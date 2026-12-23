package com.nasser.chat.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import com.nasser.chat.ui.theme.LocalNasserColors
import com.nasser.chat.ui.theme.WallpaperPreset
import kotlin.math.cos
import kotlin.math.sin

@Composable
fun WhatsAppWallpaperBackground(
    presetId: String,
    modifier: Modifier = Modifier,
) {
    val colors = LocalNasserColors.current
    val preset = WallpaperPreset.fromId(presetId)
    val bgColor = if (colors.isDark) preset.darkBg else preset.lightBg
    val patternColor = (if (colors.isDark) preset.darkPattern else preset.lightPattern)
        .copy(alpha = if (colors.isDark) 0.08f else 0.09f)

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(bgColor)
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val step = 64.dp.toPx()
            val stroke = Stroke(width = 1.4.dp.toPx())
            val cols = (size.width / step).toInt() + 2
            val rows = (size.height / step).toInt() + 2

            for (row in 0..rows) {
                for (col in 0..cols) {
                    val cx = col * step + if (row % 2 == 1) step * 0.5f else 0f
                    val cy = row * step
                    when ((row * 3 + col) % 5) {
                        0 -> {
                            // Mini chat bubble
                            drawRoundRect(
                                color = patternColor,
                                topLeft = Offset(cx - 10f, cy - 8f),
                                size = Size(22f, 16f),
                                cornerRadius = CornerRadius(6f, 6f),
                                style = stroke,
                            )
                        }
                        1 -> {
                            // Star sparkle
                            val r = 9f
                            val path = Path().apply {
                                moveTo(cx, cy - r)
                                lineTo(cx + r * 0.3f, cy - r * 0.3f)
                                lineTo(cx + r, cy)
                                lineTo(cx + r * 0.3f, cy + r * 0.3f)
                                lineTo(cx, cy + r)
                                lineTo(cx - r * 0.3f, cy + r * 0.3f)
                                lineTo(cx - r, cy)
                                lineTo(cx - r * 0.3f, cy - r * 0.3f)
                                close()
                            }
                            drawPath(path, color = patternColor, style = stroke)
                        }
                        2 -> {
                            // Double ring circle
                            drawCircle(
                                color = patternColor,
                                radius = 8f,
                                center = Offset(cx, cy),
                                style = stroke,
                            )
                        }
                        3 -> {
                            // Mini crescent / wave
                            drawArc(
                                color = patternColor,
                                startAngle = 30f,
                                sweepAngle = 210f,
                                useCenter = false,
                                topLeft = Offset(cx - 9f, cy - 9f),
                                size = Size(18f, 18f),
                                style = stroke,
                            )
                        }
                        else -> {
                            // Tiny diamond
                            val d = 8f
                            val path = Path().apply {
                                moveTo(cx, cy - d)
                                lineTo(cx + d, cy)
                                lineTo(cx, cy + d)
                                lineTo(cx - d, cy)
                                close()
                            }
                            drawPath(path, color = patternColor, style = stroke)
                        }
                    }
                }
            }
        }
    }
}
