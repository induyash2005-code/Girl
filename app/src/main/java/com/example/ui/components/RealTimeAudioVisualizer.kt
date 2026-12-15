package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.dsp.AudioVisualizerBuffer
import com.example.ui.theme.ActiveEmerald
import com.example.ui.theme.BorderSubtle
import com.example.ui.theme.CrimsonDeep
import com.example.ui.theme.CrimsonRed
import com.example.ui.theme.GoldAccent
import com.example.ui.theme.GoldAmber
import com.example.ui.theme.OledBlack
import com.example.ui.theme.SurfaceCard
import com.example.ui.theme.SurfaceElevated
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import kotlinx.coroutines.isActive
import java.util.Locale

enum class VisualizerMode(val label: String) {
    HYBRID("HYBRID"),
    WAVE("WAVE"),
    SPECTRUM("FFT")
}

@Composable
fun RealTimeAudioVisualizer(
    visualizerBuffer: AudioVisualizerBuffer,
    isLiveAudio: Boolean,
    sampleRateHz: Int,
    pitchRatio: Float,
    modifier: Modifier = Modifier
) {
    var mode by remember { mutableStateOf(VisualizerMode.HYBRID) }
    var frameTick by remember { mutableLongStateOf(0L) }

    // VSync-locked frame loop: samples the lock-free ring buffer without allocations or parent recomposition
    LaunchedEffect(isLiveAudio) {
        if (isLiveAudio) {
            while (isActive) {
                withFrameNanos { nanos ->
                    visualizerBuffer.sampleForFrame()
                    frameTick = nanos
                }
            }
        } else {
            // Drain smoothly down to rest state so bars settle naturally when stopped
            repeat(30) {
                if (!isActive) return@LaunchedEffect
                withFrameNanos { nanos ->
                    visualizerBuffer.sampleForFrame()
                    frameTick = nanos
                }
            }
        }
    }

    val wavePath = remember { Path() }
    val waveFillPath = remember { Path() }

    val spectrumBrush = remember {
        Brush.verticalGradient(
            colors = listOf(
                GoldAccent,
                CrimsonRed,
                CrimsonDeep
            )
        )
    }

    val waveStrokeBrush = remember {
        Brush.horizontalGradient(
            colors = listOf(
                CrimsonRed,
                GoldAccent,
                CrimsonRed
            )
        )
    }

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .testTag("realtime_visualizer_card"),
        shape = RoundedCornerShape(22.dp),
        color = SurfaceCard,
        border = BorderStroke(
            width = 1.dp,
            brush = Brush.linearGradient(
                colors = if (isLiveAudio) {
                    listOf(CrimsonRed.copy(alpha = 0.75f), GoldAccent.copy(alpha = 0.65f))
                } else {
                    listOf(BorderSubtle, BorderSubtle)
                }
            )
        )
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            Color(0xFF140709),
                            OledBlack
                        )
                    )
                )
                .padding(14.dp)
        ) {
            // Top Telemetry Header Row
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(9.dp)
                            .clip(CircleShape)
                            .background(if (isLiveAudio) CrimsonRed else TextMuted)
                    )
                    Text(
                        text = if (isLiveAudio) "LIVE PCM STREAM" else "PCM MONITOR STANDBY",
                        style = MaterialTheme.typography.labelMedium,
                        color = if (isLiveAudio) GoldAccent else TextSecondary,
                        fontWeight = FontWeight.Bold
                    )
                }

                // Mode Switcher Pills
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .background(SurfaceElevated)
                        .border(1.dp, BorderSubtle, RoundedCornerShape(10.dp))
                        .padding(2.dp),
                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    VisualizerMode.entries.forEach { item ->
                        val selected = mode == item
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .background(
                                    if (selected) CrimsonRed.copy(alpha = 0.24f) else Color.Transparent
                                )
                                .clickable { mode = item }
                                .padding(horizontal = 8.dp, vertical = 4.dp)
                                .testTag("vis_mode_${item.name.lowercase()}"),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = item.label,
                                style = MaterialTheme.typography.labelSmall,
                                color = if (selected) GoldAccent else TextMuted,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // High-FPS Custom Canvas Viewport
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(168.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(OledBlack)
                    .border(1.dp, BorderSubtle.copy(alpha = 0.7f), RoundedCornerShape(16.dp))
            ) {
                Canvas(
                    modifier = Modifier
                        .fillMaxSize()
                        .testTag("pcm_visualizer_canvas")
                ) {
                    // Bind draw invalidation directly to VSync frameTick without triggering recomposition
                    @Suppress("UNUSED_VARIABLE")
                    val tick = frameTick

                    val w = size.width
                    val h = size.height
                    val centerY = h * 0.5f

                    // Subtle horizontal & vertical studio grid lines
                    val gridColor = Color(0xFF1A1A22)
                    drawLine(
                        color = gridColor,
                        start = Offset(0f, centerY),
                        end = Offset(w, centerY),
                        strokeWidth = 1.dp.toPx()
                    )
                    drawLine(
                        color = gridColor.copy(alpha = 0.6f),
                        start = Offset(0f, h * 0.25f),
                        end = Offset(w, h * 0.25f),
                        strokeWidth = 0.75.dp.toPx()
                    )
                    drawLine(
                        color = gridColor.copy(alpha = 0.6f),
                        start = Offset(0f, h * 0.75f),
                        end = Offset(w, h * 0.75f),
                        strokeWidth = 0.75.dp.toPx()
                    )

                    // 1. Frequency Spectrum Layer (Crimson -> Gold gradient bars + Gold peak caps)
                    if (mode == VisualizerMode.HYBRID || mode == VisualizerMode.SPECTRUM) {
                        val spectrum = visualizerBuffer.spectrumOut
                        val peaks = visualizerBuffer.peakHoldOut
                        val bins = spectrum.size
                        val slotW = w / bins.toFloat()
                        val barW = (slotW * 0.62f).coerceAtLeast(2f)
                        val gapOffset = (slotW - barW) * 0.5f
                        val maxBarHeight = if (mode == VisualizerMode.SPECTRUM) h * 0.86f else h * 0.72f
                        val baseAlpha = if (mode == VisualizerMode.SPECTRUM) 0.95f else 0.55f

                        for (b in 0 until bins) {
                            val mag = spectrum[b].coerceIn(0f, 1f)
                            val barH = (mag * maxBarHeight).coerceAtLeast(2.dp.toPx())
                            val x = b * slotW + gapOffset
                            val topY = h - barH

                            // Crimson glow bloom behind energetic vocal formants
                            if (mag > 0.15f) {
                                drawRoundRect(
                                    color = CrimsonRed.copy(alpha = (mag * 0.22f) * baseAlpha),
                                    topLeft = Offset(x - 2.dp.toPx(), topY - 4.dp.toPx()),
                                    size = Size(barW + 4.dp.toPx(), barH + 4.dp.toPx()),
                                    cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx())
                                )
                            }

                            // Main gradient spectrum bar
                            drawRoundRect(
                                brush = spectrumBrush,
                                alpha = baseAlpha,
                                topLeft = Offset(x, topY),
                                size = Size(barW, barH),
                                cornerRadius = CornerRadius(3.dp.toPx(), 3.dp.toPx())
                            )

                            // Gold peak hold cap
                            val peakVal = peaks[b].coerceIn(0f, 1f)
                            if (peakVal > 0.04f) {
                                val peakY = (h - peakVal * maxBarHeight - 3.dp.toPx()).coerceAtLeast(2.dp.toPx())
                                drawRoundRect(
                                    color = GoldAccent.copy(alpha = if (mode == VisualizerMode.SPECTRUM) 0.95f else 0.75f),
                                    topLeft = Offset(x, peakY),
                                    size = Size(barW, 2.dp.toPx()),
                                    cornerRadius = CornerRadius(1.dp.toPx(), 1.dp.toPx())
                                )
                            }
                        }
                    }

                    // 2. Smooth Glowing PCM Waveform Layer (Crimson halo + Gold/Crimson core)
                    if (mode == VisualizerMode.HYBRID || mode == VisualizerMode.WAVE) {
                        val wave = visualizerBuffer.waveformOut
                        val count = wave.size
                        if (count > 1) {
                            wavePath.reset()
                            waveFillPath.reset()

                            val stepX = w / (count - 1).toFloat()
                            val waveCenterY = if (mode == VisualizerMode.HYBRID) h * 0.44f else centerY
                            val amplitudeScale = if (mode == VisualizerMode.HYBRID) h * 0.36f else h * 0.42f

                            val firstY = waveCenterY - wave[0] * amplitudeScale
                            wavePath.moveTo(0f, firstY)
                            waveFillPath.moveTo(0f, waveCenterY)
                            waveFillPath.lineTo(0f, firstY)

                            var prevX = 0f
                            var prevY = firstY
                            for (i in 1 until count) {
                                val x = i * stepX
                                val y = waveCenterY - wave[i] * amplitudeScale
                                val midX = (prevX + x) * 0.5f
                                val midY = (prevY + y) * 0.5f
                                wavePath.quadraticTo(prevX, prevY, midX, midY)
                                waveFillPath.quadraticTo(prevX, prevY, midX, midY)
                                prevX = x
                                prevY = y
                            }
                            wavePath.lineTo(w, prevY)
                            waveFillPath.lineTo(w, prevY)
                            waveFillPath.lineTo(w, waveCenterY)
                            waveFillPath.close()

                            // Subtle translucent crimson fill under waveform
                            drawPath(
                                path = waveFillPath,
                                brush = Brush.verticalGradient(
                                    colors = listOf(
                                        CrimsonRed.copy(alpha = 0.20f),
                                        Color.Transparent
                                    ),
                                    startY = waveCenterY - amplitudeScale,
                                    endY = waveCenterY + amplitudeScale
                                )
                            )

                            // Outer glowing Crimson aura
                            drawPath(
                                path = wavePath,
                                color = CrimsonRed.copy(alpha = 0.28f),
                                style = Stroke(
                                    width = 9.dp.toPx(),
                                    cap = StrokeCap.Round,
                                    join = StrokeJoin.Round
                                )
                            )

                            // Mid Crimson-Gold bloom
                            drawPath(
                                path = wavePath,
                                color = GoldAmber.copy(alpha = 0.35f),
                                style = Stroke(
                                    width = 4.5.dp.toPx(),
                                    cap = StrokeCap.Round,
                                    join = StrokeJoin.Round
                                )
                            )

                            // Crisp core waveform trace
                            drawPath(
                                path = wavePath,
                                brush = waveStrokeBrush,
                                style = Stroke(
                                    width = 2.dp.toPx(),
                                    cap = StrokeCap.Round,
                                    join = StrokeJoin.Round
                                )
                            )
                        }
                    }
                }

                // Bottom-Left Spectrum Axis Label
                Text(
                    text = "85Hz ── 2.6kHz (+6dB) ── 9kHz",
                    style = MaterialTheme.typography.labelSmall,
                    color = TextMuted.copy(alpha = 0.85f),
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(horizontal = 10.dp, vertical = 6.dp)
                )

                // Top-Right Live Peak dBFS Readout
                val peakDb = visualizerBuffer.currentPeakDb
                val peakText = String.format(Locale.US, "%+.0f dBFS", peakDb)
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(8.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(OledBlack.copy(alpha = 0.72f))
                        .border(1.dp, BorderSubtle, RoundedCornerShape(8.dp))
                        .padding(horizontal = 8.dp, vertical = 3.dp)
                ) {
                    Text(
                        text = if (isLiveAudio) "$peakText · ${sampleRateHz / 1000}kHz" else "SILENT",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (isLiveAudio && peakDb > -24f) GoldAccent else TextSecondary
                    )
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            // Footer Telemetry Strip
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = String.format(Locale.US, "PITCH: %.2fx", pitchRatio),
                    style = MaterialTheme.typography.labelSmall,
                    color = TextPrimary
                )
                Text(
                    text = "WINDOW: HANN OLA 26ms",
                    style = MaterialTheme.typography.labelSmall,
                    color = TextMuted
                )
                Text(
                    text = if (isLiveAudio) "60FPS VSYNC" else "READY",
                    style = MaterialTheme.typography.labelSmall,
                    color = if (isLiveAudio) ActiveEmerald else GoldAccent
                )
            }
        }
    }
}
