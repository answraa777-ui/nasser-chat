package com.nasser.chat.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nasser.chat.data.local.*
import com.nasser.chat.ui.components.AuroraBackground
import com.nasser.chat.ui.components.glassHeader
import com.nasser.chat.ui.theme.LocalNasserColors

enum class HomeTab(val labelAr: String, val icon: ImageVector) {
    CHATS("الدردشات", Icons.Rounded.Chat),
    UPDATES("المستجدات", Icons.Rounded.DonutLarge),
    COMMUNITIES("المجتمعات", Icons.Rounded.Groups),
    CALLS("المكالمات", Icons.Rounded.Call),
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    settings: AppSettings,
    chats: List<ChatEntity>,
    statuses: List<StatusEntity>,
    calls: List<CallEntity>,
    channels: List<ChannelEntity>,
    typingChats: Map<String, String>,
    isWsConnected: Boolean,
    selectedTab: HomeTab,
    onSelectTab: (HomeTab) -> Unit,
    onOpenChat: (ChatEntity) -> Unit,
    onOpenNewChat: () -> Unit,
    onOpenNewGroup: () -> Unit,
    onOpenLockedVault: () -> Unit,
    onOpenSettings: () -> Unit,
    onQuickCameraStatus: () -> Unit,
    onPinToggle: (ChatEntity) -> Unit,
    onMuteToggle: (ChatEntity) -> Unit,
    onArchiveToggle: (ChatEntity) -> Unit,
    onLockToggle: (ChatEntity) -> Unit,
    onFavoriteToggle: (ChatEntity) -> Unit,
    onDeleteChat: (ChatEntity) -> Unit,
    onAddTextStatus: (String, String) -> Unit,
    onAddImageStatus: () -> Unit,
    onViewStatus: (List<StatusEntity>, Int) -> Unit,
    onToggleChannelFollow: (ChannelEntity) -> Unit,
    onStartCall: (ChatEntity, CallType) -> Unit,
) {
    val colors = LocalNasserColors.current
    var searchQuery by remember { mutableStateOf("") }
    var menuExpanded by remember { mutableStateOf(false) }

    val totalUnreadChats = remember(chats) {
        chats.filter { !it.isLocked && !it.isArchived }.count { it.unreadCount > 0 }
    }
    val missedCallsCount = remember(calls) {
        calls.count { it.direction == CallDirection.MISSED.name }
    }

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
                    title = {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = when (selectedTab) {
                                    HomeTab.CHATS -> "دردشة ناصر"
                                    HomeTab.UPDATES -> "المستجدات"
                                    HomeTab.COMMUNITIES -> "المجتمعات"
                                    HomeTab.CALLS -> "المكالمات"
                                },
                                fontWeight = FontWeight.Bold,
                                fontSize = 21.sp,
                            )
                            if (settings.serverEnabled) {
                                Spacer(Modifier.width(8.dp))
                                Box(
                                    modifier = Modifier
                                        .size(9.dp)
                                        .clip(CircleShape)
                                        .background(if (isWsConnected) colors.onlineDot else colors.missedCall)
                                )
                            }
                        }
                    },
                    actions = {
                        IconButton(onClick = onQuickCameraStatus) {
                            Icon(
                                imageVector = Icons.Rounded.PhotoCamera,
                                contentDescription = "الكاميرا",
                                tint = colors.topBarContent,
                            )
                        }
                        Box {
                            IconButton(onClick = { menuExpanded = true }) {
                                Icon(
                                    imageVector = Icons.Rounded.MoreVert,
                                    contentDescription = "القائمة",
                                    tint = colors.topBarContent,
                                )
                            }
                            DropdownMenu(
                                expanded = menuExpanded,
                                onDismissRequest = { menuExpanded = false },
                                containerColor = colors.surfaceCard,
                            ) {
                                DropdownMenuItem(
                                    text = { Text("مجموعة جديدة", color = colors.textPrimary) },
                                    leadingIcon = {
                                        Icon(Icons.Rounded.GroupAdd, null, tint = colors.accentLight)
                                    },
                                    onClick = {
                                        menuExpanded = false
                                        onOpenNewGroup()
                                    },
                                )
                                DropdownMenuItem(
                                    text = { Text("الدردشات المقفلة", color = colors.textPrimary) },
                                    leadingIcon = {
                                        Icon(Icons.Rounded.Lock, null, tint = colors.accentLight)
                                    },
                                    onClick = {
                                        menuExpanded = false
                                        onOpenLockedVault()
                                    },
                                )
                                DropdownMenuItem(
                                    text = { Text("الإعدادات والخصوصية", color = colors.textPrimary) },
                                    leadingIcon = {
                                        Icon(Icons.Rounded.Settings, null, tint = colors.accentLight)
                                    },
                                    onClick = {
                                        menuExpanded = false
                                        onOpenSettings()
                                    },
                                )
                            }
                        }
                    },
                )
            },
            bottomBar = {
                NavigationBar(
                    containerColor = colors.bottomBar.copy(alpha = if (colors.isDark) 0.78f else 0.92f),
                    tonalElevation = 0.dp,
                ) {
                    HomeTab.entries.forEach { tab ->
                        val selected = selectedTab == tab
                        val badgeCount = when (tab) {
                            HomeTab.CHATS -> totalUnreadChats
                            HomeTab.CALLS -> missedCallsCount.coerceAtMost(9)
                            else -> 0
                        }
                        NavigationBarItem(
                            selected = selected,
                            onClick = { onSelectTab(tab) },
                            colors = NavigationBarItemDefaults.colors(
                                selectedIconColor = colors.accentLight,
                                selectedTextColor = colors.textPrimary,
                                unselectedIconColor = colors.textSecondary,
                                unselectedTextColor = colors.textSecondary,
                                indicatorColor = colors.accentSoft,
                            ),
                            icon = {
                                BadgedBox(
                                    badge = {
                                        if (badgeCount > 0) {
                                            Badge(containerColor = colors.accent) {
                                                Text(
                                                    text = badgeCount.toString(),
                                                    color = Color.White,
                                                    fontSize = 10.sp,
                                                )
                                            }
                                        }
                                    }
                                ) {
                                    Icon(imageVector = tab.icon, contentDescription = tab.labelAr)
                                }
                            },
                            label = {
                                Text(
                                    text = tab.labelAr,
                                    fontSize = 12.sp,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                )
                            },
                        )
                    }
                }
            },
            floatingActionButton = {
                when (selectedTab) {
                    HomeTab.CHATS -> FloatingActionButton(
                        onClick = onOpenNewChat,
                        containerColor = colors.accent,
                        contentColor = Color.White,
                        shape = RoundedCornerShape(16.dp),
                    ) {
                        Icon(Icons.Rounded.AddComment, contentDescription = "محادثة جديدة")
                    }
                    HomeTab.UPDATES -> FloatingActionButton(
                        onClick = onAddImageStatus,
                        containerColor = colors.accent,
                        contentColor = Color.White,
                        shape = RoundedCornerShape(16.dp),
                    ) {
                        Icon(Icons.Rounded.AddAPhoto, contentDescription = "إضافة حالة")
                    }
                    HomeTab.COMMUNITIES -> FloatingActionButton(
                        onClick = onOpenNewGroup,
                        containerColor = colors.accent,
                        contentColor = Color.White,
                        shape = RoundedCornerShape(16.dp),
                    ) {
                        Icon(Icons.Rounded.GroupAdd, contentDescription = "مجموعة جديدة")
                    }
                    HomeTab.CALLS -> FloatingActionButton(
                        onClick = onOpenNewChat,
                        containerColor = colors.accent,
                        contentColor = Color.White,
                        shape = RoundedCornerShape(16.dp),
                    ) {
                        Icon(Icons.Rounded.AddIcCall, contentDescription = "مكالمة جديدة")
                    }
                }
            },
        ) { innerPadding ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                when (selectedTab) {
                    HomeTab.CHATS -> ChatsTab(
                        chats = chats,
                        typingChats = typingChats,
                        searchQuery = searchQuery,
                        onSearchQueryChange = { searchQuery = it },
                        onChatClick = onOpenChat,
                        onOpenLockedVault = onOpenLockedVault,
                        onPinToggle = onPinToggle,
                        onMuteToggle = onMuteToggle,
                        onArchiveToggle = onArchiveToggle,
                        onLockToggle = onLockToggle,
                        onFavoriteToggle = onFavoriteToggle,
                        onDeleteChat = onDeleteChat,
                    )
                    HomeTab.UPDATES -> UpdatesTab(
                        settings = settings,
                        statuses = statuses,
                        channels = channels,
                        onAddTextStatus = onAddTextStatus,
                        onAddImageStatus = onAddImageStatus,
                        onViewStatus = onViewStatus,
                        onToggleChannelFollow = onToggleChannelFollow,
                    )
                    HomeTab.COMMUNITIES -> CommunitiesTab(
                        chats = chats.filter { it.isGroup && !it.isLocked },
                        onOpenGroup = onOpenChat,
                        onCreateGroup = onOpenNewGroup,
                    )
                    HomeTab.CALLS -> CallsTab(
                        calls = calls,
                        chats = chats.filter { !it.isLocked },
                        onStartCall = onStartCall,
                    )
                }
            }
        }
    }
}
