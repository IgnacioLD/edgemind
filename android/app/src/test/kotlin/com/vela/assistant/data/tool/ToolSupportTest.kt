// SPDX-License-Identifier: GPL-3.0-or-later
package com.vela.assistant.data.tool

import com.google.common.truth.Truth.assertThat
import org.junit.Test
import java.time.LocalDate

class ToolSupportTest {
    @Test
    fun `fold strips accents and case`() {
        assertThat(" José Muñoz ".fold()).isEqualTo("jose munoz")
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
}
