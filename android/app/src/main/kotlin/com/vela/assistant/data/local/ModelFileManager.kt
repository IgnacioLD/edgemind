package com.vela.assistant.data.local

import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

// Resolves where the Gemma 4 .litertlm file lives on disk.
// Completion is tracked via a `.ok` sentinel rather than a size comparison: the HF resolve URL
// redirects through a CDN whose Content-Length we don't know in advance, and a hardcoded size
// would make us mis-classify a complete file as partial and try to resume past EOF (HTTP 416).
@Singleton
class ModelFileManager @Inject constructor(
    @ApplicationContext private val context: Context,
) {
    val modelFile: File
        get() = File(context.getExternalFilesDir(MODELS_SUBDIR), MODEL_FILENAME)

    // Parakeet's encoder, decoder, joiner and tokens.txt, unpacked.
    val speechDir: File
        get() = File(modelFile.parentFile, "parakeet")

    // An unpacked Piper voice for one language: the .onnx, tokens.txt and espeak-ng-data.
    fun voiceDir(languageTag: String): File = File(modelFile.parentFile, "voice-$languageTag")

    val completionMarker: File
        get() = File(modelFile.parentFile, "${modelFile.name}.ok")

    val downloadUrl: String = "https://huggingface.co/${HF_REPO}/resolve/main/$MODEL_FILENAME"

    fun isModelPresent(): Boolean = modelFile.exists() && completionMarker.exists()

    fun isPartialDownloadPresent(): Boolean = modelFile.exists() && !completionMarker.exists()

    fun markComplete() {
        try {
            completionMarker.parentFile?.mkdirs()
            completionMarker.writeText("${System.currentTimeMillis()}\n${modelFile.length()}")
        } catch (e: Exception) {
            // Sentinel write failure is non-fatal; next launch will reattempt the download but
            // benefit from byte-range resume.
        }
    }

    fun clearAll() {
        modelFile.delete()
        completionMarker.delete()
    }

    private companion object {
        // shortcut: no hosted file yet, the router is pushed over adb; set the repo once the fine-tune is published.
        const val HF_REPO = "litert-community/functiongemma-270m-ft-mobile-actions"
        const val MODEL_FILENAME = "vela-router.litertlm"
        const val MODELS_SUBDIR = "models"
    }
}
