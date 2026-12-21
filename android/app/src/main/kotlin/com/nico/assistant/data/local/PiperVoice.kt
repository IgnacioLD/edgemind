// SPDX-License-Identifier: GPL-3.0-or-later
package com.nico.assistant.data.local

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import com.k2fsa.sherpa.onnx.GenerationConfig
import com.k2fsa.sherpa.onnx.OfflineTts
import com.k2fsa.sherpa.onnx.OfflineTtsConfig
import com.k2fsa.sherpa.onnx.OfflineTtsModelConfig
import com.k2fsa.sherpa.onnx.OfflineTtsSupertonicModelConfig
import com.k2fsa.sherpa.onnx.OfflineTtsVitsModelConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import timber.log.Timber
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

// Neural voice through sherpa-onnx, played as it is synthesized: Supertonic 3 (one model, the
// language passed per request) when downloaded, otherwise the Piper model of the reply language. speak() returns when the audio has actually finished playing, which is what lets
// the voice overlay reopen the microphone at the right moment.
@Singleton
class PiperVoice @Inject constructor(
    private val files: ModelFileManager,
    private val lang: AppLanguage,
    private val prefs: ToolPreferences,
) {
    private val lock = Mutex()
    private var loaded: Pair<String, OfflineTts>? = null
    @Volatile private var stopped = false
    @Volatile private var track: AudioTrack? = null

    fun isAvailable(): Boolean = files.isSupertonicPresent() || model(lang.replyTag) != null

    suspend fun speak(text: String) = withContext(Dispatchers.Default) {
        lock.withLock {
            stopped = false
            val started = System.currentTimeMillis()
            val tag = lang.replyTag
            val supertonic = files.isSupertonicPresent()
            val tts = (if (supertonic) loadSupertonic() else load(tag)) ?: return@withLock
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
                if (supertonic) {
                    // Supertonic hands back a whole chunk at once, so synthesize sentence by sentence
                    // on one thread while another plays: the first sentence sounds while the next is made.
                    val config = GenerationConfig(sid = prefs.voice.value, numSteps = steps(), extra = mapOf("lang" to tag))
                    val audio = Channel<FloatArray>(Channel.UNLIMITED)
                    coroutineScope {
                        launch {
                            try {
                                for (sentence in sentences(spokenNumbers(text, tag, speller(tag)))) {
                                    if (stopped) break
                                    audio.send(tts.generateWithConfig(sentence, config).samples)
                                }
                            } finally {
                                audio.close()
                            }
                        }
                        for (samples in audio) onSamples(samples)
                    }
                } else {
                    tts.generateWithCallback(text, 0, 1.0f, onSamples)
                }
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

    private fun loadSupertonic(): OfflineTts? {
        loaded?.let { (current, tts) -> if (current == SUPERTONIC) return tts else tts.release() }
        loaded = null
        val dir = files.supertonicDir
        val started = System.currentTimeMillis()
        return OfflineTts(
            config = OfflineTtsConfig(
                model = OfflineTtsModelConfig(
                    supertonic = OfflineTtsSupertonicModelConfig(
                        durationPredictor = File(dir, "duration_predictor.int8.onnx").absolutePath,
                        textEncoder = File(dir, "text_encoder.int8.onnx").absolutePath,
                        vectorEstimator = File(dir, "vector_estimator.int8.onnx").absolutePath,
                        vocoder = File(dir, "vocoder.int8.onnx").absolutePath,
                        ttsJson = File(dir, "tts.json").absolutePath,
                        unicodeIndexer = File(dir, "unicode_indexer.bin").absolutePath,
                        voiceStyle = File(dir, "voice.bin").absolutePath,
                    ),
                    numThreads = SUPERTONIC_THREADS,
                ),
            ),
        ).also {
            Timber.i("Supertonic ready in ${System.currentTimeMillis() - started}ms, ${it.numSpeakers()} voices")
            loaded = SUPERTONIC to it
        }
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

    private var spellers = mapOf<String, (Long, Boolean) -> String>()

    private fun speller(tag: String) = spellers[tag] ?: icuSpeller(tag).also { spellers = spellers + (tag to it) }

    private fun steps(): Int = if (prefs.naturalVoice.value) NATURAL_STEPS else FAST_STEPS

    private companion object {
        const val SUPERTONIC = "supertonic"
        // Denoising steps: 4 starts speaking in about 1-2 s on a Galaxy S22; 5 sounds fuller and
        // takes about 2.5 s. Fewer than 4 sounds broken.
        const val FAST_STEPS = 4
        const val NATURAL_STEPS = 5
        const val SUPERTONIC_THREADS = 4
    }
}

// A reply split after each . ! ? or ellipsis, so the first sentence can play while the rest is made.
internal fun sentences(text: String): List<String> =
    text.split(Regex("(?<=[.!?…])\\s+")).map { it.trim() }.filter { it.isNotEmpty() }
