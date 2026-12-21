// SPDX-License-Identifier: GPL-3.0-or-later
package com.nico.assistant.data.local

import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

// One downloadable file: where it goes, where it comes from, and what it must hash to.
data class Artifact(val path: String, val url: String, val bytes: Long, val sha256: String)

// Reads assets/models.manifest: `path|url|bytes|sha256`, with # comments.
internal fun parseManifest(text: String): List<Artifact> = text.lineSequence()
    .map { it.trim() }
    .filter { it.isNotEmpty() && !it.startsWith("#") }
    .map { line ->
        val (path, url, bytes, sha256) = line.split("|")
        Artifact(path, url, bytes.toLong(), sha256)
    }
    .toList()

// Knows where every model file lives and which ones the app language needs. A file is present
// exactly when it exists: downloads land under a temporary name and are renamed only after their
// size and SHA-256 check out (ModelDownloader), so a truncated file can never look complete.
@Singleton
class ModelFileManager @Inject constructor(
    @ApplicationContext private val context: Context,
) {
    private val dir: File get() = File(context.getExternalFilesDir(null), "models")

    private val manifest: List<Artifact> by lazy {
        parseManifest(context.assets.open("models.manifest").bufferedReader().use { it.readText() })
    }

    // shortcut: the fine-tuned router has no public URL yet, so it is not in the manifest and is
    // pushed over adb; add its manifest line once it is published.
    val modelFile: File get() = File(dir, "nico-router.litertlm")

    // Parakeet's encoder, decoder, joiner and tokens.txt.
    val speechDir: File get() = File(dir, "parakeet")

    // The Piper voice for one language: an .onnx and its tokens.txt.
    fun voiceDir(languageTag: String): File = File(dir, "voice-$languageTag")

    // Supertonic 3: one voice for every language, preferred over Piper once it is all on disk.
    val supertonicDir: File get() = File(dir, "supertonic")

    fun isSupertonicPresent(): Boolean =
        manifest.filter { it.path.startsWith("supertonic/") }.let { it.isNotEmpty() && it.all { a -> file(a).exists() } }

    fun isModelPresent(): Boolean = modelFile.exists()

    // Speech-to-text plus the voice of one language; other languages' voices are left alone.
    fun artifacts(languageTag: String): List<Artifact> =
        manifest.filter { !it.path.startsWith("voice-") || it.path.startsWith("voice-$languageTag/") }

    fun file(artifact: Artifact): File = File(dir, artifact.path)

    fun missing(languageTag: String): List<Artifact> = artifacts(languageTag).filterNot { file(it).exists() }

    // Phonemizer data every Piper voice needs. It ships in the APK (six languages, 2 MB) and is
    // unpacked once because the native library reads it from a real directory.
    fun espeakDataDir(): File {
        val target = File(context.filesDir, "espeak-ng-data")
        val done = File(target, ".unpacked")
        if (!done.exists()) {
            target.deleteRecursively()
            copyAsset("espeak-ng-data", target)
            done.createNewFile()
        }
        return target
    }

    private fun copyAsset(path: String, target: File) {
        val children = context.assets.list(path).orEmpty()
        if (children.isEmpty()) {
            target.parentFile?.mkdirs()
            context.assets.open(path).use { input -> target.outputStream().use { input.copyTo(it) } }
        } else {
            children.forEach { copyAsset("$path/$it", File(target, it)) }
        }
    }
}
