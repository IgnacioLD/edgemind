// SPDX-License-Identifier: GPL-3.0-or-later
package com.nico.assistant.data.tool

import com.google.common.truth.Truth.assertThat
import com.nico.assistant.R
import com.nico.assistant.data.local.AppLanguage
import org.junit.Test
import org.mockito.kotlin.any
import org.mockito.kotlin.doReturn
import org.mockito.kotlin.doThrow
import org.mockito.kotlin.mock
import org.mockito.kotlin.verify
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.io.File

class ToolDispatcherTest {
    private val system: SystemTools = mock {
        on { setTimer(any(), any()) } doReturn "timer set"
        on { getTime() } doThrow IllegalStateException("boom")
    }
    private val lang: AppLanguage = mock {
        on { text(R.string.tool_failed) } doReturn "failed"
        on { text(R.string.tool_unknown) } doReturn "unknown"
        on { text(R.string.ask_duration) } doReturn "how long?"
        on { text(R.string.ask_reminder_when) } doReturn "when?"
        on { text(R.string.ask_who_call) } doReturn "who?"
    }
    private val dispatcher = ToolDispatcher(system, mock(), mock(), mock(), mock(), mock(), lang)

    // The model is trained on finetune/tools.json. A tool declared there without a handler here (or
    // the reverse) is a call the app cannot run.
    @Test
    fun `handlers match the declared tools`() {
        val declared = Regex("\"name\"\\s*:\\s*\"(\\w+)\"")
            .findAll(File("../../finetune/tools.json").readText()).map { it.groupValues[1] }.toSet()
        assertThat(dispatcher.names).isEqualTo(declared)
    }

    @Test
    fun `required arguments match the declared tools`() {
        val root = Json.parseToJsonElement(File("../../finetune/tools.json").readText()).jsonObject
        val fromJson = listOf("core", "obsidian").flatMap { root.getValue(it).jsonArray }.associate { tool ->
            val f = tool.jsonObject.getValue("function").jsonObject
            f.getValue("name").jsonPrimitive.content to
                (f["parameters"]?.jsonObject?.get("required")?.jsonArray?.map { it.jsonPrimitive.content } ?: emptyList())
        }.filterValues { it.isNotEmpty() }
        assertThat(REQUIRED).isEqualTo(fromJson)
    }

    @Test
    fun `numbers arrive as whatever the runtime parsed`() {
        assertThat(dispatcher.run("set_timer", mapOf("amount" to 5.0, "unit" to "minutes"))).isEqualTo("timer set")
        assertThat(dispatcher.run("set_timer", mapOf("amount" to "5", "unit" to "minutes"))).isEqualTo("timer set")
        verify(system, org.mockito.kotlin.times(2)).setTimer(5, "minutes")
    }

    @Test
    fun `bad calls become a spoken sentence`() {
        assertThat(dispatcher.run("get_time", emptyMap())).isEqualTo("failed")
        assertThat(dispatcher.run("set_flashlight", mapOf("on" to "maybe"))).isEqualTo("failed")
        assertThat(dispatcher.run("make_coffee", emptyMap())).isEqualTo("unknown")
    }

    @Test
    fun `a call missing what the user did not say asks for it`() {
        assertThat(dispatcher.run("set_timer", mapOf("unit" to "minutes"))).isEqualTo("how long?")
        assertThat(dispatcher.run("set_reminder", mapOf("text" to "buy bread"))).isEqualTo("when?")
        assertThat(dispatcher.run("call_contact", emptyMap())).isEqualTo("who?")
    }
}
