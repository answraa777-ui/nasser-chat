package com.nasser.chat.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.GroupAdd
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nasser.chat.data.local.ChatEntity
import com.nasser.chat.ui.components.ChatAvatar
import com.nasser.chat.ui.theme.LocalNasserColors
import com.nasser.chat.util.TimeFormatters

@Composable
fun CommunitiesTab(
    chats: List<ChatEntity>,
    onOpenGroup: (ChatEntity) -> Unit,
    onCreateGroup: () -> Unit,
) {
    val colors = LocalNasserColors.current

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.background),
        contentPadding = PaddingValues(bottom = 96.dp),
    ) {
        item(key = "new_community") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onCreateGroup)
                    .padding(16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier
                        .size(52.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(colors.accent),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(Icons.Rounded.GroupAdd, null, tint = Color.White, modifier = Modifier.size(26.dp))
                }
                Spacer(Modifier.width(14.dp))
                Column {
                    Text(
                        text = "إنشاء مجتمع أو مجموعة جديدة",
                        color = colors.textPrimary,
                        fontWeight = FontWeight.Bold,
                        fontSize = 16.sp,
                    )
                    Text(
                        text = "اجمع العائلة أو الأصدقاء أو فريق العمل في مكان واحد",
                        color = colors.textSecondary,
                        fontSize = 13.sp,
                    )
                }
            }
            HorizontalDivider(color = colors.divider)
        }

        item(key = "groups_header") {
            Text(
                text = "مجموعاتك ومجتمعاتك",
                color = colors.textSecondary,
                fontWeight = FontWeight.SemiBold,
                fontSize = 13.5.sp,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
            )
        }

        if (chats.isEmpty()) {
            item(key = "empty_groups") {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(40.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(Icons.Rounded.Groups, null, tint = colors.textMuted, modifier = Modifier.size(48.dp))
                        Spacer(Modifier.height(8.dp))
                        Text("لا توجد مجموعات حالياً", color = colors.textSecondary)
                    }
                }
            }
        }

        items(chats, key = { it.id }) { group ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onOpenGroup(group) }
                    .padding(horizontal = 16.dp, vertical = 11.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                ChatAvatar(
                    name = group.name,
                    avatarColorHex = group.avatarColor,
                    size = 52.dp,
                    isGroup = true,
                )
                Spacer(Modifier.width(14.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = group.name,
                        color = colors.textPrimary,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 16.sp,
                    )
                    Text(
                        text = group.lastMessageText.ifBlank { "${group.participantCount} مشاركين" },
                        color = colors.textSecondary,
                        fontSize = 13.5.sp,
                        maxLines = 1,
                    )
                }
                Text(
                    text = TimeFormatters.formatChatListTime(group.lastMessageTimestamp),
                    color = colors.textMuted,
                    fontSize = 12.sp,
                )
            }
        }
    }
}
