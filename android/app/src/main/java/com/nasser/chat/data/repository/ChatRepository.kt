package com.nasser.chat.data.repository

import android.content.Context
import com.nasser.chat.data.local.*
import com.nasser.chat.data.remote.*
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.util.UUID

class ChatRepository(
    private val context: Context,
    private val db: AppDatabase,
    private val prefs: PreferencesManager,
    private val api: ChatApiClient,
    val wsClient: ChatWebSocketClient,
    private val scope: CoroutineScope,
) {
    private val chatDao = db.chatDao()
    private val messageDao = db.messageDao()
    private val statusDao = db.statusDao()
    private val callDao = db.callDao()
    private val channelDao = db.channelDao()

    private val _typingChats = MutableStateFlow<Map<String, String>>(emptyMap())
    val typingChats: StateFlow<Map<String, String>> = _typingChats

    private val _incomingCall = MutableStateFlow<ServerEvent.IncomingCall?>(null)
    val incomingCall: StateFlow<ServerEvent.IncomingCall?> = _incomingCall

    val chatsFlow: Flow<List<ChatEntity>> = chatDao.observeAllChats()
    val statusesFlow: Flow<List<StatusEntity>> = statusDao.observeStatuses()
    val callsFlow: Flow<List<CallEntity>> = callDao.observeCalls()
    val channelsFlow: Flow<List<ChannelEntity>> = channelDao.observeChannels()
    val settingsFlow: Flow<AppSettings> = prefs.settingsFlow

    init {
        observeServerEvents()
        observeConnectionConfig()
    }

    private fun observeConnectionConfig() {
        scope.launch {
            settingsFlow
                .map { Triple(it.serverEnabled, it.serverUrl, it.authToken) }
                .distinctUntilChanged()
                .collect { (enabled, url, token) ->
                    if (enabled && url.isNotBlank() && token.isNotBlank()) {
                        wsClient.connect(url, token)
                        syncFromServer()
                    } else {
                        wsClient.disconnect()
                    }
                }
        }
    }

    private fun observeServerEvents() {
        scope.launch {
            wsClient.events.collect { event ->
                val settings = prefs.getSettings()
                when (event) {
                    is ServerEvent.NewMessage -> handleIncomingRemoteMessage(event.message, settings)
                    is ServerEvent.MessageAck -> {
                        messageDao.getMessageById(event.clientMessageId)?.let { local ->
                            messageDao.upsertMessage(
                                local.copy(
                                    status = event.message.status,
                                    serverMessageId = event.message.id,
                                )
                            )
                        }
                        chatDao.getChatByServerId(event.message.chatId)?.let { chat ->
                            chatDao.upsertChat(chat.copy(lastMessageStatus = event.message.status))
                        }
                    }
                    is ServerEvent.MessageStatusUpdate -> {
                        for (serverId in event.messageIds) {
                            messageDao.updateStatusByServerId(serverId, event.status)
                        }
                        chatDao.getChatByServerId(event.chatId)?.let { chat ->
                            chatDao.upsertChat(chat.copy(lastMessageStatus = event.status))
                        }
                    }
                    is ServerEvent.MessageReactionUpdate -> {
                        val target = messageDao.getMessageByServerId(event.messageId)
                            ?: messageDao.getMessageById(event.messageId)
                        target?.let {
                            messageDao.updateReactions(it.id, event.reactionsSummary)
                        }
                    }
                    is ServerEvent.MessageDeleted -> {
                        val target = messageDao.getMessageByServerId(event.messageId)
                            ?: messageDao.getMessageById(event.messageId)
                        target?.let {
                            messageDao.markDeletedForEveryone(it.id)
                        }
                    }
                    is ServerEvent.Typing -> {
                        val chat = chatDao.getChatByServerId(event.chatId) ?: return@collect
                        val map = _typingChats.value.toMutableMap()
                        if (event.isTyping) {
                            map[chat.id] = if (chat.isGroup) "${event.userName} يكتب الآن..." else "يكتب الآن..."
                        } else {
                            map.remove(chat.id)
                        }
                        _typingChats.value = map
                    }
                    is ServerEvent.Presence -> {
                        val chats = chatDao.getAllChatsOnce()
                        for (c in chats) {
                            if (c.peerUserId == event.userId) {
                                chatDao.upsertChat(
                                    c.copy(
                                        isOnline = event.online,
                                        lastSeen = event.lastSeen ?: c.lastSeen,
                                    )
                                )
                            }
                        }
                    }
                    is ServerEvent.NewStatus -> {
                        val s = event.status
                        statusDao.upsertStatus(
                            StatusEntity(
                                id = s.id,
                                ownerId = s.userId,
                                ownerName = s.userName,
                                avatarColor = s.avatarColor,
                                isMine = s.userId == settings.serverUserId,
                                type = s.type,
                                text = s.text,
                                mediaUri = s.mediaUrl,
                                backgroundColor = s.backgroundColor,
                                createdAt = s.createdAt,
                                isViewed = false,
                            )
                        )
                    }
                    is ServerEvent.IncomingCall -> {
                        _incomingCall.value = event
                    }
                    is ServerEvent.CallEnded, is ServerEvent.CallRejected -> {
                        _incomingCall.value = null
                    }
                    else -> Unit
                }
            }
        }
    }

    private suspend fun handleIncomingRemoteMessage(remote: RemoteMessage, settings: AppSettings) {
        var chat = chatDao.getChatByServerId(remote.chatId)
        if (chat == null) {
            syncFromServer()
            chat = chatDao.getChatByServerId(remote.chatId) ?: return
        }
        val isFromMe = remote.senderId == settings.serverUserId
        val localMsg = MessageEntity(
            id = remote.id,
            chatId = chat.id,
            senderId = remote.senderId,
            senderName = remote.senderName,
            isFromMe = isFromMe,
            type = remote.type,
            text = remote.text,
            mediaUri = remote.mediaUrl?.let {
                if (it.startsWith("/")) "${settings.serverUrl}$it" else it
            },
            audioDurationMs = remote.audioDurationMs,
            timestamp = remote.timestamp,
            status = remote.status,
            replyToMessageId = remote.replyToMessageId,
            reactionsSummary = remote.reactionsSummary,
            isDeletedForEveryone = remote.isDeletedForEveryone,
            serverMessageId = remote.id,
        )
        messageDao.upsertMessage(localMsg)

        val preview = when (remote.type) {
            MessageType.IMAGE.name -> "📷 صورة"
            MessageType.AUDIO.name -> "🎤 رسالة صوتية"
            else -> remote.text
        }
        chatDao.upsertChat(
            chat.copy(
                lastMessageText = preview,
                lastMessageType = remote.type,
                lastMessageTimestamp = remote.timestamp,
                lastMessageStatus = remote.status,
                lastMessageFromMe = isFromMe,
                unreadCount = if (isFromMe) chat.unreadCount else chat.unreadCount + 1,
            )
        )
    }

    fun observeChat(chatId: String): Flow<ChatEntity?> = chatDao.observeChat(chatId)
    fun observeMessages(chatId: String): Flow<List<MessageEntity>> = messageDao.observeMessages(chatId)

    suspend fun openChat(chatId: String) {
        chatDao.clearUnreadCount(chatId)
        val chat = chatDao.getChatById(chatId) ?: return
        val settings = prefs.getSettings()
        if (settings.serverEnabled && chat.serverChatId != null && settings.readReceiptsEnabled) {
            wsClient.sendPayload(
                JSONObject().apply {
                    put("type", "message:read")
                    put("chatId", chat.serverChatId)
                }
            )
        }
    }

    suspend fun sendMessage(
        chatId: String,
        text: String,
        type: MessageType = MessageType.TEXT,
        mediaUri: String? = null,
        audioDurationMs: Long = 0L,
        replyTo: MessageEntity? = null,
    ) {
        val chat = chatDao.getChatById(chatId) ?: return
        val settings = prefs.getSettings()
        val msgId = UUID.randomUUID().toString()
        val now = System.currentTimeMillis()

        val previewText = when (type) {
            MessageType.IMAGE -> if (text.isNotBlank()) "📷 $text" else "📷 صورة"
            MessageType.AUDIO -> "🎤 رسالة صوتية"
            else -> text
        }

        val initialStatus = if (settings.serverEnabled) MessageStatus.PENDING.name else MessageStatus.SENT.name
        val message = MessageEntity(
            id = msgId,
            chatId = chatId,
            senderId = settings.serverUserId.ifBlank { "me" },
            senderName = settings.userName,
            isFromMe = true,
            type = type.name,
            text = text,
            mediaUri = mediaUri,
            audioDurationMs = audioDurationMs,
            timestamp = now,
            status = initialStatus,
            replyToMessageId = replyTo?.id,
            replyToText = when {
                replyTo == null -> null
                replyTo.type == MessageType.IMAGE.name -> "📷 صورة"
                replyTo.type == MessageType.AUDIO.name -> "🎤 رسالة صوتية"
                else -> replyTo.text
            },
            replyToSenderName = replyTo?.senderName,
        )
        messageDao.upsertMessage(message)
        chatDao.upsertChat(
            chat.copy(
                lastMessageText = previewText,
                lastMessageType = type.name,
                lastMessageTimestamp = now,
                lastMessageStatus = initialStatus,
                lastMessageFromMe = true,
            )
        )

        if (settings.serverEnabled && chat.serverChatId != null && settings.authToken.isNotBlank()) {
            var remoteMediaUrl: String? = null
            if (mediaUri != null && (type == MessageType.IMAGE || type == MessageType.AUDIO)) {
                val file = resolveUriToTempFile(mediaUri, if (type == MessageType.AUDIO) "m4a" else "jpg")
                if (file != null) {
                    val mime = if (type == MessageType.AUDIO) "audio/mp4" else "image/jpeg"
                    remoteMediaUrl = api.uploadMedia(settings.serverUrl, settings.authToken, file, mime).getOrNull()
                    if (mediaUri.contains("/cache/")) file.delete()
                }
            }
            wsClient.sendPayload(
                JSONObject().apply {
                    put("type", "message:send")
                    put("chatId", chat.serverChatId)
                    put("clientMessageId", msgId)
                    put("messageType", type.name)
                    put("text", text)
                    if (remoteMediaUrl != null) put("mediaUrl", remoteMediaUrl)
                    put("audioDurationMs", audioDurationMs)
                    if (replyTo?.serverMessageId != null) put("replyToMessageId", replyTo.serverMessageId)
                }
            )
        } else {
            // Instant Local Mode lifecycle + optional smart Arabic auto-reply
            simulateLocalDeliveryAndReply(chat, message, settings)
        }
    }

    private fun simulateLocalDeliveryAndReply(
        chat: ChatEntity,
        sentMessage: MessageEntity,
        settings: AppSettings,
    ) {
        scope.launch(Dispatchers.IO) {
            delay(350)
            messageDao.updateStatus(sentMessage.id, MessageStatus.DELIVERED.name)
            chatDao.getChatById(chat.id)?.let {
                if (it.lastMessageTimestamp == sentMessage.timestamp) {
                    chatDao.upsertChat(it.copy(lastMessageStatus = MessageStatus.DELIVERED.name))
                }
            }

            if (!settings.autoSimulateReplies || chat.id == "chat_vip_locked") {
                if (settings.readReceiptsEnabled) {
                    delay(600)
                    messageDao.updateStatus(sentMessage.id, MessageStatus.READ.name)
                }
                return@launch
            }

            delay(700)
            if (settings.readReceiptsEnabled) {
                messageDao.updateStatus(sentMessage.id, MessageStatus.READ.name)
                chatDao.getChatById(chat.id)?.let {
                    if (it.lastMessageTimestamp == sentMessage.timestamp) {
                        chatDao.upsertChat(it.copy(lastMessageStatus = MessageStatus.READ.name))
                    }
                }
            }

            val typingMap = _typingChats.value.toMutableMap()
            typingMap[chat.id] = if (chat.isGroup) "أحد الأعضاء يكتب الآن..." else "يكتب الآن..."
            _typingChats.value = typingMap

            delay(1300)

            val cleared = _typingChats.value.toMutableMap()
            cleared.remove(chat.id)
            _typingChats.value = cleared

            val replyText = buildSmartArabicReply(chat, sentMessage)
            val replyNow = System.currentTimeMillis()
            val replySender = if (chat.isGroup) "أحمد" else chat.name
            val incoming = MessageEntity(
                id = UUID.randomUUID().toString(),
                chatId = chat.id,
                senderId = chat.id,
                senderName = replySender,
                isFromMe = false,
                type = MessageType.TEXT.name,
                text = replyText,
                timestamp = replyNow,
                status = MessageStatus.READ.name,
            )
            messageDao.upsertMessage(incoming)
            chatDao.getChatById(chat.id)?.let { latest ->
                chatDao.upsertChat(
                    latest.copy(
                        lastMessageText = replyText,
                        lastMessageType = MessageType.TEXT.name,
                        lastMessageTimestamp = replyNow,
                        lastMessageStatus = MessageStatus.READ.name,
                        lastMessageFromMe = false,
                    )
                )
            }
        }
    }

    private fun buildSmartArabicReply(chat: ChatEntity, msg: MessageEntity): String {
        val t = msg.text.trim()
        return when {
            msg.type == MessageType.AUDIO.name -> "وصلتني رسالتك الصوتية بوضوح 🎧👍"
            msg.type == MessageType.IMAGE.name -> "صورة جميلة جداً! شكراً لمشاركتها 💜"
            t.contains("السلام") -> "وعليكم السلام ورحمة الله وبركاته يا ناصر 🌹"
            t.contains("مرحبا") || t.contains("اهلا") || t.contains("هلا") -> "أهلاً بك يا ناصر! نورت دردشة ناصر 💜"
            t.contains("كيف") || t.contains("اخبار") -> "الحمد لله بأفضل حال، وأنت كيف أمورك؟"
            t.contains("شكرا") -> "العفو يا غالي، تحت أمرك دائماً ✨"
            chat.isGroup -> "ممتاز يا ناصر، كلنا متفقون على ذلك 👍"
            else -> listOf(
                "تمام يا ناصر، وصلت رسالتك 👍",
                "جميل جداً! الثيم البنفسجي هنا مريح جداً للعين 💜",
                "أحسنت، فكرة رائعة ✨",
                "حسناً، سأتابع معك التفاصيل بعد قليل.",
            ).random()
        }
    }

    fun sendTypingIndicator(chatId: String, isTyping: Boolean) {
        scope.launch(Dispatchers.IO) {
            val settings = prefs.getSettings()
            val chat = chatDao.getChatById(chatId) ?: return@launch
            if (settings.serverEnabled && chat.serverChatId != null) {
                wsClient.sendPayload(
                    JSONObject().apply {
                        put("type", "typing")
                        put("chatId", chat.serverChatId)
                        put("isTyping", isTyping)
                    }
                )
            }
        }
    }

    suspend fun reactToMessage(messageId: String, emoji: String) {
        val msg = messageDao.getMessageById(messageId) ?: return
        val newSummary = if (msg.reactionsSummary.startsWith(emoji)) "" else "$emoji 1"
        messageDao.updateReactions(messageId, newSummary)
        val settings = prefs.getSettings()
        if (settings.serverEnabled && msg.serverMessageId != null) {
            wsClient.sendPayload(
                JSONObject().apply {
                    put("type", "message:react")
                    put("messageId", msg.serverMessageId)
                    put("emoji", if (newSummary.isEmpty()) "" else emoji)
                }
            )
        }
    }

    suspend fun toggleStarMessage(messageId: String) {
        val msg = messageDao.getMessageById(messageId) ?: return
        messageDao.setStarred(messageId, !msg.isStarred)
    }

    suspend fun deleteMessage(messageId: String, forEveryone: Boolean) {
        val msg = messageDao.getMessageById(messageId) ?: return
        if (forEveryone && msg.isFromMe) {
            messageDao.markDeletedForEveryone(messageId)
            val settings = prefs.getSettings()
            if (settings.serverEnabled && msg.serverMessageId != null) {
                wsClient.sendPayload(
                    JSONObject().apply {
                        put("type", "message:delete")
                        put("messageId", msg.serverMessageId)
                    }
                )
            }
        } else {
            messageDao.deleteMessage(messageId)
        }
    }

    suspend fun forwardMessage(sourceMessage: MessageEntity, targetChatId: String) {
        sendMessage(
            chatId = targetChatId,
            text = sourceMessage.text,
            type = MessageType.valueOf(sourceMessage.type),
            mediaUri = sourceMessage.mediaUri,
            audioDurationMs = sourceMessage.audioDurationMs,
        )
    }

    suspend fun clearChat(chatId: String) {
        messageDao.clearChatMessages(chatId)
        chatDao.getChatById(chatId)?.let {
            chatDao.upsertChat(it.copy(lastMessageText = "", unreadCount = 0))
        }
    }

    suspend fun createNewChat(name: String, phone: String, avatarColor: String): String {
        val settings = prefs.getSettings()
        if (settings.serverEnabled && settings.authToken.isNotBlank()) {
            val remote = api.createDirectChat(
                baseUrl = settings.serverUrl,
                token = settings.authToken,
                selfUserId = settings.serverUserId,
                phone = phone,
            )
            if (remote.isSuccess) {
                val r = remote.getOrThrow()
                val entity = ChatEntity(
                    id = "srv_${r.id}",
                    name = r.name,
                    phone = r.phone.orEmpty(),
                    about = r.about,
                    avatarColor = r.avatarColor,
                    isGroup = r.isGroup,
                    isOnline = r.peerOnline,
                    lastSeen = r.peerLastSeen,
                    serverChatId = r.id,
                    peerUserId = r.peerUserId,
                )
                chatDao.upsertChat(entity)
                return entity.id
            }
        }

        val id = "chat_${UUID.randomUUID()}"
        val now = System.currentTimeMillis()
        val chat = ChatEntity(
            id = id,
            name = name,
            phone = phone,
            about = "متاح على دردشة ناصر",
            avatarColor = avatarColor,
            isOnline = true,
            lastSeen = now,
            lastMessageText = "بدأت محادثة جديدة",
            lastMessageTimestamp = now,
        )
        chatDao.upsertChat(chat)
        return id
    }

    suspend fun createNewGroup(name: String, memberChatIds: List<String>, avatarColor: String): String {
        val id = "grp_${UUID.randomUUID()}"
        val now = System.currentTimeMillis()
        val chat = ChatEntity(
            id = id,
            name = name,
            about = "مجموعة في دردشة ناصر",
            avatarColor = avatarColor,
            isGroup = true,
            participantCount = memberChatIds.size + 1,
            lastMessageText = "تم إنشاء المجموعة «$name»",
            lastMessageType = MessageType.SYSTEM.name,
            lastMessageTimestamp = now,
        )
        chatDao.upsertChat(chat)
        messageDao.upsertMessage(
            MessageEntity(
                id = UUID.randomUUID().toString(),
                chatId = id,
                senderId = "system",
                senderName = "النظام",
                isFromMe = false,
                type = MessageType.SYSTEM.name,
                text = "أنشأت المجموعة «$name»",
                timestamp = now,
            )
        )
        return id
    }

    suspend fun setPinned(chatId: String, pinned: Boolean) = chatDao.setPinned(chatId, pinned)
    suspend fun setMuted(chatId: String, muted: Boolean) = chatDao.setMuted(chatId, muted)
    suspend fun setArchived(chatId: String, archived: Boolean) = chatDao.setArchived(chatId, archived)
    suspend fun setLocked(chatId: String, locked: Boolean) = chatDao.setLocked(chatId, locked)
    suspend fun setFavorite(chatId: String, favorite: Boolean) = chatDao.setFavorite(chatId, favorite)
    suspend fun deleteChat(chatId: String) {
        messageDao.clearChatMessages(chatId)
        chatDao.deleteChat(chatId)
    }

    suspend fun addMyStatus(type: String, text: String, mediaUri: String?, bgHex: String) {
        val settings = prefs.getSettings()
        var remoteUrl: String? = null
        if (settings.serverEnabled && settings.authToken.isNotBlank()) {
            if (mediaUri != null) {
                val file = resolveUriToTempFile(mediaUri, "jpg")
                if (file != null) {
                    remoteUrl = api.uploadMedia(settings.serverUrl, settings.authToken, file, "image/jpeg").getOrNull()
                }
            }
            api.postStatus(
                baseUrl = settings.serverUrl,
                token = settings.authToken,
                selfUserId = settings.serverUserId,
                type = type,
                text = text,
                mediaUrl = remoteUrl,
                backgroundColor = bgHex,
            )
        }

        statusDao.upsertStatus(
            StatusEntity(
                id = UUID.randomUUID().toString(),
                ownerId = settings.serverUserId.ifBlank { "me" },
                ownerName = "حالتي",
                avatarColor = settings.userAvatarColor,
                isMine = true,
                type = type,
                text = text,
                mediaUri = remoteUrl ?: mediaUri,
                backgroundColor = bgHex,
                createdAt = System.currentTimeMillis(),
                isViewed = true,
            )
        )
    }

    suspend fun markStatusViewed(statusId: String) {
        statusDao.markViewed(statusId)
    }

    suspend fun toggleChannelFollow(channelId: String, following: Boolean) {
        channelDao.setFollowing(channelId, following)
    }

    suspend fun recordCall(
        chat: ChatEntity,
        callType: CallType,
        direction: CallDirection,
        durationSec: Int,
    ) {
        callDao.insertCall(
            CallEntity(
                id = UUID.randomUUID().toString(),
                contactId = chat.id,
                contactName = chat.name,
                avatarColor = chat.avatarColor,
                callType = callType.name,
                direction = direction.name,
                durationSec = durationSec,
                timestamp = System.currentTimeMillis(),
            )
        )
    }

    fun sendCallSignal(type: String, callId: String, targetUserId: String?, callType: String, durationSec: Int = 0) {
        if (targetUserId.isNullOrBlank()) return
        wsClient.sendPayload(
            JSONObject().apply {
                put("type", type)
                put("callId", callId)
                put("targetUserId", targetUserId)
                put("callType", callType)
                put("durationSec", durationSec)
            }
        )
    }

    fun clearIncomingCall() {
        _incomingCall.value = null
    }

    suspend fun testServerHealth(url: String): Result<String> = api.checkHealth(url)

    /** Creates an account on the server from a phone number, name, username and PIN, then signs in to it. */
    suspend fun registerOnServer(
        url: String,
        phone: String,
        name: String,
        username: String,
        pin: String,
    ): Result<Unit> {
        val defaults = AppSettings()
        return api.register(url, phone, name, username, pin, defaults.userAbout, defaults.userAvatarColor)
            .mapCatching { auth -> finishServerAuth(url, auth) }
    }

    /** Signs in to an existing account with its phone number and PIN. */
    suspend fun loginToServer(url: String, phone: String, pin: String): Result<Unit> =
        api.login(url, phone, pin).mapCatching { auth -> finishServerAuth(url, auth) }

    /** Keeps the session and profile on this device, then pulls the account's chats. */
    private suspend fun finishServerAuth(url: String, auth: AuthResponse) {
        prefs.updateProfile(auth.user.name, auth.user.about, auth.user.phone, auth.user.avatarColor)
        prefs.setUsername(auth.user.username)
        prefs.setServerConfig(
            enabled = true,
            url = url,
            token = auth.token,
            userId = auth.user.id,
        )
        syncFromServer()
    }

    /** Asks the server whether a username is valid and still free. */
    suspend fun checkUsername(url: String, username: String): Result<UsernameCheck> =
        api.checkUsername(url, username)

    /** Changes this account's username on the server and keeps the local copy in step. */
    suspend fun changeUsername(username: String): Result<String> {
        val s = prefs.getSettings()
        if (!s.isSignedIn) return Result.failure(IllegalStateException("سجّل الدخول أولاً"))
        return api.updateProfile(
            baseUrl = s.serverUrl,
            token = s.authToken,
            name = s.userName,
            about = s.userAbout,
            avatarColor = s.userAvatarColor,
            hideLastSeen = s.hideLastSeen,
            readReceiptsEnabled = s.readReceiptsEnabled,
            username = username,
        ).map { user ->
            prefs.setUsername(user.username)
            user.username
        }
    }

    /** Signs out: forgets the session and clears the chats stored on this device. */
    suspend fun logout() {
        prefs.clearAuth()
        prefs.setUsername("")
        prefs.setLocalModeChosen(false)
        withContext(Dispatchers.IO) { db.clearAllTables() }
    }

    suspend fun syncFromServer() {
        val settings = prefs.getSettings()
        if (!settings.serverEnabled || settings.authToken.isBlank()) return
        val chatsRes = api.fetchChats(settings.serverUrl, settings.authToken, settings.serverUserId)
        chatsRes.getOrNull()?.forEach { rc ->
            val localId = "srv_${rc.id}"
            val existing = chatDao.getChatById(localId)
            val preview = when (rc.lastMessage?.type) {
                MessageType.IMAGE.name -> "📷 صورة"
                MessageType.AUDIO.name -> "🎤 رسالة صوتية"
                else -> rc.lastMessage?.text.orEmpty()
            }
            chatDao.upsertChat(
                ChatEntity(
                    id = localId,
                    name = rc.name,
                    phone = rc.phone.orEmpty(),
                    about = rc.about,
                    avatarColor = rc.avatarColor,
                    isGroup = rc.isGroup,
                    isPinned = existing?.isPinned ?: false,
                    isMuted = existing?.isMuted ?: false,
                    isArchived = existing?.isArchived ?: false,
                    isLocked = existing?.isLocked ?: false,
                    isFavorite = existing?.isFavorite ?: false,
                    lastMessageText = preview,
                    lastMessageType = rc.lastMessage?.type ?: MessageType.TEXT.name,
                    lastMessageTimestamp = rc.updatedAt,
                    lastMessageStatus = rc.lastMessage?.status ?: MessageStatus.READ.name,
                    lastMessageFromMe = rc.lastMessage?.senderId == settings.serverUserId,
                    unreadCount = rc.unreadCount,
                    isOnline = rc.peerOnline,
                    lastSeen = rc.peerLastSeen,
                    participantCount = rc.participantCount,
                    serverChatId = rc.id,
                    peerUserId = rc.peerUserId,
                )
            )
            api.fetchMessages(settings.serverUrl, settings.authToken, rc.id).getOrNull()?.let { msgs ->
                val entities = msgs.map { rm ->
                    MessageEntity(
                        id = rm.id,
                        chatId = localId,
                        senderId = rm.senderId,
                        senderName = rm.senderName,
                        isFromMe = rm.senderId == settings.serverUserId,
                        type = rm.type,
                        text = rm.text,
                        mediaUri = rm.mediaUrl?.let {
                            if (it.startsWith("/")) "${settings.serverUrl}$it" else it
                        },
                        audioDurationMs = rm.audioDurationMs,
                        timestamp = rm.timestamp,
                        status = rm.status,
                        replyToMessageId = rm.replyToMessageId,
                        reactionsSummary = rm.reactionsSummary,
                        isDeletedForEveryone = rm.isDeletedForEveryone,
                        serverMessageId = rm.id,
                    )
                }
                messageDao.upsertMessages(entities)
            }
        }
    }

    /** Finds other accounts by @username, name or phone digits. An empty query finds nothing. */
    suspend fun fetchRemoteUsers(query: String): List<RemoteUser> {
        val settings = prefs.getSettings()
        val clean = query.trim()
        if (!settings.isSignedIn || clean.isEmpty()) return emptyList()
        return api.fetchUsers(settings.serverUrl, settings.authToken, clean).getOrDefault(emptyList())
    }

    suspend fun startRemoteChatWithUser(user: RemoteUser): String {
        val settings = prefs.getSettings()
        val res = api.createDirectChat(
            baseUrl = settings.serverUrl,
            token = settings.authToken,
            selfUserId = settings.serverUserId,
            targetUserId = user.id,
        )
        val rc = res.getOrThrow()
        val localId = "srv_${rc.id}"
        chatDao.upsertChat(
            ChatEntity(
                id = localId,
                name = rc.name,
                phone = rc.phone.orEmpty(),
                about = rc.about,
                avatarColor = rc.avatarColor,
                isOnline = rc.peerOnline,
                lastSeen = rc.peerLastSeen,
                serverChatId = rc.id,
                peerUserId = rc.peerUserId,
            )
        )
        return localId
    }

    private fun resolveUriToTempFile(uriString: String, ext: String): File? {
        return try {
            if (uriString.startsWith("/")) {
                File(uriString)
            } else if (uriString.startsWith("file://")) {
                File(android.net.Uri.parse(uriString).path ?: return null)
            } else {
                val uri = android.net.Uri.parse(uriString)
                val outFile = File(context.cacheDir, "upload_${UUID.randomUUID()}.$ext")
                context.contentResolver.openInputStream(uri)?.use { input ->
                    outFile.outputStream().use { output -> input.copyTo(output) }
                }
                outFile
            }
        } catch (_: Exception) {
            null
        }
    }
}
