// SPDX-License-Identifier: GPL-3.0-or-later
package com.nico.assistant.data.tool

import com.nico.assistant.R
import com.nico.assistant.data.local.AppLanguage
import timber.log.Timber
import javax.inject.Inject
import javax.inject.Singleton

private typealias Args = Map<String, Any?>

// Runs the one tool call the router emits and returns the sentence to speak. The tool names and
// argument names are the ones declared in finetune/tools.json, which is also what the model was
// trained on; ToolDispatcherTest fails if the two drift apart.
@Singleton
class ToolDispatcher @Inject constructor(
    system: SystemTools,
    calendar: CalendarTools,
    contacts: ContactsTools,
    music: MusicTools,
    obsidian: ObsidianTools,
    weather: WeatherTools,
    private val lang: AppLanguage,
) {
    private val handlers: Map<String, (Args) -> String> = mapOf(
        "set_timer" to { a -> system.setTimer(a.int("amount"), a.str("unit")) },
        "set_alarm" to { a -> system.setAlarm(a.int("hour"), a.int("minute")) },
        "get_time" to { _ -> system.getTime() },
        "read_agenda" to { a -> calendar.readAgenda(a.str("day")) },
        "create_event" to { a ->
            calendar.createEvent(a.str("title"), a.str("day"), a.int("hour"), a.int("minute"), a.intOr("duration_minutes", 60))
        },
        "set_reminder" to { a ->
            val text = a.str("text")
            val amount = a.intOrNull("amount")
            val hour = a.intOrNull("hour")
            when {
                amount != null -> calendar.remindIn(text, amount, a.str("unit"))
                hour != null -> calendar.remindAt(text, a.strOrNull("day"), hour, a.intOr("minute", 0))
                else -> throw Missing("when")
            }
        },
        "play_music" to { a -> music.playMusic(a.str("query")) },
        "search_music" to { a -> music.searchMusic(a.str("query")) },
        "search_maps" to { a -> system.searchMaps(a.str("query")) },
        "pause_music" to { _ -> music.pauseMusic() },
        "resume_music" to { _ -> music.resumeMusic() },
        "next_track" to { _ -> music.nextTrack() },
        "previous_track" to { _ -> music.previousTrack() },
        "now_playing" to { _ -> music.nowPlaying() },
        "set_volume" to { a -> system.setVolume(a.int("percent")) },
        "change_volume" to { a -> system.changeVolume(a.str("direction")) },
        "set_flashlight" to { a -> system.setFlashlight(a.bool("on")) },
        "open_app" to { a -> system.openApp(a.str("name")) },
        "battery_status" to { _ -> system.batteryStatus() },
        "lookup_contact" to { a -> contacts.lookupContact(a.str("name")) },
        "call_contact" to { a -> contacts.callContact(a.str("name")) },
        "get_weather" to { a -> weather.getWeather(a.strOrNull("place"), a.strOrNull("day")) },
        "send_message" to { a -> contacts.sendMessage(a.str("name"), a.str("text")) },
        "cancel_timer" to { _ -> system.cancelTimer() },
        "cancel_alarm" to { _ -> system.cancelAlarm() },
        "set_do_not_disturb" to { a -> system.setDoNotDisturb(a.bool("on")) },
        // Like answer_web, calculate takes the utterance itself (RouterModel), not model output.
        "calculate" to { a -> system.calculate(a.str("query")) },
        "read_notifications" to { _ -> system.readNotifications() },
        "answer_web" to { a -> system.answerWeb(a.str("query")) },
        "append_note" to { a -> obsidian.appendNote(a.str("note"), a.str("text")) },
        "read_note" to { a -> obsidian.readNote(a.str("note")) },
    )

    val names: Set<String> get() = handlers.keys

    // Never throws: a bad argument or a failing system call becomes a spoken sentence, so one
    // broken tool cannot take the turn down with it.
    fun run(name: String, args: Args): String {
        Timber.i("TOOL $name $args")
        val handler = handlers[name] ?: return lang.text(R.string.tool_unknown)
        // The router leaves out what the user did not say ("set an alarm"). Ask; the answer is
        // routed with this request as context (RouterModel).
        missing(name, args)?.let { return lang.text(question(name, it) ?: R.string.tool_failed) }
        return try {
            handler(args)
        } catch (m: Missing) {
            lang.text(question(name, m.key) ?: R.string.tool_failed)
        } catch (t: Throwable) {
            Timber.e(t, "Tool $name failed")
            lang.text(R.string.tool_failed)
        }
    }
}

// Required arguments as declared in finetune/tools.json (ToolDispatcherTest checks they match).
internal val REQUIRED: Map<String, List<String>> = mapOf(
    "set_timer" to listOf("amount", "unit"),
    "set_alarm" to listOf("hour", "minute"),
    "read_agenda" to listOf("day"),
    "create_event" to listOf("title", "day", "hour", "minute"),
    "set_reminder" to listOf("text"),
    "play_music" to listOf("query"),
    "search_music" to listOf("query"),
    "search_maps" to listOf("query"),
    "set_volume" to listOf("percent"),
    "change_volume" to listOf("direction"),
    "set_flashlight" to listOf("on"),
    "open_app" to listOf("name"),
    "lookup_contact" to listOf("name"),
    "call_contact" to listOf("name"),
    "send_message" to listOf("name"),
    "set_do_not_disturb" to listOf("on"),
    "append_note" to listOf("note", "text"),
    "read_note" to listOf("note"),
)

// The first argument the call needs and lacks, or null. declaredOnly skips what tools.json leaves
// optional but the tool still needs (a reminder's time, a message's text), which a new request may
// rightly omit.
internal fun missing(name: String, args: Args, declaredOnly: Boolean = false): String? {
    REQUIRED[name]?.firstOrNull { args.strOrNull(it) == null }?.let { return it }
    if (declaredOnly) return null
    if (name == "send_message") return if (args.strOrNull("text") == null) "text" else null
    if (name != "set_reminder") return null
    return when {
        args.strOrNull("amount") != null -> if (args.strOrNull("unit") == null) "unit" else null
        args.strOrNull("hour") != null -> null
        else -> "when"
    }
}

private class Missing(val key: String) : IllegalArgumentException("missing $key")

internal fun question(tool: String, key: String): Int? = when {
    key == "hour" || key == "minute" -> R.string.ask_time
    key == "amount" || key == "unit" -> R.string.ask_duration
    key == "name" && tool == "call_contact" -> R.string.ask_who_call
    key == "name" && tool == "send_message" -> R.string.ask_who_message
    key == "text" && tool == "send_message" -> R.string.ask_message_what
    key == "text" && tool == "set_reminder" -> R.string.ask_reminder_what
    key == "when" -> R.string.ask_reminder_when
    else -> null
}

// The runtime hands numbers back as Double, Long or String depending on how the model wrote them.
private fun Args.str(key: String): String = strOrNull(key) ?: throw Missing(key)

private fun Args.strOrNull(key: String): String? = this[key]?.toString()?.trim()?.ifEmpty { null }

private fun Args.int(key: String): Int = intOrNull(key) ?: throw Missing(key)

private fun Args.intOr(key: String, default: Int): Int = intOrNull(key) ?: default

private fun Args.intOrNull(key: String): Int? = when (val v = this[key]) {
    is Number -> v.toInt()
    else -> v?.toString()?.trim()?.toDoubleOrNull()?.toInt()
}

private fun Args.bool(key: String): Boolean = when (val v = this[key]) {
    is Boolean -> v
    else -> v?.toString()?.trim()?.lowercase()?.toBooleanStrictOrNull() ?: throw Missing(key)
}
