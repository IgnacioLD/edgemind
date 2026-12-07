// SPDX-License-Identifier: GPL-3.0-or-later
package com.nico.assistant.data.tool

import java.text.Normalizer
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.temporal.TemporalAdjusters

private val MARKS = Regex("\\p{M}+")

// Lowercase and strip accents, so a transcribed "jose" finds "José".
internal fun String.fold(): String =
    Normalizer.normalize(this, Normalizer.Form.NFD).replace(MARKS, "").lowercase().trim()

// The item whose label best matches a spoken name: exact, then prefix, then substring. Shorter
// labels win ties so "maps" picks "Maps" over "Google Maps Go".
internal fun <T> bestMatch(items: List<T>, query: String, label: (T) -> String): T? {
    val q = query.fold()
    if (q.isEmpty()) return null
    val scored = items.mapNotNull { item ->
        val l = label(item).fold()
        val rank = when {
            l == q -> 0
            l.startsWith(q) -> 1
            l.contains(q) -> 2
            else -> return@mapNotNull null
        }
        Triple(rank, l.length, item)
    }
    return scored.minWithOrNull(compareBy({ it.first }, { it.second }))?.third
}

// The router emits "today", "tomorrow" or a weekday name; the date arithmetic stays in code. A
// weekday always means the next one, so "monday" said on a Monday is next week.
internal fun resolveDay(day: String, today: LocalDate): LocalDate? = when (day.lowercase()) {
    "today" -> today
    "tomorrow" -> today.plusDays(1)
    else -> runCatching { DayOfWeek.valueOf(day.uppercase()) }.getOrNull()
        ?.let { today.with(TemporalAdjusters.next(it)) }
}

// With no day said, a reminder is for the next time the clock shows that time.
internal fun reminderDate(day: String?, time: LocalTime, now: LocalDateTime): LocalDate? {
    val today = now.toLocalDate()
    if (day != null) return resolveDay(day, today)
    return if (time > now.toLocalTime()) today else today.plusDays(1)
}
