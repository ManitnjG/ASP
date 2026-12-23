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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.ScreenshotMonitor
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.ui.MainViewModel
import com.example.ui.components.MetricTile
import com.example.ui.components.StudioCard
import com.example.ui.theme.CrimsonStop
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.EmeraldVerified
import com.example.ui.theme.HairlineBorder
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

@Composable
fun ScreenControlScreen(
    viewModel: MainViewModel,
    onRequestScreenCapture: () -> Unit
) {
    val context = LocalContext.current
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val stats by viewModel.captureStats.collectAsStateWithLifecycle()
    val previewBmp by viewModel.previewBitmap.collectAsStateWithLifecycle()
    val exclusions by viewModel.excludedApps.collectAsStateWithLifecycle()

    var newPkg by remember { mutableStateOf("") }
    var newLabel by remember { mutableStateOf("") }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianBg),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Text("Screen Control", style = MaterialTheme.typography.headlineMedium, color = TextPrimary)
            Text("Consent-based MediaProjection with adaptive diffing & privacy masking.", style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
        }

        // Preview Box
        item {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(190.dp)
                    .clip(RoundedCornerShape(16.dp))
            ) {
                if (previewBmp != null && !settings.privateMode) {
                    Image(
                        bitmap = previewBmp!!.asImageBitmap(),
                        contentDescription = "Captured screen frame preview",
                        modifier = Modifier.fillMaxSize(),
                        contentScale = ContentScale.Crop
                    )
                } else {
                    Image(
                        painter = painterResource(id = R.drawable.img_screen_preview_bg),
                        contentDescription = "Screen preview placeholder",
                        modifier = Modifier.fillMaxSize(),
                        contentScale = ContentScale.Crop
                    )
                    Column(
                        modifier = Modifier.align(Alignment.Center),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Icon(Icons.Rounded.ScreenshotMonitor, contentDescription = null, tint = ElectricCyan, modifier = Modifier.size(28.dp))
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = if (settings.privateMode) "Private Mode — Frames Masked" else stats.statusNote,
                            style = MaterialTheme.typography.bodyMedium,
                            color = TextSecondary
                        )
                    }
                }
            }
        }

        // Capture Actions
        item {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                if (!stats.isCapturing) {
                    Button(
                        onClick = onRequestScreenCapture,
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("start_capture_button"),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = ElectricCyan, contentColor = Color(0xFF001F26))
                    ) {
                        Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Start Screen Sharing")
                    }
                } else {
                    OutlinedButton(
                        onClick = { viewModel.toggleCapturePause() },
                        modifier = Modifier.weight(1f).height(48.dp).testTag("pause_capture_button"),
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, ElectricCyan)
                    ) {
                        Icon(if (stats.isPaused) Icons.Rounded.PlayArrow else Icons.Rounded.Pause, contentDescription = null, tint = ElectricCyan)
                        Spacer(Modifier.width(6.dp))
                        Text(if (stats.isPaused) "Resume" else "Pause", color = ElectricCyan)
                    }
                    OutlinedButton(
                        onClick = { viewModel.stopScreenCapture(context) },
                        modifier = Modifier.weight(1f).height(48.dp).testTag("stop_capture_button"),
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, CrimsonStop)
                    ) {
                        Icon(Icons.Rounded.Stop, contentDescription = null, tint = CrimsonStop)
                        Spacer(Modifier.width(6.dp))
                        Text("Stop", color = CrimsonStop)
                    }
                }
            }
        }

        // Telemetry Metrics
        item {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                MetricTile("CAPTURED", "${stats.framesCaptured}", "${stats.width}x${stats.height}", ElectricCyan, Modifier.weight(1f))
                MetricTile("SKIPPED", "${stats.framesSkippedUnchanged}", "${stats.savingsPercent}% saved", EmeraldVerified, Modifier.weight(1f))
                MetricTile("LAST SIZE", "${stats.lastFrameBytes / 1024} KB", "Diff ${stats.lastChangePercent}%", TextPrimary, Modifier.weight(1f))
            }
        }

        // Adaptive Capture Settings
        item {
            StudioCard {
                Text("Adaptive Sampling & Compression", style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                Spacer(Modifier.height(10.dp))

                Text("Interval: ${settings.captureIntervalMs}ms", style = MaterialTheme.typography.labelMedium, color = ElectricCyan)
                Slider(
                    value = settings.captureIntervalMs.toFloat(),
                    onValueChange = { v -> viewModel.updateSettings { it.copy(captureIntervalMs = v.toLong()) } },
                    valueRange = 500f..5000f,
                    colors = SliderDefaults.colors(thumbColor = ElectricCyan, activeTrackColor = ElectricCyan)
                )

                Text("Max Resolution Width: ${settings.captureMaxWidth}px", style = MaterialTheme.typography.labelMedium, color = ElectricCyan)
                Slider(
                    value = settings.captureMaxWidth.toFloat(),
                    onValueChange = { v -> viewModel.updateSettings { it.copy(captureMaxWidth = v.toInt()) } },
                    valueRange = 360f..1440f,
                    colors = SliderDefaults.colors(thumbColor = ElectricCyan, activeTrackColor = ElectricCyan)
                )

                Text("JPEG Quality: ${settings.captureJpegQuality}%", style = MaterialTheme.typography.labelMedium, color = ElectricCyan)
                Slider(
                    value = settings.captureJpegQuality.toFloat(),
                    onValueChange = { v -> viewModel.updateSettings { it.copy(captureJpegQuality = v.toInt()) } },
                    valueRange = 30f..95f,
                    colors = SliderDefaults.colors(thumbColor = ElectricCyan, activeTrackColor = ElectricCyan)
                )

                Text("Change Threshold: ${(settings.changeDiffThreshold * 100).toInt()}%", style = MaterialTheme.typography.labelMedium, color = ElectricCyan)
                Slider(
                    value = settings.changeDiffThreshold,
                    onValueChange = { v -> viewModel.updateSettings { it.copy(changeDiffThreshold = v) } },
                    valueRange = 0.01f..0.25f,
                    colors = SliderDefaults.colors(thumbColor = ElectricCyan, activeTrackColor = ElectricCyan)
                )
            }
        }

        // Privacy Toggles
        item {
            StudioCard {
                Text("Privacy Masking", style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                Spacer(Modifier.height(8.dp))
                ToggleRow(
                    title = "Private Mode",
                    subtitle = "Mask frames and skip image transmission",
                    checked = settings.privateMode,
                    onCheckedChange = { c -> viewModel.updateSettings { it.copy(privateMode = c) } }
                )
                ToggleRow(
                    title = "Password Field Protection",
                    subtitle = "Redact isPassword nodes before AI calls",
                    checked = settings.maskPasswords,
                    onCheckedChange = { c -> viewModel.updateSettings { it.copy(maskPasswords = c) } }
                )
                ToggleRow(
                    title = "Sensitive Screen Masking",
                    subtitle = "Protect banking, wallet, and credential apps",
                    checked = settings.maskSensitiveScreens,
                    onCheckedChange = { c -> viewModel.updateSettings { it.copy(maskSensitiveScreens = c) } }
                )
            }
        }

        // App Exclusion List
        item {
            StudioCard {
                Text("App Exclusion List", style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = newPkg,
                    onValueChange = { newPkg = it },
                    label = { Text("Package name (e.g. com.bank.app)") },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true
                )
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(
                        value = newLabel,
                        onValueChange = { newLabel = it },
                        label = { Text("App label") },
                        modifier = Modifier.weight(1f),
                        singleLine = true
                    )
                    Button(
                        onClick = {
                            if (newPkg.isNotBlank()) {
                                viewModel.addExcludedApp(newPkg, newLabel)
                                newPkg = ""
                                newLabel = ""
                            }
                        },
                        modifier = Modifier.height(52.dp).testTag("add_exclusion_button"),
                        colors = ButtonDefaults.buttonColors(containerColor = ElectricCyan, contentColor = Color(0xFF001F26))
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = "Add excluded app")
                    }
                }
            }
        }

        items(exclusions, key = { it.packageName }) { app ->
            StudioCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(app.appLabel, style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                        Text(app.packageName, style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                    }
                    IconButton(onClick = { viewModel.removeExcludedApp(app.packageName) }) {
                        Icon(Icons.Rounded.Delete, contentDescription = "Remove exclusion", tint = CrimsonStop)
                    }
                }
                Spacer(Modifier.height(6.dp))
                ToggleRow(
                    title = "Block Screen Capture",
                    subtitle = "Skip frames when this app is in the foreground",
                    checked = app.excludeCapture,
                    onCheckedChange = { enabled ->
                        viewModel.updateExcludedAppFlags(app, excludeCapture = enabled)
                    }
                )
                ToggleRow(
                    title = "Mask UI Tree Text",
                    subtitle = "Hide node labels before AI planning",
                    checked = app.maskContent,
                    onCheckedChange = { enabled ->
                        viewModel.updateExcludedAppFlags(app, maskContent = enabled)
                    }
                )
            }
        }
    }
}

@Composable
internal fun ToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(title, style = MaterialTheme.typography.bodyLarge, color = TextPrimary)
            Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}
