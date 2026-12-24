package com.nasser.chat.data.local

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.dataStore by preferencesDataStore(name = "nasser_chat_prefs")

data class AppSettings(
    val userName: String = "ناصر",
    val userPhone: String = "",
    val userUsername: String = "",
    val userAbout: String = "متاح على دردشة ناصر 💜",
    val userAvatarColor: String = "#9333EA",
    val darkMode: Boolean = true,
    val wallpaperPreset: String = "midnight_violet",
    val fontScale: Float = 1.0f,
    val appLockEnabled: Boolean = false,
    val appLockPin: String = "1234",
    val useBiometric: Boolean = true,
    val hideLastSeen: String = LastSeenVisibility.EVERYONE.id,
    val readReceiptsEnabled: Boolean = true,
    val autoSimulateReplies: Boolean = true,
    val serverEnabled: Boolean = false,
    val serverUrl: String = "http://192.168.1.10:3000",
    val authToken: String = "",
    val serverUserId: String = "",
    /** True once the user has chosen to skip the account screen and use the offline demo mode. */
    val localModeChosen: Boolean = false,
) {
    /** Signed in to a real server account. */
    val isSignedIn: Boolean get() = serverEnabled && authToken.isNotBlank()
}

class PreferencesManager(private val context: Context) {

    private object Keys {
        val USER_NAME = stringPreferencesKey("user_name")
        val USER_PHONE = stringPreferencesKey("user_phone")
        val USER_USERNAME = stringPreferencesKey("user_username")
        val LOCAL_MODE_CHOSEN = booleanPreferencesKey("local_mode_chosen")
        val USER_ABOUT = stringPreferencesKey("user_about")
        val USER_AVATAR_COLOR = stringPreferencesKey("user_avatar_color")
        val DARK_MODE = booleanPreferencesKey("dark_mode")
        val WALLPAPER_PRESET = stringPreferencesKey("wallpaper_preset")
        val FONT_SCALE = floatPreferencesKey("font_scale")
        val APP_LOCK_ENABLED = booleanPreferencesKey("app_lock_enabled")
        val APP_LOCK_PIN = stringPreferencesKey("app_lock_pin")
        val USE_BIOMETRIC = booleanPreferencesKey("use_biometric")
        val HIDE_LAST_SEEN = stringPreferencesKey("hide_last_seen")
        val READ_RECEIPTS = booleanPreferencesKey("read_receipts")
        val AUTO_SIMULATE_REPLIES = booleanPreferencesKey("auto_simulate_replies")
        val SERVER_ENABLED = booleanPreferencesKey("server_enabled")
        val SERVER_URL = stringPreferencesKey("server_url")
        val AUTH_TOKEN = stringPreferencesKey("auth_token")
        val SERVER_USER_ID = stringPreferencesKey("server_user_id")
    }

    val settingsFlow: Flow<AppSettings> = context.dataStore.data.map { prefs ->
        AppSettings(
            userName = prefs[Keys.USER_NAME] ?: "ناصر",
            userPhone = prefs[Keys.USER_PHONE] ?: "",
            userUsername = prefs[Keys.USER_USERNAME] ?: "",
            localModeChosen = prefs[Keys.LOCAL_MODE_CHOSEN] ?: false,
            userAbout = prefs[Keys.USER_ABOUT] ?: "متاح على دردشة ناصر 💜",
            userAvatarColor = prefs[Keys.USER_AVATAR_COLOR] ?: "#9333EA",
            darkMode = prefs[Keys.DARK_MODE] ?: true,
            wallpaperPreset = prefs[Keys.WALLPAPER_PRESET] ?: "midnight_violet",
            fontScale = prefs[Keys.FONT_SCALE] ?: 1.0f,
            appLockEnabled = prefs[Keys.APP_LOCK_ENABLED] ?: false,
            appLockPin = prefs[Keys.APP_LOCK_PIN] ?: "1234",
            useBiometric = prefs[Keys.USE_BIOMETRIC] ?: true,
            hideLastSeen = prefs[Keys.HIDE_LAST_SEEN] ?: LastSeenVisibility.EVERYONE.id,
            readReceiptsEnabled = prefs[Keys.READ_RECEIPTS] ?: true,
            autoSimulateReplies = prefs[Keys.AUTO_SIMULATE_REPLIES] ?: true,
            serverEnabled = prefs[Keys.SERVER_ENABLED] ?: false,
            serverUrl = prefs[Keys.SERVER_URL] ?: "http://192.168.1.10:3000",
            authToken = prefs[Keys.AUTH_TOKEN] ?: "",
            serverUserId = prefs[Keys.SERVER_USER_ID] ?: "",
        )
    }

    suspend fun getSettings(): AppSettings = settingsFlow.first()

    suspend fun updateProfile(name: String, about: String, phone: String, avatarColor: String) {
        context.dataStore.edit { prefs ->
            prefs[Keys.USER_NAME] = name
            prefs[Keys.USER_ABOUT] = about
            prefs[Keys.USER_PHONE] = phone
            prefs[Keys.USER_AVATAR_COLOR] = avatarColor
        }
    }

    suspend fun setUsername(username: String) {
        context.dataStore.edit { it[Keys.USER_USERNAME] = username }
    }

    suspend fun setLocalModeChosen(chosen: Boolean) {
        context.dataStore.edit { it[Keys.LOCAL_MODE_CHOSEN] = chosen }
    }

    suspend fun setDarkMode(enabled: Boolean) {
        context.dataStore.edit { it[Keys.DARK_MODE] = enabled }
    }

    suspend fun setWallpaperPreset(presetId: String) {
        context.dataStore.edit { it[Keys.WALLPAPER_PRESET] = presetId }
    }

    suspend fun setFontScale(scale: Float) {
        context.dataStore.edit { it[Keys.FONT_SCALE] = scale }
    }

    suspend fun setAppLock(enabled: Boolean, pin: String? = null, useBiometric: Boolean? = null) {
        context.dataStore.edit { prefs ->
            prefs[Keys.APP_LOCK_ENABLED] = enabled
            if (pin != null) prefs[Keys.APP_LOCK_PIN] = pin
            if (useBiometric != null) prefs[Keys.USE_BIOMETRIC] = useBiometric
        }
    }

    suspend fun setPrivacy(hideLastSeen: String, readReceipts: Boolean) {
        context.dataStore.edit { prefs ->
            prefs[Keys.HIDE_LAST_SEEN] = hideLastSeen
            prefs[Keys.READ_RECEIPTS] = readReceipts
        }
    }

    suspend fun setAutoSimulateReplies(enabled: Boolean) {
        context.dataStore.edit { it[Keys.AUTO_SIMULATE_REPLIES] = enabled }
    }

    suspend fun setServerConfig(
        enabled: Boolean,
        url: String,
        token: String = "",
        userId: String = "",
    ) {
        context.dataStore.edit { prefs ->
            prefs[Keys.SERVER_ENABLED] = enabled
            prefs[Keys.SERVER_URL] = url.trim().removeSuffix("/")
            if (token.isNotEmpty()) prefs[Keys.AUTH_TOKEN] = token
            if (userId.isNotEmpty()) prefs[Keys.SERVER_USER_ID] = userId
        }
    }

    suspend fun clearAuth() {
        context.dataStore.edit { prefs ->
            prefs[Keys.AUTH_TOKEN] = ""
            prefs[Keys.SERVER_USER_ID] = ""
            prefs[Keys.SERVER_ENABLED] = false
        }
    }
}
