package com.nasser.chat.ui.viewmodel

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.nasser.chat.NasserChatApp
import com.nasser.chat.data.local.*
import com.nasser.chat.data.remote.RemoteUser
import com.nasser.chat.data.remote.ServerEvent
import com.nasser.chat.data.remote.UsernameCheck
import com.nasser.chat.media.AudioPlaybackState
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import java.io.File
import java.util.UUID

data class ActiveCallSession(
    val callId: String,
    val chat: ChatEntity,
    val callType: CallType,
    val isOutgoing: Boolean,
    val isConnected: Boolean = false,
    val statusLabel: String = "جارٍ الاتصال...",
    val elapsedSec: Int = 0,
    val isMuted: Boolean = false,
    val isSpeakerOn: Boolean = false,
    val isCameraOn: Boolean = true,
)

/** Which screen opens first: settings still loading, a new user who must sign in, or the app itself. */
enum class StartupGate { LOADING, ONBOARDING, READY }

class MainViewModel(application: Application) : AndroidViewModel(application) {
    private val app = application as NasserChatApp
    private val repo = app.repository
    private val prefs = app.preferences
    val voiceRecorder = app.voiceRecorder
    private val voicePlayer = app.voicePlayer

    val settings: StateFlow<AppSettings> = repo.settingsFlow.stateIn(
        viewModelScope,
        SharingStarted.Eagerly,
        AppSettings(),
    )

    /** Shows the sign-in screen until the user has an account or has chosen to continue without one. */
    val startupGate: StateFlow<StartupGate> = repo.settingsFlow
        .map { s -> if (s.isSignedIn || s.localModeChosen) StartupGate.READY else StartupGate.ONBOARDING }
        .stateIn(viewModelScope, SharingStarted.Eagerly, StartupGate.LOADING)

    val chats: StateFlow<List<ChatEntity>> = repo.chatsFlow.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5000),
        emptyList(),
    )

    val statuses: StateFlow<List<StatusEntity>> = repo.statusesFlow.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5000),
        emptyList(),
    )

    val calls: StateFlow<List<CallEntity>> = repo.callsFlow.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5000),
        emptyList(),
    )

    val channels: StateFlow<List<ChannelEntity>> = repo.channelsFlow.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5000),
        emptyList(),
    )

    val typingChats: StateFlow<Map<String, String>> = repo.typingChats
    val isWsConnected: StateFlow<Boolean> = repo.wsClient.isConnected
    val audioPlayback: StateFlow<AudioPlaybackState> = voicePlayer.state
    val incomingCall: StateFlow<ServerEvent.IncomingCall?> = repo.incomingCall

    private val _isAppUnlocked = MutableStateFlow(true)
    val isAppUnlocked: StateFlow<Boolean> = _isAppUnlocked

    private val _isLockedVaultUnlocked = MutableStateFlow(false)
    val isLockedVaultUnlocked: StateFlow<Boolean> = _isLockedVaultUnlocked

    private val _activeCall = MutableStateFlow<ActiveCallSession?>(null)
    val activeCall: StateFlow<ActiveCallSession?> = _activeCall

    private var callTimerJob: Job? = null

    init {
        viewModelScope.launch {
            val initial = prefs.getSettings()
            if (initial.appLockEnabled) {
                _isAppUnlocked.value = false
            }
        }
    }

    fun unlockApp() {
        _isAppUnlocked.value = true
    }

    fun lockAppIfEnabled() {
        if (settings.value.appLockEnabled) {
            _isAppUnlocked.value = false
        }
        _isLockedVaultUnlocked.value = false
    }

    fun unlockVault() {
        _isLockedVaultUnlocked.value = true
    }

    fun lockVault() {
        _isLockedVaultUnlocked.value = false
    }

    fun observeChat(chatId: String): Flow<ChatEntity?> = repo.observeChat(chatId)
    fun observeMessages(chatId: String): Flow<List<MessageEntity>> = repo.observeMessages(chatId)

    fun openChat(chatId: String) {
        viewModelScope.launch { repo.openChat(chatId) }
    }

    fun sendTextMessage(chatId: String, text: String, replyTo: MessageEntity? = null) {
        val clean = text.trim()
        if (clean.isEmpty()) return
        viewModelScope.launch {
            repo.sendMessage(
                chatId = chatId,
                text = clean,
                type = MessageType.TEXT,
                replyTo = replyTo,
            )
        }
    }

    fun sendImageMessage(chatId: String, uri: Uri, caption: String = "", replyTo: MessageEntity? = null) {
        viewModelScope.launch {
            repo.sendMessage(
                chatId = chatId,
                text = caption.trim(),
                type = MessageType.IMAGE,
                mediaUri = uri.toString(),
                replyTo = replyTo,
            )
        }
    }

    fun sendVoiceMessage(chatId: String, file: File, durationMs: Long, replyTo: MessageEntity? = null) {
        viewModelScope.launch {
            repo.sendMessage(
                chatId = chatId,
                text = "",
                type = MessageType.AUDIO,
                mediaUri = Uri.fromFile(file).toString(),
                audioDurationMs = durationMs,
                replyTo = replyTo,
            )
        }
    }

    fun toggleAudioPlayback(messageId: String, mediaUri: String) {
        voicePlayer.togglePlay(messageId, mediaUri)
    }

    fun cycleAudioSpeed() {
        voicePlayer.cycleSpeed()
    }

    fun sendTyping(chatId: String, isTyping: Boolean) {
        repo.sendTypingIndicator(chatId, isTyping)
    }

    fun reactToMessage(messageId: String, emoji: String) {
        viewModelScope.launch { repo.reactToMessage(messageId, emoji) }
    }

    fun toggleStar(messageId: String) {
        viewModelScope.launch { repo.toggleStarMessage(messageId) }
    }

    fun deleteMessage(messageId: String, forEveryone: Boolean) {
        viewModelScope.launch { repo.deleteMessage(messageId, forEveryone) }
    }

    fun forwardMessage(source: MessageEntity, targetChatId: String) {
        viewModelScope.launch { repo.forwardMessage(source, targetChatId) }
    }

    fun clearChat(chatId: String) {
        viewModelScope.launch { repo.clearChat(chatId) }
    }

    fun setPinned(chatId: String, pinned: Boolean) {
        viewModelScope.launch { repo.setPinned(chatId, pinned) }
    }

    fun setMuted(chatId: String, muted: Boolean) {
        viewModelScope.launch { repo.setMuted(chatId, muted) }
    }

    fun setArchived(chatId: String, archived: Boolean) {
        viewModelScope.launch { repo.setArchived(chatId, archived) }
    }

    fun setLocked(chatId: String, locked: Boolean) {
        viewModelScope.launch { repo.setLocked(chatId, locked) }
    }

    fun setFavorite(chatId: String, favorite: Boolean) {
        viewModelScope.launch { repo.setFavorite(chatId, favorite) }
    }

    fun deleteChat(chatId: String) {
        viewModelScope.launch { repo.deleteChat(chatId) }
    }

    fun createNewChat(name: String, phone: String, avatarColor: String, onCreated: (String) -> Unit) {
        viewModelScope.launch {
            val id = repo.createNewChat(name.trim(), phone.trim(), avatarColor)
            onCreated(id)
        }
    }

    fun createNewGroup(
        name: String,
        memberChatIds: List<String>,
        avatarColor: String,
        onCreated: (String) -> Unit,
    ) {
        viewModelScope.launch {
            val id = repo.createNewGroup(name.trim(), memberChatIds, avatarColor)
            onCreated(id)
        }
    }

    fun addTextStatus(text: String, bgHex: String) {
        val clean = text.trim()
        if (clean.isEmpty()) return
        viewModelScope.launch { repo.addMyStatus("TEXT", clean, null, bgHex) }
    }

    fun addImageStatus(uri: Uri, caption: String) {
        viewModelScope.launch { repo.addMyStatus("IMAGE", caption.trim(), uri.toString(), "#3B0764") }
    }

    fun markStatusViewed(statusId: String) {
        viewModelScope.launch { repo.markStatusViewed(statusId) }
    }

    fun toggleChannelFollow(channelId: String, following: Boolean) {
        viewModelScope.launch { repo.toggleChannelFollow(channelId, following) }
    }

    fun startCall(chat: ChatEntity, callType: CallType) {
        val callId = UUID.randomUUID().toString()
        _activeCall.value = ActiveCallSession(
            callId = callId,
            chat = chat,
            callType = callType,
            isOutgoing = true,
            isConnected = false,
            statusLabel = "جارٍ الاتصال...",
            isSpeakerOn = callType == CallType.VIDEO,
            isCameraOn = callType == CallType.VIDEO,
        )
        callTimerJob?.cancel()
        callTimerJob = viewModelScope.launch {
            val s = settings.value
            if (s.serverEnabled && chat.peerUserId != null) {
                repo.sendCallSignal("call:invite", callId, chat.peerUserId, callType.name)
                delay(1500)
                _activeCall.value?.let {
                    if (!it.isConnected) {
                        _activeCall.value = it.copy(statusLabel = "يرن الآن...")
                    }
                }
            } else {
                // Local demo ringing -> connected
                delay(1400)
                _activeCall.value = _activeCall.value?.copy(statusLabel = "يرن...")
                delay(1800)
                beginConnectedCallLoop()
            }
        }
    }

    fun acceptIncomingCall(incoming: ServerEvent.IncomingCall) {
        repo.clearIncomingCall()
        val callType = if (incoming.callType == "VIDEO") CallType.VIDEO else CallType.VOICE
        val peerChat = chats.value.firstOrNull { it.peerUserId == incoming.callerId }
            ?: ChatEntity(
                id = "call_${incoming.callerId}",
                name = incoming.callerName,
                avatarColor = incoming.callerAvatarColor,
                peerUserId = incoming.callerId,
            )
        _activeCall.value = ActiveCallSession(
            callId = incoming.callId,
            chat = peerChat,
            callType = callType,
            isOutgoing = false,
            isConnected = true,
            statusLabel = "0:00",
            isSpeakerOn = callType == CallType.VIDEO,
            isCameraOn = callType == CallType.VIDEO,
        )
        repo.sendCallSignal("call:accept", incoming.callId, incoming.callerId, callType.name)
        beginConnectedCallLoop()
    }

    fun rejectIncomingCall(incoming: ServerEvent.IncomingCall) {
        repo.clearIncomingCall()
        repo.sendCallSignal("call:reject", incoming.callId, incoming.callerId, incoming.callType)
    }

    private fun beginConnectedCallLoop() {
        callTimerJob?.cancel()
        callTimerJob = viewModelScope.launch {
            var sec = 0
            while (_activeCall.value != null) {
                val cur = _activeCall.value ?: break
                _activeCall.value = cur.copy(
                    isConnected = true,
                    elapsedSec = sec,
                    statusLabel = com.nasser.chat.util.TimeFormatters.formatDuration(sec),
                )
                delay(1000)
                sec++
            }
        }
    }

    fun endActiveCall() {
        val current = _activeCall.value ?: return
        callTimerJob?.cancel()
        _activeCall.value = null
        viewModelScope.launch {
            val direction = when {
                !current.isOutgoing && !current.isConnected -> CallDirection.MISSED
                current.isOutgoing -> CallDirection.OUTGOING
                else -> CallDirection.INCOMING
            }
            repo.recordCall(current.chat, current.callType, direction, current.elapsedSec)
            if (settings.value.serverEnabled && current.chat.peerUserId != null) {
                repo.sendCallSignal(
                    type = "call:end",
                    callId = current.callId,
                    targetUserId = current.chat.peerUserId,
                    callType = current.callType.name,
                    durationSec = current.elapsedSec,
                )
            }
        }
    }

    fun toggleCallMute() {
        _activeCall.value = _activeCall.value?.let { it.copy(isMuted = !it.isMuted) }
    }

    fun toggleCallSpeaker() {
        _activeCall.value = _activeCall.value?.let { it.copy(isSpeakerOn = !it.isSpeakerOn) }
    }

    fun toggleCallCamera() {
        _activeCall.value = _activeCall.value?.let { it.copy(isCameraOn = !it.isCameraOn) }
    }

    /** The phone number and username belong to the account, so only the name, bio and color change here. */
    fun updateProfile(name: String, about: String, avatarColor: String) {
        viewModelScope.launch {
            val cleanName = name.trim()
            val cleanAbout = about.trim()
            val s = prefs.getSettings()
            prefs.updateProfile(cleanName, cleanAbout, s.userPhone, avatarColor)
            if (s.isSignedIn) {
                app.apiClient.updateProfile(
                    s.serverUrl, s.authToken, cleanName, cleanAbout, avatarColor,
                    s.hideLastSeen, s.readReceiptsEnabled
                )
            }
        }
    }

    fun setDarkMode(enabled: Boolean) {
        viewModelScope.launch { prefs.setDarkMode(enabled) }
    }

    fun setWallpaperPreset(presetId: String) {
        viewModelScope.launch { prefs.setWallpaperPreset(presetId) }
    }

    fun setFontScale(scale: Float) {
        viewModelScope.launch { prefs.setFontScale(scale) }
    }

    fun setAppLock(enabled: Boolean, pin: String? = null, useBiometric: Boolean? = null) {
        viewModelScope.launch { prefs.setAppLock(enabled, pin, useBiometric) }
    }

    fun setPrivacy(hideLastSeen: String, readReceipts: Boolean) {
        viewModelScope.launch {
            prefs.setPrivacy(hideLastSeen, readReceipts)
            val s = prefs.getSettings()
            if (s.serverEnabled && s.authToken.isNotBlank()) {
                app.apiClient.updateProfile(
                    s.serverUrl, s.authToken, s.userName, s.userAbout, s.userAvatarColor,
                    hideLastSeen, readReceipts
                )
            }
        }
    }

    fun setAutoSimulateReplies(enabled: Boolean) {
        viewModelScope.launch { prefs.setAutoSimulateReplies(enabled) }
    }

    suspend fun testServer(url: String): Result<String> = repo.testServerHealth(url)

    /** Creates a new account on the server; on success the app opens signed in to it. */
    suspend fun registerAccount(
        url: String,
        phone: String,
        name: String,
        username: String,
        pin: String,
    ): Result<Unit> = repo.registerOnServer(url, phone, name.trim(), username, pin)

    /** Signs in to an existing account with its phone number and PIN. */
    suspend fun loginAccount(url: String, phone: String, pin: String): Result<Unit> =
        repo.loginToServer(url, phone, pin)

    suspend fun checkUsername(url: String, username: String): Result<UsernameCheck> =
        repo.checkUsername(url, username)

    /** Changes the signed-in account's username; returns the username the server saved. */
    suspend fun changeUsername(username: String): Result<String> = repo.changeUsername(username)

    /** Skips the account screen and uses the app without an account. */
    fun continueLocally() {
        viewModelScope.launch { prefs.setLocalModeChosen(true) }
    }

    fun logout() {
        viewModelScope.launch { repo.logout() }
    }

    suspend fun fetchRemoteUsers(query: String): List<RemoteUser> = repo.fetchRemoteUsers(query)

    fun startRemoteChat(user: RemoteUser, onReady: (String) -> Unit) {
        viewModelScope.launch {
            runCatching { repo.startRemoteChatWithUser(user) }
                .onSuccess { onReady(it) }
        }
    }

    override fun onCleared() {
        super.onCleared()
        voicePlayer.stop()
        voiceRecorder.cancelRecording()
    }
}
