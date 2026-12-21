// SPDX-License-Identifier: GPL-3.0-or-later
package com.nico.assistant.data.tool

import com.google.common.truth.Truth.assertThat
import org.junit.Test

class CalculatorTest {
    private fun check(text: String, expected: Double?) =
        assertThat(text to solveSum(text)).isEqualTo(text to expected)

    @Test
    fun `the four operations in six languages`() {
        check("What's 15 times 12?", 180.0)
        check("¿Cuánto es 15 por 12?", 180.0)
        check("Quanto é 15 vezes 12?", 180.0)
        check("Combien font 15 fois 12 ?", 180.0)
        check("Was ist 15 mal 12?", 180.0)
        check("Quanto fa 15 per 12?", 180.0)
        check("cuánto es 19 más 23", 42.0)
        check("quanto fa 10 più 5", 15.0)
        check("100 minus 1", 99.0)
        check("cuánto es 90 entre 4", 22.5)
        check("quanto é 9 a dividir por 3", 3.0)
        check("was ist 9 geteilt durch 3", 3.0)
        check("combien font 9 divisé par 3", 3.0)
        check("15 × 12", 180.0)
        check("7+3*2", 13.0)
    }

    @Test
    fun `verbs decide the joining word`() {
        check("divide 978 entre 2", 489.0)
        check("divide 10 por 4", 2.5)
        check("multiplica 3 por 4", 12.0)
        check("suma 2 y 3", 5.0)
        check("soma 2 e 3", 5.0)
        check("add 2 and 3", 5.0)
        check("teile 10 durch 4", 2.5)
        check("dividi 10 per 4", 2.5)
        check("multipliziere 3 mit 4", 12.0)
    }

    @Test
    fun `percentages and square roots`() {
        check("What's 20% of 80?", 16.0)
        check("cuánto es el 21 por ciento de 200", 42.0)
        check("was sind 50 Prozent von 30", 15.0)
        check("¿Cuál es la raíz cuadrada de 144?", 12.0)
        check("square root of 2", kotlin.math.sqrt(2.0))
        check("Wurzel aus 81", 9.0)
    }

    @Test
    fun `numbers as the recognizer writes them`() {
        check("cuánto es 1.500 por 2", 3000.0)
        check("1,500 times 2", 3000.0)
        check("cuánto es 3,5 por 2", 7.0)
        check("nico por favor cuánto es 2 por 3", 6.0)
    }

    @Test
    fun `no complete sum`() {
        check("cuánto es", null)
        check("what's 15", null)
        check("15 times", null)
        check("10 divided by 0", null)
        check("cuánto es quince por doce", null)
    }
}
