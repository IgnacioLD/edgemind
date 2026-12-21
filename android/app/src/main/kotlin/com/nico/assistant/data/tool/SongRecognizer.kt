// SPDX-License-Identifier: GPL-3.0-or-later
package com.nico.assistant.data.tool

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.os.Build
import com.nico.assistant.data.local.AppLanguage
import dagger.hilt.android.qualifiers.ApplicationContext
import org.json.JSONObject
import timber.log.Timber
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

// "What song is this?" for music playing around the phone: listens through the microphone,
// computes a Shazam signature on the device (ShazamSignature) and asks Shazam's servers, the way
// SongRec does. Only the signature leaves the phone, never the audio, and only when asked.
// Shazam's API is unofficial: if it changes, recognition fails with tool_song_unknown.
@Singleton
class SongRecognizer @Inject constructor(
    @ApplicationContext private val context: Context,
    private val lang: AppLanguage,
) {
    class Song(val title: String, val artist: String)

    fun hasMicPermission(): Boolean =
        context.checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED

    // Tries after a short listen and again with more audio; most songs match on the first try.
    // The caller checks hasMicPermission() first.
    @SuppressLint("MissingPermission")
    @Throws(IOException::class)
    fun listenAndRecognize(): Song? {
        val pcm = ShortArray(SAMPLE_RATE * ATTEMPTS_SECONDS.last())
        var recorded = 0
        val rec = AudioRecord(
            MediaRecorder.AudioSource.MIC, SAMPLE_RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT,
            maxOf(AudioRecord.getMinBufferSize(SAMPLE_RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT), SAMPLE_RATE),
        )
        try {
            rec.startRecording()
            for (seconds in ATTEMPTS_SECONDS) {
                val until = SAMPLE_RATE * seconds
                while (recorded < until) {
                    val read = rec.read(pcm, recorded, until - recorded)
                    if (read <= 0) throw IOException("microphone read $read")
                    recorded += read
                }
                val signature = ShazamSignature(pcm.copyOf(recorded))
                Timber.i("Song signature: ${seconds}s, ${signature.peakCount} peaks")
                query(signature)?.let { return it }
            }
            return null
        } finally {
            runCatching { rec.stop() }
            rec.release()
        }
    }

    private fun query(signature: ShazamSignature): Song? {
        val locale = lang.locale
        val country = Locale.getDefault().country.ifEmpty { "US" }
        // Fresh ids every time: nothing ties one request to the next.
        val url = "https://amp.shazam.com/discovery/v5/${locale.language}/$country/android/-/tag/" +
            "${UUID.randomUUID().toString().uppercase()}/${UUID.randomUUID()}" +
            "?sync=true&webv3=true&sampling=true&connected=&shazamapiversion=v3&sharehub=true&video=v3"
        val now = System.currentTimeMillis()
        val body = JSONObject()
            .put("signature", JSONObject().put("samplems", signature.sampleCount * 1000L / SAMPLE_RATE).put("timestamp", now).put("uri", signature.uri()))
            .put("timestamp", now)
            .put("timezone", java.util.TimeZone.getDefault().id)
        val conn = URL(url).openConnection() as HttpURLConnection
        conn.connectTimeout = 5_000
        conn.readTimeout = 8_000
        conn.requestMethod = "POST"
        conn.doOutput = true
        conn.setRequestProperty("Content-Type", "application/json")
        conn.setRequestProperty("User-Agent", "Dalvik/2.1.0 (Linux; U; Android ${Build.VERSION.RELEASE})")
        conn.setRequestProperty("Content-Language", locale.toLanguageTag().replace('-', '_'))
        try {
            conn.outputStream.use { it.write(body.toString().toByteArray()) }
            if (conn.responseCode != HttpURLConnection.HTTP_OK) throw IOException("HTTP ${conn.responseCode}")
            val track = JSONObject(conn.inputStream.bufferedReader().use { it.readText() }).optJSONObject("track") ?: return null
            val title = track.optString("title")
            return if (title.isBlank()) null else Song(title, track.optString("subtitle"))
        } finally {
            conn.disconnect()
        }
    }

    private companion object {
        const val SAMPLE_RATE = 16_000
        val ATTEMPTS_SECONDS = listOf(5, 10)
    }
}
