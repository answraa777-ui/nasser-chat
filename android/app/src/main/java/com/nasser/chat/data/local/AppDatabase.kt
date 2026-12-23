package com.nasser.chat.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.sqlite.db.SupportSQLiteDatabase
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

@Database(
    entities = [
        ChatEntity::class,
        MessageEntity::class,
        StatusEntity::class,
        CallEntity::class,
        ChannelEntity::class,
    ],
    version = 1,
    exportSchema = false,
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun chatDao(): ChatDao
    abstract fun messageDao(): MessageDao
    abstract fun statusDao(): StatusDao
    abstract fun callDao(): CallDao
    abstract fun channelDao(): ChannelDao

    companion object {
        @Volatile
        private var INSTANCE: AppDatabase? = null

        fun getInstance(context: Context): AppDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "nasser_chat.db"
                ).addCallback(object : Callback() {
                    override fun onCreate(db: SupportSQLiteDatabase) {
                        super.onCreate(db)
                        CoroutineScope(Dispatchers.IO).launch {
                            INSTANCE?.let { seedInitialData(it) }
                        }
                    }
                }).build().also { INSTANCE = it }
            }
        }

        private suspend fun seedInitialData(db: AppDatabase) {
            val now = System.currentTimeMillis()
            val minute = 60_000L
            val hour = 60 * minute

            val chats = listOf(
                ChatEntity(
                    id = "chat_ahmed",
                    name = "أحمد المنصور",
                    phone = "+218 91 234 5678",
                    about = "الحمد لله دائماً وأبداً",
                    avatarColor = "#9333EA",
                    isPinned = true,
                    isFavorite = true,
                    isOnline = true,
                    lastSeen = now,
                    lastMessageText = "الثيم البنفسجي في دردشة ناصر طلع أسطوري 🔥",
                    lastMessageType = MessageType.TEXT.name,
                    lastMessageTimestamp = now - 3 * minute,
                    lastMessageStatus = MessageStatus.READ.name,
                    lastMessageFromMe = false,
                    unreadCount = 2,
                ),
                ChatEntity(
                    id = "chat_family",
                    name = "مجموعة العائلة الكريمة",
                    phone = "",
                    about = "تجمع العائلة والأخبار السعيدة",
                    avatarColor = "#7C3AED",
                    isGroup = true,
                    isPinned = true,
                    isFavorite = true,
                    participantCount = 8,
                    lastMessageText = "لا تنسوا جمعة الغداء اليوم الساعة ٢ ظهراً",
                    lastMessageType = MessageType.TEXT.name,
                    lastMessageTimestamp = now - 28 * minute,
                    lastMessageStatus = MessageStatus.READ.name,
                    lastMessageFromMe = false,
                    unreadCount = 4,
                ),
                ChatEntity(
                    id = "chat_sara",
                    name = "سارة خالد",
                    phone = "+218 92 876 5432",
                    about = "مصممة واجهات UI/UX",
                    avatarColor = "#EC4899",
                    isFavorite = true,
                    isOnline = false,
                    lastSeen = now - 45 * minute,
                    lastMessageText = "تم إرسال الملفات والملاحظات الصوتية ✅",
                    lastMessageType = MessageType.TEXT.name,
                    lastMessageTimestamp = now - 2 * hour,
                    lastMessageStatus = MessageStatus.READ.name,
                    lastMessageFromMe = true,
                    unreadCount = 0,
                ),
                ChatEntity(
                    id = "chat_work",
                    name = "فريق تطوير المشاريع",
                    phone = "",
                    about = "متابعة المهام والإصدارات",
                    avatarColor = "#6366F1",
                    isGroup = true,
                    participantCount = 5,
                    lastMessageText = "رائع! نلتقي في مكالمة المساء للمراجعة",
                    lastMessageType = MessageType.TEXT.name,
                    lastMessageTimestamp = now - 5 * hour,
                    lastMessageStatus = MessageStatus.DELIVERED.name,
                    lastMessageFromMe = true,
                    unreadCount = 0,
                ),
                ChatEntity(
                    id = "chat_omar",
                    name = "عمر الصادق",
                    phone = "+218 94 555 1122",
                    about = "في العمل",
                    avatarColor = "#0EA5E9",
                    isOnline = true,
                    lastSeen = now,
                    lastMessageText = "هلا ناصر، كيف حالك اليوم؟",
                    lastMessageType = MessageType.TEXT.name,
                    lastMessageTimestamp = now - 24 * hour,
                    lastMessageStatus = MessageStatus.READ.name,
                    lastMessageFromMe = false,
                    unreadCount = 0,
                ),
                ChatEntity(
                    id = "chat_vip_locked",
                    name = "محادثة خاصة (مقفلة)",
                    phone = "+218 91 999 0000",
                    about = "محمية بقفل الدردشات",
                    avatarColor = "#A855F7",
                    isLocked = true,
                    isOnline = false,
                    lastSeen = now - 3 * hour,
                    lastMessageText = "هذه المحادثة محمية برمز سري أو بصمة 🔒",
                    lastMessageType = MessageType.TEXT.name,
                    lastMessageTimestamp = now - 6 * hour,
                    lastMessageStatus = MessageStatus.READ.name,
                    lastMessageFromMe = false,
                    unreadCount = 1,
                ),
                ChatEntity(
                    id = "chat_support",
                    name = "مرشد دردشة ناصر",
                    phone = "خدمة محلية",
                    about = "دليل الميزات والاتصال بالخادم",
                    avatarColor = "#10B981",
                    isArchived = false,
                    isOnline = true,
                    lastSeen = now,
                    lastMessageText = "أهلاً بك في دردشة ناصر! يمكنك التراسل فوراً أو ربط خادمك الخاص.",
                    lastMessageType = MessageType.TEXT.name,
                    lastMessageTimestamp = now - 36 * hour,
                    lastMessageStatus = MessageStatus.READ.name,
                    lastMessageFromMe = false,
                    unreadCount = 0,
                ),
            )
            db.chatDao().upsertChats(chats)

            val messages = listOf(
                MessageEntity(
                    id = "msg_1",
                    chatId = "chat_ahmed",
                    senderId = "ahmed",
                    senderName = "أحمد المنصور",
                    isFromMe = false,
                    text = "السلام عليكم يا ناصر! جربت النسخة الجديدة من تطبيقك؟",
                    timestamp = now - 15 * minute,
                    status = MessageStatus.READ.name,
                ),
                MessageEntity(
                    id = "msg_2",
                    chatId = "chat_ahmed",
                    senderId = "me",
                    senderName = "ناصر",
                    isFromMe = true,
                    text = "وعليكم السلام يا أحمد، أيوة شغال عليه الآن بتصميم بنفسجي ليلي فخم ✨",
                    timestamp = now - 10 * minute,
                    status = MessageStatus.READ.name,
                    reactionsSummary = "❤️ 1",
                ),
                MessageEntity(
                    id = "msg_3",
                    chatId = "chat_ahmed",
                    senderId = "ahmed",
                    senderName = "أحمد المنصور",
                    isFromMe = false,
                    text = "ما شاء الله! نفس ترتيب واتساب المريح لكن بشكل مختلف وأفخم بكثير.",
                    timestamp = now - 6 * minute,
                    status = MessageStatus.READ.name,
                    replyToMessageId = "msg_2",
                    replyToSenderName = "ناصر",
                    replyToText = "وعليكم السلام يا أحمد، أيوة شغال عليه الآن بتصميم بنفسجي ليلي فخم ✨",
                ),
                MessageEntity(
                    id = "msg_4",
                    chatId = "chat_ahmed",
                    senderId = "ahmed",
                    senderName = "أحمد المنصور",
                    isFromMe = false,
                    text = "الثيم البنفسجي في دردشة ناصر طلع أسطوري 🔥",
                    timestamp = now - 3 * minute,
                    status = MessageStatus.READ.name,
                ),
                MessageEntity(
                    id = "msg_fam_1",
                    chatId = "chat_family",
                    senderId = "walid",
                    senderName = "الوالد",
                    isFromMe = false,
                    text = "صباح الخير للجميع 🌹",
                    timestamp = now - 55 * minute,
                    status = MessageStatus.READ.name,
                ),
                MessageEntity(
                    id = "msg_fam_2",
                    chatId = "chat_family",
                    senderId = "me",
                    senderName = "ناصر",
                    isFromMe = true,
                    text = "صباح النور والسرور، إن شاء الله يومكم مبارك",
                    timestamp = now - 40 * minute,
                    status = MessageStatus.READ.name,
                ),
                MessageEntity(
                    id = "msg_fam_3",
                    chatId = "chat_family",
                    senderId = "khaled",
                    senderName = "خالد",
                    isFromMe = false,
                    text = "لا تنسوا جمعة الغداء اليوم الساعة ٢ ظهراً",
                    timestamp = now - 28 * minute,
                    status = MessageStatus.READ.name,
                ),
                MessageEntity(
                    id = "msg_sara_1",
                    chatId = "chat_sara",
                    senderId = "sara",
                    senderName = "سارة خالد",
                    isFromMe = false,
                    text = "مرحباً ناصر، هل تحتاج تعديل إضافي على الألوان البنفسجية؟",
                    timestamp = now - 3 * hour,
                    status = MessageStatus.READ.name,
                ),
                MessageEntity(
                    id = "msg_sara_2",
                    chatId = "chat_sara",
                    senderId = "me",
                    senderName = "ناصر",
                    isFromMe = true,
                    text = "تم إرسال الملفات والملاحظات الصوتية ✅",
                    timestamp = now - 2 * hour,
                    status = MessageStatus.READ.name,
                ),
                MessageEntity(
                    id = "msg_lock_1",
                    chatId = "chat_vip_locked",
                    senderId = "vip",
                    senderName = "محادثة خاصة",
                    isFromMe = false,
                    text = "هذه المحادثة محمية برمز سري أو بصمة 🔒",
                    timestamp = now - 6 * hour,
                    status = MessageStatus.READ.name,
                ),
                MessageEntity(
                    id = "msg_sup_1",
                    chatId = "chat_support",
                    senderId = "support",
                    senderName = "مرشد دردشة ناصر",
                    isFromMe = false,
                    text = "أهلاً بك في دردشة ناصر!\n• اسحب أي رسالة للرد عليها سريعاً.\n• اضغط مطولاً للتفاعل بالرموز أو التثبيت أو الحذف.\n• اضغط أيقونة الميكروفون لتسجيل رسالة صوتية حقيقية.\n• من الإعدادات يمكنك تفعيل قفل التطبيق أو ربط خادم Node.js للمراسلة بين الهواتف.",
                    timestamp = now - 36 * hour,
                    status = MessageStatus.READ.name,
                ),
            )
            db.messageDao().upsertMessages(messages)

            val statuses = listOf(
                StatusEntity(
                    id = "st_ahmed",
                    ownerId = "chat_ahmed",
                    ownerName = "أحمد المنصور",
                    avatarColor = "#9333EA",
                    type = "TEXT",
                    text = "مساء الخير من دردشة ناصر 💜✨",
                    backgroundColor = "#4C1D95",
                    createdAt = now - 40 * minute,
                    isViewed = false,
                ),
                StatusEntity(
                    id = "st_sara",
                    ownerId = "chat_sara",
                    ownerName = "سارة خالد",
                    avatarColor = "#EC4899",
                    type = "TEXT",
                    text = "العمل على تصاميم جديدة اليوم 🎨",
                    backgroundColor = "#701A75",
                    createdAt = now - 3 * hour,
                    isViewed = false,
                ),
                StatusEntity(
                    id = "st_omar",
                    ownerId = "chat_omar",
                    ownerName = "عمر الصادق",
                    avatarColor = "#0EA5E9",
                    type = "TEXT",
                    text = "الحمد لله على كل نعمة 🌿",
                    backgroundColor = "#1E1B4B",
                    createdAt = now - 8 * hour,
                    isViewed = true,
                ),
            )
            db.statusDao().upsertStatuses(statuses)

            val calls = listOf(
                CallEntity(
                    id = "call_1",
                    contactId = "chat_ahmed",
                    contactName = "أحمد المنصور",
                    avatarColor = "#9333EA",
                    callType = CallType.VIDEO.name,
                    direction = CallDirection.INCOMING.name,
                    durationSec = 312,
                    timestamp = now - 90 * minute,
                ),
                CallEntity(
                    id = "call_2",
                    contactId = "chat_sara",
                    contactName = "سارة خالد",
                    avatarColor = "#EC4899",
                    callType = CallType.VOICE.name,
                    direction = CallDirection.MISSED.name,
                    durationSec = 0,
                    timestamp = now - 5 * hour,
                ),
                CallEntity(
                    id = "call_3",
                    contactId = "chat_omar",
                    contactName = "عمر الصادق",
                    avatarColor = "#0EA5E9",
                    callType = CallType.VOICE.name,
                    direction = CallDirection.OUTGOING.name,
                    durationSec = 148,
                    timestamp = now - 26 * hour,
                ),
            )
            db.callDao().insertCalls(calls)

            val channels = listOf(
                ChannelEntity(
                    id = "ch_nasser",
                    name = "تحديثات دردشة ناصر",
                    followersLabel = "١٢ ألف متابع",
                    lastUpdate = "إطلاق الثيم البنفسجي الليلي الفخم رسمياً 💜",
                    avatarColor = "#9333EA",
                    isFollowing = true,
                ),
                ChannelEntity(
                    id = "ch_tech",
                    name = "أخبار التقنية والأندرويد",
                    followersLabel = "٨٥ ألف متابع",
                    lastUpdate = "أهم مميزات الخصوصية والأمان في التطبيقات الحديثة",
                    avatarColor = "#6366F1",
                    isFollowing = false,
                ),
            )
            db.channelDao().upsertChannels(channels)
        }
    }
}
