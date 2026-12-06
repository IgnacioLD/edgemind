package com.nico.assistant.data.local

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import androidx.core.content.ContextCompat
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import com.k2fsa.sherpa.onnx.SileroVadModelConfig
import com.k2fsa.sherpa.onnx.Vad
import com.k2fsa.sherpa.onnx.VadModelConfig
import timber.log.Timber
import java.io.ByteArrayOutputStream
import javax.inject.Inject
import javax.inject.Singleton

// 16 kHz mono 16-bit PCM, raw LE bytes — the format MediaPipe LlmInferenceSession.addAudio expects
// for Gemma audio modality. Caps at 30 s to match the model's max audio segment.
@Singleton
class AudioRecorder @Inject constructor(
    @ApplicationContext private val context: Context,
) {
    @Volatile private var record: AudioRecord? = null
    // Read by WakeWordService, which stands down while a push-to-talk or overlay take is running.
    @Volatile var recording = false
        private set

    fun hasMicPermission(): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
            PackageManager.PERMISSION_GRANTED

    // Recording plus how much of it was speech. Callers use speechMs to tell "user said nothing"
    // apart from "user said something quiet", which matters for follow-up listening.
    data class Recording(val pcm: ByteArray, val speechMs: Long)

    // Records PCM until any of:
    //   • the caller's stopSignal returns true (push-to-talk release, hard timer cap, etc.)
    //   • silence-based auto-stop fires (only if silenceTimeoutMs > 0)
    //   • no speech has been detected for noSpeechTimeoutMs (only if > 0)
    //   • the model's 30s hard limit is reached
    //
    // Speech is detected by Silero VAD, so music or a fan does not count as talking. At least
    // minSpeechMs of speech must be heard before trailing silence can end the take.
    @SuppressLint("MissingPermission") // checked at the call site via hasMicPermission()
    suspend fun recordUntilStop(
        stopSignal: () -> Boolean,
        silenceTimeoutMs: Long = 0L,
        minSpeechMs: Long = 700L,
        noSpeechTimeoutMs: Long = 0L,
    ): Recording = withContext(Dispatchers.IO) {
        check(hasMicPermission()) { "RECORD_AUDIO permission not granted" }

        val minBuf = AudioRecord.getMinBufferSize(SAMPLE_RATE, CHANNEL_CONFIG, AUDIO_FORMAT)
        val bufferSize = maxOf(minBuf, READ_CHUNK_BYTES)

        val rec = AudioRecord(
            MediaRecorder.AudioSource.VOICE_RECOGNITION,
            SAMPLE_RATE,
            CHANNEL_CONFIG,
            AUDIO_FORMAT,
            bufferSize,
        )
        record = rec
        recording = true

        val tracker = SilenceTracker(
            silenceTimeoutMs = silenceTimeoutMs,
            minSpeechMs = minSpeechMs,
            noSpeechTimeoutMs = noSpeechTimeoutMs,
        )

        val vad = Vad(
            assetManager = context.assets,
            config = VadModelConfig(
                sileroVadModelConfig = SileroVadModelConfig(model = "silero_vad.onnx", windowSize = VAD_WINDOW),
                sampleRate = SAMPLE_RATE,
                numThreads = 1,
            ),
        )
        val window = FloatArray(VAD_WINDOW)

        return@withContext try {
            rec.startRecording()
            val out = ByteArrayOutputStream()
            val buffer = ByteArray(READ_CHUNK_BYTES)
            val maxBytes = MAX_DURATION_SEC * SAMPLE_RATE * BYTES_PER_SAMPLE

            while (recording && !stopSignal() && out.size() < maxBytes) {
                val read = rec.read(buffer, 0, buffer.size)
                if (read > 0) {
                    out.write(buffer, 0, read)
                    val chunkMs = (read.toLong() / BYTES_PER_SAMPLE) * 1000L / SAMPLE_RATE
                    // Speech if any 32 ms window in the chunk sounds like a voice to Silero.
                    var speech = false
                    for (start in 0..read / BYTES_PER_SAMPLE - VAD_WINDOW step VAD_WINDOW) {
                        for (i in 0 until VAD_WINDOW) {
                            val at = (start + i) * BYTES_PER_SAMPLE
                            window[i] = ((buffer[at + 1].toInt() shl 8) or (buffer[at].toInt() and 0xFF)) / 32768f
                        }
                        if (vad.compute(window) >= VAD_SPEECH_PROBABILITY) speech = true
                    }
                    if (tracker.onChunk(chunkMs, speech)) {
                        Timber.i("VAD stop: speech=${tracker.speechMs}ms")
                        break
                    }
                } else if (read < 0) {
                    Timber.w("AudioRecord.read returned $read")
                    break
                }
            }
            val pcm = out.toByteArray()
            Timber.i("Audio captured: ${pcm.size} bytes (${pcm.size / BYTES_PER_SAMPLE / SAMPLE_RATE.toFloat()}s)")
            Recording(pcm, tracker.speechMs)
        } finally {
            try { rec.stop() } catch (_: IllegalStateException) {}
            rec.release()
            vad.release()
            record = null
            recording = false
        }
    }

    fun stop() {
        recording = false
    }

    private companion object {
        const val SAMPLE_RATE = 16_000
        const val CHANNEL_CONFIG = AudioFormat.CHANNEL_IN_MONO
        const val AUDIO_FORMAT = AudioFormat.ENCODING_PCM_16BIT
        const val BYTES_PER_SAMPLE = 2 // 16-bit
        const val READ_CHUNK_BYTES = 4096
        const val MAX_DURATION_SEC = 30
        const val VAD_WINDOW = 512 // samples; the size Silero is trained on at 16 kHz
        const val VAD_SPEECH_PROBABILITY = 0.5f
    }
}

// Stop decision for one take. Extracted so the thresholds are unit-testable without AudioRecord.
internal class SilenceTracker(
    private val silenceTimeoutMs: Long,
    private val minSpeechMs: Long,
    private val noSpeechTimeoutMs: Long,
) {
    var speechMs: Long = 0L
        private set
    private var silenceMs: Long = 0L

    fun onChunk(chunkMs: Long, speech: Boolean): Boolean {
        if (speech) {
            speechMs += chunkMs
            silenceMs = 0L
        } else {
            silenceMs += chunkMs
        }
        val trailingSilenceStop =
            silenceTimeoutMs > 0L && speechMs >= minSpeechMs && silenceMs >= silenceTimeoutMs
        val noSpeechStop =
            noSpeechTimeoutMs > 0L && speechMs == 0L && silenceMs >= noSpeechTimeoutMs
        return trailingSilenceStop || noSpeechStop
    }
}
