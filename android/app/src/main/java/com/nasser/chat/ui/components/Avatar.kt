package com.nasser.chat.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nasser.chat.ui.theme.LocalNasserColors
import com.nasser.chat.ui.theme.parseHexColor

@Composable
fun ChatAvatar(
    name: String,
    avatarColorHex: String,
    modifier: Modifier = Modifier,
    size: Dp = 50.dp,
    isGroup: Boolean = false,
    isOnline: Boolean = false,
    statusCount: Int = 0,
    hasUnseenStatus: Boolean = false,
) {
    val colors = LocalNasserColors.current
    val baseColor = parseHexColor(avatarColorHex, colors.accent)
    val initials = name.trim()
        .split(" ")
        .filter { it.isNotBlank() }
        .take(2)
        .mapNotNull { it.firstOrNull()?.toString() }
        .joinToString("")
        .ifBlank { "ن" }

    Box(
        modifier = modifier.size(size),
        contentAlignment = Alignment.Center,
    ) {
        if (statusCount > 0) {
            val ringColor = if (hasUnseenStatus) colors.accentLight else colors.textMuted.copy(alpha = 0.45f)
            Canvas(modifier = Modifier.size(size)) {
                val stroke = 2.6.dp.toPx()
                val gap = if (statusCount > 1) 8f else 0f
                val sweep = (360f - gap * statusCount) / statusCount
                for (i in 0 until statusCount) {
                    drawArc(
                        color = ringColor,
                        startAngle = -90f + i * (sweep + gap),
                        sweepAngle = sweep,
                        useCenter = false,
                        style = Stroke(width = stroke, cap = StrokeCap.Round),
                    )
                }
            }
        }

        val innerSize = if (statusCount > 0) size - 8.dp else size
        Box(
            modifier = Modifier
                .size(innerSize)
                .clip(CircleShape)
                .background(
                    Brush.linearGradient(
                        listOf(
                            baseColor,
                            baseColor.copy(alpha = 0.72f),
                        )
                    )
                ),
            contentAlignment = Alignment.Center,
        ) {
            if (isGroup) {
                Icon(
                    imageVector = Icons.Rounded.Groups,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(innerSize * 0.52f),
                )
            } else {
                Text(
                    text = initials,
                    color = Color.White,
                    fontWeight = FontWeight.Bold,
                    fontSize = (innerSize.value * 0.36f).sp,
                )
            }
        }

        if (isOnline && !isGroup) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .offset(x = 2.dp, y = (-2).dp)
                    .size(13.dp)
                    .clip(CircleShape)
                    .background(colors.onlineDot)
                    .border(2.dp, colors.background, CircleShape),
            )
        }
    }
}
