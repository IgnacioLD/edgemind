// SPDX-License-Identifier: GPL-3.0-or-later
package com.nico.assistant.data.local

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import timber.log.Timber
import java.io.File
import java.io.RandomAccessFile
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import javax.inject.Inject
import javax.inject.Singleton

// Downloads one artifact with resume, and only gives it its real name once the size and SHA-256
// match. Bytes arrive in `<name>.part`; an interrupted download continues from there, and a file
// that fails verification is deleted so the next attempt starts clean.
@Singleton
class ModelDownloader @Inject constructor() {
    sealed class DownloadProgress {
        data class Progress(val bytesDone: Long) : DownloadProgress()
        data object Complete : DownloadProgress()
        data class Failed(val message: String) : DownloadProgress()
    }

    fun download(artifact: Artifact, destination: File): Flow<DownloadProgress> = flow {
        destination.parentFile?.mkdirs()
        val part = File(destination.path + ".part")
        if (part.length() > artifact.bytes) part.delete()
        try {
            if (part.length() < artifact.bytes) fetch(artifact, part) { emit(DownloadProgress.Progress(it)) }
            if (part.length() != artifact.bytes || sha256(part) != artifact.sha256) {
                part.delete()
                emit(DownloadProgress.Failed("${destination.name} arrived damaged. Try again."))
            } else if (part.renameTo(destination)) {
                emit(DownloadProgress.Complete)
            } else {
                emit(DownloadProgress.Failed("Could not save ${destination.name}."))
            }
        } catch (e: Exception) {
            Timber.e(e, "Download of ${artifact.path} failed")
            emit(DownloadProgress.Failed(e.message ?: e.javaClass.simpleName))
        }
    }.flowOn(Dispatchers.IO)

    private suspend fun fetch(artifact: Artifact, part: File, onProgress: suspend (Long) -> Unit) {
        val resumeFrom = part.length()
        val connection = (URL(artifact.url).openConnection() as HttpURLConnection).apply {
            connectTimeout = CONNECT_TIMEOUT_MS
            readTimeout = READ_TIMEOUT_MS
            instanceFollowRedirects = true
            if (resumeFrom > 0) setRequestProperty("Range", "bytes=$resumeFrom-")
        }
        try {
            val code = connection.responseCode
            Timber.i("${artifact.path}: HTTP $code (resuming from $resumeFrom)")
            // 200 on a ranged request means the server ignored the range: start over.
            val append = code == HttpURLConnection.HTTP_PARTIAL
            check(append || code == HttpURLConnection.HTTP_OK) { "Server returned HTTP $code" }
            connection.inputStream.use { input ->
                RandomAccessFile(part, "rw").use { file ->
                    if (append) file.seek(resumeFrom) else file.setLength(0)
                    val buffer = ByteArray(BUFFER_SIZE)
                    var done = if (append) resumeFrom else 0L
                    var lastEmittedAt = 0L
                    while (true) {
                        val read = input.read(buffer)
                        if (read == -1) break
                        file.write(buffer, 0, read)
                        done += read
                        val now = System.currentTimeMillis()
                        if (now - lastEmittedAt >= EMIT_INTERVAL_MS) {
                            onProgress(done)
                            lastEmittedAt = now
                        }
                    }
                }
            }
        } finally {
            connection.disconnect()
        }
    }

    private fun sha256(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { input ->
            val buffer = ByteArray(BUFFER_SIZE)
            while (true) {
                val read = input.read(buffer)
                if (read == -1) break
                digest.update(buffer, 0, read)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    private companion object {
        const val BUFFER_SIZE = 64 * 1024
        const val CONNECT_TIMEOUT_MS = 30_000
        const val READ_TIMEOUT_MS = 60_000
        const val EMIT_INTERVAL_MS = 250L
    }
}
