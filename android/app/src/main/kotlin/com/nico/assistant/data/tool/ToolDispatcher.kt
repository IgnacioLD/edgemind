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
        return try {
            handler(args)
        } catch (t: Throwable) {
            Timber.e(t, "Tool $name failed")
            lang.text(R.string.tool_failed)
        }
    }
}

// The runtime hands numbers back as Double, Long or String depending on how the model wrote them.
private fun Args.str(key: String): String = this[key]?.toString()?.trim().orEmpty()
    .ifEmpty { throw IllegalArgumentException("missing $key") }

private fun Args.int(key: String): Int = intOrNull(key) ?: throw IllegalArgumentException("missing $key")

private fun Args.intOr(key: String, default: Int): Int = intOrNull(key) ?: default

private fun Args.intOrNull(key: String): Int? = when (val v = this[key]) {
    is Number -> v.toInt()
    else -> v?.toString()?.trim()?.toDoubleOrNull()?.toInt()
}

private fun Args.bool(key: String): Boolean = when (val v = this[key]) {
    is Boolean -> v
    else -> v?.toString()?.trim()?.lowercase()?.toBooleanStrictOrNull() ?: throw IllegalArgumentException("missing $key")
}
