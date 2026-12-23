package com.nasser.chat

import android.app.Application
import com.nasser.chat.data.local.AppDatabase
import com.nasser.chat.data.local.PreferencesManager
import com.nasser.chat.data.remote.ChatApiClient
import com.nasser.chat.data.remote.ChatWebSocketClient
import com.nasser.chat.data.repository.ChatRepository
import com.nasser.chat.media.VoicePlayer
import com.nasser.chat.media.VoiceRecorder
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

class NasserChatApp : Application() {
    val applicationScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    val database: AppDatabase by lazy { AppDatabase.getInstance(this) }
    val preferences: PreferencesManager by lazy { PreferencesManager(this) }
    val apiClient: ChatApiClient by lazy { ChatApiClient() }
    val wsClient: ChatWebSocketClient by lazy { ChatWebSocketClient(applicationScope) }
    val voiceRecorder: VoiceRecorder by lazy { VoiceRecorder(this) }
    val voicePlayer: VoicePlayer by lazy { VoicePlayer(this, applicationScope) }

    val repository: ChatRepository by lazy {
        ChatRepository(
            context = this,
            db = database,
            prefs = preferences,
            api = apiClient,
            wsClient = wsClient,
            scope = applicationScope,
        )
    }
}
