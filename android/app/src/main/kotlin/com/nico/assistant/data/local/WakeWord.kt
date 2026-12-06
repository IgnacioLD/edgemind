// SPDX-License-Identifier: GPL-3.0-or-later
package com.nico.assistant.data.local

import com.nico.assistant.data.tool.fold
import java.io.ByteArrayOutputStream

// The wake word is found by transcription, not by a keyword model: the small keyword spotters are
// English-only and missed most Spanish, French, Portuguese and Italian voices. Parakeet writes the
// name the same way in all six languages. "Nico" was picked by measurement: it is transcribed
// reliably and never showed up in 720 other requests (the earlier name, "Vela", came out as "Bella", "villa", ...).
private val WAKE_WORDS = setOf("nico", "niko", "nicco", "nikko")

// Returns what follows the wake word ("" when the name was said alone), or null when the
// transcript does not open with it. Up to two words may come first: "hey Nico", "oye Nico".
internal fun wakeCommand(heard: String): String? {
    val words = heard.trim().split(Regex("\\s+"))
    val at = words.take(3).indexOfFirst { it.fold().replace(Regex("[^a-z]"), "") in WAKE_WORDS }
    return if (at < 0) null else words.drop(at + 1).joinToString(" ")
}

// Cuts a continuous microphone stream into utterances. Fed one fixed-size PCM window at a time
// with the VAD's verdict; returns the finished utterance when trailing silence closes it.
internal class SpeechSegmenter(
    private val windowMs: Int,
    private val endSilenceMs: Int = 800,
    private val minSpeechMs: Int = 250,
    private val maxMs: Int = 12_000,
    // Kept from before the VAD fires so the first consonant is not clipped.
    private val preRollWindows: Int = 10,
) {
    private val preRoll = ArrayDeque<ByteArray>()
    private val out = ByteArrayOutputStream()
    var active = false
        private set
    private var speechMs = 0
    private var silenceMs = 0
    private var totalMs = 0

    fun feed(window: ByteArray, speech: Boolean): ByteArray? {
        if (!active) {
            preRoll.addLast(window.copyOf())
            if (preRoll.size > preRollWindows) preRoll.removeFirst()
            if (!speech) return null
            active = true
            preRoll.forEach(out::write)
            preRoll.clear()
            speechMs = windowMs
            return null
        }
        out.write(window)
        totalMs += windowMs
        if (speech) {
            speechMs += windowMs
            silenceMs = 0
        } else {
            silenceMs += windowMs
        }
        if (silenceMs < endSilenceMs && totalMs < maxMs) return null
        val pcm = out.toByteArray().takeIf { speechMs >= minSpeechMs }
        reset()
        return pcm
    }

    fun reset() {
        preRoll.clear()
        out.reset()
        active = false
        speechMs = 0
        silenceMs = 0
        totalMs = 0
    }
}
