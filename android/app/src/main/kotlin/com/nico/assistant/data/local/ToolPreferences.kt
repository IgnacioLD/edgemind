// SPDX-License-Identifier: GPL-3.0-or-later
package com.nico.assistant.data.local

import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import javax.inject.Inject
import javax.inject.Singleton

// Which optional tool groups are exposed to the model. Kept separate from OnboardingPreferences
// because these gates change at runtime and every change must rebuild the conversation (the tool
// schemas are fixed at Conversation creation).
//
// Obsidian is opt-in on purpose: its five note tools dominated tool selection on Gemma 4 E2B and
// routinely fired for plain "write about X" requests, writing junk notes into the user's vault.
@Singleton
class ToolPreferences @Inject constructor(
    @ApplicationContext context: Context,
) {
    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val _obsidianEnabled = MutableStateFlow(prefs.getBoolean(KEY_OBSIDIAN, false))
    val obsidianEnabled: StateFlow<Boolean> = _obsidianEnabled.asStateFlow()

    fun setObsidianEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_OBSIDIAN, enabled).apply()
        _obsidianEnabled.value = enabled
    }

    // On by default: without it every question that is not a device action gets no answer. It is
    // the only tool that sends anything off the device (the question, to Wikipedia).
    private val _webAnswersEnabled = MutableStateFlow(prefs.getBoolean(KEY_WEB, true))
    val webAnswersEnabled: StateFlow<Boolean> = _webAnswersEnabled.asStateFlow()

    fun setWebAnswersEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_WEB, enabled).apply()
        _webAnswersEnabled.value = enabled
    }

    // Off by default: it keeps the microphone open and the speech model loaded all day.
    private val _wakeWordEnabled = MutableStateFlow(prefs.getBoolean(KEY_WAKE, false))
    val wakeWordEnabled: StateFlow<Boolean> = _wakeWordEnabled.asStateFlow()

    fun setWakeWordEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_WAKE, enabled).apply()
        _wakeWordEnabled.value = enabled
    }

    // Off by default: a fuller voice that takes a moment longer to start speaking.
    private val _naturalVoice = MutableStateFlow(prefs.getBoolean(KEY_NATURAL_VOICE, false))
    val naturalVoice: StateFlow<Boolean> = _naturalVoice.asStateFlow()

    fun setNaturalVoice(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_NATURAL_VOICE, enabled).apply()
        _naturalVoice.value = enabled
    }

    // Which Supertonic voice speaks: 0-4 are women's voices, 5-9 men's. M1 by default.
    private val _voice = MutableStateFlow(prefs.getInt(KEY_VOICE, 5))
    val voice: StateFlow<Int> = _voice.asStateFlow()

    fun setVoice(id: Int) {
        prefs.edit().putInt(KEY_VOICE, id).apply()
        _voice.value = id
    }

    // On by default but only used when asked what song is playing: it sends an audio signature
    // (not audio) to Shazam.
    private val _songRecognition = MutableStateFlow(prefs.getBoolean(KEY_SONG, true))
    val songRecognition: StateFlow<Boolean> = _songRecognition.asStateFlow()

    fun setSongRecognition(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_SONG, enabled).apply()
        _songRecognition.value = enabled
    }

    private companion object {
        const val KEY_SONG = "song_recognition"
        const val KEY_VOICE = "voice"
        const val KEY_NATURAL_VOICE = "natural_voice"
        const val KEY_WAKE = "wake_word_enabled"
        const val PREFS_NAME = "nico_tools"
        const val KEY_OBSIDIAN = "obsidian_enabled"
        const val KEY_WEB = "web_answers_enabled"
    }
}
