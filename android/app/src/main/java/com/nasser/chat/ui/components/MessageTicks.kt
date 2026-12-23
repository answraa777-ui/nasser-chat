package com.nasser.chat.ui.components

import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Done
import androidx.compose.material.icons.rounded.DoneAll
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.nasser.chat.data.local.MessageStatus
import com.nasser.chat.ui.theme.LocalNasserColors

@Composable
fun MessageStatusTicks(
    status: String,
    modifier: Modifier = Modifier,
    size: Dp = 15.dp,
    tintOverride: Color? = null,
) {
    val colors = LocalNasserColors.current
    val parsed = runCatching { MessageStatus.valueOf(status) }.getOrDefault(MessageStatus.SENT)

    val (icon, tint) = when (parsed) {
        MessageStatus.PENDING -> Icons.Rounded.Schedule to (tintOverride ?: colors.textMuted)
        MessageStatus.SENT -> Icons.Rounded.Done to (tintOverride ?: colors.sentTick)
        MessageStatus.DELIVERED -> Icons.Rounded.DoneAll to (tintOverride ?: colors.sentTick)
        MessageStatus.READ -> Icons.Rounded.DoneAll to colors.readTick
    }

    Icon(
        imageVector = icon,
        contentDescription = null,
        tint = tint,
        modifier = modifier.size(size),
    )
}
