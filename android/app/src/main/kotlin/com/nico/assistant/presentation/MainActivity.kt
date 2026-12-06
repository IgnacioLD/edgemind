// SPDX-License-Identifier: GPL-3.0-or-later
package com.nico.assistant.presentation

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.nico.assistant.data.local.OnboardingPreferences
import com.nico.assistant.data.local.ToolPreferences
import com.nico.assistant.presentation.voice.WakeWordService
import kotlinx.coroutines.launch
import com.nico.assistant.presentation.chat.ChatScreen
import com.nico.assistant.presentation.common.theme.NicoTheme
import com.nico.assistant.presentation.onboarding.OnboardingScreen
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject

// Single-Activity host. Routing between OnboardingScreen and ChatScreen is driven by the
// onboarding-complete StateFlow rather than Compose Navigation — the route graph would have
// exactly two nodes and back-handling for a one-shot first-run flow is simpler this way.
// "Replay onboarding" from the settings dialog flips the flag back to false, and this
// collectAsState pulls the activity into the onboarding flow without needing a manual restart.
@AndroidEntryPoint
class MainActivity : ComponentActivity() {

    @Inject lateinit var onboardingPrefs: OnboardingPreferences
    @Inject lateinit var toolPreferences: ToolPreferences

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        // Started from here because Android 14 only lets a visible app start a microphone service.
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                toolPreferences.wakeWordEnabled.collect { WakeWordService.sync(this@MainActivity, toolPreferences) }
            }
        }

        setContent {
            NicoTheme {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background,
                ) {
                    val onboardingComplete by onboardingPrefs.isComplete.collectAsState()
                    if (onboardingComplete) {
                        ChatScreen()
                    } else {
                        OnboardingScreen(onComplete = { onboardingPrefs.markComplete() })
                    }
                }
            }
        }
    }
}
