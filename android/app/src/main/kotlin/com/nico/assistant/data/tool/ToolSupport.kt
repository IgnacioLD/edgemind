// SPDX-License-Identifier: GPL-3.0-or-later
package com.nico.assistant.data.tool

import java.text.Normalizer
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.temporal.TemporalAdjusters

private val MARKS = Regex("\\p{M}+")
private val NOT_WORD = Regex("[^\\p{L}\\p{N}]+")

// Lowercase, strip accents and punctuation, so a transcribed "jeremy, hermano" finds "Jeremy Hermano".
internal fun String.fold(): String =
    Normalizer.normalize(this, Normalizer.Form.NFD).replace(MARKS, "").replace(NOT_WORD, " ").lowercase().trim()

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

// Question and command words dropped before a Wikipedia search, so the search sees the topic.
private val FILLER: Map<String, Set<String>> = mapOf(
    "en" to "who what when where how which why is are was were the a an of tell me about search for look up do you know",
    "es" to "quién quien quiénes qué que cuál cual cuáles cuándo cuando dónde donde cómo como cuánto cuántos cuántas por es son fue fueron era eran está el la los las un una de del al háblame hablame dime cuéntame cuentame busca buscar sobre información acerca me puedes decir sabes",
    "pt" to "quem que qual quais quando onde como quanto quantos quantas porque é são foi foram era eram está o a os as um uma de do da dos das fala fale me diz diga conta busca procura pesquisa sobre informação acerca podes sabes",
    "fr" to "qui que quoi quel quelle quels quelles quand où comment combien pourquoi est sont était étaient a le la les l un une de du des d parle moi dis raconte cherche recherche sur à propos sais tu c qu ce",
    "de" to "wer was wann wo wie welche welcher welches warum ist sind war waren der die das den dem des ein eine einen erzähl erzähle mir über sag sage such suche weißt du von",
    "it" to "chi che cosa cos quale quali quando dove come quanto quanti quante perché è sono era erano fu il lo la i gli le l un una uno di del della dei degli delle parlami dimmi raccontami cerca su sai mi",
).mapValues { (_, words) -> words.split(" ").toSet() }

internal fun searchTerms(query: String, lang: String): String {
    val filler = FILLER[lang].orEmpty()
    val words = Regex("[\\p{L}\\p{N}-]+").findAll(query).map { it.value }.toList()
    return words.filterNot { it.lowercase() in filler }.joinToString(" ").ifEmpty { words.joinToString(" ") }
}
