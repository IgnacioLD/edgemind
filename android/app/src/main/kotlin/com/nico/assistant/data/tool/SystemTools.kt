package com.nico.assistant.data.tool

import android.app.SearchManager
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.media.AudioManager
import android.net.Uri
import android.os.BatteryManager
import android.provider.AlarmClock
import com.nico.assistant.R
import com.nico.assistant.data.local.AppLanguage
import com.nico.assistant.data.local.ToolPreferences
import dagger.hilt.android.qualifiers.ApplicationContext
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import javax.inject.Inject
import javax.inject.Singleton

// Tools that need no runtime permission. Every function returns the sentence Nico speaks.
@Singleton
class SystemTools @Inject constructor(
    @ApplicationContext private val context: Context,
    private val lang: AppLanguage,
    private val prefs: ToolPreferences,
) {
    fun setTimer(amount: Int, unit: String): String {
        val (seconds, label) = when (unit) {
            "seconds" -> amount to R.plurals.unit_seconds
            "minutes" -> amount * 60 to R.plurals.unit_minutes
            "hours" -> amount * 3600 to R.plurals.unit_hours
            else -> return lang.text(R.string.tool_bad_time)
        }
        if (amount <= 0 || seconds > 24 * 3600) return lang.text(R.string.tool_bad_time)
        val intent = Intent(AlarmClock.ACTION_SET_TIMER)
            .putExtra(AlarmClock.EXTRA_LENGTH, seconds)
            .putExtra(AlarmClock.EXTRA_MESSAGE, "Nico")
            .putExtra(AlarmClock.EXTRA_SKIP_UI, true)
        if (!start(intent)) return lang.text(R.string.tool_no_clock_app)
        return lang.text(R.string.tool_timer_set, lang.plural(label, amount))
    }

    fun setAlarm(hour: Int, minute: Int): String {
        if (hour !in 0..23 || minute !in 0..59) return lang.text(R.string.tool_bad_time)
        val intent = Intent(AlarmClock.ACTION_SET_ALARM)
            .putExtra(AlarmClock.EXTRA_HOUR, hour)
            .putExtra(AlarmClock.EXTRA_MINUTES, minute)
            .putExtra(AlarmClock.EXTRA_MESSAGE, "Nico")
            .putExtra(AlarmClock.EXTRA_SKIP_UI, true)
        if (!start(intent)) return lang.text(R.string.tool_no_clock_app)
        return lang.text(R.string.tool_alarm_set, clock(LocalTime.of(hour, minute)))
    }

    fun getTime(): String {
        val now = LocalDateTime.now()
        val date = now.format(DateTimeFormatter.ofLocalizedDate(FormatStyle.FULL).withLocale(lang.locale))
        return lang.text(R.string.tool_time_now, clock(now.toLocalTime()), date)
    }

    fun setFlashlight(on: Boolean): String {
        val cm = context.getSystemService(Context.CAMERA_SERVICE) as CameraManager
        val id = cm.cameraIdList.firstOrNull {
            cm.getCameraCharacteristics(it).get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
        } ?: return lang.text(R.string.tool_no_flash)
        cm.setTorchMode(id, on)
        return lang.text(if (on) R.string.tool_flash_on else R.string.tool_flash_off)
    }

    fun setVolume(percent: Int): String {
        val am = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        val clamped = percent.coerceIn(0, 100)
        val max = am.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
        am.setStreamVolume(AudioManager.STREAM_MUSIC, clamped * max / 100, AudioManager.FLAG_SHOW_UI)
        return lang.text(R.string.tool_volume_set, clamped)
    }

    fun changeVolume(direction: String): String {
        val am = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        val up = direction == "up"
        // One platform step is barely audible on most phones; two is what a person means by "a bit".
        repeat(2) {
            am.adjustStreamVolume(
                AudioManager.STREAM_MUSIC,
                if (up) AudioManager.ADJUST_RAISE else AudioManager.ADJUST_LOWER,
                AudioManager.FLAG_SHOW_UI,
            )
        }
        return lang.text(if (up) R.string.tool_volume_up else R.string.tool_volume_down)
    }

    fun openApp(name: String): String {
        val pm = context.packageManager
        val launchable = pm.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0)
        val match = bestMatch(launchable, name) { it.loadLabel(pm).toString() }
            ?: return lang.text(R.string.tool_app_not_found, name)
        val intent = pm.getLaunchIntentForPackage(match.activityInfo.packageName)
            ?: return lang.text(R.string.tool_app_not_found, name)
        context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        return lang.text(R.string.tool_app_opening, match.loadLabel(pm).toString())
    }

    // A place, an address or "pharmacy near me". The maps app decides between showing the place
    // and offering directions.
    fun searchMaps(query: String): String {
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse("geo:0,0?q=" + Uri.encode(query)))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        // Google Maps when present, so two installed map apps do not raise a chooser.
        if (context.packageManager.queryIntentActivities(intent, 0).any { it.activityInfo.packageName == GOOGLE_MAPS }) {
            intent.setPackage(GOOGLE_MAPS)
        }
        return try {
            context.startActivity(intent)
            lang.text(R.string.tool_search_showing, query)
        } catch (e: ActivityNotFoundException) {
            lang.text(R.string.tool_maps_no_app)
        }
    }

    fun batteryStatus(): String {
        val bm = context.getSystemService(Context.BATTERY_SERVICE) as BatteryManager
        val level = bm.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)
        return lang.text(if (bm.isCharging) R.string.tool_battery_charging else R.string.tool_battery, level)
    }

    // The catch-all: anything that is not one of Nico's actions. Answers from the Wikipedia of the
    // user's language, which leaves the device, so it has its own switch.
    // shortcut: only "who/what is X" questions get a good answer; add dedicated tools (weather,
    // maths) when they are asked for.
    fun answerWeb(query: String): String {
        if (!prefs.webAnswersEnabled.value) return lang.text(R.string.tool_web_off)
        val host = "https://${lang.replyTag}.wikipedia.org"
        return try {
            val key = getJson("$host/w/rest.php/v1/search/page?limit=1&q=${Uri.encode(query)}")
                .optJSONArray("pages")?.optJSONObject(0)?.optString("key").orEmpty()
            val extract = if (key.isEmpty()) "" else getJson("$host/api/rest_v1/page/summary/${Uri.encode(key)}").optString("extract")
            if (extract.isBlank()) searchInBrowser(query) else extract.split(SENTENCE_END).take(2).joinToString(" ")
        } catch (e: IOException) {
            lang.text(R.string.tool_web_offline)
        }
    }

    private fun searchInBrowser(query: String): String {
        start(Intent(Intent.ACTION_WEB_SEARCH).putExtra(SearchManager.QUERY, query))
        return lang.text(R.string.tool_web_none)
    }

    private fun getJson(url: String): JSONObject {
        val conn = URL(url).openConnection() as HttpURLConnection
        conn.connectTimeout = 4_000
        conn.readTimeout = 4_000
        conn.setRequestProperty("User-Agent", "Nico/2 (Android voice assistant)")
        try {
            if (conn.responseCode == HttpURLConnection.HTTP_NOT_FOUND) return JSONObject()
            if (conn.responseCode != HttpURLConnection.HTTP_OK) throw IOException("HTTP ${conn.responseCode}")
            return JSONObject(conn.inputStream.bufferedReader().use { it.readText() })
        } finally {
            conn.disconnect()
        }
    }

    private fun clock(time: LocalTime): String =
        time.format(DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT).withLocale(lang.locale))

    // Resolve first: these intents do nothing at all on a phone with no handler, instead of throwing.
    private fun start(intent: Intent): Boolean {
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        if (intent.resolveActivity(context.packageManager) == null) return false
        context.startActivity(intent)
        return true
    }

    private companion object {
        val SENTENCE_END = Regex("(?<=[.!?])\\s+")
        const val GOOGLE_MAPS = "com.google.android.apps.maps"
    }
}
