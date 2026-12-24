package com.nasser.chat.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nasser.chat.data.local.ChatEntity
import com.nasser.chat.ui.components.AuroraBackground
import com.nasser.chat.ui.components.ChatAvatar
import com.nasser.chat.ui.components.glassHeader
import com.nasser.chat.ui.theme.LocalNasserColors
import com.nasser.chat.util.TimeFormatters

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LockedChatsScreen(
    lockedChats: List<ChatEntity>,
    onBack: () -> Unit,
    onOpenChat: (ChatEntity) -> Unit,
    onUnlockChat: (ChatEntity) -> Unit,
) {
    val colors = LocalNasserColors.current

    Box(modifier = Modifier.fillMaxSize()) {
        AuroraBackground()
        Scaffold(
            containerColor = Color.Transparent,
            topBar = {
                TopAppBar(
                    modifier = Modifier.glassHeader(colors),
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = Color.Transparent,
                        titleContentColor = colors.topBarContent,
                    ),
                    navigationIcon = {
                        IconButton(onClick = onBack) {
                            Icon(Icons.AutoMirrored.Rounded.ArrowBack, null, tint = colors.topBarContent)
                        }
                    },
                    title = { Text("الدردشات المقفلة", fontWeight = FontWeight.Bold) },
                )
            },
        ) { innerPadding ->
            if (lockedChats.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                        .padding(32.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(Icons.Rounded.Shield, null, tint = colors.accentLight, modifier = Modifier.size(56.dp))
                        Spacer(Modifier.height(12.dp))
                        Text("لا توجد محادثات مقفلة حالياً", color = colors.textPrimary, fontWeight = FontWeight.Bold)
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = "اضغط مطولاً على أي محادثة واختر «قفل المحادثة» لإخفائها هنا",
                            color = colors.textSecondary,
                            fontSize = 13.sp,
                        )
                    }
                }
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding),
                ) {
                    items(lockedChats, key = { it.id }) { chat ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onOpenChat(chat) }
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            ChatAvatar(name = chat.name, avatarColorHex = chat.avatarColor, size = 50.dp, isGroup = chat.isGroup)
                            Spacer(Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(chat.name, color = colors.textPrimary, fontWeight = FontWeight.SemiBold, fontSize = 16.sp)
                                Text(chat.lastMessageText, color = colors.textSecondary, fontSize = 13.sp, maxLines = 1)
                            }
                            Column(horizontalAlignment = Alignment.End) {
                                Text(TimeFormatters.formatChatListTime(chat.lastMessageTimestamp), color = colors.textMuted, fontSize = 11.sp)
                                IconButton(onClick = { onUnlockChat(chat) }) {
                                    Icon(Icons.Rounded.LockOpen, contentDescription = "إلغاء القفل", tint = colors.accentLight)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
