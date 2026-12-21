// SPDX-License-Identifier: GPL-3.0-or-later
package com.nico.assistant.presentation.chat

import android.app.role.RoleManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.Settings
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.DoNotDisturbOn
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.People
import androidx.compose.material.icons.filled.RecordVoiceOver
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Replay
import androidx.compose.material.icons.filled.School
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.outlined.Memory
import androidx.compose.material3.AlertDialog
import com.nico.assistant.data.local.AppLanguage
import androidx.compose.material3.Checkbox
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.RadioButton
import androidx.compose.material3.TextButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.compose.runtime.DisposableEffect
import com.nico.assistant.R
import com.nico.assistant.BuildConfig
import com.nico.assistant.domain.model.ModelStatus
import com.nico.assistant.presentation.common.theme.StatusError
import com.nico.assistant.presentation.common.theme.StatusMuted
import com.nico.assistant.presentation.common.theme.StatusReady

// Replaces the previous Permissions & Roles AlertDialog. A bottom sheet with grouped sections
// scans better, has room for status pills next to each row, and pulls live state (permission
// grants, assistant role, notification-listener bind) from Android each time the user
// re-opens it.
//
// Each row that opens a system Settings page is fire-and-forget: we don't try to detect the
// user's choice on return. Instead, when the sheet resumes (Lifecycle.RESUMED) we re-query
// every state pill. That keeps the code free of result-launchers for grants Android delivers
// out-of-band anyway.
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsSheet(
    modelStatus: ModelStatus,
    loadFailed: Boolean,
    activeBackend: String,
    obsidianToolsEnabled: Boolean,
    onObsidianToolsChange: (Boolean) -> Unit,
    wakeWordEnabled: Boolean,
    onWakeWordChange: (Boolean) -> Unit,
    naturalVoice: Boolean,
    onNaturalVoiceChange: (Boolean) -> Unit,
    voice: Int,
    onVoiceChange: (Int) -> Unit,
    songRecognition: Boolean,
    onSongRecognitionChange: (Boolean) -> Unit,
    webAnswers: Boolean,
    onWebAnswersChange: (Boolean) -> Unit,
    appLanguage: String,
    spokenLanguages: Set<String>,
    onSpokenLanguagesChange: (Set<String>) -> Unit,
    onRequestToolPermissions: () -> Unit,
    onReplayOnboarding: () -> Unit,
    onRunBenchmark: () -> Unit,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    // Compose's `LocalLifecycleOwner` was moved to androidx.lifecycle.compose in newer
    // versions; the platform one still works on the lifecycle 2.6.x we're pinned to. The
    // deprecation warning is cosmetic — both resolve to the same provider via context.
    @Suppress("DEPRECATION")
    val lifecycleOwner = androidx.compose.ui.platform.LocalLifecycleOwner.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    // Permission/role/listener pills are queried imperatively against Context. We refresh them
    // whenever the host activity resumes — i.e. when the user returns from a Settings page they
    // opened from this sheet.
    var refreshTick by remember { mutableStateOf(0) }
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) refreshTick++
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val calendarGranted = remember(refreshTick) { isPermissionGranted(context, android.Manifest.permission.READ_CALENDAR) }
    val contactsGranted = remember(refreshTick) {
        isPermissionGranted(context, android.Manifest.permission.READ_CONTACTS) &&
            isPermissionGranted(context, android.Manifest.permission.CALL_PHONE)
    }
    val locationGranted = remember(refreshTick) { isPermissionGranted(context, android.Manifest.permission.ACCESS_COARSE_LOCATION) }
    val dndGranted = remember(refreshTick) {
        context.getSystemService(android.app.NotificationManager::class.java).isNotificationPolicyAccessGranted
    }
    val notificationListenerEnabled = remember(refreshTick) { isNotificationListenerEnabled(context) }
    val isDefaultAssistant = remember(refreshTick) { isDefaultAssistant(context) }
    val obsidianGranted = remember(refreshTick) { hasAllFilesAccess() }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 32.dp),
        ) {
            Text(
                text = stringResource(R.string.ui_settings),
                style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.SemiBold),
                modifier = Modifier.padding(top = 4.dp, bottom = 20.dp),
            )

            SectionHeader(stringResource(R.string.ui_section_status))
            SettingsCard {
                StatusRow(
                    icon = Icons.Outlined.Memory,
                    title = stringResource(R.string.ui_models),
                    subtitle = if (loadFailed) stringResource(R.string.ui_model_load_failed) else modelStatusSubtitle(modelStatus, activeBackend),
                    pill = if (loadFailed) StatusPill.Failed else modelStatusPill(modelStatus),
                )
            }

            SectionHeader(stringResource(R.string.ui_section_permissions))
            SettingsCard {
                ActionRow(
                    icon = Icons.Filled.CalendarMonth,
                    title = stringResource(R.string.ui_calendar),
                    subtitle = stringResource(R.string.ui_calendar_sub),
                    pill = if (calendarGranted) StatusPill.Granted else StatusPill.Required,
                    trailing = if (calendarGranted) TrailingIcon.OpenExternal else TrailingIcon.Chevron,
                    onClick = if (calendarGranted) ({ openAppDetails(context) }) else onRequestToolPermissions,
                )
                Divider()
                ActionRow(
                    icon = Icons.Filled.People,
                    title = stringResource(R.string.ui_contacts),
                    subtitle = stringResource(R.string.ui_contacts_sub),
                    pill = if (contactsGranted) StatusPill.Granted else StatusPill.Required,
                    trailing = if (contactsGranted) TrailingIcon.OpenExternal else TrailingIcon.Chevron,
                    onClick = if (contactsGranted) ({ openAppDetails(context) }) else onRequestToolPermissions,
                )
                Divider()
                ActionRow(
                    icon = Icons.Filled.LocationOn,
                    title = stringResource(R.string.ui_location),
                    subtitle = stringResource(R.string.ui_location_sub),
                    pill = if (locationGranted) StatusPill.Granted else StatusPill.Optional,
                    trailing = if (locationGranted) TrailingIcon.OpenExternal else TrailingIcon.Chevron,
                    onClick = if (locationGranted) ({ openAppDetails(context) }) else onRequestToolPermissions,
                )
                Divider()
                ActionRow(
                    icon = Icons.Filled.MusicNote,
                    title = stringResource(R.string.ui_music),
                    subtitle = stringResource(R.string.ui_music_sub),
                    pill = if (notificationListenerEnabled) StatusPill.Granted else StatusPill.Required,
                    trailing = TrailingIcon.OpenExternal,
                    onClick = { openNotificationListenerSettings(context) },
                )
                Divider()
                ActionRow(
                    icon = Icons.Filled.DoNotDisturbOn,
                    title = stringResource(R.string.ui_dnd),
                    subtitle = stringResource(R.string.ui_dnd_sub),
                    pill = if (dndGranted) StatusPill.Granted else StatusPill.Optional,
                    trailing = TrailingIcon.OpenExternal,
                    onClick = {
                        context.startActivity(
                            android.content.Intent(android.provider.Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS)
                                .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK),
                        )
                    },
                )
                Divider()
                ActionRow(
                    icon = Icons.Filled.Mic,
                    title = stringResource(R.string.ui_assistant),
                    subtitle = stringResource(R.string.ui_assistant_sub),
                    pill = if (isDefaultAssistant) StatusPill.Active else StatusPill.Optional,
                    trailing = TrailingIcon.OpenExternal,
                    onClick = { requestAssistantRole(context) },
                )
                Divider()
                ActionRow(
                    icon = Icons.Filled.Folder,
                    title = stringResource(R.string.ui_vault),
                    subtitle = stringResource(R.string.ui_vault_sub),
                    pill = if (obsidianGranted) StatusPill.Granted else StatusPill.Optional,
                    trailing = TrailingIcon.OpenExternal,
                    onClick = { openAllFilesAccessSettings(context) },
                )
                Divider()
                ToggleRow(
                    icon = Icons.Filled.Folder,
                    title = stringResource(R.string.ui_notes),
                    subtitle = stringResource(R.string.ui_notes_sub),
                    checked = obsidianToolsEnabled,
                    onCheckedChange = onObsidianToolsChange,
                )
                Divider()
                ToggleRow(
                    icon = Icons.Filled.Mic,
                    title = stringResource(R.string.wake_channel),
                    subtitle = stringResource(R.string.ui_wake_sub),
                    checked = wakeWordEnabled,
                    onCheckedChange = onWakeWordChange,
                )
                Divider()
                ToggleRow(
                    icon = Icons.Filled.Public,
                    title = stringResource(R.string.ui_web),
                    subtitle = stringResource(R.string.ui_web_sub),
                    checked = webAnswers,
                    onCheckedChange = onWebAnswersChange,
                )
                Divider()
                ToggleRow(
                    icon = Icons.Filled.MusicNote,
                    title = stringResource(R.string.ui_song),
                    subtitle = stringResource(R.string.ui_song_sub),
                    checked = songRecognition,
                    onCheckedChange = onSongRecognitionChange,
                )
                Divider()
                var pickingLanguages by remember { mutableStateOf(false) }
                ActionRow(
                    icon = Icons.Filled.Translate,
                    title = stringResource(R.string.ui_languages),
                    subtitle = AppLanguage.SUPPORTED.filter { it in spokenLanguages || it == appLanguage }
                        .joinToString(", ") { languageName(it) },
                    pill = null,
                    trailing = TrailingIcon.Chevron,
                    onClick = { pickingLanguages = true },
                )
                if (pickingLanguages) {
                    LanguagePicker(
                        appLanguage = appLanguage,
                        selected = spokenLanguages,
                        onChange = onSpokenLanguagesChange,
                        onDismiss = { pickingLanguages = false },
                    )
                }
                Divider()
                var pickingVoice by remember { mutableStateOf(false) }
                ActionRow(
                    icon = Icons.Filled.RecordVoiceOver,
                    title = stringResource(R.string.ui_voice),
                    subtitle = voiceLabel(voice),
                    pill = null,
                    trailing = TrailingIcon.Chevron,
                    onClick = { pickingVoice = true },
                )
                if (pickingVoice) {
                    VoicePicker(selected = voice, onSelect = onVoiceChange, onDismiss = { pickingVoice = false })
                }
                Divider()
                ToggleRow(
                    icon = Icons.Filled.GraphicEq,
                    title = stringResource(R.string.ui_natural_voice),
                    subtitle = stringResource(R.string.ui_natural_voice_sub),
                    checked = naturalVoice,
                    onCheckedChange = onNaturalVoiceChange,
                )
            }

            SectionHeader(stringResource(R.string.ui_section_advanced))
            SettingsCard {
                ActionRow(
                    icon = Icons.Filled.School,
                    title = stringResource(R.string.ui_replay),
                    subtitle = stringResource(R.string.ui_replay_sub),
                    pill = null,
                    trailing = TrailingIcon.Chevron,
                    onClick = {
                        onReplayOnboarding()
                        onDismiss()
                    },
                )
                Divider()
                ActionRow(
                    icon = Icons.Filled.Speed,
                    title = stringResource(R.string.ui_benchmark),
                    subtitle = stringResource(R.string.ui_benchmark_sub),
                    pill = null,
                    trailing = TrailingIcon.Chevron,
                    onClick = {
                        onRunBenchmark()
                        onDismiss()
                    },
                )
                Divider()
                ActionRow(
                    icon = Icons.Filled.Notifications,
                    title = stringResource(R.string.ui_app_settings),
                    subtitle = stringResource(R.string.ui_app_settings_sub),
                    pill = null,
                    trailing = TrailingIcon.OpenExternal,
                    onClick = { openAppDetails(context) },
                )
            }

            SectionHeader(stringResource(R.string.ui_section_about))
            SettingsCard {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        imageVector = Icons.Filled.Info,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(22.dp),
                    )
                    Spacer(Modifier.width(14.dp))
                    Column(Modifier.weight(1f)) {
                        Text(
                            text = "Nico",
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                        )
                        Text(
                            text = stringResource(R.string.ui_version, BuildConfig.VERSION_NAME, BuildConfig.VERSION_CODE),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Text(
                            text = stringResource(R.string.ui_about_body),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SectionHeader(label: String) {
    Text(
        text = label.uppercase(),
        style = MaterialTheme.typography.labelSmall.copy(
            fontWeight = FontWeight.SemiBold,
            letterSpacing = 1.2.sp,
        ),
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(top = 12.dp, bottom = 8.dp, start = 4.dp),
    )
}

@Composable
private fun SettingsCard(content: @Composable () -> Unit) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .background(
                color = MaterialTheme.colorScheme.surfaceVariant,
                shape = RoundedCornerShape(12.dp),
            ),
    ) {
        Column { content() }
    }
}

@Composable
private fun Divider() {
    HorizontalDivider(
        modifier = Modifier.padding(start = 56.dp),
        thickness = 0.5.dp,
        color = MaterialTheme.colorScheme.outlineVariant,
    )
}

@Composable
private fun StatusRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    pill: StatusPill?,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(22.dp),
        )
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (pill != null) PillChip(pill)
    }
}

@Composable
private fun ActionRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    pill: StatusPill?,
    trailing: TrailingIcon,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(22.dp),
        )
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (pill != null) {
            PillChip(pill)
            Spacer(Modifier.width(8.dp))
        }
        Icon(
            imageVector = when (trailing) {
                TrailingIcon.Chevron -> Icons.Filled.ChevronRight
                TrailingIcon.OpenExternal -> Icons.AutoMirrored.Filled.OpenInNew
            },
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
            modifier = Modifier.size(18.dp),
        )
    }
}

// Men's voices first: Nico is a man's name. Ids are Supertonic's: 5-9 men, 0-4 women.
private val VOICES = listOf(5, 6, 7, 8, 9, 0, 1, 2, 3, 4)

@Composable
private fun voiceLabel(id: Int): String =
    if (id >= 5) stringResource(R.string.ui_voice_man, id - 4) else stringResource(R.string.ui_voice_woman, id + 1)

// Tapping a voice selects it and plays a sample; the dialog stays open to compare.
@Composable
private fun VoicePicker(selected: Int, onSelect: (Int) -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.ui_voice)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Text(
                    text = stringResource(R.string.ui_voice_sub),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(bottom = 8.dp),
                )
                VOICES.forEach { id ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onSelect(id) }
                            .padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RadioButton(selected = id == selected, onClick = { onSelect(id) })
                        Spacer(Modifier.width(8.dp))
                        Text(voiceLabel(id), style = MaterialTheme.typography.bodyLarge)
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.ui_done)) } },
    )
}

// Each language in its own name ("Español", "Deutsch"), as language pickers usually show them.
private fun languageName(tag: String): String =
    java.util.Locale.forLanguageTag(tag).let { it.getDisplayLanguage(it).replaceFirstChar { c -> c.titlecase(it) } }

// The app language stays on: menus and the fallback reply use it.
@Composable
private fun LanguagePicker(appLanguage: String, selected: Set<String>, onChange: (Set<String>) -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.ui_languages)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Text(
                    text = stringResource(R.string.ui_languages_sub),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(bottom = 8.dp),
                )
                AppLanguage.SUPPORTED.forEach { tag ->
                    val fixed = tag == appLanguage
                    val checked = fixed || tag in selected
                    val toggle = { onChange(if (checked) selected - tag else selected + tag) }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(enabled = !fixed, onClick = toggle)
                            .padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Checkbox(checked = checked, onCheckedChange = { toggle() }, enabled = !fixed)
                        Spacer(Modifier.width(8.dp))
                        Text(languageName(tag), style = MaterialTheme.typography.bodyLarge)
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.ui_done)) } },
    )
}

@Composable
private fun ToggleRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            // Whole row toggles, not just the switch: the switch is a small target.
            .clickable { onCheckedChange(!checked) }
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(22.dp),
        )
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Spacer(Modifier.width(12.dp))
        // The theme's outline is a hairline colour, too dark to show an off switch on a card.
        val off = MaterialTheme.colorScheme.onSurfaceVariant
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                uncheckedThumbColor = off,
                uncheckedBorderColor = off,
                uncheckedTrackColor = MaterialTheme.colorScheme.background,
            ),
        )
    }
}

@Composable
private fun PillChip(pill: StatusPill) {
    val (label, fg, bg) = when (pill) {
        StatusPill.Granted -> Triple(stringResource(R.string.ui_pill_granted), StatusReady, StatusReady.copy(alpha = 0.15f))
        StatusPill.Active -> Triple(stringResource(R.string.ui_pill_active), StatusReady, StatusReady.copy(alpha = 0.15f))
        StatusPill.Required -> Triple(stringResource(R.string.ui_pill_required), StatusError, StatusError.copy(alpha = 0.15f))
        StatusPill.Optional -> Triple(stringResource(R.string.ui_pill_optional), StatusMuted, StatusMuted.copy(alpha = 0.15f))
        StatusPill.Loading -> Triple(stringResource(R.string.ui_pill_loading), StatusMuted, StatusMuted.copy(alpha = 0.15f))
        StatusPill.Failed -> Triple(stringResource(R.string.ui_pill_failed), StatusError, StatusError.copy(alpha = 0.15f))
        StatusPill.Missing -> Triple(stringResource(R.string.ui_pill_missing), StatusError, StatusError.copy(alpha = 0.15f))
    }
    Box(
        modifier = Modifier
            .background(color = bg, shape = RoundedCornerShape(6.dp))
            .padding(horizontal = 10.dp, vertical = 4.dp),
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
            color = fg,
        )
    }
}

private enum class StatusPill { Granted, Active, Required, Optional, Loading, Failed, Missing }

private enum class TrailingIcon { Chevron, OpenExternal }

private fun modelStatusPill(status: ModelStatus): StatusPill = when (status) {
    is ModelStatus.Ready -> StatusPill.Active
    is ModelStatus.Downloading -> StatusPill.Loading
    is ModelStatus.Failed -> StatusPill.Failed
    ModelStatus.Missing -> StatusPill.Missing
}

@Composable
private fun modelStatusSubtitle(status: ModelStatus, activeBackend: String): String = when (status) {
    is ModelStatus.Ready -> stringResource(R.string.ui_models_ready)
    is ModelStatus.Downloading -> {
        val mb = status.bytesDone / 1_000_000
        val totalMb = (status.bytesTotal / 1_000_000).coerceAtLeast(1)
        stringResource(R.string.ui_models_downloading, mb.toInt(), totalMb.toInt())
    }
    is ModelStatus.Failed -> status.message
    ModelStatus.Missing -> stringResource(R.string.ui_models_missing)
}

// ── Imperative platform queries ─────────────────────────────────────────────────────────────

private fun isPermissionGranted(context: Context, permission: String): Boolean =
    ContextCompat.checkSelfPermission(context, permission) == android.content.pm.PackageManager.PERMISSION_GRANTED

// Notification-listener bind state isn't exposed via PackageManager. The supported check is to
// scan Settings.Secure.ENABLED_NOTIFICATION_LISTENERS for our component's flattened name —
// that's what the platform itself does when deciding whether to bind the listener.
private fun isNotificationListenerEnabled(context: Context): Boolean {
    val packageName = context.packageName
    val flat = Settings.Secure.getString(context.contentResolver, "enabled_notification_listeners") ?: return false
    return flat.split(":").any { it.startsWith("$packageName/") }
}

private fun isDefaultAssistant(context: Context): Boolean {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return false
    val rm = context.getSystemService(RoleManager::class.java) ?: return false
    return rm.isRoleAvailable(RoleManager.ROLE_ASSISTANT) && rm.isRoleHeld(RoleManager.ROLE_ASSISTANT)
}

private fun openNotificationListenerSettings(context: Context) {
    val intent = Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)
        .apply { flags = Intent.FLAG_ACTIVITY_NEW_TASK }
    runCatching { context.startActivity(intent) }
}

private fun openAppDetails(context: Context) {
    val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
        data = Uri.fromParts("package", context.packageName, null)
        flags = Intent.FLAG_ACTIVITY_NEW_TASK
    }
    runCatching { context.startActivity(intent) }
}

// MANAGE_EXTERNAL_STORAGE — broad file access required to read/write the Obsidian vault.
// On API < 30 the legacy storage permissions still work and the dedicated settings page
// doesn't exist; falling back to the app details panel covers both branches.
private fun hasAllFilesAccess(): Boolean =
    Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && Environment.isExternalStorageManager()

private fun openAllFilesAccessSettings(context: Context) {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
        val intent = Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION).apply {
            data = Uri.fromParts("package", context.packageName, null)
            flags = Intent.FLAG_ACTIVITY_NEW_TASK
        }
        runCatching { context.startActivity(intent) }.onSuccess { return }
        // Some OEM-customized Android 11+ builds gate the per-app variant — the global page
        // still works.
        runCatching {
            context.startActivity(
                Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION).apply {
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK
                },
            )
        }
        return
    }
    openAppDetails(context)
}

private fun requestAssistantRole(context: Context) {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
        val rm = context.getSystemService(RoleManager::class.java)
        if (rm?.isRoleAvailable(RoleManager.ROLE_ASSISTANT) == true) {
            val intent = rm.createRequestRoleIntent(RoleManager.ROLE_ASSISTANT).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK
            }
            runCatching { context.startActivity(intent) }
            return
        }
    }
    val fallback = Intent(Settings.ACTION_VOICE_INPUT_SETTINGS).apply {
        flags = Intent.FLAG_ACTIVITY_NEW_TASK
    }
    runCatching { context.startActivity(fallback) }
}
