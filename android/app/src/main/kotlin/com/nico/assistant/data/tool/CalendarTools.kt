package com.nico.assistant.data.tool

import android.Manifest
import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.content.pm.PackageManager
import android.provider.CalendarContract
import androidx.core.content.ContextCompat
import com.nico.assistant.R
import com.nico.assistant.data.local.AppLanguage
import dagger.hilt.android.qualifiers.ApplicationContext
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.time.format.TextStyle
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class CalendarTools @Inject constructor(
    @ApplicationContext private val context: Context,
    private val lang: AppLanguage,
) {
    fun readAgenda(day: String): String {
        if (!granted(Manifest.permission.READ_CALENDAR)) return lang.text(R.string.perm_calendar)
        val zone = ZoneId.systemDefault()
        val today = LocalDate.now(zone)
        val date = resolveDay(day, today) ?: return lang.text(R.string.tool_failed)
        // For today, start from now: what already finished is not what the user is asking about,
        // but an event still in progress overlaps the window and is kept.
        val from = if (date == today) System.currentTimeMillis() else date.atStartOfDay(zone).toInstant().toEpochMilli()
        val to = date.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()

        // Instances, not Events: Events holds only the first date of a repeating event.
        val uri = CalendarContract.Instances.CONTENT_URI.buildUpon()
            .also { ContentUris.appendId(it, from); ContentUris.appendId(it, to) }.build()
        val rows = mutableListOf<String>()
        context.contentResolver.query(
            uri,
            arrayOf(CalendarContract.Instances.TITLE, CalendarContract.Instances.BEGIN, CalendarContract.Instances.ALL_DAY),
            null, null, "${CalendarContract.Instances.BEGIN} ASC",
        )?.use { c ->
            while (c.moveToNext() && rows.size < MAX_EVENTS) {
                val title = c.getString(0).orEmpty().ifBlank { continue }
                val begin = Instant.ofEpochMilli(c.getLong(1))
                if (c.getInt(2) == 1) {
                    // All-day instances are stored at UTC midnight and leak into the neighbouring
                    // day in other time zones.
                    if (begin.atZone(ZoneOffset.UTC).toLocalDate() != date) continue
                    rows += "$title, ${lang.text(R.string.tool_all_day)}"
                } else {
                    rows += "${clock(begin.atZone(zone).toLocalTime())} $title"
                }
            }
        }
        val label = dayLabel(date, today)
        return if (rows.isEmpty()) lang.text(R.string.tool_agenda_none, label)
        else lang.text(R.string.tool_agenda_list, label, rows.joinToString(", "))
    }

    fun createEvent(title: String, day: String, hour: Int, minute: Int, durationMinutes: Int = 60): String {
        if (!granted(Manifest.permission.WRITE_CALENDAR)) return lang.text(R.string.perm_calendar)
        if (hour !in 0..23 || minute !in 0..59) return lang.text(R.string.tool_bad_time)
        val zone = ZoneId.systemDefault()
        val today = LocalDate.now(zone)
        val date = resolveDay(day, today) ?: return lang.text(R.string.tool_failed)
        val time = LocalTime.of(hour, minute)
        val start = date.atTime(time).atZone(zone).toInstant().toEpochMilli()
        val calendarId = writableCalendarId() ?: return lang.text(R.string.tool_no_calendar)

        val values = ContentValues().apply {
            put(CalendarContract.Events.CALENDAR_ID, calendarId)
            put(CalendarContract.Events.TITLE, title)
            put(CalendarContract.Events.DTSTART, start)
            put(CalendarContract.Events.DTEND, start + durationMinutes.coerceIn(1, 24 * 60) * 60_000L)
            put(CalendarContract.Events.EVENT_TIMEZONE, zone.id)
        }
        context.contentResolver.insert(CalendarContract.Events.CONTENT_URI, values)
            ?: return lang.text(R.string.tool_failed)
        return lang.text(R.string.tool_event_created, title, dayLabel(date, today), clock(time))
    }

    // A reminder is a calendar event with an alert at its start, so the calendar app notifies
    // even when Nico is not running, and the user can see and edit it.
    fun remindIn(text: String, amount: Int, unit: String): String {
        val (minutes, label) = when (unit) {
            "minutes" -> amount to R.plurals.unit_minutes
            "hours" -> amount * 60 to R.plurals.unit_hours
            else -> return lang.text(R.string.tool_bad_time)
        }
        if (amount <= 0 || minutes > 7 * 24 * 60) return lang.text(R.string.tool_bad_time)
        val failure = insertReminder(text, System.currentTimeMillis() + minutes * 60_000L)
        return failure ?: lang.text(R.string.tool_reminder_in, text, lang.plural(label, amount))
    }

    fun remindAt(text: String, day: String?, hour: Int, minute: Int): String {
        if (hour !in 0..23 || minute !in 0..59) return lang.text(R.string.tool_bad_time)
        val zone = ZoneId.systemDefault()
        val now = ZonedDateTime.now(zone).toLocalDateTime()
        val today = now.toLocalDate()
        val time = LocalTime.of(hour, minute)
        val date = reminderDate(day, time, now) ?: return lang.text(R.string.tool_failed)
        val failure = insertReminder(text, date.atTime(time).atZone(zone).toInstant().toEpochMilli())
        return failure ?: lang.text(R.string.tool_reminder_at, text, dayLabel(date, today), clock(time))
    }

    // Returns the sentence to say when it fails, null on success.
    private fun insertReminder(text: String, at: Long): String? {
        if (!granted(Manifest.permission.WRITE_CALENDAR)) return lang.text(R.string.perm_calendar)
        val calendarId = writableCalendarId() ?: return lang.text(R.string.tool_no_calendar)
        val event = context.contentResolver.insert(
            CalendarContract.Events.CONTENT_URI,
            ContentValues().apply {
                put(CalendarContract.Events.CALENDAR_ID, calendarId)
                put(CalendarContract.Events.TITLE, text)
                put(CalendarContract.Events.DTSTART, at)
                put(CalendarContract.Events.DTEND, at)
                put(CalendarContract.Events.EVENT_TIMEZONE, ZoneId.systemDefault().id)
                put(CalendarContract.Events.HAS_ALARM, 1)
            },
        ) ?: return lang.text(R.string.tool_failed)
        context.contentResolver.insert(
            CalendarContract.Reminders.CONTENT_URI,
            ContentValues().apply {
                put(CalendarContract.Reminders.EVENT_ID, ContentUris.parseId(event))
                put(CalendarContract.Reminders.MINUTES, 0)
                put(CalendarContract.Reminders.METHOD, CalendarContract.Reminders.METHOD_ALERT)
            },
        ) ?: return lang.text(R.string.tool_failed)
        return null
    }

    // The primary calendar when it is writable, otherwise any calendar the user can add to.
    // Read-only ones (holidays, birthdays) silently reject inserts.
    private fun writableCalendarId(): Long? = context.contentResolver.query(
        CalendarContract.Calendars.CONTENT_URI,
        arrayOf(CalendarContract.Calendars._ID),
        "${CalendarContract.Calendars.CALENDAR_ACCESS_LEVEL} >= ${CalendarContract.Calendars.CAL_ACCESS_CONTRIBUTOR}" +
            " AND ${CalendarContract.Calendars.VISIBLE} = 1",
        null,
        "${CalendarContract.Calendars.IS_PRIMARY} DESC",
    )?.use { c -> if (c.moveToFirst()) c.getLong(0) else null }

    private fun dayLabel(date: LocalDate, today: LocalDate): String = when (date) {
        today -> lang.text(R.string.day_today)
        today.plusDays(1) -> lang.text(R.string.day_tomorrow)
        else -> date.dayOfWeek.getDisplayName(TextStyle.FULL, lang.locale).replaceFirstChar { it.titlecase(lang.locale) }
    }

    private fun clock(time: LocalTime): String =
        time.format(DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT).withLocale(lang.locale))

    private fun granted(permission: String): Boolean =
        ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED

    private companion object {
        const val MAX_EVENTS = 6
    }
}
