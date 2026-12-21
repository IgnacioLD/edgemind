// SPDX-License-Identifier: GPL-3.0-or-later
package com.nico.assistant.data.tool

import com.google.common.truth.Truth.assertThat
import org.junit.Test
import java.security.MessageDigest

class ShazamSignatureTest {
    // Integer-only test signal (two sawtooths and noise, changing pitch every 0.25 s), so Python and
    // Kotlin produce the same samples. The expected hash is SongRec's Python generator on this
    // signal, run with no time or peak limit (songrec-python, fingerprinting/algorithm.py).
    private fun signal(n: Int): ShortArray {
        var seed = 12345L
        return ShortArray(n) { i ->
            val seg = i / 4000
            val p = 20 + (seg * 7) % 30
            val q = 9 + (seg * 3) % 11
            seed = (seed * 1103515245 + 12345) % 2147483648
            ((i % p) * 6000 / p - 3000 + (i % q) * 4000 / q - 2000 + (seed shr 16).toInt() % 401 - 200).toShort()
        }
    }

    @Test
    fun `matches SongRec byte for byte`() {
        val signature = ShazamSignature(signal(16000 * 8))
        val bytes = signature.encode()
        assertThat(signature.sampleCount).isEqualTo(128000)
        assertThat(signature.peakCount).isEqualTo(414)
        assertThat(bytes.size).isEqualTo(2164)
        val sha = MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }
        assertThat(sha).isEqualTo("26fcfd3498a686f3cf0d2a26c2b716c16bdd8b224a86ada1b2496d22c69ea3c0")
    }
}
