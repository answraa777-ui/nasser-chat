package com.nasser.chat.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.PhotoCamera
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nasser.chat.data.local.AppSettings
import com.nasser.chat.data.local.ChannelEntity
import com.nasser.chat.data.local.StatusEntity
import com.nasser.chat.ui.components.ChatAvatar
import com.nasser.chat.ui.theme.LocalNasserColors
import com.nasser.chat.ui.theme.parseHexColor
import com.nasser.chat.util.TimeFormatters

private val StatusBgColors = listOf(
    "#4C1D95",
    "#701A75",
    "#1E1B4B",
    "#0F766E",
    "#9D174D",
    "#312E81",
)

@Composable
fun UpdatesTab(
    settings: AppSettings,
    statuses: List<StatusEntity>,
    channels: List<ChannelEntity>,
    onAddTextStatus: (String, String) -> Unit,
    onAddImageStatus: () -> Unit,
    onViewStatus: (List<StatusEntity>, Int) -> Unit,
    onToggleChannelFollow: (ChannelEntity) -> Unit,
) {
    val colors = LocalNasserColors.current
    var showCreateTextStatus by remember { mutableStateOf(false) }
    var statusText by remember { mutableStateOf("") }
    var bgIdx by remember { mutableIntStateOf(0) }

    val myStatuses = remember(statuses) { statuses.filter { it.isMine } }
    val recentStatuses = remember(statuses) { statuses.filter { !it.isMine && !it.isViewed } }
    val viewedStatuses = remember(statuses) { statuses.filter { !it.isMine && it.isViewed } }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.background),
        contentPadding = PaddingValues(bottom = 96.dp),
    ) {
        item(key = "header_status") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "الحالة",
                    color = colors.textPrimary,
                    fontWeight = FontWeight.Bold,
                    fontSize = 18.sp,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    IconButton(onClick = { showCreateTextStatus = true }) {
                        Icon(Icons.Rounded.Edit, contentDescription = "حالة نصية", tint = colors.accentLight)
                    }
                    IconButton(onClick = onAddImageStatus) {
                        Icon(Icons.Rounded.PhotoCamera, contentDescription = "حالة صورة", tint = colors.accentLight)
                    }
                }
            }
        }

        // My status row
        item(key = "my_status") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable {
                        if (myStatuses.isNotEmpty()) {
                            onViewStatus(myStatuses, 0)
                        } else {
                            showCreateTextStatus = true
                        }
                    }
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(contentAlignment = Alignment.BottomStart) {
                    ChatAvatar(
                        name = settings.userName,
                        avatarColorHex = settings.userAvatarColor,
                        size = 54.dp,
                        statusCount = myStatuses.size,
                        hasUnseenStatus = false,
                    )
                    if (myStatuses.isEmpty()) {
                        Box(
                            modifier = Modifier
                                .size(22.dp)
                                .clip(CircleShape)
                                .background(colors.accent)
                                .border(2.dp, colors.background, CircleShape),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(Icons.Rounded.Add, null, tint = Color.White, modifier = Modifier.size(14.dp))
                        }
                    }
                }
                Spacer(Modifier.width(14.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "حالتي",
                        color = colors.textPrimary,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 16.sp,
                    )
                    Text(
                        text = if (myStatuses.isNotEmpty())
                            "آخر تحديث ${TimeFormatters.formatMessageTime(myStatuses.first().createdAt)}"
                        else "انقر لإضافة حالة نصية أو مصورة",
                        color = colors.textSecondary,
                        fontSize = 13.5.sp,
                    )
                }
            }
        }

        if (recentStatuses.isNotEmpty()) {
            item(key = "recent_title") {
                Text(
                    text = "التحديثات الأخيرة",
                    color = colors.textSecondary,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                )
            }
            items(recentStatuses.size, key = { recentStatuses[it].id }) { idx ->
                val st = recentStatuses[idx]
                StatusRow(status = st) {
                    onViewStatus(recentStatuses, idx)
                }
            }
        }

        if (viewedStatuses.isNotEmpty()) {
            item(key = "viewed_title") {
                Text(
                    text = "التحديثات التي تمت مشاهدتها",
                    color = colors.textSecondary,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                )
            }
            items(viewedStatuses.size, key = { viewedStatuses[it].id }) { idx ->
                val st = viewedStatuses[idx]
                StatusRow(status = st) {
                    onViewStatus(viewedStatuses, idx)
                }
            }
        }

        item(key = "channels_divider") {
            HorizontalDivider(color = colors.divider, modifier = Modifier.padding(vertical = 12.dp))
            Text(
                text = "القنوات",
                color = colors.textPrimary,
                fontWeight = FontWeight.Bold,
                fontSize = 18.sp,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
            )
        }

        items(channels, key = { it.id }) { channel ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                ChatAvatar(name = channel.name, avatarColorHex = channel.avatarColor, size = 48.dp)
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = channel.name,
                        color = colors.textPrimary,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 15.sp,
                    )
                    Text(
                        text = channel.lastUpdate,
                        color = colors.textSecondary,
                        fontSize = 13.sp,
                        maxLines = 1,
                    )
                    Text(
                        text = channel.followersLabel,
                        color = colors.textMuted,
                        fontSize = 11.5.sp,
                    )
                }
                Spacer(Modifier.width(8.dp))
                FilledTonalButton(
                    onClick = { onToggleChannelFollow(channel) },
                    colors = ButtonDefaults.filledTonalButtonColors(
                        containerColor = if (channel.isFollowing) colors.surfaceCard else colors.accentSoft,
                        contentColor = colors.accentLight,
                    ),
                ) {
                    Text(if (channel.isFollowing) "متابع" else "متابعة", fontSize = 12.5.sp)
                }
            }
        }
    }

    if (showCreateTextStatus) {
        val currentBg = StatusBgColors[bgIdx % StatusBgColors.size]
        AlertDialog(
            onDismissRequest = { showCreateTextStatus = false },
            containerColor = colors.topBar,
            title = { Text("كتابة حالة جديدة", color = colors.textPrimary) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(160.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .background(parseHexColor(currentBg))
                            .padding(16.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        TextField(
                            value = statusText,
                            onValueChange = { statusText = it },
                            placeholder = { Text("اكتب حالتك هنا...", color = Color.White.copy(alpha = 0.7f)) },
                            colors = TextFieldDefaults.colors(
                                focusedContainerColor = Color.Transparent,
                                unfocusedContainerColor = Color.Transparent,
                                focusedTextColor = Color.White,
                                unfocusedTextColor = Color.White,
                                focusedIndicatorColor = Color.Transparent,
                                unfocusedIndicatorColor = Color.Transparent,
                            ),
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("لون الخلفية", color = colors.textSecondary, fontSize = 13.sp)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            StatusBgColors.forEachIndexed { idx, hex ->
                                Box(
                                    modifier = Modifier
                                        .size(26.dp)
                                        .clip(CircleShape)
                                        .background(parseHexColor(hex))
                                        .border(
                                            width = if (idx == bgIdx) 2.5.dp else 0.dp,
                                            color = Color.White,
                                            shape = CircleShape,
                                        )
                                        .clickable { bgIdx = idx }
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (statusText.isNotBlank()) {
                            onAddTextStatus(statusText, currentBg)
                            statusText = ""
                            showCreateTextStatus = false
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = colors.accent),
                ) {
                    Text("نشر", color = Color.White)
                }
            },
            dismissButton = {
                TextButton(onClick = { showCreateTextStatus = false }) {
                    Text("إلغاء", color = colors.textSecondary)
                }
            },
        )
    }
}

@Composable
private fun StatusRow(status: StatusEntity, onClick: () -> Unit) {
    val colors = LocalNasserColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ChatAvatar(
            name = status.ownerName,
            avatarColorHex = status.avatarColor,
            size = 54.dp,
            statusCount = 1,
            hasUnseenStatus = !status.isViewed,
        )
        Spacer(Modifier.width(14.dp))
        Column {
            Text(
                text = status.ownerName,
                color = colors.textPrimary,
                fontWeight = FontWeight.SemiBold,
                fontSize = 15.5.sp,
            )
            Text(
                text = TimeFormatters.formatMessageTime(status.createdAt),
                color = colors.textSecondary,
                fontSize = 13.sp,
            )
        }
    }
}
