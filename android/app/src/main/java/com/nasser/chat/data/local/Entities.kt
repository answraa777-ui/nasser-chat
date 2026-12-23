package com.nasser.chat.data.local

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

enum class MessageType {
    TEXT,
    IMAGE,
    AUDIO,
    SYSTEM
}

enum class MessageStatus {
    PENDING,
    SENT,
    DELIVERED,
    READ
}

enum class CallType {
    VOICE,
    VIDEO
}

enum class CallDirection {
    INCOMING,
    OUTGOING,
    MISSED
}

enum class LastSeenVisibility(val id: String, val labelAr: String) {
    EVERYONE("everyone", "الكل"),
    CONTACTS("contacts", "جهات الاتصال"),
    NOBODY("nobody", "لا أحد");

    companion object {
        fun fromId(id: String?): LastSeenVisibility =
            entries.firstOrNull { it.id == id } ?: EVERYONE
    }
}

@Entity(tableName = "chats")
data class ChatEntity(
    @PrimaryKey val id: String,
    val name: String,
    val phone: String = "",
    val about: String = "متاح على دردشة ناصر",
    val avatarColor: String = "#7C3AED",
    val isGroup: Boolean = false,
    val isPinned: Boolean = false,
    val isMuted: Boolean = false,
    val isArchived: Boolean = false,
    val isLocked: Boolean = false,
    val isFavorite: Boolean = false,
    val lastMessageText: String = "",
    val lastMessageType: String = MessageType.TEXT.name,
    val lastMessageTimestamp: Long = System.currentTimeMillis(),
    val lastMessageStatus: String = MessageStatus.READ.name,
    val lastMessageFromMe: Boolean = false,
    val unreadCount: Int = 0,
    val isOnline: Boolean = false,
    val lastSeen: Long = System.currentTimeMillis(),
    val participantCount: Int = 2,
    val serverChatId: String? = null,
    val peerUserId: String? = null,
)

@Entity(
    tableName = "messages",
    indices = [Index(value = ["chatId", "timestamp"])]
)
data class MessageEntity(
    @PrimaryKey val id: String,
    val chatId: String,
    val senderId: String,
    val senderName: String,
    val isFromMe: Boolean,
    val type: String = MessageType.TEXT.name,
    val text: String = "",
    val mediaUri: String? = null,
    val audioDurationMs: Long = 0L,
    val timestamp: Long = System.currentTimeMillis(),
    val status: String = MessageStatus.SENT.name,
    val replyToMessageId: String? = null,
    val replyToText: String? = null,
    val replyToSenderName: String? = null,
    val reactionsSummary: String = "",
    val isStarred: Boolean = false,
    val isDeletedForEveryone: Boolean = false,
    val serverMessageId: String? = null,
)

@Entity(tableName = "statuses")
data class StatusEntity(
    @PrimaryKey val id: String,
    val ownerId: String,
    val ownerName: String,
    val avatarColor: String = "#7C3AED",
    val isMine: Boolean = false,
    val type: String = "TEXT", // TEXT or IMAGE
    val text: String = "",
    val mediaUri: String? = null,
    val backgroundColor: String = "#5B21B6",
    val createdAt: Long = System.currentTimeMillis(),
    val isViewed: Boolean = false,
)

@Entity(tableName = "calls")
data class CallEntity(
    @PrimaryKey val id: String,
    val contactId: String,
    val contactName: String,
    val avatarColor: String = "#7C3AED",
    val callType: String = CallType.VOICE.name,
    val direction: String = CallDirection.OUTGOING.name,
    val durationSec: Int = 0,
    val timestamp: Long = System.currentTimeMillis(),
)

@Entity(tableName = "channels")
data class ChannelEntity(
    @PrimaryKey val id: String,
    val name: String,
    val followersLabel: String,
    val lastUpdate: String,
    val avatarColor: String = "#7C3AED",
    val isFollowing: Boolean = true,
)
