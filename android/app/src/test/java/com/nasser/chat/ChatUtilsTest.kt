package com.nasser.chat

import com.nasser.chat.data.local.LastSeenVisibility
import com.nasser.chat.data.remote.ChatApiClient
import com.nasser.chat.ui.theme.WallpaperPreset
import com.nasser.chat.util.TimeFormatters
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test

class ChatUtilsTest {

    @Test
    fun formatDuration_formatsMinutesAndSeconds() {
        assertEquals("0:00", TimeFormatters.formatDuration(0))
        assertEquals("0:09", TimeFormatters.formatDuration(9))
        assertEquals("2:05", TimeFormatters.formatDuration(125))
    }

    @Test
    fun formatLastSeen_respectsPrivacyFlag() {
        val now = System.currentTimeMillis()
        assertEquals("", TimeFormatters.formatLastSeen(now, isOnline = true, hidePrivacy = true))
        assertEquals("متصل الآن", TimeFormatters.formatLastSeen(now, isOnline = true, hidePrivacy = false))
    }

    @Test
    fun wallpaperPreset_resolvesFallback() {
        assertEquals(WallpaperPreset.ROYAL_PLUM, WallpaperPreset.fromId("royal_plum"))
        assertEquals(WallpaperPreset.MIDNIGHT_VIOLET, WallpaperPreset.fromId("unknown_id"))
    }

    @Test
    fun lastSeenVisibility_resolvesFallback() {
        assertEquals(LastSeenVisibility.NOBODY, LastSeenVisibility.fromId("nobody"))
        assertEquals(LastSeenVisibility.EVERYONE, LastSeenVisibility.fromId(null))
    }

    @Test
    fun apiClient_parsesMessageReactions() {
        val json = JSONObject(
            """
            {
              "id": "m1",
              "chatId": "c1",
              "senderId": "u1",
              "senderName": "ناصر",
              "type": "TEXT",
              "text": "مرحباً",
              "status": "READ",
              "reactions": { "u1": "💜", "u2": "💜" },
              "timestamp": 1730000000000
            }
            """.trimIndent()
        )
        val parsed = ChatApiClient.parseMessage(json)
        assertEquals("m1", parsed.id)
        assertEquals("ناصر", parsed.senderName)
        assertEquals("READ", parsed.status)
        assertEquals("💜 2", parsed.reactionsSummary)
    }
}
