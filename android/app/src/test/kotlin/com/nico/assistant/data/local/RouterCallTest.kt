// SPDX-License-Identifier: GPL-3.0-or-later
package com.nico.assistant.data.local

import com.google.common.truth.Truth.assertThat
import org.junit.Test

class RouterCallTest {
    @Test
    fun `developer text matches the training render`() {
        // Copied from finetune/gen/build.py DEV and finetune/train.py NOTES_ON.
        assertThat(routerInstruction(notesEnabled = false))
            .isEqualTo("You are a model that can do function calling with the following functions")
        assertThat(routerInstruction(notesEnabled = true))
            .isEqualTo("You are a model that can do function calling with the following functions Notes are enabled.")
    }

    @Test
    fun `parses strings, numbers and booleans`() {
        val call = parseRouterCall(
            "<start_function_call>call:create_event{day:<escape>thursday<escape>,duration_minutes:45,hour:14,minute:0," +
                "title:<escape>lunch, {maybe} at 2:30<escape>}<end_function_call>",
        )
        assertThat(call).isEqualTo(
            RouterCall(
                "create_event",
                mapOf("day" to "thursday", "duration_minutes" to 45L, "hour" to 14L, "minute" to 0L, "title" to "lunch, {maybe} at 2:30"),
            ),
        )
        assertThat(parseRouterCall("call:set_flashlight{on:false}")?.args).isEqualTo(mapOf("on" to false))
        assertThat(parseRouterCall("call:answer_web{}")).isEqualTo(RouterCall("answer_web", emptyMap()))
    }

    @Test
    fun `prose and cut-off calls are not calls`() {
        assertThat(parseRouterCall("I can certainly help with that.")).isNull()
        assertThat(parseRouterCall("call:set_timer{amount:5,unit:<escape>min")).isNull()
        assertThat(parseRouterCall("call:set_timer{amount:5")).isNull()
        assertThat(parseRouterCall("call:{}")).isNull()
    }

    @Test
    fun `a request soon after another carries it as a context line`() {
        assertThat(routerInput("set an alarm", 1_000, " at  7\n", 5_000)).isEqualTo("set an alarm\nat 7")
        assertThat(routerInput("set an alarm", 1_000, "at 7", 1_000 + CONTEXT_WINDOW_MS + 1)).isEqualTo("at 7")
        assertThat(routerInput(null, 0, "what time is it", 5_000)).isEqualTo("what time is it")
    }

    @Test
    fun `context only when the request alone is not enough`() {
        // Stands on its own: never mixed with the previous request.
        assertThat(needsContext(false, RouterCall("lookup_contact", mapOf("name" to "Jeremy Yoigo")))).isFalse()
        // A reminder without a time is a new request; the tool asks when.
        assertThat(needsContext(false, RouterCall("set_reminder", mapOf("text" to "call the dentist")))).isFalse()
        // "call her", "and tomorrow?", and any answer to a question Nico asked.
        assertThat(needsContext(false, RouterCall("call_contact", emptyMap()))).isTrue()
        assertThat(needsContext(false, RouterCall("answer_web", emptyMap()))).isTrue()
        assertThat(needsContext(false, null)).isTrue()
        assertThat(needsContext(true, RouterCall("get_time", emptyMap()))).isTrue()
    }
}
