package com.vela.assistant.presentation.voice

import android.service.voice.VoiceInteractionService
import com.vela.assistant.data.local.ToolPreferences
import dagger.hilt.android.AndroidEntryPoint
import timber.log.Timber
import javax.inject.Inject

// Android binds this while Vela is the device's default assistant and keeps it alive, including
// after a reboot. The overlay lives in the SessionService; this class restarts the wake-word
// listener, so hands-free works without opening the app first.
@AndroidEntryPoint
class VelaVoiceInteractionService : VoiceInteractionService() {
    @Inject lateinit var toolPreferences: ToolPreferences

    override fun onReady() {
        super.onReady()
        Timber.i("Assistant role active")
        WakeWordService.sync(this, toolPreferences)
    }
}
