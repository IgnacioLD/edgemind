// SPDX-License-Identifier: GPL-3.0-or-later
package com.vela.assistant.data.local

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import com.k2fsa.sherpa.onnx.OfflineTts
import com.k2fsa.sherpa.onnx.OfflineTtsConfig
import com.k2fsa.sherpa.onnx.OfflineTtsModelConfig
import com.k2fsa.sherpa.onnx.OfflineTtsVitsModelConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import timber.log.Timber
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

// Neural voice: a Piper model run through sherpa-onnx, one per language, played as it is
// synthesized. speak() returns when the audio has actually finished playing, which is what lets
// the voice overlay reopen the microphone at the right moment.
@Singleton
class PiperVoice @Inject constructor(
    private val files: ModelFileManager,
    private val lang: AppLanguage,
) {
    private val lock = Mutex()
    private var loaded: Pair<String, OfflineTts>? = null
    @Volatile private var stopped = false
    @Volatile private var track: AudioTrack? = null

    fun isAvailable(): Boolean = model(lang.tag.value) != null

    suspend fun speak(text: String) = withContext(Dispatchers.Default) {
        lock.withLock {
            stopped = false
            val started = System.currentTimeMillis()
            val tts = load(lang.tag.value) ?: return@withLock
            val out = AudioTrack(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_ASSISTANT)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                    .build(),
                AudioFormat.Builder()
                    .setEncoding(AudioFormat.ENCODING_PCM_FLOAT)
                    .setSampleRate(tts.sampleRate())
                    .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                    .build(),
                AudioTrack.getMinBufferSize(tts.sampleRate(), AudioFormat.CHANNEL_OUT_MONO, AudioFormat.ENCODING_PCM_FLOAT),
                AudioTrack.MODE_STREAM,
                AudioManager.AUDIO_SESSION_ID_GENERATE,
            )
            track = out
            try {
                out.play()
                var frames = 0
                var first = true
                // Sentences arrive one at a time, so a long web answer starts playing after the
                // first sentence instead of after the whole text. Returning 0 aborts synthesis.
                // An object, not a lambda: the native side looks up invoke(float[]) by its exact
                // signature, which compiled lambdas do not have. (Keep it from R8 in release.)
                val onSamples = object : (FloatArray) -> Int {
                    override fun invoke(samples: FloatArray): Int {
                        if (first) Timber.i("Voice started after ${System.currentTimeMillis() - started}ms")
                        first = false
                        if (!stopped) frames += out.write(samples, 0, samples.size, AudioTrack.WRITE_BLOCKING).coerceAtLeast(0)
                        return if (stopped) 0 else 1
                    }
                }
                tts.generateWithCallback(text, 0, 1.0f, onSamples)
                // write() returns once the samples are queued; wait for them to leave the speaker.
                while (!stopped && out.playbackHeadPosition < frames) delay(20)
            } finally {
                track = null
                runCatching { out.pause() }
                out.release()
            }
        }
    }

    fun stop() {
        stopped = true
        runCatching { track?.pause() }
    }

    private fun model(tag: String): File? = files.voiceDir(tag).let { dir ->
        dir.listFiles { f -> f.extension == "onnx" }?.firstOrNull()?.takeIf { File(dir, "tokens.txt").exists() }
    }

    private fun load(tag: String): OfflineTts? {
        loaded?.let { (current, tts) -> if (current == tag) return tts else tts.release() }
        loaded = null
        val onnx = model(tag) ?: return null
        val dir = files.voiceDir(tag)
        return OfflineTts(
            config = OfflineTtsConfig(
                model = OfflineTtsModelConfig(
                    vits = OfflineTtsVitsModelConfig(
                        model = onnx.absolutePath,
                        tokens = File(dir, "tokens.txt").absolutePath,
                        dataDir = files.espeakDataDir().absolutePath,
                    ),
                    numThreads = 4,
                ),
            ),
        ).also { loaded = tag to it }
    }
}
