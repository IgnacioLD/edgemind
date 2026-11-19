// SPDX-License-Identifier: GPL-3.0-or-later
package com.nico.assistant.data.local

import com.google.common.truth.Truth.assertThat
import org.junit.Test

class WakeWordTest {
    @Test
    fun `finds the name as Parakeet writes it`() {
        assertThat(wakeCommand("Nico, set a timer for 5 minutes.")).isEqualTo("set a timer for 5 minutes.")
        assertThat(wakeCommand("Oye Niko pon un temporizador")).isEqualTo("pon un temporizador")
        assertThat(wakeCommand("Nico.")).isEqualTo("")
    }

    @Test
    fun `other speech is not the wake word`() {
        assertThat(wakeCommand("Nice one, set a timer")).isNull()
        assertThat(wakeCommand("Nicole called")).isNull()
        assertThat(wakeCommand("I told you that Nico is late")).isNull()
        assertThat(wakeCommand("")).isNull()
    }

    @Test
    fun `segmenter returns one utterance with its lead-in and drops blips`() {
        val seg = SpeechSegmenter(windowMs = 100, endSilenceMs = 300, minSpeechMs = 200, preRollWindows = 2)
        val w = ByteArray(4)
        repeat(5) { assertThat(seg.feed(w, speech = false)).isNull() }
        repeat(3) { assertThat(seg.feed(w, speech = true)).isNull() }
        assertThat(seg.feed(w, speech = false)).isNull()
        assertThat(seg.feed(w, speech = false)).isNull()
        // 1 lead-in window + 3 speech + 3 silence.
        assertThat(seg.feed(w, speech = false)).hasLength(7 * 4)

        // A single 100 ms blip is under minSpeechMs: closed and thrown away.
        seg.feed(w, speech = true)
        repeat(2) { assertThat(seg.feed(w, speech = false)).isNull() }
        assertThat(seg.feed(w, speech = false)).isNull()
    }
}
