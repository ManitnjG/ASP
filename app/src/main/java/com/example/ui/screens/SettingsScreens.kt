package com.example.ui.screens

import android.content.Intent
import android.provider.Settings
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.DeleteForever
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.LinkOff
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.core.model.ExecutionMode
import com.example.core.model.SpeechEngine
import com.example.core.model.SupportedLanguage
import com.example.core.model.VoiceInputMode
import com.example.core.protocol.BridgeConnectionState
import com.example.core.protocol.McpRegistry
import com.example.ui.MainViewModel
import com.example.ui.components.MetricTile
import com.example.ui.components.StatusPill
import com.example.ui.components.StudioCard
import com.example.ui.theme.AmberCaution
import com.example.ui.theme.CrimsonStop
import com.example.ui.theme.CyanContainer
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.EmeraldVerified
import com.example.ui.theme.GraphiteElevated
import com.example.ui.theme.GraphiteSurface
import com.example.ui.theme.HairlineBorder
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

@Composable
private fun SettingsHeader(title: String, subtitle: String, onBack: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = onBack) {
            Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back", tint = TextPrimary)
        }
        Column {
            Text(title, style = MaterialTheme.typography.headlineMedium, color = TextPrimary)
            Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
        }
    }
}

@Composable
fun AutomationSettingsScreen(viewModel: MainViewModel, onBack: () -> Unit) {
    val context = LocalContext.current
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val a11yReady by viewModel.isAccessibilityConnected.collectAsStateWithLifecycle()

    LazyColumn(
        modifier = Modifier.fillMaxSize().background(ObsidianBg),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            SettingsHeader("Automation Settings", "Execution mode, accessibility service, and safety gates.", onBack)
        }
        item {
            StudioCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Accessibility Service", style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                    StatusPill(
                        label = if (a11yReady) "CONNECTED" else "NOT ENABLED",
                        accentColor = if (a11yReady) EmeraldVerified else AmberCaution
                    )
                }
                Spacer(Modifier.height(6.dp))
                Text(
                    "Enable Freefall Automation in Android Accessibility Settings to run live taps, scrolls, swipes, and text entry. Without it, Freefall runs safely in the simulated sandbox.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextSecondary
                )
                Spacer(Modifier.height(10.dp))
                OutlinedButton(
                    onClick = {
                        runCatching { context.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) }
                    },
                    border = BorderStroke(1.dp, ElectricCyan)
                ) {
                    Icon(Icons.AutoMirrored.Rounded.OpenInNew, contentDescription = null, tint = ElectricCyan, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Open Accessibility Settings", color = ElectricCyan)
                }
            }
        }
        item {
            StudioCard {
                Text("Default Execution Mode", style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                Spacer(Modifier.height(8.dp))
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(ExecutionMode.entries) { mode ->
                        val selected = settings.executionMode == mode
                        FilterChip(
                            selected = selected,
                            onClick = { viewModel.setExecutionMode(mode) },
                            label = { Text(mode.label) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = CyanContainer,
                                selectedLabelColor = ElectricCyan,
                                containerColor = GraphiteSurface,
                                labelColor = TextSecondary
                            )
                        )
                    }
                }
            }
        }
        item {
            StudioCard {
                Text("Mandatory Confirmations", style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                Spacer(Modifier.height(6.dp))
                ToggleRow("Messages & Emails", "Ask before sending messages or emails", settings.confirmMessages) { v ->
                    viewModel.updateSettings { it.copy(confirmMessages = v) }
                }
                ToggleRow("File / Data Deletion", "Ask before deleting files or clearing items", settings.confirmDeletes) { v ->
                    viewModel.updateSettings { it.copy(confirmDeletes = v) }
                }
                ToggleRow("Payments & Purchases", "Ask before checkout, transfers, or orders", settings.confirmPayments) { v ->
                    viewModel.updateSettings { it.copy(confirmPayments = v) }
                }
                ToggleRow("Credentials & Forms", "Ask before logins or sensitive forms", settings.confirmCredentials) { v ->
                    viewModel.updateSettings { it.copy(confirmCredentials = v) }
                }
                ToggleRow("Irreversible Actions", "Ask before permanent system changes", settings.confirmIrreversible) { v ->
                    viewModel.updateSettings { it.copy(confirmIrreversible = v) }
                }
            }
        }
        item {
            StudioCard {
                Text("Executor Timing & Retries", style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                Spacer(Modifier.height(8.dp))
                Text("Max Retries: ${settings.maxRetriesPerAction}", style = MaterialTheme.typography.labelMedium, color = ElectricCyan)
                Slider(
                    value = settings.maxRetriesPerAction.toFloat(),
                    onValueChange = { v -> viewModel.updateSettings { it.copy(maxRetriesPerAction = v.toInt()) } },
                    valueRange = 0f..5f,
                    steps = 4,
                    colors = SliderDefaults.colors(thumbColor = ElectricCyan, activeTrackColor = ElectricCyan)
                )
                Text("Action Timeout: ${settings.actionTimeoutMs}ms", style = MaterialTheme.typography.labelMedium, color = ElectricCyan)
                Slider(
                    value = settings.actionTimeoutMs.toFloat(),
                    onValueChange = { v -> viewModel.updateSettings { it.copy(actionTimeoutMs = v.toLong()) } },
                    valueRange = 1000f..15000f,
                    colors = SliderDefaults.colors(thumbColor = ElectricCyan, activeTrackColor = ElectricCyan)
                )
            }
        }
    }
}

@Composable
fun VoiceSettingsScreen(viewModel: MainViewModel, onBack: () -> Unit) {
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val voices by viewModel.voice.availableVoices.collectAsStateWithLifecycle()
    val whisperStatus by viewModel.whisperProbeStatus.collectAsStateWithLifecycle()
    var whisperUrl by remember(settings.localWhisperUrl) { mutableStateOf(settings.localWhisperUrl) }

    LazyColumn(
        modifier = Modifier.fillMaxSize().background(ObsidianBg),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            SettingsHeader("Voice Settings", "Multilingual STT, local Whisper server, and TTS playback.", onBack)
        }
        item {
            StudioCard {
                Text("Recognition Language", style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                Spacer(Modifier.height(8.dp))
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(SupportedLanguage.entries) { lang ->
                        val selected = settings.language == lang
                        FilterChip(
                            selected = selected,
                            onClick = { viewModel.setLanguage(lang) },
                            label = { Text("${lang.displayName} (${lang.nativeName})") },
                            modifier = Modifier.testTag("lang_chip_${lang.code}"),
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = CyanContainer,
                                selectedLabelColor = ElectricCyan,
                                containerColor = GraphiteSurface,
                                labelColor = TextSecondary
                            )
                        )
                    }
                }
            }
        }
        item {
            StudioCard {
                Text("Voice Input Mode", style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                Spacer(Modifier.height(8.dp))
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(VoiceInputMode.entries) { mode ->
                        val selected = settings.voiceInputMode == mode
                        FilterChip(
                            selected = selected,
                            onClick = { viewModel.setVoiceMode(mode) },
                            label = { Text(mode.label) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = CyanContainer,
                                selectedLabelColor = ElectricCyan,
                                containerColor = GraphiteSurface,
                                labelColor = TextSecondary
                            )
                        )
                    }
                }
                Spacer(Modifier.height(8.dp))
                ToggleRow(
                    title = "Optional Wake Word (${settings.wakeWordPhrase})",
                    subtitle = "Listen for trigger phrase during active Live session",
                    checked = settings.wakeWordEnabled,
                    onCheckedChange = { c -> viewModel.updateSettings { it.copy(wakeWordEnabled = c) } }
                )
            }
        }
        item {
            StudioCard {
                Text("Speech Recognition Provider", style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    SpeechEngine.entries.forEach { engine ->
                        val selected = settings.speechEngine == engine
                        FilterChip(
                            selected = selected,
                            onClick = { viewModel.setSpeechEngine(engine) },
                            label = { Text(engine.label) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = CyanContainer,
                                selectedLabelColor = ElectricCyan
                            )
                        )
                    }
                }
                Spacer(Modifier.height(10.dp))
                OutlinedTextField(
                    value = whisperUrl,
                    onValueChange = { whisperUrl = it },
                    label = { Text("Local Whisper Server URL") },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true
                )
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Button(
                        onClick = {
                            viewModel.updateSettings { it.copy(localWhisperUrl = whisperUrl.trim()) }
                            viewModel.probeWhisper(whisperUrl.trim())
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = ElectricCyan, contentColor = Color(0xFF001F26))
                    ) {
                        Text("Test Whisper")
                    }
                    Text(whisperStatus, style = MaterialTheme.typography.bodyMedium, color = TextSecondary, modifier = Modifier.weight(1f))
                }
            }
        }
        item {
            StudioCard {
                Text("Text-to-Speech", style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                ToggleRow(
                    title = "Spoken AI Responses",
                    subtitle = "Read plan summaries aloud via Android TTS",
                    checked = settings.ttsEnabled,
                    onCheckedChange = { c -> viewModel.updateSettings { it.copy(ttsEnabled = c) } }
                )
                Text("Speech Speed: ${"%.1f".format(settings.ttsSpeechRate)}x", style = MaterialTheme.typography.labelMedium, color = ElectricCyan)
                Slider(
                    value = settings.ttsSpeechRate,
                    onValueChange = { r -> viewModel.updateSettings { it.copy(ttsSpeechRate = r) } },
                    valueRange = 0.5f..2.0f,
                    colors = SliderDefaults.colors(thumbColor = ElectricCyan, activeTrackColor = ElectricCyan)
                )
                if (voices.isNotEmpty()) {
                    Text("Voice Selection", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                    Spacer(Modifier.height(4.dp))
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(voices.take(8)) { name ->
                            FilterChip(
                                selected = settings.ttsVoiceName == name,
                                onClick = { viewModel.updateSettings { it.copy(ttsVoiceName = name) } },
                                label = { Text(name.takeLast(14)) }
                            )
                        }
                    }
                }
                Spacer(Modifier.height(8.dp))
                OutlinedButton(
                    onClick = {
                        viewModel.voice.speak(
                            "Freefall voice check ready.",
                            settings.language,
                            settings.ttsSpeechRate,
                            settings.ttsVoiceName
                        )
                    },
                    border = BorderStroke(1.dp, ElectricCyan)
                ) {
                    Icon(Icons.Rounded.PlayArrow, contentDescription = null, tint = ElectricCyan, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Test Voice Output", color = ElectricCyan)
                }
            }
        }
    }
}

@Composable
fun PrivacySecurityScreen(
    viewModel: MainViewModel,
    micGranted: Boolean,
    notificationsGranted: Boolean,
    onSignOut: () -> Unit,
    onBack: () -> Unit
) {
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val a11yReady by viewModel.isAccessibilityConnected.collectAsStateWithLifecycle()
    val captureStats by viewModel.captureStats.collectAsStateWithLifecycle()
    val cloudStatus by viewModel.cloudSyncStatus.collectAsStateWithLifecycle()
    val cloudTaskCount by viewModel.cloudTaskCount.collectAsStateWithLifecycle()
    val cloudExclusionCount by viewModel.cloudExclusionCount.collectAsStateWithLifecycle()
    var showWipeConfirm by remember { mutableStateOf(false) }

    LazyColumn(
        modifier = Modifier.fillMaxSize().background(ObsidianBg),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            SettingsHeader("Privacy & Security", "Account sync, permissions, Keystore vault, and private mode.", onBack)
        }
        item {
            val isSignedIn = viewModel.userId.isNotBlank()
            StudioCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Rounded.CloudDone,
                            contentDescription = null,
                            tint = ElectricCyan,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text("Account & Cloud Sync", style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                    }
                    StatusPill(
                        label = cloudStatus.uppercase(),
                        accentColor = if (isSignedIn && (cloudStatus.equals("Synced", ignoreCase = true) || cloudStatus.equals("Connected", ignoreCase = true))) {
                            EmeraldVerified
                        } else {
                            AmberCaution
                        }
                    )
                }
                Spacer(Modifier.height(6.dp))
                if (isSignedIn) {
                    Text(
                        viewModel.currentUserDisplayName.ifBlank { "Google Account" },
                        style = MaterialTheme.typography.bodyLarge,
                        color = TextPrimary
                    )
                    Text(
                        viewModel.currentUserEmail.ifBlank { "Signed in" },
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextSecondary
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "Cloud workspace: $cloudTaskCount task(s), $cloudExclusionCount exclusion(s). BYOK API keys are never uploaded.",
                        style = MaterialTheme.typography.labelSmall,
                        color = TextSecondary
                    )
                    Spacer(Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = { viewModel.syncNow() },
                            modifier = Modifier.height(48.dp).testTag("sync_now_button"),
                            colors = ButtonDefaults.buttonColors(containerColor = ElectricCyan, contentColor = Color(0xFF001F26))
                        ) {
                            Icon(Icons.Rounded.Sync, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Sync Now")
                        }
                        OutlinedButton(
                            onClick = onSignOut,
                            modifier = Modifier.height(48.dp).testTag("sign_out_button"),
                            border = BorderStroke(1.dp, HairlineBorder)
                        ) {
                            Icon(Icons.AutoMirrored.Rounded.Logout, contentDescription = null, tint = TextPrimary, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Sign Out", color = TextPrimary)
                        }
                    }
                } else {
                    Text(
                        "Local Studio Mode",
                        style = MaterialTheme.typography.bodyLarge,
                        color = TextPrimary
                    )
                    Text(
                        "Firebase cloud sync and built-in Gemini are not bundled in this build. Local history, Demo Mode, and BYOK providers work offline without signing in.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextSecondary
                    )
                }
            }
        }
        item {
            StudioCard {
                Text("Permission Status", style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                Spacer(Modifier.height(8.dp))
                PermissionRow("Microphone", micGranted)
                PermissionRow("Notifications (Foreground Service)", notificationsGranted)
                PermissionRow("Accessibility Automation", a11yReady)
                PermissionRow("Screen Capture (Active Session)", captureStats.isCapturing)
            }
        }
        item {
            StudioCard {
                Text("Data Protection", style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                ToggleRow(
                    title = "Private Mode",
                    subtitle = "No screen images transmitted while active",
                    checked = settings.privateMode,
                    onCheckedChange = { c -> viewModel.updateSettings { it.copy(privateMode = c) } }
                )
                ToggleRow(
                    title = "Allow Local LAN HTTP",
                    subtitle = "Permits local Ollama / LM Studio / vLLM / Whisper servers",
                    checked = settings.allowLocalHttp,
                    onCheckedChange = { c -> viewModel.updateSettings { it.copy(allowLocalHttp = c) } }
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    "API Key Vault: Android Keystore AES-256-GCM (${if (viewModel.isHardwareKeystoreBacked()) "Hardware-backed" else "Software test fallback"})",
                    style = MaterialTheme.typography.labelMedium,
                    color = EmeraldVerified
                )
            }
        }
        item {
            StudioCard {
                Text("Local Session Retention", style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                Spacer(Modifier.height(6.dp))
                Text("Retain history for ${settings.retentionDays} days", style = MaterialTheme.typography.labelMedium, color = ElectricCyan)
                Slider(
                    value = settings.retentionDays.toFloat(),
                    onValueChange = { d -> viewModel.updateSettings { it.copy(retentionDays = d.toInt()) } },
                    valueRange = 1f..90f,
                    colors = SliderDefaults.colors(thumbColor = ElectricCyan, activeTrackColor = ElectricCyan)
                )
                Spacer(Modifier.height(8.dp))
                Button(
                    onClick = { showWipeConfirm = true },
                    modifier = Modifier.fillMaxWidth().height(48.dp).testTag("clear_history_button"),
                    colors = ButtonDefaults.buttonColors(containerColor = CrimsonStop, contentColor = Color.White)
                ) {
                    Icon(Icons.Rounded.DeleteForever, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Clear All Local History & Logs")
                }
            }
        }
    }

    if (showWipeConfirm) {
        AlertDialog(
            onDismissRequest = { showWipeConfirm = false },
            title = { Text("Clear History?") },
            text = { Text("This permanently removes all saved tasks, execution steps, and action logs from this device.") },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.clearAllHistory()
                        showWipeConfirm = false
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = CrimsonStop)
                ) { Text("Clear Data") }
            },
            dismissButton = {
                OutlinedButton(onClick = { showWipeConfirm = false }) { Text("Cancel") }
            }
        )
    }
}

@Composable
private fun PermissionRow(name: String, granted: Boolean) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(name, style = MaterialTheme.typography.bodyLarge, color = TextPrimary)
        StatusPill(
            label = if (granted) "GRANTED" else "OFF",
            accentColor = if (granted) EmeraldVerified else AmberCaution
        )
    }
}

@Composable
fun DiagnosticsScreen(viewModel: MainViewModel, onBack: () -> Unit) {
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val bridgeState by viewModel.bridgeState.collectAsStateWithLifecycle()
    val bridgeMessage by viewModel.bridgeMessage.collectAsStateWithLifecycle()
    val events by viewModel.recentEvents.collectAsStateWithLifecycle()
    val captureStats by viewModel.captureStats.collectAsStateWithLifecycle()
    val providers by viewModel.providers.collectAsStateWithLifecycle()
    var wsUrl by remember(settings.wsBridgeUrl) { mutableStateOf(settings.wsBridgeUrl) }

    val runtime = Runtime.getRuntime()
    val usedMb = (runtime.totalMemory() - runtime.freeMemory()) / (1024 * 1024)
    val maxMb = runtime.maxMemory() / (1024 * 1024)

    LazyColumn(
        modifier = Modifier.fillMaxSize().background(ObsidianBg),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            SettingsHeader("Diagnostics & Bridge", "System readiness, WebSocket protocol, MCP tools & stats.", onBack)
        }
        item {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                MetricTile("RAM USED", "$usedMb MB", "of $maxMb MB", ElectricCyan, Modifier.weight(1f))
                MetricTile("SAVINGS", "${captureStats.savingsPercent}%", "${captureStats.framesSkippedUnchanged} skipped", EmeraldVerified, Modifier.weight(1f))
                MetricTile("PROVIDERS", "${providers.size}", "ready", TextPrimary, Modifier.weight(1f))
            }
        }
        item {
            StudioCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("WebSocket Bridge", style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                    StatusPill(
                        label = bridgeState.label,
                        accentColor = when (bridgeState) {
                            BridgeConnectionState.CONNECTED -> EmeraldVerified
                            BridgeConnectionState.ERROR -> CrimsonStop
                            else -> ElectricCyan
                        }
                    )
                }
                Spacer(Modifier.height(6.dp))
                Text(bridgeMessage, style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = wsUrl,
                    onValueChange = { wsUrl = it },
                    label = { Text("Bridge URL (ws:// or wss://)") },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true
                )
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = { viewModel.connectWsBridge(wsUrl) },
                        colors = ButtonDefaults.buttonColors(containerColor = ElectricCyan, contentColor = Color(0xFF001F26))
                    ) {
                        Icon(Icons.Rounded.Link, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Connect")
                    }
                    OutlinedButton(
                        onClick = { viewModel.disconnectWsBridge() },
                        border = BorderStroke(1.dp, HairlineBorder)
                    ) {
                        Icon(Icons.Rounded.LinkOff, contentDescription = null, tint = TextSecondary, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Local Only", color = TextPrimary)
                    }
                }
            }
        }
        item {
            StudioCard {
                Text("MCP Tool Schema Registry", style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                Spacer(Modifier.height(8.dp))
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    McpRegistry.tools.forEach { tool ->
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(10.dp),
                            color = GraphiteElevated,
                            border = BorderStroke(1.dp, HairlineBorder)
                        ) {
                            Column(modifier = Modifier.padding(10.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(tool.name, style = MaterialTheme.typography.labelMedium, color = ElectricCyan)
                                    if (tool.safetyGated) {
                                        Text("GATED", style = MaterialTheme.typography.labelSmall, color = AmberCaution)
                                    }
                                }
                                Text(tool.description, style = MaterialTheme.typography.bodyMedium, color = TextPrimary)
                                Text(tool.inputSchemaSummary, style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                            }
                        }
                    }
                }
            }
        }
        item {
            Text("Live Protocol Events (${events.size})", style = MaterialTheme.typography.titleMedium, color = TextPrimary)
        }
        items(events.take(16)) { ev ->
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(8.dp),
                color = GraphiteSurface,
                border = BorderStroke(1.dp, HairlineBorder)
            ) {
                Column(modifier = Modifier.padding(10.dp)) {
                    Text(ev.type, style = MaterialTheme.typography.labelMedium, color = ElectricCyan)
                    Text(ev.payload, style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                }
            }
        }
    }
}
