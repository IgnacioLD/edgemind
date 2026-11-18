package com.vela.assistant.presentation.voice

import android.content.Context
import android.os.Bundle
import android.service.voice.VoiceInteractionSession
import android.view.View
import android.widget.Button
import android.widget.ImageButton
import android.widget.TextView
import com.vela.assistant.R
import com.vela.assistant.data.local.AndroidTtsEngine
import com.vela.assistant.data.local.AudioRecorder
import com.vela.assistant.data.local.Gemma4ModelWrapper
import com.vela.assistant.domain.model.InferenceRequest
import com.vela.assistant.domain.model.InferenceResult
import com.vela.assistant.domain.repository.ModelRepository
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.launch
import timber.log.Timber

// Overlay session that runs when the user invokes the assistant (long-press home / assist
// gesture) once Vela is the device's default Assistant. The "wake word" is the system
// trigger itself — implementing a real always-on wake word would need Porcupine or similar.
//
// Choreographed flow inspired by the user's order-taking UX request:
//   1. Trigger fires → session shown.
//   2. If model isn't loaded yet, speak "Cargando" / "Loading" while preloading concurrently.
//   3. The moment the model is ready, recording starts immediately — no second prompt. The
//      status TextView flips to "Listening…" as the visual cue. Skipping the spoken "Dime"
//      removes a ~700 ms gap and is what the user explicitly requested.
//   4. Recording stops on mic-tap OR a hard 12-second cap (no VAD on-device).
//   5. We speak a short ack ("Vale" / "OK") so the user knows we heard them, then send audio
//      to Gemma; the final response is spoken via TTS; session auto-dismisses.
//
// Locale picks Spanish prompts when device locale is es-*; otherwise English.
//
// Hilt note: VoiceInteractionSession isn't an Android component Hilt can directly inject, so
// dependencies come via an EntryPoint accessed off the application context.
class VelaVoiceInteractionSession(
    context: Context,
) : VoiceInteractionSession(context) {

    @EntryPoint
    @InstallIn(SingletonComponent::class)
    interface Deps {
        fun audioRecorder(): AudioRecorder
        fun tts(): AndroidTtsEngine
        fun modelRepository(): ModelRepository
        fun gemma(): Gemma4ModelWrapper
    }

    private val deps: Deps by lazy {
        EntryPointAccessors.fromApplication(context.applicationContext, Deps::class.java)
    }
    private val scope = CoroutineScope(Dispatchers.Main + SupervisorJob())

    private var statusView: TextView? = null
    private var responseView: TextView? = null
    private var micButton: ImageButton? = null

    private var orchestratorJob: Job? = null
    @Volatile private var recording: Boolean = false
    @Volatile private var stopRequested: Boolean = false

    private val loadingPrompt = "Loading"
    private val ackPrompt = "OK"
    private val listeningStatus = "Listening…"
    private val thinkingStatus = "Thinking…"
    private val speakingStatus = "Speaking…"

    override fun onCreateContentView(): View {
        val view = layoutInflater.inflate(R.layout.voice_overlay, null)
        statusView = view.findViewById(R.id.voice_status)
        responseView = view.findViewById(R.id.voice_response)
        micButton = view.findViewById(R.id.voice_mic)

        // The mic button is now a "stop early" affordance during auto-listening. Tap to send
        // what was captured so far.
        micButton?.setOnClickListener {
            if (recording) stopRequested = true
        }

        view.findViewById<Button>(R.id.voice_close).setOnClickListener { finishGracefully() }
        return view
    }

    override fun onShow(args: Bundle?, showFlags: Int) {
        super.onShow(args, showFlags)
        responseView?.text = ""
        orchestratorJob = scope.launch { runOrchestratedFlow() }
    }

    override fun onHide() {
        cancelAllWork()
        super.onHide()
    }

    private suspend fun runOrchestratedFlow() {
        try {
            // Step 1: load (or skip if already warm).
            if (!deps.gemma().isLoaded()) {
                setStatus(loadingPrompt)
                // Speak + preload concurrently. Whichever finishes first waits for the other.
                val ttsJob = scope.async { deps.tts().speakAndAwait(loadingPrompt) }
                val preloadJob = scope.async {
                    runCatching { deps.gemma().preload() }
                        .onFailure { Timber.e(it, "Voice session preload failed") }
                }
                ttsJob.await()
                preloadJob.await()
            } else {
                Timber.i("Model already loaded; skipping 'Cargando' prompt")
            }

            // Step 2: listen, answer, then keep the session open for a short follow-up so a
            // multi-part request ("set a timer" -> "for ten minutes") works without re-triggering
            // the assistant. Silence on the follow-up window closes the session.
            var firstTurn = true
            var turn = 0
            while (turn < MAX_TURNS) {
                setStatus(listeningStatus)
                val recording = recordWithCap(
                    capMs = if (firstTurn) FIRST_TURN_CAP_MS else FOLLOW_UP_CAP_MS,
                    noSpeechTimeoutMs = if (firstTurn) 0L else FOLLOW_UP_NO_SPEECH_MS,
                )
                if (recording.speechMs <= 0L) {
                    if (firstTurn) {
                        setStatus("I didn't hear anything.")
                        delay(1200)
                    }
                    break
                }

                setStatus(thinkingStatus)
                if (firstTurn) {
                    // Spoken ack bridges the prefill+decode gap on the first turn.
                    deps.tts().speakAndAwait(ackPrompt)
                } else {
                    // Follow-ups: a chime is enough, and much faster than repeating "OK".
                    deps.tts().playConfirmChime()
                }
                if (!processAudio(recording.pcm)) break
                firstTurn = false
                turn++
                // Let the audio route settle after TTS before reopening the mic.
                delay(FOLLOW_UP_SETTLE_MS)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Throwable) {
            Timber.e(e, "Orchestrated voice flow failed")
            setStatus("Error: ${e.message}")
            delay(2000)
        }
        finishGracefully()
    }

    private suspend fun recordWithCap(capMs: Long, noSpeechTimeoutMs: Long): AudioRecorder.Recording {
        if (!deps.audioRecorder().hasMicPermission()) {
            setStatus("Mic permission missing.")
            return AudioRecorder.Recording(ByteArray(0), 0L)
        }
        recording = true
        stopRequested = false
        // Hard cap as a safety net in case the user is in a noisy environment where the RMS
        // never drops below the silence threshold. VAD is the primary stop signal.
        val capJob = scope.launch {
            delay(capMs)
            stopRequested = true
        }
        return try {
            deps.audioRecorder().recordUntilStop(
                stopSignal = { stopRequested },
                silenceTimeoutMs = SILENCE_TIMEOUT_MS,
                minSpeechMs = MIN_SPEECH_MS,
                silenceRmsThreshold = SILENCE_RMS_THRESHOLD,
                noSpeechTimeoutMs = noSpeechTimeoutMs,
            )
        } finally {
            recording = false
            capJob.cancel()
        }
    }

    // Returns true when a reply was spoken and the session may continue with a follow-up.
    private suspend fun processAudio(pcm: ByteArray): Boolean {
        setStatus(thinkingStatus)

        var answered = true
        val accumulated = StringBuilder()
        deps.modelRepository()
            .runInference(InferenceRequest(prompt = "", audioPcm = pcm))
            .catch { error ->
                Timber.e(error, "Voice inference failed")
                setStatus("Error: ${error.message}")
                answered = false
            }
            .collect { result ->
                when (result) {
                    is InferenceResult.Loading -> Unit
                    is InferenceResult.Streaming -> {
                        accumulated.append(result.text)
                        responseView?.text = accumulated.toString()
                    }
                    is InferenceResult.Success -> {
                        responseView?.text = result.text
                        setStatus(speakingStatus)
                        // Match the voice to whatever language Gemma chose. Without this the
                        // overlay reads Spanish replies with the device's default English voice.
                        deps.tts().speakInDetectedLanguageAndAwait(result.text)
                    }
                    is InferenceResult.Error -> {
                        setStatus(result.message)
                        delay(2000)
                        answered = false
                    }
                }
            }
        return answered
    }

    private fun setStatus(text: String) {
        statusView?.text = text
    }

    private fun cancelAllWork() {
        recording = false
        stopRequested = true
        orchestratorJob?.cancel()
        deps.audioRecorder().stop()
        deps.tts().stop()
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
        // If the user stays silent this long after a reply, close the session instead of making
        // them wait out the hard cap.
        const val FOLLOW_UP_NO_SPEECH_MS = 3_000L
        const val FOLLOW_UP_SETTLE_MS = 200L
        // First turn + 3 follow-ups. Keeps a runaway session from pinning the mic open.
        const val MAX_TURNS = 4
        const val SILENCE_TIMEOUT_MS = 1_500L  // ms of trailing silence before auto-stop
        const val MIN_SPEECH_MS = 700L         // require at least this much speech first
        const val SILENCE_RMS_THRESHOLD = 500  // sub-threshold = silence (16-bit signed)
    }
}
