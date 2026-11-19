// SPDX-License-Identifier: GPL-3.0-or-later
package com.vela.assistant.data.local

import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.net.InetAddress
import java.net.ServerSocket
import kotlin.concurrent.thread
import java.security.MessageDigest

class ModelDownloaderTest {
    @get:Rule val tmp = TemporaryFolder()

    private val content = ByteArray(300_000) { (it * 31).toByte() }
    private val sha = MessageDigest.getInstance("SHA-256").digest(content).joinToString("") { "%02x".format(it) }
    private val ranges = mutableListOf<String?>()
    private var served = content
    private lateinit var server: ServerSocket

    // A one-file HTTP server that honours Range, on a plain socket.
    @Before
    fun start() {
        server = ServerSocket(0, 10, InetAddress.getLoopbackAddress())
        thread(isDaemon = true) {
            while (true) {
                val socket = runCatching { server.accept() }.getOrNull() ?: break
                socket.use {
                    val reader = it.getInputStream().bufferedReader()
                    val headers = generateSequence { reader.readLine()?.takeIf(String::isNotEmpty) }.toList()
                    val range = headers.firstOrNull { h -> h.startsWith("Range:", ignoreCase = true) }?.substringAfter(":")?.trim()
                    ranges += range
                    val from = range?.removePrefix("bytes=")?.removeSuffix("-")?.toInt() ?: 0
                    val body = served.copyOfRange(from, served.size)
                    val status = if (range == null) "200 OK" else "206 Partial Content"
                    it.getOutputStream().apply {
                        write("HTTP/1.1 $status\r\nContent-Length: ${body.size}\r\nConnection: close\r\n\r\n".toByteArray())
                        write(body)
                        flush()
                    }
                }
            }
        }
    }

    @After
    fun stop() = server.close()

    private fun download(destination: File) = runBlocking {
        val artifact = Artifact("model", "http://127.0.0.1:${server.localPort}/model", content.size.toLong(), sha)
        ModelDownloader().download(artifact, destination).toList().last()
    }

    @Test
    fun `a verified download gets its real name`() {
        val destination = File(tmp.root, "model")
        assertThat(download(destination)).isEqualTo(ModelDownloader.DownloadProgress.Complete)
        assertThat(destination.readBytes()).isEqualTo(content)
        assertThat(File(destination.path + ".part").exists()).isFalse()
    }

    @Test
    fun `an interrupted download resumes where it stopped`() {
        val destination = File(tmp.root, "model")
        File(destination.path + ".part").writeBytes(content.copyOf(100_000))
        assertThat(download(destination)).isEqualTo(ModelDownloader.DownloadProgress.Complete)
        assertThat(ranges).containsExactly("bytes=100000-")
        assertThat(destination.readBytes()).isEqualTo(content)
    }

    @Test
    fun `damaged or truncated content is rejected and removed`() {
        val destination = File(tmp.root, "model")
        served = content.copyOf().also { it[5] = 0 }
        assertThat(download(destination)).isInstanceOf(ModelDownloader.DownloadProgress.Failed::class.java)
        served = content.copyOf(200_000)
        assertThat(download(destination)).isInstanceOf(ModelDownloader.DownloadProgress.Failed::class.java)
        assertThat(destination.exists()).isFalse()
        assertThat(File(destination.path + ".part").exists()).isFalse()
    }

    @Test
    fun `manifest lines parse and comments are skipped`() {
        assertThat(parseManifest("# comment\n\nvoice-es/a.onnx|https://x/a.onnx|42|abc\n"))
            .containsExactly(Artifact("voice-es/a.onnx", "https://x/a.onnx", 42, "abc"))
    }
}
