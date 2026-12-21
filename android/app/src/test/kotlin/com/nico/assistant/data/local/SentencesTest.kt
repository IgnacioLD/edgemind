// SPDX-License-Identifier: GPL-3.0-or-later
package com.nico.assistant.data.local

import com.google.common.truth.Truth.assertThat
import org.junit.Test

class SentencesTest {
    @Test
    fun `splits after sentence ends, keeps times and lists whole`() {
        assertThat(sentences("Hoy: 13:00 Comer, 15:45 Hackerspace. ¿Algo más?  Vale…  Adiós!"))
            .containsExactly("Hoy: 13:00 Comer, 15:45 Hackerspace.", "¿Algo más?", "Vale…", "Adiós!").inOrder()
        assertThat(sentences("Son las 11:40")).containsExactly("Son las 11:40")
        assertThat(sentences("  ")).isEmpty()
    }
}
