// SPDX-License-Identifier: GPL-3.0-or-later
package com.nico.assistant.data.local

import com.google.common.truth.Truth.assertThat
import org.junit.Test

class SpokenNumbersTest {
    // Stands in for ICU (not available on the JVM). Like real words it has no digits: each digit
    // becomes a letter (0=a, 1=b ... 9=j), "f" marks feminine. 11 -> <bbf>, 40 -> <ea>.
    private val spell = { n: Long, feminine: Boolean ->
        "<${n.toString().map { 'a' + (it - '0') }.joinToString("")}${if (feminine) "f" else ""}>"
    }

    @Test
    fun `times read the way each language says them`() {
        assertThat(spokenNumbers("Son las 11:40.", "es", spell)).isEqualTo("Son las <bbf> y <ea>.")
        assertThat(spokenNumbers("Es ist 13:00.", "de", spell)).isEqualTo("Es ist <bdf> Uhr.")
        assertThat(spokenNumbers("Il est 1:05.", "fr", spell)).isEqualTo("Il est <bf> heure <f>.")
        assertThat(spokenNumbers("It's 9:05.", "en", spell)).isEqualTo("It's <jf> oh <f>.")
        assertThat(spokenNumbers("It's 9:00.", "en", spell)).isEqualTo("It's <jf> o'clock.")
    }

    @Test
    fun `percentages, phone numbers and plain numbers`() {
        assertThat(spokenNumbers("Batería al 87%.", "es", spell)).isEqualTo("Batería al <ih> por ciento.")
        assertThat(spokenNumbers("Akku bei 87 %.", "de", spell)).isEqualTo("Akku bei <ih> Prozent.")
        assertThat(spokenNumbers("+34 600 12-34", "es", spell)).isEqualTo("<d> <e> <g> <a> <a> <b> <c> <d> <e>")
        assertThat(spokenNumbers("dentro de 2 minutos", "es", spell)).isEqualTo("dentro de <c> minutos")
    }

    @Test
    fun `decimals use the decimal word, thousands stay whole`() {
        assertThat(spokenNumbers("Son 22,5.", "es", spell)).isEqualTo("Son <cc> coma <f>.")
        assertThat(spokenNumbers("That's 3.75.", "en", spell)).isEqualTo("That's <d> point <hf>.")
        assertThat(spokenNumbers("Das ist 12,05.", "de", spell)).isEqualTo("Das ist <bc> Komma <a> <f>.")
        assertThat(spokenNumbers("1.500 habitantes", "es", spell)).isEqualTo("<b>.<faa> habitantes")
    }

    @Test
    fun `negative temperatures, not hyphens`() {
        assertThat(spokenNumbers("Ahora -3 grados. Hoy entre -4 y 2.", "es", spell))
            .isEqualTo("Ahora menos <d> grados. Hoy entre menos <e> y <c>.")
        assertThat(spokenNumbers("Pages 10-12", "en", spell)).isEqualTo("Pages <ba>-<bc>")
    }
}
