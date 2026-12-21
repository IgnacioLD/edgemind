// SPDX-License-Identifier: GPL-3.0-or-later
package com.nico.assistant.data.tool

import com.google.common.truth.Truth.assertThat
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime

class ToolSupportTest {
    @Test
    fun `fold strips accents and case`() {
        assertThat(" José Muñoz ".fold()).isEqualTo("jose munoz")
        assertThat("Jeremy,  hermano.".fold()).isEqualTo("jeremy hermano")
    }

    @Test
    fun `bestMatch prefers exact, then prefix, then the shortest label`() {
        val apps = listOf("Google Maps Go", "Maps", "Mapsted", "Calendar")
        assertThat(bestMatch(apps, "maps") { it }).isEqualTo("Maps")
        assertThat(bestMatch(apps, "google") { it }).isEqualTo("Google Maps Go")
        assertThat(bestMatch(apps, "map") { it }).isEqualTo("Maps")
        assertThat(bestMatch(apps, "spotify") { it }).isNull()
        assertThat(bestMatch(apps, " ") { it }).isNull()
    }

    @Test
    fun `resolveDay turns a weekday into its next occurrence`() {
        val thursday = LocalDate.of(2026, 12, 31)
        assertThat(resolveDay("today", thursday)).isEqualTo(thursday)
        assertThat(resolveDay("tomorrow", thursday)).isEqualTo(LocalDate.of(2027, 1, 1))
        assertThat(resolveDay("Monday", thursday)).isEqualTo(LocalDate.of(2027, 1, 4))
        assertThat(resolveDay("thursday", thursday)).isEqualTo(LocalDate.of(2027, 1, 7))
        assertThat(resolveDay("someday", thursday)).isNull()
    }

    @Test
    fun `a reminder without a day is for the next time the clock shows that time`() {
        val now = LocalDateTime.of(2026, 12, 6, 18, 0) // a Sunday
        assertThat(reminderDate(null, LocalTime.of(21, 0), now)).isEqualTo(LocalDate.of(2026, 12, 6))
        assertThat(reminderDate(null, LocalTime.of(9, 0), now)).isEqualTo(LocalDate.of(2026, 12, 7))
        assertThat(reminderDate("tomorrow", LocalTime.of(9, 0), now)).isEqualTo(LocalDate.of(2026, 12, 7))
        assertThat(reminderDate("monday", LocalTime.of(9, 0), now)).isEqualTo(LocalDate.of(2026, 12, 7))
    }

    @Test
    fun `searchTerms keeps the topic of a question`() {
        assertThat(searchTerms("¿Quién fue Napoleón?", "es")).isEqualTo("Napoleón")
        assertThat(searchTerms("háblame de la torre Eiffel", "es")).isEqualTo("torre Eiffel")
        assertThat(searchTerms("Wer war Goethe?", "de")).isEqualTo("Goethe")
        assertThat(searchTerms("qué es", "es")).isEqualTo("qué es")
    }
}
