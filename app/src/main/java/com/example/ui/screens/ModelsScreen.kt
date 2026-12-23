package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.NetworkCheck
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.core.database.ProviderConfigEntity
import com.example.core.model.ProviderType
import com.example.ui.MainViewModel
import com.example.ui.components.StatusPill
import com.example.ui.components.StudioCard
import com.example.ui.theme.AmberCaution
import com.example.ui.theme.CrimsonStop
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.EmeraldVerified
import com.example.ui.theme.HairlineBorder
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

@Composable
fun ModelsScreen(
    viewModel: MainViewModel,
    onBack: () -> Unit
) {
    val providers by viewModel.providers.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val testingId by viewModel.testingProviderId.collectAsStateWithLifecycle()

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianBg),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back to Hub", tint = TextPrimary)
                }
                Column {
                    Text("AI Models & Providers", style = MaterialTheme.typography.headlineMedium, color = TextPrimary)
                    Text(
                        text = if (viewModel.isFirebaseConfigured) {
                            "Built-in Gemini works without an API key. Optional BYOK keys are Keystore-encrypted."
                        } else {
                            "Firebase isn't bundled in this build. Configure a BYOK provider (encrypted) or select Demo Mode."
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextSecondary
                    )
                }
            }
        }

        item {
            StudioCard {
                Text("Active Dual-Model Assignment", style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                Spacer(Modifier.height(6.dp))
                Text(
                    "Planner: ${providers.firstOrNull { it.providerId == settings.activePlannerProviderId }?.displayName ?: settings.activePlannerProviderId}",
                    style = MaterialTheme.typography.labelMedium,
                    color = ElectricCyan
                )
                Text(
                    "Decision: ${providers.firstOrNull { it.providerId == settings.activeDecisionProviderId }?.displayName ?: settings.activeDecisionProviderId}",
                    style = MaterialTheme.typography.labelMedium,
                    color = EmeraldVerified
                )
            }
        }

        items(providers, key = { it.providerId }) { config ->
            ProviderConfigCard(
                config = config,
                isPlanner = settings.activePlannerProviderId == config.providerId,
                isDecision = settings.activeDecisionProviderId == config.providerId,
                isTesting = testingId == config.providerId,
                isFirebaseConfigured = viewModel.isFirebaseConfigured,
                onSetPlanner = { viewModel.setPlannerProvider(config.providerId) },
                onSetDecision = { viewModel.setDecisionProvider(config.providerId) },
                onSave = { updated, plainKey -> viewModel.saveProviderConfig(updated, plainKey) },
                onClearKey = { viewModel.clearProviderApiKey(config) },
                onTest = { viewModel.testProvider(config) }
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ProviderConfigCard(
    config: ProviderConfigEntity,
    isPlanner: Boolean,
    isDecision: Boolean,
    isTesting: Boolean,
    isFirebaseConfigured: Boolean,
    onSetPlanner: () -> Unit,
    onSetDecision: () -> Unit,
    onSave: (ProviderConfigEntity, String?) -> Unit,
    onClearKey: () -> Unit,
    onTest: () -> Unit
) {
    val type = ProviderType.fromId(config.providerId)
    var baseUrl by remember(config.providerId, config.baseUrl) { mutableStateOf(config.baseUrl) }
    var plannerModel by remember(config.providerId, config.plannerModel) { mutableStateOf(config.plannerModel) }
    var decisionModel by remember(config.providerId, config.decisionModel) { mutableStateOf(config.decisionModel) }
    var apiKeyInput by remember(config.providerId) { mutableStateOf("") }
    var expanded by remember(config.providerId) { mutableStateOf(isPlanner) }

    StudioCard {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(config.displayName, style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                Text(
                    text = when (type) {
                        ProviderType.GEMINI_BUILTIN -> if (isFirebaseConfigured) {
                            "Firebase AI Logic • No API key needed"
                        } else {
                            "Requires google-services.json at build time"
                        }
                        ProviderType.DEMO -> "Offline scripted sandbox • Simulated"
                        else -> if (config.encryptedApiKey.isNotBlank()) "Key stored encrypted" else if (type.requiresApiKey) "API key required" else "Local / optional key"
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = if (type == ProviderType.GEMINI_BUILTIN && !isFirebaseConfigured) AmberCaution else TextSecondary
                )
            }
            StatusPill(
                label = when {
                    type == ProviderType.GEMINI_BUILTIN && !isFirebaseConfigured -> "NEEDS CONFIG"
                    config.lastTestStatus == "OK" -> "OK ${config.lastLatencyMs}ms"
                    config.lastTestStatus == "FAILED" -> "FAILED"
                    else -> "READY"
                },
                accentColor = when {
                    type == ProviderType.GEMINI_BUILTIN && !isFirebaseConfigured -> AmberCaution
                    config.lastTestStatus == "OK" -> EmeraldVerified
                    config.lastTestStatus == "FAILED" -> CrimsonStop
                    else -> AmberCaution
                }
            )
        }

        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(
                onClick = onSetPlanner,
                modifier = Modifier.heightIn(min = 48.dp),
                border = BorderStroke(1.dp, if (isPlanner) ElectricCyan else HairlineBorder)
            ) {
                if (isPlanner) {
                    Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = ElectricCyan, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                }
                Text("Planner", color = if (isPlanner) ElectricCyan else TextSecondary)
            }
            OutlinedButton(
                onClick = onSetDecision,
                modifier = Modifier.heightIn(min = 48.dp),
                border = BorderStroke(1.dp, if (isDecision) EmeraldVerified else HairlineBorder)
            ) {
                if (isDecision) {
                    Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = EmeraldVerified, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                }
                Text("Decision", color = if (isDecision) EmeraldVerified else TextSecondary)
            }
            OutlinedButton(
                onClick = { expanded = !expanded },
                modifier = Modifier.heightIn(min = 48.dp),
                border = BorderStroke(1.dp, HairlineBorder)
            ) {
                Text(if (expanded) "Hide" else "Configure", color = TextPrimary)
            }
        }

        if (config.totalTokensUsed > 0) {
            Spacer(Modifier.height(6.dp))
            Text("Tokens recorded: ${config.totalTokensUsed}", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
        }
        if (config.lastTestMessage.isNotBlank()) {
            Spacer(Modifier.height(4.dp))
            Text(config.lastTestMessage, style = MaterialTheme.typography.bodyMedium, color = if (config.lastTestStatus == "FAILED") CrimsonStop else TextSecondary)
        }

        if (expanded && type != ProviderType.DEMO) {
            Spacer(Modifier.height(10.dp))
            if (type != ProviderType.GEMINI_BUILTIN) {
                OutlinedTextField(
                    value = baseUrl,
                    onValueChange = { baseUrl = it },
                    label = { Text("Base URL") },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true
                )
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = apiKeyInput,
                    onValueChange = { apiKeyInput = it },
                    label = { Text(if (config.encryptedApiKey.isNotBlank()) "Replace API Key (Encrypted)" else "API Key (Encrypted)") },
                    leadingIcon = { Icon(Icons.Rounded.Key, contentDescription = null, tint = ElectricCyan) },
                    visualTransformation = PasswordVisualTransformation(),
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true
                )
                Spacer(Modifier.height(8.dp))
            }
            OutlinedTextField(
                value = plannerModel,
                onValueChange = { plannerModel = it },
                label = { Text("Planner Model ID") },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true
            )
            Spacer(Modifier.height(8.dp))
            OutlinedTextField(
                value = decisionModel,
                onValueChange = { decisionModel = it },
                label = { Text("Decision Model ID") },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true
            )
            Spacer(Modifier.height(10.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = {
                        onSave(
                            config.copy(
                                baseUrl = baseUrl.trim(),
                                plannerModel = plannerModel.trim(),
                                decisionModel = decisionModel.trim()
                            ),
                            if (apiKeyInput.isBlank()) null else apiKeyInput
                        )
                        apiKeyInput = ""
                    },
                    modifier = Modifier.height(48.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = ElectricCyan, contentColor = Color(0xFF001F26))
                ) {
                    Icon(Icons.Rounded.Save, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Save")
                }
                OutlinedButton(
                    onClick = onTest,
                    enabled = !isTesting,
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("test_provider_${config.providerId}"),
                    border = BorderStroke(1.dp, ElectricCyan)
                ) {
                    if (isTesting) {
                        CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = ElectricCyan)
                    } else {
                        Icon(Icons.Rounded.NetworkCheck, contentDescription = null, tint = ElectricCyan, modifier = Modifier.size(18.dp))
                    }
                    Spacer(Modifier.width(6.dp))
                    Text("Test", color = ElectricCyan)
                }
                if (type != ProviderType.GEMINI_BUILTIN && config.encryptedApiKey.isNotBlank()) {
                    OutlinedButton(
                        onClick = onClearKey,
                        modifier = Modifier.height(48.dp).testTag("clear_key_${config.providerId}"),
                        border = BorderStroke(1.dp, CrimsonStop)
                    ) {
                        Icon(Icons.Rounded.DeleteOutline, contentDescription = "Clear stored API key", tint = CrimsonStop, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Clear Key", color = CrimsonStop)
                    }
                }
            }
        } else if (expanded && type == ProviderType.DEMO) {
            Spacer(Modifier.height(8.dp))
            OutlinedButton(
                onClick = onTest,
                modifier = Modifier.height(48.dp),
                border = BorderStroke(1.dp, EmeraldVerified)
            ) {
                Text("Verify Offline Sandbox", color = EmeraldVerified)
            }
        }
    }
}
