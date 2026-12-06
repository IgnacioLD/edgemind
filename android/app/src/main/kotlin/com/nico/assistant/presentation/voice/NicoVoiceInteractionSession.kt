package com.nico.assistant.presentation.voice

import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.os.Bundle
import android.service.voice.VoiceInteractionSession
import android.view.View
import android.widget.Button
import android.widget.ImageButton
import android.widget.TextView
import com.nico.assistant.R
import com.nico.assistant.data.local.AndroidTtsEngine
import com.nico.assistant.data.local.AppLanguage
import com.nico.assistant.data.local.AudioRecorder
import com.nico.assistant.data.local.ModelFileManager
import com.nico.assistant.data.local.RouterModel
import com.nico.assistant.data.local.SpeechToText
import com.nico.assistant.domain.model.InferenceRequest
import com.nico.assistant.domain.model.InferenceResult
import com.nico.assistant.domain.repository.ModelRepository
import com.nico.assistant.presentation.MainActivity
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.launch
import timber.log.Timber

// Overlay session that runs when the user invokes the assistant (long-press home / assist gesture)
// once Nico is the device's default assistant.
//
// Flow: the microphone opens at once while the models warm up in the background; when the user
// stops talking a chime confirms, the request is transcribed, routed and run, and the reply is
// spoken. The session then listens briefly for a follow-up and closes on silence.
//
// Hilt note: VoiceInteractionSession isn't an Android component Hilt can directly inject, so
// dependencies come via an EntryPoint accessed off the application context.
class NicoVoiceInteractionSession(
    context: Context,
) : VoiceInteractionSession(context) {

    @EntryPoint
    @InstallIn(SingletonComponent::class)
    interface Deps {
        fun audioRecorder(): AudioRecorder
        fun tts(): AndroidTtsEngine
        fun modelRepository(): ModelRepository
        fun router(): RouterModel
        fun speech(): SpeechToText
        fun files(): ModelFileManager
        fun lang(): AppLanguage
    }

    private val deps: Deps by lazy {
        EntryPointAccessors.fromApplication(context.applicationContext, Deps::class.java)
    }
    private val scope = CoroutineScope(Dispatchers.Main + SupervisorJob())
    private val audioManager by lazy { context.getSystemService(Context.AUDIO_SERVICE) as AudioManager }
    // Duck, not pause: "pause the music" must still find the music playing.
    private val focusRequest by lazy {
        AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK)
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_ASSISTANT)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                    .build(),
            )
            .build()
    }

    private var statusView: TextView? = null
    private var responseView: TextView? = null
    private var micButton: ImageButton? = null

    private var orchestratorJob: Job? = null
    @Volatile private var recording: Boolean = false
    @Volatile private var stopRequested: Boolean = false

    override fun onCreateContentView(): View {
        val view = layoutInflater.inflate(R.layout.voice_overlay, null)
        statusView = view.findViewById(R.id.voice_status)
        responseView = view.findViewById(R.id.voice_response)
        micButton = view.findViewById(R.id.voice_mic)

        // Tap the mic to send what was captured so far instead of waiting for silence.
        micButton?.setOnClickListener {
            if (recording) stopRequested = true
        }

        view.findViewById<Button>(R.id.voice_close).setOnClickListener { finishGracefully() }
        return view
    }

    override fun onShow(args: Bundle?, showFlags: Int) {
        super.onShow(args, showFlags)
        responseView?.text = ""
        // A second trigger while a turn is running restarts it rather than running two.
        cancelAllWork()
        WakeWordService.overlayOpen = true
        audioManager.requestAudioFocus(focusRequest)
        // Set when the wake word already heard the request ("Nico, what time is it").
        val heard = args?.getString(NicoVoiceInteractionService.EXTRA_REQUEST)
        orchestratorJob = scope.launch { runOrchestratedFlow(heard) }
    }

    override fun onHide() {
        cancelAllWork()
        WakeWordService.overlayOpen = false
        audioManager.abandonAudioFocusRequest(focusRequest)
        super.onHide()
    }

    private suspend fun runOrchestratedFlow(heard: String?) {
        try {
            if (!deps.files().isModelPresent() || !deps.speech().isAvailable()) {
                // Nothing to listen with. Say so and take the user to the download screen.
                say(R.string.voice_models_missing)
                context.startActivity(Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                finishGracefully()
                return
            }
            if (!deps.audioRecorder().hasMicPermission()) {
                say(R.string.voice_mic_missing)
                finishGracefully()
                return
            }
            // Warm both models while the user is still talking.
            scope.launch {
                runCatching { deps.router().preload() }.onFailure { Timber.e(it, "Router preload failed") }
            }
            scope.launch {
                runCatching { deps.speech().preload() }.onFailure { Timber.e(it, "Speech preload failed") }
            }

            // Listen, answer, then stay open briefly so a second request needs no new trigger.
            var turn = 0
            while (turn < MAX_TURNS) {
                val request = if (turn == 0 && !heard.isNullOrBlank()) {
                    InferenceRequest(prompt = heard)
                } else {
                    setStatus(R.string.voice_listening)
                    val take = record(
                        capMs = if (turn == 0) FIRST_TURN_CAP_MS else FOLLOW_UP_CAP_MS,
                        noSpeechTimeoutMs = if (turn == 0) FIRST_NO_SPEECH_MS else FOLLOW_UP_NO_SPEECH_MS,
                    )
                    if (take.speechMs <= 0L) {
                        if (turn == 0) say(R.string.voice_nothing_heard)
                        break
                    }
                    deps.tts().playConfirmChime()
                    InferenceRequest(prompt = "", audioPcm = take.pcm)
                }
                if (!answer(request)) break
                turn++
                // Let the audio route settle after speech before reopening the mic.
                delay(FOLLOW_UP_SETTLE_MS)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Throwable) {
            Timber.e(e, "Voice flow failed")
            say(R.string.tool_failed)
        }
        finishGracefully()
    }

    private suspend fun record(capMs: Long, noSpeechTimeoutMs: Long): AudioRecorder.Recording {
        recording = true
        stopRequested = false
        // Safety net for a noisy room where silence never registers.
        val capJob = scope.launch {
            delay(capMs)
            stopRequested = true
        }
        return try {
            deps.audioRecorder().recordUntilStop(
                stopSignal = { stopRequested },
                silenceTimeoutMs = SILENCE_TIMEOUT_MS,
                minSpeechMs = MIN_SPEECH_MS,
                noSpeechTimeoutMs = noSpeechTimeoutMs,
            )
        } finally {
            recording = false
            capJob.cancel()
        }
    }

    // Returns true when a reply was spoken and the session may continue with a follow-up.
    private suspend fun answer(request: InferenceRequest): Boolean {
        setStatus(R.string.voice_thinking)
        var answered = false
        deps.modelRepository()
            .runInference(request)
            .catch { error ->
                Timber.e(error, "Voice inference failed")
                say(R.string.tool_failed)
            }
            .collect { result ->
                when (result) {
                    is InferenceResult.Loading, is InferenceResult.Streaming -> Unit
                    is InferenceResult.Success -> {
                        responseView?.text = result.text
                        setStatus(R.string.voice_speaking)
                        deps.tts().speakReplyAndAwait(result.text)
                        answered = true
                    }
                    // Errors are spoken as well as shown: the user is usually not looking.
                    is InferenceResult.Error -> {
                        responseView?.text = result.message
                        deps.tts().speakReplyAndAwait(result.message)
                    }
                }
            }
        return answered
    }

    private suspend fun say(id: Int) {
        val text = deps.lang().text(id)
        statusView?.text = text
        deps.tts().speakReplyAndAwait(text)
    }

    private fun setStatus(id: Int) {
        statusView?.text = deps.lang().text(id)
    }

    private fun cancelAllWork() {
        recording = false
        stopRequested = true
        orchestratorJob?.cancel()
        deps.audioRecorder().stop()
        deps.tts().stop()
        // Abort a decode in flight; otherwise it keeps the CPU and blocks the next trigger.
        deps.router().cancel()
    }

    private fun finishGracefully() {
        cancelAllWork()
        finish()
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }

    private companion object {
        const val FIRST_TURN_CAP_MS = 12_000L
        const val FOLLOW_UP_CAP_MS = 10_000L
        // Silence this long with nothing said closes the session instead of waiting out the cap.
        const val FIRST_NO_SPEECH_MS = 5_000L
        const val FOLLOW_UP_NO_SPEECH_MS = 3_000L
        const val FOLLOW_UP_SETTLE_MS = 200L
        // First turn + 3 follow-ups. Keeps a runaway session from pinning the mic open.
        const val MAX_TURNS = 4
        const val SILENCE_TIMEOUT_MS = 1_500L  // ms of trailing silence before auto-stop
        const val MIN_SPEECH_MS = 700L         // require at least this much speech first
    }
}
