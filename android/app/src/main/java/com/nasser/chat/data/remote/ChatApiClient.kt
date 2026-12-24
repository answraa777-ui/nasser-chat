package com.nasser.chat.data.remote

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.asRequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.concurrent.TimeUnit

data class RemoteUser(
    val id: String,
    val phone: String,
    val name: String,
    val about: String,
    val avatarColor: String,
    val online: Boolean,
    val lastSeen: Long?,
    val username: String = "",
)

data class AuthResponse(
    val token: String,
    val user: RemoteUser,
)

/** Answer from the server to "is this username free?" */
data class UsernameCheck(
    val available: Boolean,
    val username: String,
    val reason: String,
)

data class RemoteMessage(
    val id: String,
    val chatId: String,
    val senderId: String,
    val senderName: String,
    val type: String,
    val text: String,
    val mediaUrl: String?,
    val audioDurationMs: Long,
    val replyToMessageId: String?,
    val status: String,
    val reactionsSummary: String,
    val isDeletedForEveryone: Boolean,
    val timestamp: Long,
)

data class RemoteChat(
    val id: String,
    val isGroup: Boolean,
    val name: String,
    val phone: String?,
    val about: String,
    val avatarColor: String,
    val participantCount: Int,
    val peerUserId: String?,
    val peerOnline: Boolean,
    val peerLastSeen: Long,
    val unreadCount: Int,
    val lastMessage: RemoteMessage?,
    val updatedAt: Long,
)

data class RemoteStatus(
    val id: String,
    val userId: String,
    val userName: String,
    val avatarColor: String,
    val type: String,
    val text: String,
    val mediaUrl: String?,
    val backgroundColor: String,
    val createdAt: Long,
    val isViewed: Boolean,
)

class ChatApiClient {

    private val client = OkHttpClient.Builder()
        .connectTimeout(8, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .writeTimeout(20, TimeUnit.SECONDS)
        .build()

    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()

    suspend fun checkHealth(baseUrl: String): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val clean = baseUrl.trim().removeSuffix("/")
            val req = Request.Builder().url("$clean/health").get().build()
            client.newCall(req).execute().use { resp ->
                val body = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) error("HTTP ${resp.code}")
                val json = JSONObject(body)
                json.optString("app", "دردشة ناصر")
            }
        }
    }

    /** Creates a new account. Fails with the server's message, e.g. when the phone or username is taken. */
    suspend fun register(
        baseUrl: String,
        phone: String,
        name: String,
        username: String,
        pin: String,
        about: String,
        avatarColor: String,
    ): Result<AuthResponse> = withContext(Dispatchers.IO) {
        runCatching {
            val clean = baseUrl.trim().removeSuffix("/")
            val payload = JSONObject().apply {
                put("phone", phone)
                put("name", name)
                put("username", username)
                put("pin", pin)
                put("about", about)
                put("avatarColor", avatarColor)
            }
            val req = Request.Builder()
                .url("$clean/api/auth/register")
                .post(payload.toString().toRequestBody(jsonMediaType))
                .build()
            client.newCall(req).execute().use { resp -> parseAuthResponse(resp, "فشل إنشاء الحساب") }
        }
    }

    /** Signs in to an existing account with its phone number and PIN. */
    suspend fun login(baseUrl: String, phone: String, pin: String): Result<AuthResponse> =
        withContext(Dispatchers.IO) {
            runCatching {
                val clean = baseUrl.trim().removeSuffix("/")
                val payload = JSONObject().apply {
                    put("phone", phone)
                    put("pin", pin)
                }
                val req = Request.Builder()
                    .url("$clean/api/auth/login")
                    .post(payload.toString().toRequestBody(jsonMediaType))
                    .build()
                client.newCall(req).execute().use { resp -> parseAuthResponse(resp, "فشل تسجيل الدخول") }
            }
        }

    /** Asks the server whether a username is valid and still free. */
    suspend fun checkUsername(baseUrl: String, username: String): Result<UsernameCheck> =
        withContext(Dispatchers.IO) {
            runCatching {
                val clean = baseUrl.trim().removeSuffix("/")
                val encoded = java.net.URLEncoder.encode(username, "UTF-8")
                val req = Request.Builder()
                    .url("$clean/api/auth/check-username?username=$encoded")
                    .get()
                    .build()
                client.newCall(req).execute().use { resp ->
                    val json = parseJsonOrEmpty(resp.body?.string().orEmpty())
                    if (!resp.isSuccessful) error(json.optString("error", "تعذر التحقق من اسم المستخدم"))
                    UsernameCheck(
                        available = json.optBoolean("available", false),
                        username = json.optString("username", ""),
                        reason = json.optString("reason", ""),
                    )
                }
            }
        }

    suspend fun updateProfile(
        baseUrl: String,
        token: String,
        name: String,
        about: String,
        avatarColor: String,
        hideLastSeen: String,
        readReceiptsEnabled: Boolean,
        username: String? = null,
    ): Result<RemoteUser> = withContext(Dispatchers.IO) {
        runCatching {
            val clean = baseUrl.trim().removeSuffix("/")
            val payload = JSONObject().apply {
                put("name", name)
                put("about", about)
                put("avatarColor", avatarColor)
                put("hideLastSeen", hideLastSeen)
                put("readReceiptsEnabled", readReceiptsEnabled)
                if (username != null) put("username", username)
            }
            val req = Request.Builder()
                .url("$clean/api/users/me")
                .header("Authorization", "Bearer $token")
                .put(payload.toString().toRequestBody(jsonMediaType))
                .build()
            client.newCall(req).execute().use { resp ->
                val body = resp.body?.string().orEmpty()
                val json = JSONObject(body)
                if (!resp.isSuccessful) error(json.optString("error", "تعذر تحديث الملف الشخصي"))
                parseUser(json.getJSONObject("user"))
            }
        }
    }

    suspend fun fetchUsers(baseUrl: String, token: String, query: String = ""): Result<List<RemoteUser>> =
        withContext(Dispatchers.IO) {
            runCatching {
                val clean = baseUrl.trim().removeSuffix("/")
                val req = Request.Builder()
                    .url("$clean/api/users?q=${java.net.URLEncoder.encode(query, "UTF-8")}")
                    .header("Authorization", "Bearer $token")
                    .get()
                    .build()
                client.newCall(req).execute().use { resp ->
                    val body = resp.body?.string().orEmpty()
                    val json = JSONObject(body)
                    if (!resp.isSuccessful) error(json.optString("error", "خطأ في جلب المستخدمين"))
                    val arr = json.getJSONArray("users")
                    List(arr.length()) { i -> parseUser(arr.getJSONObject(i)) }
                }
            }
        }

    suspend fun fetchChats(baseUrl: String, token: String, selfUserId: String): Result<List<RemoteChat>> =
        withContext(Dispatchers.IO) {
            runCatching {
                val clean = baseUrl.trim().removeSuffix("/")
                val req = Request.Builder()
                    .url("$clean/api/chats")
                    .header("Authorization", "Bearer $token")
                    .get()
                    .build()
                client.newCall(req).execute().use { resp ->
                    val body = resp.body?.string().orEmpty()
                    val json = JSONObject(body)
                    if (!resp.isSuccessful) error(json.optString("error", "خطأ في جلب الدردشات"))
                    val arr = json.getJSONArray("chats")
                    List(arr.length()) { i -> parseChat(arr.getJSONObject(i), selfUserId) }
                }
            }
        }

    suspend fun createDirectChat(
        baseUrl: String,
        token: String,
        selfUserId: String,
        targetUserId: String? = null,
        phone: String? = null,
        username: String? = null,
    ): Result<RemoteChat> = withContext(Dispatchers.IO) {
        runCatching {
            val clean = baseUrl.trim().removeSuffix("/")
            val payload = JSONObject().apply {
                if (targetUserId != null) put("userId", targetUserId)
                if (phone != null) put("phone", phone)
                if (username != null) put("username", username)
            }
            val req = Request.Builder()
                .url("$clean/api/chats/direct")
                .header("Authorization", "Bearer $token")
                .post(payload.toString().toRequestBody(jsonMediaType))
                .build()
            client.newCall(req).execute().use { resp ->
                val body = resp.body?.string().orEmpty()
                val json = JSONObject(body)
                if (!resp.isSuccessful) error(json.optString("error", "تعذر بدء المحادثة"))
                parseChat(json.getJSONObject("chat"), selfUserId)
            }
        }
    }

    suspend fun createGroupChat(
        baseUrl: String,
        token: String,
        selfUserId: String,
        name: String,
        participantIds: List<String>,
        avatarColor: String,
    ): Result<RemoteChat> = withContext(Dispatchers.IO) {
        runCatching {
            val clean = baseUrl.trim().removeSuffix("/")
            val payload = JSONObject().apply {
                put("name", name)
                put("participantIds", JSONArray(participantIds))
                put("avatarColor", avatarColor)
            }
            val req = Request.Builder()
                .url("$clean/api/chats/group")
                .header("Authorization", "Bearer $token")
                .post(payload.toString().toRequestBody(jsonMediaType))
                .build()
            client.newCall(req).execute().use { resp ->
                val body = resp.body?.string().orEmpty()
                val json = JSONObject(body)
                if (!resp.isSuccessful) error(json.optString("error", "تعذر إنشاء المجموعة"))
                parseChat(json.getJSONObject("chat"), selfUserId)
            }
        }
    }

    suspend fun fetchMessages(baseUrl: String, token: String, chatId: String): Result<List<RemoteMessage>> =
        withContext(Dispatchers.IO) {
            runCatching {
                val clean = baseUrl.trim().removeSuffix("/")
                val req = Request.Builder()
                    .url("$clean/api/chats/$chatId/messages")
                    .header("Authorization", "Bearer $token")
                    .get()
                    .build()
                client.newCall(req).execute().use { resp ->
                    val body = resp.body?.string().orEmpty()
                    val json = JSONObject(body)
                    if (!resp.isSuccessful) error(json.optString("error", "تعذر جلب الرسائل"))
                    val arr = json.getJSONArray("messages")
                    List(arr.length()) { i -> parseMessage(arr.getJSONObject(i)) }
                }
            }
        }

    suspend fun uploadMedia(
        baseUrl: String,
        token: String,
        file: File,
        mimeType: String,
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val clean = baseUrl.trim().removeSuffix("/")
            val fileBody = file.asRequestBody(mimeType.toMediaType())
            val multipart = MultipartBody.Builder()
                .setType(MultipartBody.FORM)
                .addFormDataPart("file", file.name, fileBody)
                .build()
            val req = Request.Builder()
                .url("$clean/api/media/upload")
                .header("Authorization", "Bearer $token")
                .post(multipart)
                .build()
            client.newCall(req).execute().use { resp ->
                val body = resp.body?.string().orEmpty()
                val json = JSONObject(body)
                if (!resp.isSuccessful) error(json.optString("error", "فشل رفع الملف"))
                val relative = json.getString("url")
                if (relative.startsWith("http")) relative else "$clean$relative"
            }
        }
    }

    suspend fun fetchStatuses(baseUrl: String, token: String, selfUserId: String): Result<List<RemoteStatus>> =
        withContext(Dispatchers.IO) {
            runCatching {
                val clean = baseUrl.trim().removeSuffix("/")
                val req = Request.Builder()
                    .url("$clean/api/statuses")
                    .header("Authorization", "Bearer $token")
                    .get()
                    .build()
                client.newCall(req).execute().use { resp ->
                    val body = resp.body?.string().orEmpty()
                    val json = JSONObject(body)
                    if (!resp.isSuccessful) error(json.optString("error", "تعذر جلب الحالات"))
                    val arr = json.getJSONArray("statuses")
                    List(arr.length()) { i -> parseStatus(arr.getJSONObject(i), selfUserId) }
                }
            }
        }

    suspend fun postStatus(
        baseUrl: String,
        token: String,
        selfUserId: String,
        type: String,
        text: String,
        mediaUrl: String?,
        backgroundColor: String,
    ): Result<RemoteStatus> = withContext(Dispatchers.IO) {
        runCatching {
            val clean = baseUrl.trim().removeSuffix("/")
            val payload = JSONObject().apply {
                put("type", type)
                put("text", text)
                if (mediaUrl != null) put("mediaUrl", mediaUrl)
                put("backgroundColor", backgroundColor)
            }
            val req = Request.Builder()
                .url("$clean/api/statuses")
                .header("Authorization", "Bearer $token")
                .post(payload.toString().toRequestBody(jsonMediaType))
                .build()
            client.newCall(req).execute().use { resp ->
                val body = resp.body?.string().orEmpty()
                val json = JSONObject(body)
                if (!resp.isSuccessful) error(json.optString("error", "تعذر نشر الحالة"))
                parseStatus(json.getJSONObject("status"), selfUserId)
            }
        }
    }

    /** Reads the reply to register or login: the token and the account, or the server's own error message. */
    private fun parseAuthResponse(resp: Response, fallbackError: String): AuthResponse {
        val json = parseJsonOrEmpty(resp.body?.string().orEmpty())
        if (!resp.isSuccessful) error(json.optString("error", fallbackError))
        val token = json.optString("token", "")
        val user = json.optJSONObject("user") ?: error(fallbackError)
        if (token.isBlank()) error(fallbackError)
        return AuthResponse(token = token, user = parseUser(user))
    }

    /** Parses a JSON body; an unreadable body becomes an empty object so the caller can fall back to its own message. */
    private fun parseJsonOrEmpty(body: String): JSONObject =
        runCatching { JSONObject(body) }.getOrElse { JSONObject() }

    companion object {
        fun parseUser(obj: JSONObject): RemoteUser = RemoteUser(
            id = obj.getString("id"),
            phone = obj.optString("phone", ""),
            name = obj.optString("name", "مستخدم"),
            about = obj.optString("about", ""),
            avatarColor = obj.optString("avatarColor", "#7C3AED"),
            online = obj.optBoolean("online", false),
            lastSeen = if (obj.isNull("lastSeen")) null else obj.optLong("lastSeen"),
            username = obj.optString("username", ""),
        )

        fun parseMessage(obj: JSONObject): RemoteMessage {
            val reactionsObj = obj.optJSONObject("reactions")
            val reactionsSummary = if (reactionsObj != null && reactionsObj.length() > 0) {
                val counts = mutableMapOf<String, Int>()
                val keys = reactionsObj.keys()
                while (keys.hasNext()) {
                    val k = keys.next()
                    val emoji = reactionsObj.optString(k)
                    if (emoji.isNotBlank()) counts[emoji] = (counts[emoji] ?: 0) + 1
                }
                counts.entries.joinToString("  ") { "${it.key} ${it.value}" }
            } else ""

            return RemoteMessage(
                id = obj.getString("id"),
                chatId = obj.getString("chatId"),
                senderId = obj.getString("senderId"),
                senderName = obj.optString("senderName", "مستخدم"),
                type = obj.optString("type", "TEXT"),
                text = obj.optString("text", ""),
                mediaUrl = if (obj.isNull("mediaUrl")) null else obj.optString("mediaUrl"),
                audioDurationMs = obj.optLong("audioDurationMs", 0L),
                replyToMessageId = if (obj.isNull("replyToMessageId")) null else obj.optString("replyToMessageId"),
                status = obj.optString("status", "SENT"),
                reactionsSummary = reactionsSummary,
                isDeletedForEveryone = obj.optBoolean("isDeletedForEveryone", false),
                timestamp = obj.optLong("timestamp", System.currentTimeMillis()),
            )
        }

        fun parseChat(obj: JSONObject, selfUserId: String): RemoteChat {
            val participantsArr = obj.optJSONArray("participants") ?: JSONArray()
            var peer: RemoteUser? = null
            for (i in 0 until participantsArr.length()) {
                val p = parseUser(participantsArr.getJSONObject(i))
                if (p.id != selfUserId) {
                    peer = p
                    break
                }
            }
            val lastMsgJson = obj.optJSONObject("lastMessage")
            return RemoteChat(
                id = obj.getString("id"),
                isGroup = obj.optBoolean("isGroup", false),
                name = obj.optString("name", peer?.name ?: "مستخدم"),
                phone = if (obj.isNull("phone")) peer?.phone else obj.optString("phone"),
                about = obj.optString("about", ""),
                avatarColor = obj.optString("avatarColor", "#7C3AED"),
                participantCount = obj.optJSONArray("participantIds")?.length() ?: 2,
                peerUserId = peer?.id,
                peerOnline = peer?.online ?: false,
                peerLastSeen = peer?.lastSeen ?: System.currentTimeMillis(),
                unreadCount = obj.optInt("unreadCount", 0),
                lastMessage = lastMsgJson?.let { parseMessage(it) },
                updatedAt = obj.optLong("updatedAt", System.currentTimeMillis()),
            )
        }

        fun parseStatus(obj: JSONObject, selfUserId: String): RemoteStatus {
            val viewedArr = obj.optJSONArray("viewedBy") ?: JSONArray()
            var viewed = false
            for (i in 0 until viewedArr.length()) {
                if (viewedArr.optString(i) == selfUserId) {
                    viewed = true
                    break
                }
            }
            return RemoteStatus(
                id = obj.getString("id"),
                userId = obj.getString("userId"),
                userName = obj.optString("userName", "مستخدم"),
                avatarColor = obj.optString("avatarColor", "#7C3AED"),
                type = obj.optString("type", "TEXT"),
                text = obj.optString("text", ""),
                mediaUrl = if (obj.isNull("mediaUrl")) null else obj.optString("mediaUrl"),
                backgroundColor = obj.optString("backgroundColor", "#5B21B6"),
                createdAt = obj.optLong("createdAt", System.currentTimeMillis()),
                isViewed = viewed,
            )
        }
    }
}
