package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.BugReport
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.core.protocol.BridgeConnectionState
import com.example.ui.MainViewModel
import com.example.ui.components.StatusPill
import com.example.ui.theme.AmberCaution
import com.example.ui.theme.CyanContainer
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.EmeraldVerified
import com.example.ui.theme.GraphiteSurface
import com.example.ui.theme.HairlineBorder
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

@Composable
fun HubScreen(
    viewModel: MainViewModel,
    onOpenModels: () -> Unit,
    onOpenAutomation: () -> Unit,
    onOpenVoice: () -> Unit,
    onOpenPrivacy: () -> Unit,
    onOpenDiagnostics: () -> Unit
) {
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val a11yReady by viewModel.isAccessibilityConnected.collectAsStateWithLifecycle()
    val cloudStatus by viewModel.cloudSyncStatus.collectAsStateWithLifecycle()
    val bridgeState by viewModel.bridgeState.collectAsStateWithLifecycle()

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianBg),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Text("Studio Hub", style = MaterialTheme.typography.headlineMedium, color = TextPrimary)
            Text("Models, automation guardrails, voice pipeline, privacy, and diagnostics.", style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
            Spacer(Modifier.height(4.dp))
        }
        item {
            HubNavTile(
                title = "AI Models & Providers",
                subtitle = "Built-in Gemini, OpenAI, Claude, OpenRouter, Ollama, LM Studio, vLLM & Custom",
                badgeLabel = viewModel.activePlannerName(),
                badgeColor = ElectricCyan,
                icon = Icons.Rounded.AutoAwesome,
                testTag = "hub_models_tile",
                onClick = onOpenModels
            )
        }
        item {
            HubNavTile(
                title = "Automation Settings",
                subtitle = "Execution modes, Accessibility status, confirmation gates, retries & timeouts",
                badgeLabel = if (a11yReady) "${settings.executionMode.label} • A11Y ON" else "${settings.executionMode.label} • SANDBOX",
                badgeColor = if (a11yReady) EmeraldVerified else AmberCaution,
                icon = Icons.Rounded.Tune,
                testTag = "hub_automation_tile",
                onClick = onOpenAutomation
            )
        }
        item {
            HubNavTile(
                title = "Voice Settings",
                subtitle = "English, Tamil, Hindi, Telugu, Malayalam, Kannada, Local Whisper & TTS",
                badgeLabel = "${settings.language.displayName} • ${if (settings.ttsEnabled) "TTS ON" else "TTS OFF"}",
                badgeColor = ElectricCyan,
                icon = Icons.Rounded.Mic,
                testTag = "hub_voice_tile",
                onClick = onOpenVoice
            )
        }
        item {
            HubNavTile(
                title = "Privacy & Security",
                subtitle = "Account sync, permissions matrix, Private Mode, retention & Keystore vault",
                badgeLabel = if (settings.privateMode) "PRIVATE • $cloudStatus" else cloudStatus.uppercase(),
                badgeColor = if (settings.privateMode || cloudStatus.equals("Local Only", ignoreCase = true)) AmberCaution else EmeraldVerified,
                icon = Icons.Rounded.Security,
                testTag = "hub_privacy_tile",
                onClick = onOpenPrivacy
            )
        }
        item {
            HubNavTile(
                title = "Diagnostics & Bridge",
                subtitle = "Readiness checks, WebSocket bridge, MCP tool schemas, logs & stats",
                badgeLabel = bridgeState.label.uppercase(),
                badgeColor = when (bridgeState) {
                    BridgeConnectionState.CONNECTED -> EmeraldVerified
                    BridgeConnectionState.ERROR -> MaterialTheme.colorScheme.error
                    else -> TextSecondary
                },
                icon = Icons.Rounded.BugReport,
                testTag = "hub_diagnostics_tile",
                onClick = onOpenDiagnostics
            )
        }
    }
}

@Composable
private fun HubNavTile(
    title: String,
    subtitle: String,
    badgeLabel: String,
    badgeColor: Color,
    icon: ImageVector,
    testTag: String,
    onClick: () -> Unit
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .testTag(testTag),
        shape = RoundedCornerShape(16.dp),
        color = GraphiteSurface,
        border = BorderStroke(1.dp, HairlineBorder)
    ) {
        Row(
            modifier = Modifier.padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Surface(
                modifier = Modifier.size(44.dp),
                shape = RoundedCornerShape(12.dp),
                color = CyanContainer
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = title,
                    tint = ElectricCyan,
                    modifier = Modifier.padding(10.dp)
                )
            }
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(title, style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
                Spacer(Modifier.height(2.dp))
                StatusPill(label = badgeLabel, accentColor = badgeColor)
            }
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                contentDescription = null,
                tint = TextSecondary
            )
        }
    }
}
