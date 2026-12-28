package com.redmiwatch.navcopilot.hud.cockpit

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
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
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.redmiwatch.navcopilot.core.contract.WristVoiceSessionState
import com.redmiwatch.navcopilot.core.model.GeminiWatchCard
import com.redmiwatch.navcopilot.hud.theme.LocalCoolwalkPalette
import kotlin.math.PI

/**
 * Animated Wrist Gemini HFP SCO waveform banner and dismissible reply strip with 1-tap navigation handoff.
 * The infinite waveform animation only runs while the voice session is active (0% idle overhead).
 */
@Composable
fun WristGeminiVoiceBanner(
    wristVoiceState: WristVoiceSessionState,
    micRmsDbfs: Float,
    activeGeminiCard: GeminiWatchCard?,
    onLaunchDestination: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalCoolwalkPalette.current
    var dismissedSessionId by remember { mutableStateOf<String?>(null) }

    Column(modifier = modifier.fillMaxWidth()) {
        AnimatedVisibility(
            visible = wristVoiceState != WristVoiceSessionState.Idle,
            enter = expandVertically(),
            exit = shrinkVertically()
        ) {
            ActiveGeminiVoiceBar(
                wristVoiceState = wristVoiceState,
                micRmsDbfs = micRmsDbfs
            )
        }

        val showReply = activeGeminiCard != null && activeGeminiCard.sessionId != dismissedSessionId
        AnimatedVisibility(
            visible = showReply,
            enter = expandVertically(),
            exit = shrinkVertically()
        ) {
            activeGeminiCard?.let { card ->
                Surface(
                    color = palette.overlayCardBg,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 4.dp)
                        .border(1.dp, palette.cardBorder, RoundedCornerShape(14.dp)),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = card.headerTitle,
                                color = palette.progressCyan,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            Box(
                                modifier = Modifier
                                    .size(40.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable { dismissedSessionId = card.sessionId },
                                contentAlignment = Alignment.Center
                            ) {
                                HudCloseIcon(tint = palette.textSecondary, modifier = Modifier.size(14.dp))
                            }
                        }
                        Text(
                            text = card.bodyLines.take(2).joinToString(" • "),
                            color = palette.textPrimary,
                            fontSize = 12.sp,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        val firstDest = card.destinations.firstOrNull()
                        if (firstDest != null) {
                            val target = firstDest.mapsShortUrl
                                ?: firstDest.fullAddress.ifBlank { firstDest.displayName }
                            Button(
                                onClick = { onLaunchDestination(target) },
                                colors = ButtonDefaults.buttonColors(containerColor = palette.routePolyline),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.heightIn(min = 44.dp)
                            ) {
                                Text(
                                    "Dẫn đường (Xe máy): ${firstDest.displayName}",
                                    color = Color.White,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ActiveGeminiVoiceBar(
    wristVoiceState: WristVoiceSessionState,
    micRmsDbfs: Float
) {
    val isError = wristVoiceState is WristVoiceSessionState.Error
    val transition = rememberInfiniteTransition(label = "gemini_wave")
    val phaseRad by transition.animateFloat(
        initialValue = 0f,
        targetValue = (2.0 * PI).toFloat(),
        animationSpec = infiniteRepeatable(tween(900, easing = LinearEasing), RepeatMode.Restart),
        label = "gemini_wave_phase"
    )
    val effectiveRms = when (wristVoiceState) {
        is WristVoiceSessionState.ListeningOnWatchMic -> wristVoiceState.rmsDbfs
        is WristVoiceSessionState.RunningScoLoopback -> wristVoiceState.rmsDbfs
        is WristVoiceSessionState.SpeakingOnWatchSpeaker -> -14f
        is WristVoiceSessionState.ConnectingSco, WristVoiceSessionState.QueryingGemini -> -32f
        else -> micRmsDbfs
    }
    val bars = normalizeMicRmsBars(effectiveRms, phaseRad, barCount = 7)
    val label = when (wristVoiceState) {
        is WristVoiceSessionState.ConnectingSco -> "Đang mở Mic đồng hồ (HFP SCO)..."
        is WristVoiceSessionState.ListeningOnWatchMic -> "Đang nghe Gemini"
        WristVoiceSessionState.QueryingGemini -> "Gemini đang xử lý..."
        is WristVoiceSessionState.SpeakingOnWatchSpeaker -> "Đang đọc trả lời qua loa đồng hồ"
        is WristVoiceSessionState.RunningScoLoopback -> "SCO Loopback: ${wristVoiceState.phaseLabelVi}"
        is WristVoiceSessionState.Error -> wristVoiceState.messageVi
        WristVoiceSessionState.Idle -> ""
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(if (isError) Color(0xFFB71C1C) else Color(0xFF1565C0))
            .padding(horizontal = 12.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        if (!isError) {
            Canvas(
                modifier = Modifier
                    .width(42.dp)
                    .height(20.dp)
            ) {
                val barW = size.width / (bars.size * 1.65f)
                val gap = barW * 0.65f
                bars.forEachIndexed { idx, value ->
                    val bh = size.height * value
                    val x = idx * (barW + gap)
                    drawRoundRect(
                        color = Color.White,
                        topLeft = Offset(x, (size.height - bh) / 2f),
                        size = Size(barW, bh),
                        cornerRadius = CornerRadius(barW / 2f, barW / 2f)
                    )
                }
            }
        }

        Text(
            text = label,
            color = Color.White,
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )

        if (!isError) {
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .background(Color.Black.copy(alpha = 0.28f))
                    .padding(horizontal = 6.dp, vertical = 2.dp)
            ) {
                Text(
                    text = "${"%.0f".format(effectiveRms)} dBFS",
                    color = Color.White,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.SemiBold,
                    style = TextStyle(fontFeatureSettings = "tnum")
                )
            }
        }
    }
}
