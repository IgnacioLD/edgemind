// SPDX-License-Identifier: GPL-3.0-or-later
package com.nico.assistant.data.local

import com.k2fsa.sherpa.onnx.FeatureConfig
import com.k2fsa.sherpa.onnx.OfflineModelConfig
import com.k2fsa.sherpa.onnx.OfflineRecognizer
import com.k2fsa.sherpa.onnx.OfflineRecognizerConfig
import com.k2fsa.sherpa.onnx.OfflineTransducerModelConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import timber.log.Timber
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

// On-device speech-to-text: Parakeet TDT v3 (int8) through sherpa-onnx. One model covers all of
// Nico's languages and detects which one is spoken, so there is nothing to configure per locale.
@Singleton
class SpeechToText @Inject constructor(
    private val files: ModelFileManager,
) {
    private val lock = Mutex()
    private var recognizer: OfflineRecognizer? = null

    fun isAvailable(): Boolean =
        listOf("encoder.int8.onnx", "decoder.int8.onnx", "joiner.int8.onnx", TOKENS).all { File(files.speechDir, it).exists() }

    suspend fun preload() = withContext(Dispatchers.Default) { lock.withLock { load() } }

    // Takes 16 kHz mono 16-bit little-endian PCM, the format AudioRecorder produces.
    suspend fun transcribe(pcm: ByteArray): String = withContext(Dispatchers.Default) {
        lock.withLock {
            val started = System.currentTimeMillis()
            val samples = FloatArray(pcm.size / 2) { i ->
                ((pcm[2 * i + 1].toInt() shl 8) or (pcm[2 * i].toInt() and 0xff)) / 32768f
            }
            val model = load()
            val stream = model.createStream()
            try {
                stream.acceptWaveform(samples, SAMPLE_RATE)
                model.decode(stream)
                model.getResult(stream).text.trim().also {
                    Timber.i("Heard in ${System.currentTimeMillis() - started}ms (${samples.size / SAMPLE_RATE}s of audio): $it")
                }
            } finally {
                stream.release()
            }
        }
    }

    private fun load(): OfflineRecognizer = recognizer ?: run {
        val started = System.currentTimeMillis()
        fun path(name: String) = File(files.speechDir, name).absolutePath
        OfflineRecognizer(
            config = OfflineRecognizerConfig(
                featConfig = FeatureConfig(sampleRate = SAMPLE_RATE, featureDim = 80),
                modelConfig = OfflineModelConfig(
                    transducer = OfflineTransducerModelConfig(
                        encoder = path("encoder.int8.onnx"),
                        decoder = path("decoder.int8.onnx"),
                        joiner = path("joiner.int8.onnx"),
                    ),
                    tokens = path(TOKENS),
                    modelType = "nemo_transducer",
                    numThreads = 4,
                ),
            ),
        ).also {
            recognizer = it
            Timber.i("Speech-to-text ready in ${System.currentTimeMillis() - started}ms")
        }
    }

    private companion object {
        const val SAMPLE_RATE = 16_000
        const val TOKENS = "tokens.txt"
    }
}
