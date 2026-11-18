package com.vela.assistant.data.local

import com.google.common.truth.Truth.assertThat
import org.junit.Test

class SilenceTrackerTest {

    private val chunkMs = 100L

    @Test
    fun `stops after trailing silence once enough speech was heard`() {
        val tracker = SilenceTracker(
            silenceTimeoutMs = 1_500L,
            minSpeechMs = 700L,
            rmsThreshold = 500,
            noSpeechTimeoutMs = 0L,
        )

        // 1 s of speech, then 1.4 s of silence: speech requirement met, trailing silence not yet.
        repeat(10) { assertThat(tracker.onChunk(chunkMs, rms = 2_000)).isFalse() }
        repeat(14) { assertThat(tracker.onChunk(chunkMs, rms = 10)).isFalse() }
        assertThat(tracker.speechMs).isEqualTo(1_000L)

        // 1.5 s of silence is the stop threshold.
        assertThat(tracker.onChunk(chunkMs, rms = 10)).isTrue()
    }

    @Test
    fun `ignores trailing silence before minimum speech`() {
        val tracker = SilenceTracker(
            silenceTimeoutMs = 1_000L,
            minSpeechMs = 700L,
            rmsThreshold = 500,
            noSpeechTimeoutMs = 0L,
        )

        repeat(5) { assertThat(tracker.onChunk(chunkMs, rms = 2_000)).isFalse() }
        repeat(30) { assertThat(tracker.onChunk(chunkMs, rms = 10)).isFalse() }
    }

    @Test
    fun `gives up when nothing is said`() {
        val tracker = SilenceTracker(
            silenceTimeoutMs = 1_500L,
            minSpeechMs = 700L,
            rmsThreshold = 500,
            noSpeechTimeoutMs = 3_000L,
        )

        repeat(29) { assertThat(tracker.onChunk(chunkMs, rms = 10)).isFalse() }
        assertThat(tracker.onChunk(chunkMs, rms = 10)).isTrue()
        assertThat(tracker.speechMs).isEqualTo(0L)
    }

    @Test
    fun `no-speech timeout is disabled when zero`() {
        val tracker = SilenceTracker(
            silenceTimeoutMs = 0L,
            minSpeechMs = 700L,
            rmsThreshold = 500,
            noSpeechTimeoutMs = 0L,
        )

        repeat(300) { assertThat(tracker.onChunk(chunkMs, rms = 0)).isFalse() }
    }

    @Test
    fun `rms at the threshold counts as speech`() {
        val tracker = SilenceTracker(
            silenceTimeoutMs = 1_500L,
            minSpeechMs = 700L,
            rmsThreshold = 500,
            noSpeechTimeoutMs = 0L,
        )

        repeat(10) { assertThat(tracker.onChunk(chunkMs, rms = 500)).isFalse() }
        assertThat(tracker.speechMs).isEqualTo(1_000L)
    }
}
