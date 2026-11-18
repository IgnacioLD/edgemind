// SPDX-License-Identifier: GPL-3.0-or-later
package com.vela.assistant.data.local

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

    private companion object {
        const val PREFS_NAME = "vela_tools"
        const val KEY_OBSIDIAN = "obsidian_enabled"
    }
}
