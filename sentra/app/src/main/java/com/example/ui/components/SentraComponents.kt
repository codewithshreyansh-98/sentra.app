package com.example.ui.components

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
import androidx.compose.foundation.gestures.detectTapGestures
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
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.WifiOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.SentraBorderSubtle
import com.example.ui.theme.SentraBrightCyan
import com.example.ui.theme.SentraCardBg
import com.example.ui.theme.SentraCardBgElevated
import com.example.ui.theme.SentraElectricBlue
import com.example.ui.theme.SentraEmergencyRed
import com.example.ui.theme.SentraEmergencyRedDeep
import com.example.ui.theme.SentraTextPrimary
import com.example.ui.theme.SentraTextSecondary
import com.example.ui.theme.SentraWarningAmber
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
fun SentraGlassCard(
    modifier: Modifier = Modifier,
    accentColor: Color = SentraBorderSubtle,
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    val shape = RoundedCornerShape(20.dp)
    val baseModifier = modifier
        .fillMaxWidth()
        .clip(shape)
        .let { if (onClick != null) it.clickable(onClick = onClick) else it }

    Surface(
        modifier = baseModifier,
        shape = shape,
        color = SentraCardBg.copy(alpha = 0.88f),
        border = BorderStroke(
            width = 1.dp,
            brush = Brush.linearGradient(
                colors = listOf(
                    accentColor.copy(alpha = 0.55f),
                    SentraBorderSubtle.copy(alpha = 0.35f)
                )
            )
        )
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            content = content
        )
    }
}

@Composable
fun StatusPill(
    text: String,
    color: Color,
    icon: ImageVector? = null,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(50),
        color = color.copy(alpha = 0.14f),
        border = BorderStroke(1.dp, color.copy(alpha = 0.45f))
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
                    tint = color,
                    modifier = Modifier.size(13.dp)
                )
            }
            Text(
                text = text,
                style = MaterialTheme.typography.labelSmall,
                color = color,
                fontWeight = FontWeight.SemiBold
            )
        }
    }
}

@Composable
fun OfflineStatusBanner(
    isOnline: Boolean,
    modifier: Modifier = Modifier
) {
    if (isOnline) return
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        color = SentraWarningAmber.copy(alpha = 0.14f),
        border = BorderStroke(1.dp, SentraWarningAmber.copy(alpha = 0.5f))
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.Default.WifiOff,
                contentDescription = "Offline status",
                tint = SentraWarningAmber,
                modifier = Modifier.size(18.dp)
            )
            Spacer(Modifier.width(10.dp))
            Text(
                text = "Offline mode: SOS incidents save locally, and SMS composer + 112 dialing remain available.",
                style = MaterialTheme.typography.bodyMedium,
                color = SentraTextPrimary
            )
        }
    }
}

@Composable
fun Emergency112QuickButton(
    onCall112: () -> Unit,
    modifier: Modifier = Modifier
) {
    Button(
        onClick = onCall112,
        modifier = modifier
            .height(48.dp)
            .testTag("call_112_button"),
        shape = RoundedCornerShape(14.dp),
        colors = ButtonDefaults.buttonColors(
            containerColor = SentraEmergencyRed,
            contentColor = SentraTextPrimary
        )
    ) {
        Icon(
            imageVector = Icons.Default.Call,
            contentDescription = "Call India emergency number 112",
            modifier = Modifier.size(18.dp)
        )
        Spacer(Modifier.width(8.dp))
        Text(
            text = "Call 112 (Emergency)",
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.Bold
        )
    }
}

@Composable
fun SentraSosHoldButton(
    isTriggering: Boolean,
    onSosActivated: () -> Unit,
    modifier: Modifier = Modifier
) {
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    var holdProgress by remember { mutableFloatStateOf(0f) }
    var isHolding by remember { mutableStateOf(false) }

    val pulseTransition = rememberInfiniteTransition(label = "sos_pulse")
    val pulseScale by pulseTransition.animateFloat(
        initialValue = 0.92f,
        targetValue = 1.08f,
        animationSpec = infiniteRepeatable(
            animation = tween(1600, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pulse_scale"
    )

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = modifier
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(216.dp)
                .testTag("sos_hold_button")
                .pointerInput(isTriggering) {
                    if (isTriggering) return@pointerInput
                    detectTapGestures(
                        onPress = {
                            isHolding = true
                            holdProgress = 0f
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            val holdJob = scope.launch {
                                val steps = 30
                                val stepMs = 40L // ~1.2 seconds hold safeguard
                                for (i in 1..steps) {
                                    delay(stepMs)
                                    holdProgress = i / steps.toFloat()
                                }
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                isHolding = false
                                holdProgress = 0f
                                onSosActivated()
                            }
                            tryAwaitRelease()
                            if (holdJob.isActive) {
                                holdJob.cancel()
                            }
                            isHolding = false
                            holdProgress = 0f
                        }
                    )
                }
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val center = this.center
                val outerRadius = (size.minDimension / 2f) * pulseScale
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            SentraEmergencyRed.copy(alpha = 0.34f),
                            SentraElectricBlue.copy(alpha = 0.14f),
                            Color.Transparent
                        ),
                        center = center,
                        radius = outerRadius
                    ),
                    radius = outerRadius,
                    center = center
                )

                // Ring track
                val ringRadius = size.minDimension * 0.43f
                drawCircle(
                    color = SentraCardBgElevated,
                    radius = ringRadius,
                    center = center,
                    style = Stroke(width = 6.dp.toPx())
                )

                // Hold progress arc
                if (holdProgress > 0f) {
                    drawArc(
                        brush = Brush.sweepGradient(
                            colors = listOf(SentraBrightCyan, SentraEmergencyRed, SentraBrightCyan)
                        ),
                        startAngle = -90f,
                        sweepAngle = 360f * holdProgress,
                        useCenter = false,
                        style = Stroke(width = 8.dp.toPx(), cap = StrokeCap.Round)
                    )
                }
            }

            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(162.dp)
                    .clip(CircleShape)
                    .background(
                        brush = Brush.verticalGradient(
                            colors = if (isHolding) {
                                listOf(SentraEmergencyRed, SentraEmergencyRedDeep)
                            } else {
                                listOf(
                                    SentraEmergencyRed.copy(alpha = 0.94f),
                                    SentraElectricBlue.copy(alpha = 0.85f)
                                )
                            }
                        )
                    )
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = if (isTriggering) "..." else "SOS",
                        style = MaterialTheme.typography.displayLarge.copy(
                            fontSize = 40.sp,
                            letterSpacing = 3.sp
                        ),
                        color = SentraTextPrimary,
                        fontWeight = FontWeight.ExtraBold
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = when {
                            isTriggering -> "PREPARING"
                            isHolding -> "KEEP HOLDING"
                            else -> "HOLD 1.2s"
                        },
                        style = MaterialTheme.typography.labelMedium,
                        color = SentraTextPrimary.copy(alpha = 0.92f)
                    )
                }
            }
        }

        Spacer(Modifier.height(8.dp))
        Text(
            text = "Press & hold to prevent accidental triggers",
            style = MaterialTheme.typography.bodyMedium,
            color = SentraTextSecondary,
            textAlign = TextAlign.Center
        )
    }
}
