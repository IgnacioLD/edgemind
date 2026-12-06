package com.nico.assistant.presentation.voice

import android.os.Bundle
import android.service.voice.VoiceInteractionService
import com.nico.assistant.data.local.ToolPreferences
import dagger.hilt.android.AndroidEntryPoint
import timber.log.Timber
import javax.inject.Inject

// Android binds this while Nico is the device's default assistant and keeps it alive, including
// after a reboot. The overlay lives in the SessionService; this class restarts the wake-word
// listener, so hands-free works without opening the app first.
@AndroidEntryPoint
class NicoVoiceInteractionService : VoiceInteractionService() {
    @Inject lateinit var toolPreferences: ToolPreferences

    override fun onReady() {
        super.onReady()
        Timber.i("Assistant role active")
        instance = this
        WakeWordService.sync(this, toolPreferences)
    }

    override fun onShutdown() {
        instance = null
        super.onShutdown()
    }

    companion object {
        const val EXTRA_REQUEST = "request"
        @Volatile private var instance: NicoVoiceInteractionService? = null

        // Opens the overlay for a request the wake word already heard ("" = just listen). The
        // overlay puts the app in front, which is what gets it full CPU speed: answering from the
        // background service alone took 5 to 8 s on a Galaxy S22 instead of 1.
        // Returns false when Nico is not the default assistant. Main thread only.
        fun show(request: String): Boolean {
            val service = instance ?: return false
            service.showSession(Bundle().apply { putString(EXTRA_REQUEST, request) }, 0)
            return true
        }
    }
}
