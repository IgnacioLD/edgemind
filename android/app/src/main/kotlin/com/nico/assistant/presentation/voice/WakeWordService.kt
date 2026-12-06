// SPDX-License-Identifier: GPL-3.0-or-later
package com.nico.assistant.presentation.voice

import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import android.os.SystemClock
import com.k2fsa.sherpa.onnx.SileroVadModelConfig
import com.k2fsa.sherpa.onnx.Vad
import com.k2fsa.sherpa.onnx.VadModelConfig
import com.nico.assistant.R
import com.nico.assistant.data.local.AndroidTtsEngine
import com.nico.assistant.data.local.AppLanguage
import com.nico.assistant.data.local.AudioRecorder
import com.nico.assistant.data.local.ModelFileManager
import com.nico.assistant.data.local.SpeechSegmenter
import com.nico.assistant.data.local.SpeechToText
import com.nico.assistant.data.local.ToolPreferences
import com.nico.assistant.data.local.wakeCommand
import com.nico.assistant.domain.model.InferenceRequest
import com.nico.assistant.domain.model.InferenceResult
import com.nico.assistant.domain.repository.ModelRepository
import com.nico.assistant.presentation.MainActivity
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import timber.log.Timber
import javax.inject.Inject

// Hands-free trigger. Keeps the microphone open, lets Silero cut the stream into utterances and
// has Parakeet transcribe each one; an utterance that opens with the wake word is answered.
// "Nico, set a timer for five minutes" works in one breath; "Nico" alone chimes and takes the next
// utterance as the request. Nothing is transcribed or kept unless someone is speaking.
@AndroidEntryPoint
class WakeWordService : Service() {

    @Inject lateinit var recorder: AudioRecorder
    @Inject lateinit var speech: SpeechToText
    @Inject lateinit var files: ModelFileManager
    @Inject lateinit var repository: ModelRepository
    @Inject lateinit var tts: AndroidTtsEngine
    @Inject lateinit var lang: AppLanguage

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var job: Job? = null
    // Without it the CPU sleeps a few seconds after the screen turns off and listening stops.
    private val wakeLock by lazy {
        getSystemService(PowerManager::class.java).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "nico:wakeword")
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val type = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE else 0
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) startForeground(1, notification(), type) else startForeground(1, notification())
        } catch (e: Exception) {
            // Android 14 refuses a microphone service started from the background (e.g. a sticky
            // restart). The listener comes back the next time the app is opened.
            Timber.w(e, "Wake word cannot start now")
            stopSelf()
            return START_NOT_STICKY
        }
        if (!recorder.hasMicPermission() || !speech.isAvailable() || !files.isModelPresent()) {
            Timber.w("Wake word needs the microphone permission and the downloaded models")
            stopSelf()
            return START_NOT_STICKY
        }
        if (!wakeLock.isHeld) wakeLock.acquire()
        if (job == null) job = scope.launch { runCatching { listen() }.onFailure { Timber.e(it, "Wake word listener died") } }
        return START_STICKY
    }

    override fun onDestroy() {
        scope.cancel()
        if (wakeLock.isHeld) wakeLock.release()
        super.onDestroy()
    }

    @SuppressLint("MissingPermission") // checked in onStartCommand
    private suspend fun listen() {
        speech.preload()
        val vad = Vad(
            assetManager = assets,
            config = VadModelConfig(
                sileroVadModelConfig = SileroVadModelConfig(model = "silero_vad.onnx", windowSize = WINDOW),
                sampleRate = SAMPLE_RATE,
                numThreads = 1,
            ),
        )
        val rec = AudioRecord(
            MediaRecorder.AudioSource.VOICE_RECOGNITION, SAMPLE_RATE, AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT, maxOf(AudioRecord.getMinBufferSize(SAMPLE_RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT), SAMPLE_RATE * 2),
        )
        val segmenter = SpeechSegmenter(windowMs = WINDOW * 1000 / SAMPLE_RATE)
        val bytes = ByteArray(WINDOW * 2)
        val floats = FloatArray(WINDOW)
        // After the bare name, the next utterance is the request until this uptime passes.
        var requestUntil = 0L
        var floor = Float.MAX_VALUE
        try {
            rec.startRecording()
            Timber.i("Wake word listening")
            while (scope.isActive) {
                var got = 0
                while (got < bytes.size) {
                    val n = rec.read(bytes, got, bytes.size - got)
                    if (n <= 0) error("AudioRecord.read returned $n")
                    got += n
                }
                // The overlay or push-to-talk owns the conversation; do not answer it twice.
                if (recorder.recording || overlayOpen) {
                    segmenter.reset()
                    continue
                }
                var energy = 0f
                for (i in 0 until WINDOW) {
                    floats[i] = ((bytes[2 * i + 1].toInt() shl 8) or (bytes[2 * i].toInt() and 0xFF)) / 32768f
                    energy += floats[i] * floats[i]
                }
                // Battery: a quiet room is most of the day, and it is settled here without running
                // the VAD network 31 times a second.
                // The floor follows the room: it drops to any quieter window at once and creeps up
                // about 10% a second, so steady noise (traffic, a fan) becomes the new silence.
                // A window of digital zeros (the microphone starting up) must not pin the floor at zero.
                floor = if (energy < floor) maxOf(energy, QUIET_ENERGY / 100) else floor * 1.003f
                val quiet = !segmenter.active && energy < maxOf(floor * ABOVE_FLOOR, QUIET_ENERGY)
                val utterance = segmenter.feed(bytes, !quiet && vad.compute(floats) >= SPEECH_PROBABILITY) ?: continue
                val awaiting = SystemClock.uptimeMillis() < requestUntil
                // Battery: the name is in the first words, so long talk that is not for us (TV,
                // conversation) costs a short transcription instead of a full one.
                if (!awaiting && utterance.size > PREFIX_BYTES && wakeCommand(speech.transcribe(utterance.copyOf(PREFIX_BYTES))) == null) continue
                val heard = speech.transcribe(utterance)
                val request = if (awaiting && heard.isNotBlank()) heard else wakeCommand(heard) ?: continue
                tts.playConfirmChime()
                // As the default assistant, hand over to the overlay: it shows the reply and runs
                // at full speed. Otherwise answer from here, without a screen.
                if (withContext(Dispatchers.Main) { NicoVoiceInteractionService.show(request) }) {
                    requestUntil = 0L
                    segmenter.reset()
                    continue
                }
                if (request.isBlank()) {
                    requestUntil = SystemClock.uptimeMillis() + REQUEST_WINDOW_MS
                    continue
                }
                requestUntil = 0L
                // Close the microphone while answering so the reply is not heard as a new request.
                rec.stop()
                // Nico asked for something it was missing ("At what time?"): the answer needs no name.
                if (answer(request).trimEnd().endsWith("?")) requestUntil = SystemClock.uptimeMillis() + REQUEST_WINDOW_MS
                segmenter.reset()
                rec.startRecording()
            }
        } finally {
            runCatching { rec.stop() }
            rec.release()
            vad.release()
        }
    }

    // Returns what was said back.
    private suspend fun answer(request: String): String {
        var reply = ""
        runCatching {
            repository.runInference(InferenceRequest(prompt = request)).collect { result ->
                when (result) {
                    is InferenceResult.Success -> reply = result.text
                    is InferenceResult.Error -> reply = result.message
                    is InferenceResult.Loading, is InferenceResult.Streaming -> return@collect
                }
                tts.speakReplyAndAwait(reply)
            }
        }.onFailure {
            Timber.e(it, "Wake word request failed")
            reply = lang.text(R.string.tool_failed)
            tts.speakReplyAndAwait(reply)
        }
        return reply
    }

    private fun notification(): Notification {
        val manager = getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(
            NotificationChannel(CHANNEL, lang.text(R.string.wake_channel), NotificationManager.IMPORTANCE_LOW),
        )
        return Notification.Builder(this, CHANNEL)
            .setSmallIcon(R.drawable.ic_stat_nico)
            .setContentTitle(lang.text(R.string.wake_listening))
            .setOngoing(true)
            .setContentIntent(
                PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE),
            )
            .build()
    }

    companion object {
        private const val CHANNEL = "wake_word"
        private const val SAMPLE_RATE = 16_000
        private const val WINDOW = 512 // samples; the size Silero is trained on at 16 kHz
        private const val SPEECH_PROBABILITY = 0.5f
        private const val REQUEST_WINDOW_MS = 8_000L
        // Below about -50 dBFS is silence whatever the floor says.
        private const val QUIET_ENERGY = WINDOW * 0.003f * 0.003f
        // A window must carry four times the floor's energy (6 dB) to be worth asking the VAD.
        private const val ABOVE_FLOOR = 4f
        private const val PREFIX_BYTES = 3 * SAMPLE_RATE * 2 // three seconds of 16-bit audio

        // Set by the overlay while it is on screen.
        @Volatile var overlayOpen = false

        // Call only while the app is on screen: Android 14 blocks microphone services otherwise.
        fun sync(context: Context, preferences: ToolPreferences) {
            val intent = Intent(context, WakeWordService::class.java)
            if (preferences.wakeWordEnabled.value) {
                runCatching { context.startForegroundService(intent) }.onFailure { Timber.w(it, "Wake word start refused") }
            } else {
                context.stopService(intent)
            }
        }
    }
}
