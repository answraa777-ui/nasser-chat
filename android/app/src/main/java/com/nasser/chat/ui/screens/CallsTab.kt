package com.nasser.chat.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.CallMade
import androidx.compose.material.icons.automirrored.rounded.CallReceived
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nasser.chat.data.local.*
import com.nasser.chat.ui.components.ChatAvatar
import com.nasser.chat.ui.theme.LocalNasserColors
import com.nasser.chat.util.TimeFormatters

@Composable
fun CallsTab(
    calls: List<CallEntity>,
    chats: List<ChatEntity>,
    onStartCall: (ChatEntity, CallType) -> Unit,
) {
    val colors = LocalNasserColors.current
    val favoriteContacts = chats.filter { !it.isGroup }.take(5)

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.background),
        contentPadding = PaddingValues(bottom = 96.dp),
    ) {
        if (favoriteContacts.isNotEmpty()) {
            item(key = "fav_calls_header") {
                Text(
                    text = "اتصال سريع بالمفضلة",
                    color = colors.textPrimary,
                    fontWeight = FontWeight.Bold,
                    fontSize = 15.sp,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                )
            }
            items(favoriteContacts, key = { "fav_${it.id}" }) { contact ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    ChatAvatar(
                        name = contact.name,
                        avatarColorHex = contact.avatarColor,
                        size = 44.dp,
                        isOnline = contact.isOnline,
                    )
                    Spacer(Modifier.width(12.dp))
                    Text(
                        text = contact.name,
                        color = colors.textPrimary,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 15.sp,
                        modifier = Modifier.weight(1f),
                    )
                    IconButton(onClick = { onStartCall(contact, CallType.VOICE) }) {
                        Icon(Icons.Rounded.Call, contentDescription = "اتصال صوتي", tint = colors.accentLight)
                    }
                    IconButton(onClick = { onStartCall(contact, CallType.VIDEO) }) {
                        Icon(Icons.Rounded.Videocam, contentDescription = "مكالمة فيديو", tint = colors.accentLight)
                    }
                }
            }
            item(key = "calls_sep") {
                HorizontalDivider(color = colors.divider, modifier = Modifier.padding(vertical = 8.dp))
            }
        }

        item(key = "recent_calls_header") {
            Text(
                text = "المكالمات الأخيرة",
                color = colors.textPrimary,
                fontWeight = FontWeight.Bold,
                fontSize = 15.sp,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
            )
        }

        if (calls.isEmpty()) {
            item(key = "no_calls") {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(40.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text("لا يوجد سجل مكالمات بعد", color = colors.textSecondary)
                }
            }
        }

        items(calls, key = { it.id }) { call ->
            val isMissed = call.direction == CallDirection.MISSED.name
            val isVideo = call.callType == CallType.VIDEO.name
            val targetChat = chats.firstOrNull { it.id == call.contactId }
                ?: ChatEntity(
                    id = call.contactId,
                    name = call.contactName,
                    avatarColor = call.avatarColor,
                )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable {
                        onStartCall(targetChat, if (isVideo) CallType.VIDEO else CallType.VOICE)
                    }
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                ChatAvatar(name = call.contactName, avatarColorHex = call.avatarColor, size = 48.dp)
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = call.contactName,
                        color = if (isMissed) colors.missedCall else colors.textPrimary,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 15.5.sp,
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = when (call.direction) {
                                CallDirection.OUTGOING.name -> Icons.AutoMirrored.Rounded.CallMade
                                else -> Icons.AutoMirrored.Rounded.CallReceived
                            },
                            contentDescription = null,
                            tint = if (isMissed) colors.missedCall else colors.onlineDot,
                            modifier = Modifier.size(15.dp),
                        )
                        Spacer(Modifier.width(5.dp))
                        val dur = if (call.durationSec > 0) " • ${TimeFormatters.formatDuration(call.durationSec)}" else ""
                        Text(
                            text = "${TimeFormatters.formatChatListTime(call.timestamp)}$dur",
                            color = colors.textSecondary,
                            fontSize = 13.sp,
                        )
                    }
                }
                IconButton(
                    onClick = {
                        onStartCall(targetChat, if (isVideo) CallType.VIDEO else CallType.VOICE)
                    }
                ) {
                    Icon(
                        imageVector = if (isVideo) Icons.Rounded.Videocam else Icons.Rounded.Call,
                        contentDescription = "إعادة الاتصال",
                        tint = colors.accentLight,
                    )
                }
            }
        }
    }
}
