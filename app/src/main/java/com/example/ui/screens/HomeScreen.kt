package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.BugReport
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.ScreenshotMonitor
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.SmartToy
import androidx.compose.material.icons.rounded.TaskAlt
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.core.model.AssistantState
import com.example.core.model.ExecutionMode
import com.example.ui.MainViewModel
import com.example.ui.components.EmergencyStopButton
import com.example.ui.components.StatusPill
import com.example.ui.components.StudioCard
import com.example.ui.components.VoicePulseOrb
import com.example.ui.theme.AmberCaution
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
fun HomeScreen(
    viewModel: MainViewModel,
    onRequestMicAndListen: () -> Unit,
    onOpenLive: () -> Unit,
    onOpenModels: () -> Unit,
    onOpenScreen: () -> Unit,
    onOpenDiagnostics: () -> Unit
) {
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val state by viewModel.assistantState.collectAsStateWithLifecycle()
    val audioLevel by viewModel.voice.audioLevel.collectAsStateWithLifecycle()
    val partial by viewModel.voice.partialTranscript.collectAsStateWithLifecycle()
    val tasks by viewModel.tasks.collectAsStateWithLifecycle()
    val a11yReady by viewModel.isAccessibilityConnected.collectAsStateWithLifecycle()
    val captureStats by viewModel.captureStats.collectAsStateWithLifecycle()
    val providers by viewModel.providers.collectAsStateWithLifecycle()
    val cloudSyncStatus by viewModel.cloudSyncStatus.collectAsStateWithLifecycle()

    var commandText by remember { mutableStateOf("") }
    val activeProvider = providers.firstOrNull { it.providerId == settings.activePlannerProviderId }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianBg),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Studio Hero Header
        item {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(20.dp))
                    .background(GraphiteSurface)
            ) {
                Image(
                    painter = painterResource(id = R.drawable.img_studio_hero),
                    contentDescription = "Freefall studio backdrop",
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(148.dp),
                    contentScale = ContentScale.Crop
                )
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(148.dp)
                        .background(
                            Brush.horizontalGradient(
                                colors = listOf(
                                    ObsidianBg.copy(alpha = 0.94f),
                                    ObsidianBg.copy(alpha = 0.58f),
                                    Color.Transparent
                                )
                            )
                        )
                )
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        StatusPill(
                            label = state.label.uppercase(),
                            accentColor = when (state) {
                                AssistantState.LISTENING, AssistantState.SPEAKING -> ElectricCyan
                                AssistantState.EXECUTING -> EmeraldVerified
                                AssistantState.AWAITING_CONFIRMATION, AssistantState.PAUSED -> AmberCaution
                                AssistantState.ERROR -> MaterialTheme.colorScheme.error
                                else -> TextSecondary
                            }
                        )
                        if (activeProvider?.providerId == "demo") {
                            StatusPill(label = "SIMULATED", accentColor = AmberCaution)
                        }
                        if (viewModel.userId.isNotBlank()) {
                            StatusPill(
                                label = cloudSyncStatus.uppercase(),
                                accentColor = if (cloudSyncStatus.equals("Synced", ignoreCase = true) || cloudSyncStatus.equals("Connected", ignoreCase = true)) {
                                    EmeraldVerified
                                } else {
                                    AmberCaution
                                }
                            )
                        } else {
                            StatusPill(label = "LOCAL MODE", accentColor = AmberCaution)
                        }
                    }
                    Text(
                        text = "Freefall Android",
                        style = MaterialTheme.typography.headlineMedium,
                        color = TextPrimary
                    )
                    Text(
                        text = "${activeProvider?.displayName ?: "Gemini (Built-in)"} • ${activeProvider?.plannerModel ?: "gemini-4-hydrogen"}",
                        style = MaterialTheme.typography.labelMedium,
                        color = ElectricCyan
                    )
                }
            }
        }

        if (!viewModel.isFirebaseConfigured && settings.activePlannerProviderId == "gemini_builtin") {
            item {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp),
                    color = AmberCaution.copy(alpha = 0.12f),
                    border = BorderStroke(1.dp, AmberCaution.copy(alpha = 0.45f))
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            "Built-in Gemini Not Bundled",
                            style = MaterialTheme.typography.titleMedium,
                            color = AmberCaution
                        )
                        Text(
                            "Voice & text need a configured AI provider in this build. Use Demo Mode offline or add a BYOK provider.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = TextSecondary
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                onClick = { viewModel.switchToDemoMode() },
                                modifier = Modifier.height(48.dp).testTag("home_use_demo_button"),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = AmberCaution,
                                    contentColor = ObsidianBg
                                )
                            ) {
                                Text("Use Demo Mode")
                            }
                            OutlinedButton(
                                onClick = onOpenModels,
                                modifier = Modifier.height(48.dp).testTag("home_configure_models_button"),
                                border = BorderStroke(1.dp, ElectricCyan)
                            ) {
                                Text("Configure Models", color = ElectricCyan)
                            }
                        }
                    }
                }
            }
        }

        // Voice Control Deck
        item {
            StudioCard {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(
                                text = settings.voiceInputMode.label,
                                style = MaterialTheme.typography.titleMedium,
                                color = TextPrimary
                            )
                            Text(
                                text = "Language: ${settings.language.displayName} (${settings.language.nativeName})",
                                style = MaterialTheme.typography.bodyMedium,
                                color = TextSecondary
                            )
                        }
                        if (state != AssistantState.IDLE) {
                            EmergencyStopButton(onStop = { viewModel.emergencyStop() })
                        }
                    }

                    VoicePulseOrb(
                        state = state,
                        audioLevel = audioLevel,
                        onClick = {
                            if (state == AssistantState.LISTENING) {
                                viewModel.stopVoiceCapture()
                            } else {
                                onRequestMicAndListen()
                            }
                        }
                    )

                    if (partial.isNotBlank()) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = GraphiteElevated,
                            border = BorderStroke(1.dp, HairlineBorder)
                        ) {
                            Text(
                                text = partial,
                                style = MaterialTheme.typography.labelMedium,
                                color = ElectricCyan,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                            )
                        }
                    }

                    // Command Input
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedTextField(
                            value = commandText,
                            onValueChange = { commandText = it },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("home_command_input"),
                            placeholder = {
                                Text(
                                    "Ask Freefall to navigate, read, or run…",
                                    color = TextSecondary,
                                    style = MaterialTheme.typography.bodyMedium
                                )
                            },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                            keyboardActions = KeyboardActions(
                                onSend = {
                                    if (commandText.isNotBlank()) {
                                        viewModel.sendGoal(commandText)
                                        commandText = ""
                                        onOpenLive()
                                    }
                                }
                            ),
                            shape = RoundedCornerShape(14.dp),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = ElectricCyan,
                                unfocusedBorderColor = HairlineBorder,
                                focusedTextColor = TextPrimary,
                                unfocusedTextColor = TextPrimary
                            )
                        )
                        IconButton(
                            onClick = {
                                if (commandText.isNotBlank()) {
                                    viewModel.sendGoal(commandText)
                                    commandText = ""
                                    onOpenLive()
                                }
                            },
                            modifier = Modifier
                                .size(48.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(CyanContainer)
                                .testTag("home_send_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.Send,
                                contentDescription = "Send command",
                                tint = ElectricCyan
                            )
                        }
                    }
                }
            }
        }

        // Execution Modes
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Execution Mode",
                    style = MaterialTheme.typography.titleMedium,
                    color = TextPrimary
                )
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(ExecutionMode.entries) { mode ->
                        val selected = settings.executionMode == mode
                        FilterChip(
                            selected = selected,
                            onClick = { viewModel.setExecutionMode(mode) },
                            label = { Text(mode.label) },
                            modifier = Modifier.testTag("mode_chip_${mode.name.lowercase()}"),
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = CyanContainer,
                                selectedLabelColor = ElectricCyan,
                                containerColor = GraphiteSurface,
                                labelColor = TextSecondary
                            ),
                            border = BorderStroke(1.dp, if (selected) ElectricCyan else HairlineBorder)
                        )
                    }
                }
                Text(
                    text = settings.executionMode.subtitle,
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextSecondary
                )
            }
        }

        // Readiness Strip
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                ReadinessCard(
                    label = "Accessibility",
                    status = if (a11yReady) "Active" else "Off",
                    ready = a11yReady,
                    icon = Icons.Rounded.Shield,
                    onClick = onOpenDiagnostics,
                    modifier = Modifier.weight(1f)
                )
                ReadinessCard(
                    label = "Screen Share",
                    status = if (captureStats.isCapturing) "Live" else "Idle",
                    ready = captureStats.isCapturing,
                    icon = Icons.Rounded.ScreenshotMonitor,
                    onClick = onOpenScreen,
                    modifier = Modifier.weight(1f)
                )
                ReadinessCard(
                    label = "AI Engine",
                    status = when {
                        !viewModel.isFirebaseConfigured && settings.activePlannerProviderId == "gemini_builtin" -> "Setup"
                        activeProvider?.lastTestStatus == "OK" -> "Ready"
                        else -> "Default"
                    },
                    ready = viewModel.isFirebaseConfigured || settings.activePlannerProviderId != "gemini_builtin",
                    icon = Icons.Rounded.SmartToy,
                    onClick = onOpenModels,
                    modifier = Modifier.weight(1f)
                )
            }
        }

        // Quick Actions including offline Demo Simulation
        item {
            StudioCard {
                Text(
                    text = "Quick Actions",
                    style = MaterialTheme.typography.titleMedium,
                    color = TextPrimary
                )
                Spacer(Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Button(
                        onClick = {
                            viewModel.sendGoal("Send a demo message confirming arrival", forceDemo = true)
                            onOpenLive()
                        },
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("run_demo_button"),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = ElectricCyan,
                            contentColor = Color(0xFF001F26)
                        )
                    ) {
                        Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Run Demo")
                    }
                    OutlinedButton(
                        onClick = onOpenModels,
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("quick_models_button"),
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, HairlineBorder)
                    ) {
                        Icon(Icons.Rounded.AutoAwesome, contentDescription = null, tint = ElectricCyan, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("AI Models", color = TextPrimary)
                    }
                }
            }
        }

        // Recent Task Card
        item {
            val latest = tasks.firstOrNull()
            StudioCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Recent Task", style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                    if (latest != null) {
                        StatusPill(
                            label = if (latest.isSimulated) "${latest.status} • SIM" else latest.status,
                            accentColor = when (latest.status) {
                                "COMPLETED" -> EmeraldVerified
                                "FAILED", "CANCELLED" -> MaterialTheme.colorScheme.error
                                else -> ElectricCyan
                            }
                        )
                    }
                }
                Spacer(Modifier.height(8.dp))
                if (latest == null) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(Icons.Rounded.TaskAlt, contentDescription = null, tint = TextSecondary)
                        Text(
                            "No tasks run yet. Tap the microphone orb or Run Demo to test the planner and Safety Gate.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = TextSecondary
                        )
                    }
                } else {
                    Text(latest.prompt, style = MaterialTheme.typography.bodyLarge, color = TextPrimary)
                    Spacer(Modifier.height(4.dp))
                    Text(
                        latest.summary.ifBlank { "${latest.executionMode} • ${latest.modelName}" },
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextSecondary
                    )
                }
            }
        }

        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .clickable(onClick = onOpenDiagnostics)
                    .padding(horizontal = 8.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.Rounded.BugReport, contentDescription = null, tint = TextSecondary, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text("Open System Diagnostics & WebSocket Bridge", style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
            }
        }
    }
}

@Composable
private fun ReadinessCard(
    label: String,
    status: String,
    ready: Boolean,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(14.dp),
        color = GraphiteSurface,
        border = BorderStroke(1.dp, if (ready) ElectricCyan.copy(alpha = 0.4f) else HairlineBorder)
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Icon(icon, contentDescription = label, tint = if (ready) ElectricCyan else TextSecondary, modifier = Modifier.size(20.dp))
            Text(label, style = MaterialTheme.typography.labelSmall, color = TextSecondary, maxLines = 1)
            Text(status, style = MaterialTheme.typography.labelLarge, color = if (ready) EmeraldVerified else AmberCaution)
        }
    }
}
