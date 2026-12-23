package com.nasser.chat.ui.screens

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nasser.chat.data.local.ChatEntity
import com.nasser.chat.data.local.MessageType
import com.nasser.chat.ui.components.ChatAvatar
import com.nasser.chat.ui.components.MessageStatusTicks
import com.nasser.chat.ui.theme.LocalNasserColors
import com.nasser.chat.util.TimeFormatters

enum class ChatFilter(val labelAr: String) {
    ALL("الكل"),
    UNREAD("غير مقروءة"),
    FAVORITES("المفضلة"),
    GROUPS("المجموعات"),
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChatsTab(
    chats: List<ChatEntity>,
    typingChats: Map<String, String>,
    searchQuery: String,
    onSearchQueryChange: (String) -> Unit,
    onChatClick: (ChatEntity) -> Unit,
    onOpenLockedVault: () -> Unit,
    onPinToggle: (ChatEntity) -> Unit,
    onMuteToggle: (ChatEntity) -> Unit,
    onArchiveToggle: (ChatEntity) -> Unit,
    onLockToggle: (ChatEntity) -> Unit,
    onFavoriteToggle: (ChatEntity) -> Unit,
    onDeleteChat: (ChatEntity) -> Unit,
) {
    val colors = LocalNasserColors.current
    var selectedFilter by remember { mutableStateOf(ChatFilter.ALL) }
    var showArchivedView by remember { mutableStateOf(false) }
    var actionTargetChat by remember { mutableStateOf<ChatEntity?>(null) }

    val lockedCount = remember(chats) { chats.count { it.isLocked } }
    val archivedCount = remember(chats) { chats.count { it.isArchived && !it.isLocked } }

    val filteredChats = remember(chats, selectedFilter, showArchivedView, searchQuery) {
        val base = chats.filter { !it.isLocked }
            .filter { if (showArchivedView) it.isArchived else !it.isArchived }
        val byChip = when (selectedFilter) {
            ChatFilter.ALL -> base
            ChatFilter.UNREAD -> base.filter { it.unreadCount > 0 }
            ChatFilter.FAVORITES -> base.filter { it.isFavorite }
            ChatFilter.GROUPS -> base.filter { it.isGroup }
        }
        val q = searchQuery.trim().lowercase()
        if (q.isEmpty()) byChip
        else byChip.filter {
            it.name.lowercase().contains(q) || it.lastMessageText.lowercase().contains(q)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.background)
    ) {
        // WhatsApp style search bar
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 8.dp)
        ) {
            OutlinedTextField(
                value = searchQuery,
                onValueChange = onSearchQueryChange,
                placeholder = {
                    Text(
                        "اسأل أو ابحث في دردشة ناصر...",
                        color = colors.textMuted,
                        fontSize = 14.sp,
                    )
                },
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Rounded.Search,
                        contentDescription = null,
                        tint = colors.accentLight,
                    )
                },
                trailingIcon = {
                    if (searchQuery.isNotEmpty()) {
                        IconButton(onClick = { onSearchQueryChange("") }) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = "مسح",
                                tint = colors.textMuted,
                            )
                        }
                    }
                },
                singleLine = true,
                shape = RoundedCornerShape(26.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = colors.surfaceCard,
                    unfocusedContainerColor = colors.surfaceCard,
                    focusedBorderColor = colors.accent,
                    unfocusedBorderColor = Color.Transparent,
                    focusedTextColor = colors.textPrimary,
                    unfocusedTextColor = colors.textPrimary,
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp),
            )
        }

        // Filter Chips row (الكل / غير مقروءة / المفضلة / المجموعات)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 14.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            ChatFilter.entries.forEach { filter ->
                val selected = selectedFilter == filter
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(18.dp))
                        .background(if (selected) colors.chipSelected else colors.chipUnselected)
                        .clickable { selectedFilter = filter }
                        .padding(horizontal = 14.dp, vertical = 7.dp),
                ) {
                    Text(
                        text = filter.labelAr,
                        color = if (selected) colors.chipSelectedText else colors.textSecondary,
                        fontSize = 13.sp,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                    )
                }
            }
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(bottom = 88.dp),
        ) {
            // Locked chats vault row
            if (lockedCount > 0 && !showArchivedView) {
                item(key = "locked_banner") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(onClick = onOpenLockedVault)
                            .padding(horizontal = 18.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(CircleShape)
                                .background(colors.accentSoft),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Lock,
                                contentDescription = null,
                                tint = colors.accentLight,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                        Spacer(Modifier.width(14.dp))
                        Text(
                            text = "الدردشات المقفلة",
                            color = colors.textPrimary,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 15.sp,
                            modifier = Modifier.weight(1f),
                        )
                        Text(
                            text = lockedCount.toString(),
                            color = colors.accentLight,
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.sp,
                        )
                    }
                }
            }

            // Archived row
            if (archivedCount > 0 || showArchivedView) {
                item(key = "archived_banner") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { showArchivedView = !showArchivedView }
                            .padding(horizontal = 18.dp, vertical = 11.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(CircleShape)
                                .background(colors.surfaceCard),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = if (showArchivedView) Icons.Rounded.Unarchive else Icons.Rounded.Archive,
                                contentDescription = null,
                                tint = colors.accentLight,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                        Spacer(Modifier.width(14.dp))
                        Text(
                            text = if (showArchivedView) "العودة للدردشات الرئيسية" else "المؤرشفة",
                            color = colors.textPrimary,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 15.sp,
                            modifier = Modifier.weight(1f),
                        )
                        if (!showArchivedView) {
                            Text(
                                text = archivedCount.toString(),
                                color = colors.textSecondary,
                                fontSize = 13.sp,
                            )
                        }
                    }
                }
            }

            if (filteredChats.isEmpty()) {
                item(key = "empty_state") {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(48.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Icon(
                                imageVector = Icons.Rounded.Forum,
                                contentDescription = null,
                                tint = colors.textMuted,
                                modifier = Modifier.size(48.dp),
                            )
                            Spacer(Modifier.height(10.dp))
                            Text(
                                text = "لا توجد محادثات مطابقة",
                                color = colors.textSecondary,
                                fontSize = 15.sp,
                            )
                        }
                    }
                }
            }

            items(filteredChats, key = { it.id }) { chat ->
                ChatListRow(
                    chat = chat,
                    typingText = typingChats[chat.id],
                    onClick = { onChatClick(chat) },
                    onLongClick = { actionTargetChat = chat },
                )
            }
        }
    }

    actionTargetChat?.let { target ->
        ModalBottomSheet(
            onDismissRequest = { actionTargetChat = null },
            containerColor = colors.topBar,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 24.dp)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    ChatAvatar(
                        name = target.name,
                        avatarColorHex = target.avatarColor,
                        size = 42.dp,
                        isGroup = target.isGroup,
                    )
                    Spacer(Modifier.width(12.dp))
                    Text(
                        text = target.name,
                        color = colors.textPrimary,
                        fontWeight = FontWeight.Bold,
                        fontSize = 17.sp,
                    )
                }
                HorizontalDivider(color = colors.divider)
                ChatSheetAction(
                    icon = Icons.Rounded.PushPin,
                    label = if (target.isPinned) "إلغاء التثبيت" else "تثبيت المحادثة",
                ) {
                    onPinToggle(target)
                    actionTargetChat = null
                }
                ChatSheetAction(
                    icon = Icons.Rounded.Star,
                    label = if (target.isFavorite) "إزالة من المفضلة" else "إضافة إلى المفضلة",
                ) {
                    onFavoriteToggle(target)
                    actionTargetChat = null
                }
                ChatSheetAction(
                    icon = Icons.AutoMirrored.Rounded.VolumeOff,
                    label = if (target.isMuted) "إلغاء كتم الإشعارات" else "كتم الإشعارات",
                ) {
                    onMuteToggle(target)
                    actionTargetChat = null
                }
                ChatSheetAction(
                    icon = Icons.Rounded.Archive,
                    label = if (target.isArchived) "إلغاء الأرشفة" else "أرشفة المحادثة",
                ) {
                    onArchiveToggle(target)
                    actionTargetChat = null
                }
                ChatSheetAction(
                    icon = Icons.Rounded.Lock,
                    label = if (target.isLocked) "فتح قفل المحادثة" else "قفل المحادثة (إخفاء برمز)",
                ) {
                    onLockToggle(target)
                    actionTargetChat = null
                }
                ChatSheetAction(
                    icon = Icons.Rounded.DeleteOutline,
                    label = "حذف المحادثة",
                    tint = colors.missedCall,
                ) {
                    onDeleteChat(target)
                    actionTargetChat = null
                }
            }
        }
    }
}

@Composable
private fun ChatSheetAction(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    tint: Color? = null,
    onClick: () -> Unit,
) {
    val colors = LocalNasserColors.current
    val resolvedTint = tint ?: colors.textPrimary
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 20.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(imageVector = icon, contentDescription = null, tint = tint ?: colors.accentLight)
        Spacer(Modifier.width(16.dp))
        Text(text = label, color = resolvedTint, fontSize = 15.sp)
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun ChatListRow(
    chat: ChatEntity,
    typingText: String?,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
) {
    val colors = LocalNasserColors.current

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .combinedClickable(
                onClick = onClick,
                onLongClick = onLongClick,
            )
            .padding(horizontal = 16.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ChatAvatar(
            name = chat.name,
            avatarColorHex = chat.avatarColor,
            size = 54.dp,
            isGroup = chat.isGroup,
            isOnline = chat.isOnline,
        )

        Spacer(Modifier.width(14.dp))

        Column(modifier = Modifier.weight(1f)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = chat.name,
                    color = colors.textPrimary,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 16.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = TimeFormatters.formatChatListTime(chat.lastMessageTimestamp),
                    color = if (chat.unreadCount > 0) colors.accentLight else colors.textMuted,
                    fontSize = 12.sp,
                    fontWeight = if (chat.unreadCount > 0) FontWeight.SemiBold else FontWeight.Normal,
                )
            }

            Spacer(Modifier.height(4.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (typingText != null) {
                    Text(
                        text = typingText,
                        color = colors.accentLight,
                        fontSize = 13.5.sp,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                } else {
                    if (chat.lastMessageFromMe && chat.lastMessageType != MessageType.SYSTEM.name) {
                        MessageStatusTicks(
                            status = chat.lastMessageStatus,
                            size = 16.dp,
                        )
                        Spacer(Modifier.width(4.dp))
                    }
                    Text(
                        text = chat.lastMessageText.ifBlank { "لا توجد رسائل بعد" },
                        color = colors.textSecondary,
                        fontSize = 13.5.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                }

                Spacer(Modifier.width(8.dp))

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    if (chat.isMuted) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.VolumeOff,
                            contentDescription = null,
                            tint = colors.textMuted,
                            modifier = Modifier.size(16.dp),
                        )
                    }
                    if (chat.isPinned) {
                        Icon(
                            imageVector = Icons.Rounded.PushPin,
                            contentDescription = null,
                            tint = colors.textMuted,
                            modifier = Modifier.size(15.dp),
                        )
                    }
                    if (chat.unreadCount > 0) {
                        Box(
                            modifier = Modifier
                                .defaultMinSize(minWidth = 22.dp, minHeight = 22.dp)
                                .clip(CircleShape)
                                .background(colors.unreadBadge)
                                .padding(horizontal = 6.dp, vertical = 2.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = chat.unreadCount.toString(),
                                color = Color.White,
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.Bold,
                            )
                        }
                    }
                }
            }
        }
    }
}
