package com.nico.assistant.data.local

import com.google.common.truth.Truth.assertThat
import org.junit.Test

class SilenceTrackerTest {

    private val chunkMs = 100L

    @Test
    fun `stops after trailing silence once enough speech was heard`() {
        val tracker = SilenceTracker(
            silenceTimeoutMs = 1_500L,
            minSpeechMs = 700L,
            noSpeechTimeoutMs = 0L,
        )

        // 1 s of speech, then 1.4 s of silence: speech requirement met, trailing silence not yet.
        repeat(10) { assertThat(tracker.onChunk(chunkMs, speech = true)).isFalse() }
        repeat(14) { assertThat(tracker.onChunk(chunkMs, speech = false)).isFalse() }
        assertThat(tracker.speechMs).isEqualTo(1_000L)

        // 1.5 s of silence is the stop threshold.
        assertThat(tracker.onChunk(chunkMs, speech = false)).isTrue()
    }

    @Test
    fun `ignores trailing silence before minimum speech`() {
        val tracker = SilenceTracker(
            silenceTimeoutMs = 1_000L,
            minSpeechMs = 700L,
            noSpeechTimeoutMs = 0L,
        )

        repeat(5) { assertThat(tracker.onChunk(chunkMs, speech = true)).isFalse() }
        repeat(30) { assertThat(tracker.onChunk(chunkMs, speech = false)).isFalse() }
    }

    @Test
    fun `gives up when nothing is said`() {
        val tracker = SilenceTracker(
            silenceTimeoutMs = 1_500L,
            minSpeechMs = 700L,
            noSpeechTimeoutMs = 3_000L,
        )

        repeat(29) { assertThat(tracker.onChunk(chunkMs, speech = false)).isFalse() }
        assertThat(tracker.onChunk(chunkMs, speech = false)).isTrue()
        assertThat(tracker.speechMs).isEqualTo(0L)
    }

    @Test
    fun `no-speech timeout is disabled when zero`() {
        val tracker = SilenceTracker(
            silenceTimeoutMs = 0L,
            minSpeechMs = 700L,
            noSpeechTimeoutMs = 0L,
        )

        repeat(300) { assertThat(tracker.onChunk(chunkMs, speech = false)).isFalse() }
    }

    @Test
    fun `speech chunks add up to speechMs`() {
        val tracker = SilenceTracker(
            silenceTimeoutMs = 1_500L,
            minSpeechMs = 700L,
            noSpeechTimeoutMs = 0L,
        )

        repeat(10) { assertThat(tracker.onChunk(chunkMs, speech = true)).isFalse() }
        assertThat(tracker.speechMs).isEqualTo(1_000L)
    }
}
