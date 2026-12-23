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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.ui.MainViewModel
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
fun TasksScreen(viewModel: MainViewModel) {
    val tasks by viewModel.tasks.collectAsStateWithLifecycle()
    val recentSteps by viewModel.recentSteps.collectAsStateWithLifecycle()
    val logs by viewModel.logs.collectAsStateWithLifecycle()
    val cloudTasks by viewModel.cloudTasks.collectAsStateWithLifecycle()

    val filters = listOf("ALL", "RUNNING", "COMPLETED", "FAILED", "CANCELLED")
    var selectedFilter by remember { mutableStateOf("ALL") }
    var expandedTaskId by remember { mutableStateOf<Long?>(null) }
    var showClearConfirm by remember { mutableStateOf(false) }

    val filtered = remember(tasks, selectedFilter) {
        if (selectedFilter == "ALL") tasks else tasks.filter { it.status == selectedFilter }
    }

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
                Column(modifier = Modifier.weight(1f)) {
                    Text("Task Manager", style = MaterialTheme.typography.headlineMedium, color = TextPrimary)
                    Text("Execution steps, verification notes, retries, and safety logs.", style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
                }
                if (tasks.isNotEmpty() || logs.isNotEmpty()) {
                    IconButton(
                        onClick = { showClearConfirm = true },
                        modifier = Modifier.testTag("tasks_clear_button")
                    ) {
                        Icon(Icons.Rounded.DeleteSweep, contentDescription = "Clear local task history", tint = TextSecondary)
                    }
                }
            }
        }

        item {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(filters) { filter ->
                    val selected = filter == selectedFilter
                    FilterChip(
                        selected = selected,
                        onClick = { selectedFilter = filter },
                        label = { Text(filter) },
                        modifier = Modifier.testTag("task_filter_${filter.lowercase()}"),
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
        }

        if (filtered.isEmpty()) {
            item {
                StudioCard {
                    Text("No tasks match \"$selectedFilter\".", style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                    Spacer(Modifier.height(4.dp))
                    Text("Run a voice command or launch Demo Mode from Home to populate execution traces.", style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
                }
            }
        } else {
            items(filtered, key = { it.id }) { task ->
                val expanded = expandedTaskId == task.id
                val steps = recentSteps.filter { it.taskId == task.id }.sortedBy { it.stepIndex }
                StudioCard(
                    modifier = Modifier.clickable { expandedTaskId = if (expanded) null else task.id }
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        StatusPill(
                            label = if (task.isSimulated) "${task.status} • SIM" else task.status,
                            accentColor = when (task.status) {
                                "COMPLETED" -> EmeraldVerified
                                "FAILED", "CANCELLED" -> CrimsonStop
                                else -> ElectricCyan
                            }
                        )
                        Text(task.executionMode, style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                    }
                    Spacer(Modifier.height(8.dp))
                    Text(task.prompt, style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                    if (task.summary.isNotBlank()) {
                        Spacer(Modifier.height(4.dp))
                        Text(task.summary, style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
                    }
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "${task.modelName} • ${steps.size} steps",
                        style = MaterialTheme.typography.labelSmall,
                        color = ElectricCyan
                    )

                    if (expanded && steps.isNotEmpty()) {
                        Spacer(Modifier.height(10.dp))
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            steps.forEach { step ->
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = GraphiteElevated,
                                    border = BorderStroke(1.dp, HairlineBorder)
                                ) {
                                    Column(modifier = Modifier.fillMaxWidth().padding(10.dp)) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            Text(step.commandSummary, style = MaterialTheme.typography.labelLarge, color = TextPrimary, modifier = Modifier.weight(1f))
                                            Text(
                                                step.status,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = when (step.status) {
                                                    "VERIFIED" -> EmeraldVerified
                                                    "BLOCKED" -> AmberCaution
                                                    "FAILED" -> CrimsonStop
                                                    else -> ElectricCyan
                                                }
                                            )
                                        }
                                        Text(step.commandRaw, style = MaterialTheme.typography.labelSmall, color = ElectricCyan)
                                        if (step.verificationNote.isNotBlank()) {
                                            Text(step.verificationNote, style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
                                        }
                                    }
                                }
                            }
                        }
                    }

                    Spacer(Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        OutlinedButton(
                            onClick = { viewModel.retryTask(task) },
                            modifier = Modifier.heightIn(min = 48.dp),
                            border = BorderStroke(1.dp, ElectricCyan)
                        ) {
                            Icon(Icons.Rounded.Refresh, contentDescription = "Retry task", tint = ElectricCyan, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Retry", color = ElectricCyan)
                        }
                        if (task.status == "RUNNING") {
                            OutlinedButton(
                                onClick = { viewModel.emergencyStop("Cancelled from Task Manager") },
                                modifier = Modifier.heightIn(min = 48.dp),
                                border = BorderStroke(1.dp, CrimsonStop)
                            ) {
                                Icon(Icons.Rounded.Stop, contentDescription = "Cancel task", tint = CrimsonStop, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Cancel", color = CrimsonStop)
                            }
                        }
                        Spacer(Modifier.weight(1f))
                        IconButton(onClick = { viewModel.deleteTask(task.id) }) {
                            Icon(Icons.Rounded.Delete, contentDescription = "Delete task record", tint = TextSecondary)
                        }
                    }
                }
            }
        }

        // Action Logs
        item {
            Text("Recent Action Logs", style = MaterialTheme.typography.titleMedium, color = TextPrimary)
        }
        items(logs.take(15), key = { it.id }) { log ->
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(10.dp),
                color = GraphiteSurface,
                border = BorderStroke(1.dp, HairlineBorder)
            ) {
                Row(
                    modifier = Modifier.padding(10.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    StatusPill(
                        label = log.level,
                        accentColor = when (log.level) {
                            "SAFETY" -> AmberCaution
                            "ERROR" -> CrimsonStop
                            "WARN" -> AmberCaution
                            else -> ElectricCyan
                        }
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(log.category, style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                        Text(log.message, style = MaterialTheme.typography.bodyMedium, color = TextPrimary)
                    }
                }
            }
        }
        if (cloudTasks.isNotEmpty()) {
            item {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(Icons.Rounded.CloudDone, contentDescription = null, tint = EmeraldVerified, modifier = Modifier.size(18.dp))
                    Text("Cloud Synced Tasks (${cloudTasks.size})", style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                }
            }
            items(cloudTasks.take(10), key = { "cloud_${it.id}" }) { ct ->
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(10.dp),
                    color = GraphiteSurface,
                    border = BorderStroke(1.dp, HairlineBorder)
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            StatusPill(
                                label = if (ct.simulated) "${ct.status} • SIM" else ct.status,
                                accentColor = if (ct.status == "COMPLETED") EmeraldVerified else ElectricCyan
                            )
                            Text(ct.executionMode, style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                        }
                        Text(ct.prompt, style = MaterialTheme.typography.bodyLarge, color = TextPrimary)
                        if (!ct.summary.isNullOrBlank()) {
                            Text(ct.summary, style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
                        }
                    }
                }
            }
        }
    }

    if (showClearConfirm) {
        AlertDialog(
            onDismissRequest = { showClearConfirm = false },
            title = { Text("Clear Local History?") },
            text = { Text("This removes all saved tasks, execution steps, and action logs from this device. Synced cloud records remain available in Firestore.") },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.clearAllHistory()
                        showClearConfirm = false
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = CrimsonStop)
                ) { Text("Clear Local Data") }
            },
            dismissButton = {
                OutlinedButton(onClick = { showClearConfirm = false }) { Text("Cancel") }
            }
        )
    }
}
