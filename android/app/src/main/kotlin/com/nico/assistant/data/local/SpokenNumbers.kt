// SPDX-License-Identifier: GPL-3.0-or-later
package com.nico.assistant.data.local

import android.icu.text.MessageFormat
import java.util.Locale

// Supertonic reads characters, not numbers: "13:00" or "87%" come out garbled or in English. Times,
// percentages and other numbers are spelled out in the reply language before synthesis.
// spell(n, feminine) gives the words for n; hours are feminine in es/pt/fr ("la una", "une heure").
internal fun spokenNumbers(text: String, lang: String, spell: (Long, Boolean) -> String): String {
    // Phone numbers digit by digit: "+34 600 12 34 56".
    val phones = Regex("\\+?\\d[\\d \\-]{5,}\\d").replace(text) { m ->
        m.value.filter { it.isDigit() }.map { spell(it.digitToInt().toLong(), false) }.joinToString(" ")
    }
    val time = Regex("\\b([01]?\\d|2[0-3]):([0-5]\\d)\\b").replace(phones) { m ->
        val h = m.groupValues[1].toLong()
        val min = m.groupValues[2].toLong()
        val hour = spell(h, true)
        val minutes = if (min == 0L) null else spell(min, false)
        when (lang) {
            "de" -> listOfNotNull("$hour Uhr", minutes).joinToString(" ")
            "fr" -> listOfNotNull("$hour ${if (h == 1L) "heure" else "heures"}", minutes).joinToString(" ")
            "en" -> if (minutes == null) "$hour o'clock" else if (min < 10) "$hour oh $minutes" else "$hour $minutes"
            "es" -> listOfNotNull(hour, minutes).joinToString(" y ")
            else -> listOfNotNull(hour, minutes).joinToString(" e ")
        }
    }
    val percent = Regex("(\\d+)\\s?%").replace(time) { m -> "${spell(m.groupValues[1].toLong(), false)} ${PERCENT[lang] ?: "percent"}" }
    // "22,5" or "22.5": a decimal point word, then the decimals (digit by digit after a leading zero).
    val decimals = Regex("(?<!\\d|\\d[.,])(\\d+)[.,](\\d{1,2})(?!\\d|[.,]\\d)").replace(percent) { m ->
        val (whole, fraction) = m.destructured
        val tail = if (fraction.startsWith("0")) fraction.map { spell(it.digitToInt().toLong(), false) }.joinToString(" ")
        else spell(fraction.toLong(), false)
        "${spell(whole.toLong(), false)} ${POINT[lang] ?: "point"} $tail"
    }
    // "-3 grados": a minus sign right before a number, not a hyphen between words or numbers.
    val signed = Regex("(?<![\\p{L}\\p{N}])-(?=\\d)").replace(decimals) { "${MINUS[lang] ?: "minus"} " }
    return Regex("\\d+").replace(signed) { m -> m.value.toLongOrNull()?.let { spell(it, false) } ?: m.value }
}

private val MINUS = mapOf(
    "en" to "minus", "es" to "menos", "pt" to "menos", "fr" to "moins", "de" to "minus", "it" to "meno",
)

private val POINT = mapOf(
    "en" to "point", "es" to "coma", "pt" to "vírgula", "fr" to "virgule", "de" to "Komma", "it" to "virgola",
)

private val PERCENT = mapOf(
    "en" to "percent", "es" to "por ciento", "pt" to "por cento",
    "fr" to "pour cent", "de" to "Prozent", "it" to "per cento",
)

// ICU's spell-out rules, which Android ships for all six languages (RuleBasedNumberFormat itself is
// not public API; MessageFormat's spellout type reaches the same rules). Languages without a
// feminine rule set fall back to the plain cardinal.
internal fun icuSpeller(lang: String): (Long, Boolean) -> String {
    val locale = Locale.forLanguageTag(lang)
    val plain = MessageFormat("{0,spellout,%spellout-cardinal}", locale)
    val feminine = runCatching { MessageFormat("{0,spellout,%spellout-cardinal-feminine}", locale).also { it.format(arrayOf(1L)) } }
        .getOrNull() ?: plain
    return { n, female -> (if (female) feminine else plain).format(arrayOf(n)) }
}
