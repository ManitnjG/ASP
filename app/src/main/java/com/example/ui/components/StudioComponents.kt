package com.example.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.core.model.AssistantState
import com.example.core.model.PendingConfirmation
import com.example.ui.theme.AmberCaution
import com.example.ui.theme.CrimsonContainer
import com.example.ui.theme.CrimsonStop
import com.example.ui.theme.CyanContainer
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.EmeraldVerified
import com.example.ui.theme.GraphiteElevated
import com.example.ui.theme.GraphiteSurface
import com.example.ui.theme.HairlineBorder
import com.example.ui.theme.SkySecondary
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

@Composable
fun StudioCard(
    modifier: Modifier = Modifier,
    containerColor: Color = GraphiteSurface,
    borderColor: Color = HairlineBorder,
    content: @Composable ColumnScope.() -> Unit
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = containerColor,
        border = BorderStroke(1.dp, borderColor),
        tonalElevation = 1.dp
    ) {
        Column(modifier = Modifier.padding(16.dp), content = content)
    }
}

@Composable
fun StatusPill(
    label: String,
    accentColor: Color,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(50),
        color = accentColor.copy(alpha = 0.14f),
        border = BorderStroke(1.dp, accentColor.copy(alpha = 0.35f))
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            if (icon != null) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = accentColor,
                    modifier = Modifier.size(13.dp)
                )
            } else {
                Box(
                    modifier = Modifier
                        .size(7.dp)
                        .clip(CircleShape)
                        .background(accentColor)
                )
            }
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = accentColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
fun MetricTile(
    title: String,
    value: String,
    subtitle: String? = null,
    accentColor: Color = ElectricCyan,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(14.dp),
        color = GraphiteElevated,
        border = BorderStroke(1.dp, HairlineBorder)
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.labelSmall,
                color = TextSecondary,
                maxLines = 1
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = value,
                style = MaterialTheme.typography.titleMedium,
                color = accentColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.labelSmall,
                    color = TextSecondary,
                    maxLines = 1
                )
            }
        }
    }
}

@Composable
fun VoicePulseOrb(
    state: AssistantState,
    audioLevel: Float,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    testTag: String = "voice_mic_orb"
) {
    val activeColor by animateColorAsState(
        targetValue = when (state) {
            AssistantState.LISTENING -> ElectricCyan
            AssistantState.PROCESSING -> SkySecondary
            AssistantState.AWAITING_CONFIRMATION -> AmberCaution
            AssistantState.EXECUTING -> EmeraldVerified
            AssistantState.SPEAKING -> ElectricCyan
            AssistantState.ERROR -> CrimsonStop
            AssistantState.PAUSED -> AmberCaution
            AssistantState.IDLE -> ElectricCyan
        },
        label = "orb_color"
    )
    val isActive = state != AssistantState.IDLE && state != AssistantState.PAUSED
    val transition = rememberInfiniteTransition(label = "orb_pulse")
    val pulse by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(1400, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "pulse_ring"
    )

    Box(
        modifier = modifier
            .size(132.dp)
            .clip(CircleShape)
            .clickable(onClick = onClick)
            .testTag(testTag),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val baseRadius = size.minDimension * 0.34f
            if (isActive) {
                val expand = pulse * size.minDimension * 0.16f + (audioLevel * 12f)
                drawCircle(
                    color = activeColor.copy(alpha = (1f - pulse) * 0.35f),
                    radius = baseRadius + expand,
                    style = Stroke(width = 3f)
                )
            }
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        activeColor.copy(alpha = if (isActive) 0.28f else 0.12f),
                        Color.Transparent
                    )
                ),
                radius = size.minDimension * 0.48f
            )
            drawCircle(
                color = activeColor.copy(alpha = 0.25f),
                radius = baseRadius + 6f,
                style = Stroke(width = 2.5f)
            )
        }
        Surface(
            modifier = Modifier.size(84.dp),
            shape = CircleShape,
            color = if (isActive) activeColor else CyanContainer,
            border = BorderStroke(2.dp, activeColor)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = if (state == AssistantState.LISTENING) Icons.Rounded.Stop else Icons.Rounded.Mic,
                    contentDescription = if (state == AssistantState.LISTENING) "Stop listening" else "Start voice command",
                    tint = if (isActive) Color(0xFF001F26) else ElectricCyan,
                    modifier = Modifier.size(34.dp)
                )
            }
        }
    }
}

@Composable
fun EmergencyStopButton(
    onStop: () -> Unit,
    modifier: Modifier = Modifier
) {
    Button(
        onClick = onStop,
        modifier = modifier
            .height(48.dp)
            .testTag("emergency_stop_button"),
        shape = RoundedCornerShape(12.dp),
        colors = ButtonDefaults.buttonColors(
            containerColor = CrimsonContainer,
            contentColor = CrimsonStop
        ),
        border = BorderStroke(1.dp, CrimsonStop.copy(alpha = 0.7f))
    ) {
        Icon(
            imageVector = Icons.Rounded.Stop,
            contentDescription = "Emergency stop",
            modifier = Modifier.size(18.dp)
        )
        Spacer(Modifier.width(6.dp))
        Text(
            text = "STOP",
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.Bold
        )
    }
}

@Composable
fun SafetyConfirmationDialog(
    confirmation: PendingConfirmation,
    onApprove: () -> Unit,
    onDecline: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDecline,
        containerColor = GraphiteSurface,
        iconContentColor = AmberCaution,
        icon = {
            Icon(
                imageVector = Icons.Rounded.Security,
                contentDescription = "Safety confirmation required",
                modifier = Modifier.size(32.dp)
            )
        },
        title = {
            Text(
                text = "Safety Gate: ${confirmation.riskCategory.label}",
                style = MaterialTheme.typography.titleLarge,
                color = TextPrimary
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = confirmation.reason,
                    style = MaterialTheme.typography.bodyLarge,
                    color = TextPrimary
                )
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = GraphiteElevated,
                    border = BorderStroke(1.dp, HairlineBorder)
                ) {
                    Text(
                        text = confirmation.command.raw,
                        style = MaterialTheme.typography.labelMedium,
                        color = ElectricCyan,
                        modifier = Modifier.padding(10.dp)
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = onApprove,
                modifier = Modifier.testTag("confirm_approve_button"),
                colors = ButtonDefaults.buttonColors(
                    containerColor = AmberCaution,
                    contentColor = Color(0xFF1A1000)
                )
            ) {
                Text("Approve Once")
            }
        },
        dismissButton = {
            OutlinedButton(
                onClick = onDecline,
                modifier = Modifier.testTag("confirm_decline_button"),
                border = BorderStroke(1.dp, CrimsonStop)
            ) {
                Text("Cancel Task", color = CrimsonStop)
            }
        }
    )
}
