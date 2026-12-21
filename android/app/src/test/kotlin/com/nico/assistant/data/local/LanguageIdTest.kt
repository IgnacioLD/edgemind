// SPDX-License-Identifier: GPL-3.0-or-later
package com.nico.assistant.data.local

import com.google.common.truth.Truth.assertThat
import org.junit.Test
import java.io.File

class LanguageIdTest {
    private val table = File("src/main/assets/langid.tsv").useLines { parseLanguageTable(it) }

    @Test
    fun `tells the six languages apart on short requests`() {
        val said = mapOf(
            "what time is it" to "en", "set a timer for five minutes" to "en",
            "qué hora es" to "es", "pon un temporizador de cinco minutos" to "es",
            "que horas são" to "pt", "quelle heure est-il" to "fr",
            "wie spät ist es" to "de", "che ore sono" to "it",
        )
        for ((text, lang) in said) assertThat(detectLanguage(table, text, preferred = "en")).isEqualTo(lang)
    }

    @Test
    fun `unknown words keep the default and ties lean to the app language`() {
        assertThat(detectLanguage(table, "zzzxqj 42", preferred = "es")).isNull()
        assertThat(detectLanguage(table, "pausa", preferred = "es")).isEqualTo("es")
        assertThat(detectLanguage(table, "pausa", preferred = "it")).isEqualTo("it")
    }

    @Test
    fun `only answers in the languages the user speaks`() {
        assertThat(detectLanguage(table, "quelle heure est-il", preferred = "es", allowed = setOf("es", "en"))).isIn(setOf("es", "en"))
        assertThat(detectLanguage(table, "che ore sono", preferred = "es", allowed = setOf("es"))).isEqualTo("es")
    }
}
