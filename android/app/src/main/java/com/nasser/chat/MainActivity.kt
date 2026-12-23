package com.nasser.chat

import android.net.Uri
import android.os.Bundle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.viewmodel.compose.viewModel
import com.nasser.chat.data.local.CallType
import com.nasser.chat.data.local.StatusEntity
import com.nasser.chat.ui.components.PinLockDialog
import com.nasser.chat.ui.components.StatusViewerDialog
import com.nasser.chat.ui.screens.*
import com.nasser.chat.ui.theme.LocalNasserColors
import com.nasser.chat.ui.theme.NasserChatTheme
import com.nasser.chat.ui.viewmodel.MainViewModel

sealed class ScreenRoute {
    data object Home : ScreenRoute()
    data class Chat(val chatId: String) : ScreenRoute()
    data object NewChat : ScreenRoute()
    data object NewGroup : ScreenRoute()
    data object LockedChats : ScreenRoute()
    data object Settings : ScreenRoute()
}

class MainActivity : FragmentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val vm: MainViewModel = viewModel()
            val settings by vm.settings.collectAsState()
            val chats by vm.chats.collectAsState()
            val statuses by vm.statuses.collectAsState()
            val calls by vm.calls.collectAsState()
            val channels by vm.channels.collectAsState()
            val typingChats by vm.typingChats.collectAsState()
            val isWsConnected by vm.isWsConnected.collectAsState()
            val audioPlayback by vm.audioPlayback.collectAsState()
            val isAppUnlocked by vm.isAppUnlocked.collectAsState()
            val isVaultUnlocked by vm.isLockedVaultUnlocked.collectAsState()
            val activeCall by vm.activeCall.collectAsState()
            val incomingCall by vm.incomingCall.collectAsState()

            var route by remember { mutableStateOf<ScreenRoute>(ScreenRoute.Home) }
            var selectedHomeTab by remember { mutableStateOf(HomeTab.CHATS) }

            // Vault unlock prompt
            var showVaultPinPrompt by remember { mutableStateOf(false) }

            // Status viewer state
            var viewingStatusPair by remember { mutableStateOf<Pair<List<StatusEntity>, Int>?>(null) }

            // Pending status image upload
            var pendingStatusImageUri by remember { mutableStateOf<Uri?>(null) }
            var pendingStatusCaption by remember { mutableStateOf("") }

            val statusImageLauncher = rememberLauncherForActivityResult(
                ActivityResultContracts.PickVisualMedia()
            ) { uri ->
                if (uri != null) {
                    pendingStatusImageUri = uri
                    pendingStatusCaption = ""
                }
            }

            NasserChatTheme(darkTheme = settings.darkMode) {
                if (!isAppUnlocked && settings.appLockEnabled) {
                    AppLockScreen(
                        settings = settings,
                        onUnlocked = { vm.unlockApp() },
                    )
                } else {
                    BackHandler(enabled = route != ScreenRoute.Home) {
                        route = ScreenRoute.Home
                    }

                    Box(modifier = Modifier.fillMaxSize()) {
                        when (val current = route) {
                            ScreenRoute.Home -> {
                                HomeScreen(
                                    settings = settings,
                                    chats = chats,
                                    statuses = statuses,
                                    calls = calls,
                                    channels = channels,
                                    typingChats = typingChats,
                                    isWsConnected = isWsConnected,
                                    selectedTab = selectedHomeTab,
                                    onSelectTab = { selectedHomeTab = it },
                                    onOpenChat = { chat ->
                                        vm.openChat(chat.id)
                                        route = ScreenRoute.Chat(chat.id)
                                    },
                                    onOpenNewChat = { route = ScreenRoute.NewChat },
                                    onOpenNewGroup = { route = ScreenRoute.NewGroup },
                                    onOpenLockedVault = {
                                        if (isVaultUnlocked) {
                                            route = ScreenRoute.LockedChats
                                        } else {
                                            showVaultPinPrompt = true
                                        }
                                    },
                                    onOpenSettings = { route = ScreenRoute.Settings },
                                    onQuickCameraStatus = {
                                        statusImageLauncher.launch(
                                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                        )
                                    },
                                    onPinToggle = { vm.setPinned(it.id, !it.isPinned) },
                                    onMuteToggle = { vm.setMuted(it.id, !it.isMuted) },
                                    onArchiveToggle = { vm.setArchived(it.id, !it.isArchived) },
                                    onLockToggle = { vm.setLocked(it.id, !it.isLocked) },
                                    onFavoriteToggle = { vm.setFavorite(it.id, !it.isFavorite) },
                                    onDeleteChat = { vm.deleteChat(it.id) },
                                    onAddTextStatus = { text, bg -> vm.addTextStatus(text, bg) },
                                    onAddImageStatus = {
                                        statusImageLauncher.launch(
                                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                        )
                                    },
                                    onViewStatus = { list, index ->
                                        viewingStatusPair = list to index
                                    },
                                    onToggleChannelFollow = { ch ->
                                        vm.toggleChannelFollow(ch.id, !ch.isFollowing)
                                    },
                                    onStartCall = { chat, type -> vm.startCall(chat, type) },
                                )
                            }

                            is ScreenRoute.Chat -> {
                                val chatObj by vm.observeChat(current.chatId).collectAsState(initial = null)
                                val messages by vm.observeMessages(current.chatId).collectAsState(initial = emptyList())
                                val resolvedChat = chatObj
                                if (resolvedChat != null) {
                                    ChatScreen(
                                        chat = resolvedChat,
                                        allChats = chats,
                                        messages = messages,
                                        settings = settings,
                                        typingText = typingChats[resolvedChat.id],
                                        audioPlayback = audioPlayback,
                                        voiceRecorder = vm.voiceRecorder,
                                        onBack = { route = ScreenRoute.Home },
                                        onSendText = { text, reply -> vm.sendTextMessage(resolvedChat.id, text, reply) },
                                        onSendImage = { uri, cap, reply -> vm.sendImageMessage(resolvedChat.id, uri, cap, reply) },
                                        onSendVoice = { file, dur, reply -> vm.sendVoiceMessage(resolvedChat.id, file, dur, reply) },
                                        onTypingChange = { isTyping -> vm.sendTyping(resolvedChat.id, isTyping) },
                                        onToggleAudio = { msgId, uri -> vm.toggleAudioPlayback(msgId, uri) },
                                        onCycleAudioSpeed = { vm.cycleAudioSpeed() },
                                        onReactMessage = { msgId, emoji -> vm.reactToMessage(msgId, emoji) },
                                        onToggleStar = { msgId -> vm.toggleStar(msgId) },
                                        onDeleteMessage = { msgId, forAll -> vm.deleteMessage(msgId, forAll) },
                                        onForwardMessage = { src, targetId -> vm.forwardMessage(src, targetId) },
                                        onStartCall = { type -> vm.startCall(resolvedChat, type) },
                                        onToggleLockChat = {
                                            vm.setLocked(resolvedChat.id, !resolvedChat.isLocked)
                                            if (!resolvedChat.isLocked) route = ScreenRoute.Home
                                        },
                                        onToggleMuteChat = { vm.setMuted(resolvedChat.id, !resolvedChat.isMuted) },
                                        onClearChat = { vm.clearChat(resolvedChat.id) },
                                        onChangeWallpaper = { preset -> vm.setWallpaperPreset(preset) },
                                    )
                                }
                            }

                            ScreenRoute.NewChat -> {
                                NewChatScreen(
                                    settings = settings,
                                    existingChats = chats,
                                    fetchRemoteUsers = { vm.fetchRemoteUsers() },
                                    onBack = { route = ScreenRoute.Home },
                                    onOpenChat = { c ->
                                        vm.openChat(c.id)
                                        route = ScreenRoute.Chat(c.id)
                                    },
                                    onCreateLocalContact = { name, phone, color ->
                                        vm.createNewChat(name, phone, color) { createdId ->
                                            vm.openChat(createdId)
                                            route = ScreenRoute.Chat(createdId)
                                        }
                                    },
                                    onOpenNewGroup = { route = ScreenRoute.NewGroup },
                                    onSelectRemoteUser = { user ->
                                        vm.startRemoteChat(user) { createdId ->
                                            vm.openChat(createdId)
                                            route = ScreenRoute.Chat(createdId)
                                        }
                                    },
                                )
                            }

                            ScreenRoute.NewGroup -> {
                                NewGroupScreen(
                                    contacts = chats,
                                    onBack = { route = ScreenRoute.Home },
                                    onCreateGroup = { name, memberIds, color ->
                                        vm.createNewGroup(name, memberIds, color) { createdId ->
                                            route = ScreenRoute.Chat(createdId)
                                        }
                                    },
                                )
                            }

                            ScreenRoute.LockedChats -> {
                                LockedChatsScreen(
                                    lockedChats = chats.filter { it.isLocked },
                                    onBack = {
                                        vm.lockVault()
                                        route = ScreenRoute.Home
                                    },
                                    onOpenChat = { c ->
                                        vm.openChat(c.id)
                                        route = ScreenRoute.Chat(c.id)
                                    },
                                    onUnlockChat = { c -> vm.setLocked(c.id, false) },
                                )
                            }

                            ScreenRoute.Settings -> {
                                SettingsScreen(
                                    settings = settings,
                                    isWsConnected = isWsConnected,
                                    onBack = { route = ScreenRoute.Home },
                                    onUpdateProfile = { name, about, phone, color ->
                                        vm.updateProfile(name, about, phone, color)
                                    },
                                    onToggleDarkMode = { vm.setDarkMode(it) },
                                    onChangeWallpaper = { vm.setWallpaperPreset(it) },
                                    onChangeFontScale = { vm.setFontScale(it) },
                                    onUpdateAppLock = { en, pin, bio -> vm.setAppLock(en, pin, bio) },
                                    onUpdatePrivacy = { lastSeen, receipts -> vm.setPrivacy(lastSeen, receipts) },
                                    onToggleAutoReplies = { vm.setAutoSimulateReplies(it) },
                                    onTestServer = { url -> vm.testServer(url) },
                                    onConnectServer = { url, phone, name, about, color ->
                                        vm.connectServer(url, phone, name, about, color)
                                    },
                                    onDisconnectServer = { vm.disconnectServer() },
                                )
                            }
                        }

                        // Active call screen overlay
                        activeCall?.let { session ->
                            ActiveCallOverlay(
                                session = session,
                                onToggleMute = { vm.toggleCallMute() },
                                onToggleSpeaker = { vm.toggleCallSpeaker() },
                                onToggleCamera = { vm.toggleCallCamera() },
                                onEndCall = { vm.endActiveCall() },
                            )
                        }

                        // Incoming call screen overlay
                        incomingCall?.let { incoming ->
                            IncomingCallOverlay(
                                incoming = incoming,
                                onAccept = { vm.acceptIncomingCall(incoming) },
                                onReject = { vm.rejectIncomingCall(incoming) },
                            )
                        }
                    }

                    if (showVaultPinPrompt) {
                        PinLockDialog(
                            title = "فتح الدردشات المقفلة",
                            subtitle = "أدخل الرمز السري (${settings.appLockPin} افتراضياً) أو استخدم البصمة",
                            expectedPin = settings.appLockPin,
                            useBiometric = settings.useBiometric,
                            onSuccess = {
                                showVaultPinPrompt = false
                                vm.unlockVault()
                                route = ScreenRoute.LockedChats
                            },
                            onDismiss = { showVaultPinPrompt = false },
                        )
                    }

                    viewingStatusPair?.let { (list, startIdx) ->
                        StatusViewerDialog(
                            statuses = list,
                            startIndex = startIdx,
                            onViewed = { vm.markStatusViewed(it) },
                            onReply = { st, reply ->
                                val targetChat = chats.firstOrNull { it.id == st.ownerId || it.name == st.ownerName }
                                if (targetChat != null) {
                                    vm.sendTextMessage(targetChat.id, "رد على حالتك: $reply")
                                }
                            },
                            onDismiss = { viewingStatusPair = null },
                        )
                    }

                    pendingStatusImageUri?.let { uri ->
                        val colors = LocalNasserColors.current
                        AlertDialog(
                            onDismissRequest = { pendingStatusImageUri = null },
                            containerColor = colors.topBar,
                            title = { Text("نشر صورة في حالتي", color = colors.textPrimary) },
                            text = {
                                OutlinedTextField(
                                    value = pendingStatusCaption,
                                    onValueChange = { pendingStatusCaption = it },
                                    placeholder = { Text("أضف تعليقاً...", color = colors.textMuted) },
                                )
                            },
                            confirmButton = {
                                Button(
                                    onClick = {
                                        vm.addImageStatus(uri, pendingStatusCaption)
                                        pendingStatusImageUri = null
                                    },
                                    colors = ButtonDefaults.buttonColors(containerColor = colors.accent),
                                ) {
                                    Text("نشر الحالة", color = Color.White)
                                }
                            },
                            dismissButton = {
                                TextButton(onClick = { pendingStatusImageUri = null }) {
                                    Text("إلغاء", color = colors.textSecondary)
                                }
                            },
                        )
                    }
                }
            }
        }
    }
}
