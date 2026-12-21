// SPDX-License-Identifier: GPL-3.0-or-later
package com.nico.assistant.data.tool

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationManager
import android.net.Uri
import android.os.Build
import com.nico.assistant.R
import com.nico.assistant.data.local.AppLanguage
import com.nico.assistant.data.local.ToolPreferences
import dagger.hilt.android.qualifiers.ApplicationContext
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.time.LocalDate
import java.time.format.TextStyle
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.roundToInt

// The weather from Open-Meteo (free, no key, no account): here, from the phone's coarse location,
// or in a place the user names. It leaves the device, so it follows the web answers switch.
@Singleton
class WeatherTools @Inject constructor(
    @ApplicationContext private val context: Context,
    private val lang: AppLanguage,
    private val prefs: ToolPreferences,
) {
    fun getWeather(place: String?, day: String?): String {
        if (!prefs.webAnswersEnabled.value) return lang.text(R.string.tool_web_off)
        val today = LocalDate.now()
        val date = day?.let { resolveDay(it, today) } ?: today
        return try {
            val (lat, lon, name) = if (place != null) {
                geocode(place) ?: return lang.text(R.string.tool_weather_place_unknown, place)
            } else {
                if (!granted()) return lang.text(R.string.perm_location)
                val here = location() ?: return lang.text(R.string.tool_weather_where)
                Triple(here.latitude, here.longitude, null)
            }
            val forecast = getJson(
                "https://api.open-meteo.com/v1/forecast?latitude=$lat&longitude=$lon" +
                    "&current=temperature_2m,weather_code" +
                    "&daily=weather_code,temperature_2m_max,temperature_2m_min,precipitation_probability_max" +
                    "&timezone=auto&forecast_days=8",
            )
            val daily = forecast.getJSONObject("daily")
            val i = (0 until daily.getJSONArray("time").length()).firstOrNull { daily.getJSONArray("time").getString(it) == date.toString() }
                ?: return lang.text(R.string.tool_failed)
            val high = daily.getJSONArray("temperature_2m_max").getDouble(i).roundToInt()
            val low = daily.getJSONArray("temperature_2m_min").getDouble(i).roundToInt()
            val rain = daily.getJSONArray("precipitation_probability_max").optInt(i, 0)
            val report = if (date == today) {
                val now = forecast.getJSONObject("current")
                lang.text(
                    R.string.tool_weather_now, now.getDouble("temperature_2m").roundToInt(),
                    condition(now.getInt("weather_code")), low, high, rain,
                )
            } else {
                lang.text(R.string.tool_weather_day, dayLabel(date, today), condition(daily.getJSONArray("weather_code").getInt(i)), low, high, rain)
            }
            if (name == null) report else lang.text(R.string.tool_weather_in, name, lowerFirst(report))
        } catch (e: IOException) {
            lang.text(R.string.tool_web_offline)
        }
    }

    // The place's name as Open-Meteo knows it in the reply language ("Múnich" for "munich").
    private fun geocode(place: String): Triple<Double, Double, String>? {
        val hit = getJson(
            "https://geocoding-api.open-meteo.com/v1/search?count=1&format=json" +
                "&language=${lang.replyTag}&name=${Uri.encode(place)}",
        ).optJSONArray("results")?.optJSONObject(0) ?: return null
        return Triple(hit.getDouble("latitude"), hit.getDouble("longitude"), hit.optString("name").ifEmpty { place })
    }

    private fun granted() =
        context.checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED

    // The freshest last-known fix; asks for a new one (up to 5 s) when that is over an hour old.
    @Suppress("MissingPermission")
    private fun location(): Location? {
        val manager = context.getSystemService(LocationManager::class.java)
        val last = manager.getProviders(true).mapNotNull { runCatching { manager.getLastKnownLocation(it) }.getOrNull() }
            .maxByOrNull { it.time }
        if (last != null && System.currentTimeMillis() - last.time < HOUR_MS) return last
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R || !manager.isProviderEnabled(LocationManager.NETWORK_PROVIDER)) return last
        var fresh: Location? = null
        val done = CountDownLatch(1)
        manager.getCurrentLocation(LocationManager.NETWORK_PROVIDER, null, context.mainExecutor) { fresh = it; done.countDown() }
        done.await(5, TimeUnit.SECONDS)
        return fresh ?: last
    }

    private fun condition(code: Int): String = lang.text(
        when (code) {
            0 -> R.string.weather_clear
            1, 2 -> R.string.weather_partly_cloudy
            3 -> R.string.weather_cloudy
            45, 48 -> R.string.weather_fog
            in 51..57 -> R.string.weather_drizzle
            in 71..77, 85, 86 -> R.string.weather_snow
            in 95..99 -> R.string.weather_storm
            else -> R.string.weather_rain
        },
    )

    private fun dayLabel(date: LocalDate, today: LocalDate): String = when (date) {
        today.plusDays(1) -> lang.text(R.string.day_tomorrow)
        else -> date.dayOfWeek.getDisplayName(TextStyle.FULL, lang.locale).replaceFirstChar { it.titlecase(lang.locale) }
    }

    // German capitalises nouns, so its sentences keep their first letter after "In Berlin:".
    private fun lowerFirst(text: String) =
        if (lang.replyTag == "de") text else text.replaceFirstChar { it.lowercase(lang.locale) }

    private fun getJson(url: String): JSONObject {
        val conn = URL(url).openConnection() as HttpURLConnection
        conn.connectTimeout = 4_000
        conn.readTimeout = 6_000
        try {
            if (conn.responseCode != HttpURLConnection.HTTP_OK) throw IOException("HTTP ${conn.responseCode}")
            return JSONObject(conn.inputStream.bufferedReader().use { it.readText() })
        } finally {
            conn.disconnect()
        }
    }

    private companion object {
        const val HOUR_MS = 3_600_000L
    }
}
