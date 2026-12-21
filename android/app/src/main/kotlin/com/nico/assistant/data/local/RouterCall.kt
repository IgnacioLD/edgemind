// SPDX-License-Identifier: GPL-3.0-or-later
package com.nico.assistant.data.local

import com.nico.assistant.data.tool.missing

// The router's wire format. The developer text must stay byte-identical to what finetune/train.py
// renders with --bare: the model has memorised its tools and was never shown anything else, so a
// changed word here costs accuracy silently.

private const val DEVELOPER = "You are a model that can do function calling with the following functions"
private const val NOTES_ON = " Notes are enabled."
private const val ESCAPE = "<escape>"

internal fun routerInstruction(notesEnabled: Boolean): String = if (notesEnabled) DEVELOPER + NOTES_ON else DEVELOPER

// A request that follows another within this window is routed with it as context, one line each:
// "what do I have today\nand tomorrow?", or "set an alarm\nat 7" after Nico asked for the time.
// Same format as the context rows in finetune/gen/build.py.
internal const val CONTEXT_WINDOW_MS = 120_000L

internal fun routerInput(previous: String?, previousAt: Long, prompt: String, now: Long): String {
    val request = prompt.oneLine()
    return if (previous != null && now - previousAt in 0..CONTEXT_WINDOW_MS) "${previous.oneLine()}\n$request" else request
}

// The model copies from the context line even into a request that stands on its own ("Jeremy
// Yoigo's number" after "Jeremy Hermano's number"), so a request is routed alone first and again with
// context only when Nico just asked a question, or when alone it maps to no tool or to a call that
// lacks a declared argument ("and tomorrow?", "call her").
internal fun needsContext(previousAsked: Boolean, alone: RouterCall?): Boolean =
    previousAsked || alone == null || alone.name == "answer_web" ||
        missing(alone.name, alone.args, declaredOnly = true) != null

private fun String.oneLine(): String = replace(Regex("\\s+"), " ").trim()

internal data class RouterCall(val name: String, val args: Map<String, Any?>)

// Reads `call:set_timer{amount:5,unit:<escape>minutes<escape>}`. Strings sit between <escape>
// markers; anything else is a number or a boolean. Returns null for text that is not a call.
internal fun parseRouterCall(text: String): RouterCall? {
    val start = text.indexOf("call:").takeIf { it >= 0 } ?: return null
    val open = text.indexOf('{', start).takeIf { it >= 0 } ?: return null
    val name = text.substring(start + 5, open).trim().ifEmpty { return null }
    val args = mutableMapOf<String, Any>()
    var i = open + 1
    while (i < text.length && text[i] != '}') {
        val colon = text.indexOf(':', i).takeIf { it >= 0 } ?: return null
        val key = text.substring(i, colon).trim()
        i = colon + 1
        if (text.startsWith(ESCAPE, i)) {
            val end = text.indexOf(ESCAPE, i + ESCAPE.length).takeIf { it >= 0 } ?: return null
            args[key] = text.substring(i + ESCAPE.length, end)
            i = end + ESCAPE.length
        } else {
            val end = (i until text.length).firstOrNull { text[it] == ',' || text[it] == '}' } ?: return null
            val raw = text.substring(i, end).trim()
            args[key] = raw.toBooleanStrictOrNull() ?: raw.toLongOrNull() ?: raw.toDoubleOrNull() ?: raw
            i = end
        }
        if (i < text.length && text[i] == ',') i++
    }
    return if (i < text.length) RouterCall(name, args) else null
}
