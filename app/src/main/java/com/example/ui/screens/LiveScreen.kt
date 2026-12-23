package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.VolumeOff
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.core.automation.FreefallAccessibilityService
import com.example.core.model.AssistantState
import com.example.ui.MainViewModel
import com.example.ui.components.EmergencyStopButton
import com.example.ui.components.StatusPill
import com.example.ui.components.StudioCard
import com.example.ui.theme.AmberCaution
import com.example.ui.theme.CyanContainer
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.EmeraldVerified
import com.example.ui.theme.GraphiteElevated
import com.example.ui.theme.HairlineBorder
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

@Composable
fun LiveScreen(
    viewModel: MainViewModel,
    onRequestMicAndListen: () -> Unit,
    onOpenModels: () -> Unit
) {
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val state by viewModel.assistantState.collectAsStateWithLifecycle()
    val transcript by viewModel.voice.partialTranscript.collectAsStateWithLifecycle()
    val response by viewModel.orchestrator.streamingResponse.collectAsStateWithLifecycle()
    val currentAction by viewModel.orchestrator.currentActionLabel.collectAsStateWithLifecycle()
    val lastDecision by viewModel.orchestrator.lastDecision.collectAsStateWithLifecycle()
    val simulated by viewModel.orchestrator.isCurrentRunSimulated.collectAsStateWithLifecycle()
    val lastError by viewModel.orchestrator.lastError.collectAsStateWithLifecycle()
    val previewBmp by viewModel.previewBitmap.collectAsStateWithLifecycle()
    val captureStats by viewModel.captureStats.collectAsStateWithLifecycle()
    val voiceError by viewModel.voice.lastError.collectAsStateWithLifecycle()
    val isSpeaking by viewModel.voice.isSpeaking.collectAsStateWithLifecycle()
    val activePackage by FreefallAccessibilityService.activePackage.collectAsStateWithLifecycle()
    var livePrompt by remember { mutableStateOf("") }
    val quickPrompts = listOf("Read screen", "Scroll down", "Go home", "Go back")

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianBg),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text("Live Assistant", style = MaterialTheme.typography.headlineMedium, color = TextPrimary)
                    Text("Observe → Plan → Decide → Gate → Act", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (simulated) {
                        StatusPill(label = "SIMULATED", accentColor = AmberCaution)
                    }
                    StatusPill(
                        label = state.label.uppercase(),
                        accentColor = when (state) {
                            AssistantState.EXECUTING -> EmeraldVerified
                            AssistantState.ERROR -> MaterialTheme.colorScheme.error
                            AssistantState.AWAITING_CONFIRMATION, AssistantState.PAUSED -> AmberCaution
                            else -> ElectricCyan
                        }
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
                            "Built-in Gemini isn't bundled in this APK",
                            style = MaterialTheme.typography.titleMedium,
                            color = AmberCaution
                        )
                        Text(
                            "Switch to Demo Mode for offline testing, or configure your own provider in AI Models.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = TextSecondary
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                onClick = { viewModel.switchToDemoMode() },
                                modifier = Modifier.height(48.dp).testTag("live_use_demo_button"),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = AmberCaution,
                                    contentColor = ObsidianBg
                                )
                            ) {
                                Text("Use Demo Mode")
                            }
                            OutlinedButton(
                                onClick = onOpenModels,
                                modifier = Modifier.height(48.dp).testTag("live_open_models_button"),
                                border = BorderStroke(1.dp, ElectricCyan)
                            ) {
                                Text("AI Models", color = ElectricCyan)
                            }
                        }
                    }
                }
            }
        }

        // Live Screen Preview
        item {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(210.dp)
                    .clip(RoundedCornerShape(16.dp))
            ) {
                if (previewBmp != null) {
                    Image(
                        bitmap = previewBmp!!.asImageBitmap(),
                        contentDescription = "Live screen capture preview",
                        modifier = Modifier.fillMaxSize(),
                        contentScale = ContentScale.Crop
                    )
                } else {
                    Image(
                        painter = painterResource(id = R.drawable.img_screen_preview_bg),
                        contentDescription = "Idle screen preview backdrop",
                        modifier = Modifier.fillMaxSize(),
                        contentScale = ContentScale.Crop
                    )
                    Column(
                        modifier = Modifier.align(Alignment.Center),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text("Screen Preview Ready", style = MaterialTheme.typography.titleMedium, color = ElectricCyan)
                        Text(captureStats.statusNote, style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
                    }
                }
                Surface(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(10.dp),
                    shape = RoundedCornerShape(8.dp),
                    color = ObsidianBg.copy(alpha = 0.85f),
                    border = BorderStroke(1.dp, HairlineBorder)
                ) {
                    Text(
                        text = "DIFF ${captureStats.lastChangePercent}% • SAVED ${captureStats.savingsPercent}%",
                        style = MaterialTheme.typography.labelSmall,
                        color = ElectricCyan,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
                Surface(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(10.dp),
                    shape = RoundedCornerShape(8.dp),
                    color = ObsidianBg.copy(alpha = 0.85f),
                    border = BorderStroke(1.dp, HairlineBorder)
                ) {
                    Text(
                        text = activePackage.ifBlank { "com.freefall.sandbox" },
                        style = MaterialTheme.typography.labelSmall,
                        color = TextSecondary,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }
        }

        // Action & Decision Banner
        item {
            StudioCard {
                Text("Running Action", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                Spacer(Modifier.height(4.dp))
                Text(
                    text = currentAction.ifBlank { "Idle — ready for voice or text command." },
                    style = MaterialTheme.typography.titleMedium,
                    color = TextPrimary
                )
                if (lastDecision != null) {
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        StatusPill(
                            label = "DECISION: ${lastDecision!!.verdict.name}",
                            accentColor = if (lastDecision!!.isActionRisky) AmberCaution else EmeraldVerified
                        )
                        Text(
                            "${lastDecision!!.latencyMs}ms",
                            style = MaterialTheme.typography.labelSmall,
                            color = TextSecondary
                        )
                    }
                    Spacer(Modifier.height(4.dp))
                    Text(lastDecision!!.reason, style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
                }
            }
        }

        // Voice Transcript
        item {
            StudioCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Voice Transcript", style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                    if (isSpeaking) {
                        OutlinedButton(
                            onClick = { viewModel.voice.stopSpeaking() },
                            border = BorderStroke(1.dp, ElectricCyan)
                        ) {
                            Icon(Icons.Rounded.VolumeOff, contentDescription = "Interrupt speech", tint = ElectricCyan, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Interrupt", color = ElectricCyan)
                        }
                    }
                }
                Spacer(Modifier.height(8.dp))
                Text(
                    text = transcript.ifBlank { "Tap Listen below to stream speech recognition in real time." },
                    style = MaterialTheme.typography.bodyLarge,
                    color = if (transcript.isBlank()) TextSecondary else TextPrimary
                )
                if (!voiceError.isNullOrBlank()) {
                    Spacer(Modifier.height(6.dp))
                    Text(voiceError!!, style = MaterialTheme.typography.bodyMedium, color = AmberCaution)
                }
            }
        }

        // Planner Command Stream
        item {
            StudioCard {
                Text("Planner Command Stream", style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                Spacer(Modifier.height(8.dp))
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(10.dp),
                    color = GraphiteElevated,
                    border = BorderStroke(1.dp, HairlineBorder)
                ) {
                    Text(
                        text = response.ifBlank { "// Streamed Freefall grammar commands appear here." },
                        style = MaterialTheme.typography.labelMedium,
                        color = if (response.isBlank()) TextSecondary else ElectricCyan,
                        modifier = Modifier.padding(12.dp)
                    )
                }
                if (!lastError.isNullOrBlank()) {
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = "Error: $lastError",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.error
                    )
                    if (!viewModel.isFirebaseConfigured) {
                        Spacer(Modifier.height(8.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(
                                onClick = { viewModel.switchToDemoMode() },
                                modifier = Modifier.height(48.dp),
                                border = BorderStroke(1.dp, AmberCaution)
                            ) {
                                Text("Use Demo Mode", color = AmberCaution)
                            }
                            OutlinedButton(
                                onClick = onOpenModels,
                                modifier = Modifier.height(48.dp),
                                border = BorderStroke(1.dp, ElectricCyan)
                            ) {
                                Text("Open AI Models", color = ElectricCyan)
                            }
                        }
                    }
                }
            }
        }

        // Quick Command Bar
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(quickPrompts) { prompt ->
                        FilterChip(
                            selected = false,
                            onClick = { viewModel.sendGoal(prompt) },
                            label = { Text(prompt) },
                            colors = FilterChipDefaults.filterChipColors(
                                containerColor = GraphiteElevated,
                                labelColor = ElectricCyan
                            ),
                            border = BorderStroke(1.dp, HairlineBorder)
                        )
                    }
                    item {
                        FilterChip(
                            selected = false,
                            onClick = { viewModel.sendGoal("Send a demo message confirming arrival", forceDemo = true) },
                            label = { Text("Demo Safety Gate") },
                            colors = FilterChipDefaults.filterChipColors(
                                containerColor = GraphiteElevated,
                                labelColor = AmberCaution
                            ),
                            border = BorderStroke(1.dp, AmberCaution.copy(alpha = 0.4f))
                        )
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = livePrompt,
                        onValueChange = { livePrompt = it },
                        modifier = Modifier.weight(1f).testTag("live_command_input"),
                        placeholder = { Text("Type a command to execute…", color = TextSecondary) },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                        keyboardActions = KeyboardActions(
                            onSend = {
                                if (livePrompt.isNotBlank()) {
                                    viewModel.sendGoal(livePrompt)
                                    livePrompt = ""
                                }
                            }
                        ),
                        shape = RoundedCornerShape(12.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = ElectricCyan,
                            unfocusedBorderColor = HairlineBorder,
                            focusedTextColor = TextPrimary,
                            unfocusedTextColor = TextPrimary
                        )
                    )
                    IconButton(
                        onClick = {
                            if (livePrompt.isNotBlank()) {
                                viewModel.sendGoal(livePrompt)
                                livePrompt = ""
                            }
                        },
                        modifier = Modifier
                            .size(48.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(CyanContainer)
                            .testTag("live_send_button")
                    ) {
                        Icon(Icons.AutoMirrored.Rounded.Send, contentDescription = "Send live command", tint = ElectricCyan)
                    }
                }
            }
        }

        // Controls Row
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Button(
                    onClick = {
                        if (state == AssistantState.LISTENING) viewModel.stopVoiceCapture()
                        else onRequestMicAndListen()
                    },
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("live_listen_button"),
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = ElectricCyan,
                        contentColor = Color(0xFF001F26)
                    )
                ) {
                    Icon(Icons.Rounded.Mic, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(if (state == AssistantState.LISTENING) "Listening…" else "Listen")
                }

                OutlinedButton(
                    onClick = { viewModel.togglePause() },
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("live_pause_button"),
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, HairlineBorder)
                ) {
                    Icon(
                        if (state == AssistantState.PAUSED) Icons.Rounded.PlayArrow else Icons.Rounded.Pause,
                        contentDescription = if (state == AssistantState.PAUSED) "Resume" else "Pause",
                        tint = TextPrimary
                    )
                }

                EmergencyStopButton(onStop = { viewModel.emergencyStop() })
            }
        }
    }
}
