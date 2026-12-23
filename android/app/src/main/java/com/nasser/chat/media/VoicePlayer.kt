package com.nasser.chat.media

import android.content.Context
import android.media.MediaPlayer
import android.net.Uri
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

data class AudioPlaybackState(
    val activeMessageId: String? = null,
    val isPlaying: Boolean = false,
    val progress: Float = 0f,
    val currentPositionMs: Long = 0L,
    val durationMs: Long = 0L,
    val speed: Float = 1.0f,
)

class VoicePlayer(
    private val context: Context,
    private val scope: CoroutineScope,
) {
    private var mediaPlayer: MediaPlayer? = null
    private var progressJob: Job? = null

    private val _state = MutableStateFlow(AudioPlaybackState())
    val state: StateFlow<AudioPlaybackState> = _state

    fun togglePlay(messageId: String, uriString: String) {
        val current = _state.value
        if (current.activeMessageId == messageId && mediaPlayer != null) {
            if (current.isPlaying) {
                mediaPlayer?.pause()
                _state.value = current.copy(isPlaying = false)
            } else {
                mediaPlayer?.start()
                applySpeed(current.speed)
                _state.value = current.copy(isPlaying = true)
                startProgressLoop()
            }
            return
        }

        stop()
        try {
            val mp = MediaPlayer().apply {
                if (uriString.startsWith("http")) {
                    setDataSource(uriString)
                } else {
                    setDataSource(context, Uri.parse(uriString))
                }
                prepare()
                setOnCompletionListener {
                    progressJob?.cancel()
                    _state.value = _state.value.copy(
                        isPlaying = false,
                        progress = 0f,
                        currentPositionMs = 0L,
                    )
                }
                start()
            }
            mediaPlayer = mp
            applySpeed(_state.value.speed)
            _state.value = _state.value.copy(
                activeMessageId = messageId,
                isPlaying = true,
                progress = 0f,
                currentPositionMs = 0L,
                durationMs = mp.duration.toLong().coerceAtLeast(1L),
            )
            startProgressLoop()
        } catch (_: Exception) {
            stop()
        }
    }

    fun cycleSpeed() {
        val next = when (_state.value.speed) {
            1.0f -> 1.5f
            1.5f -> 2.0f
            else -> 1.0f
        }
        _state.value = _state.value.copy(speed = next)
        applySpeed(next)
    }

    private fun applySpeed(speed: Float) {
        try {
            mediaPlayer?.let { mp ->
                mp.playbackParams = mp.playbackParams.setSpeed(speed)
            }
        } catch (_: Exception) {
        }
    }

    private fun startProgressLoop() {
        progressJob?.cancel()
        progressJob = scope.launch {
            while (mediaPlayer != null && _state.value.isPlaying) {
                val mp = mediaPlayer ?: break
                val dur = mp.duration.coerceAtLeast(1)
                val pos = mp.currentPosition.coerceAtLeast(0)
                _state.value = _state.value.copy(
                    currentPositionMs = pos.toLong(),
                    durationMs = dur.toLong(),
                    progress = (pos.toFloat() / dur.toFloat()).coerceIn(0f, 1f),
                )
                delay(80)
            }
        }
    }

    fun stop() {
        progressJob?.cancel()
        try {
            mediaPlayer?.stop()
            mediaPlayer?.release()
        } catch (_: Exception) {
        }
        mediaPlayer = null
        _state.value = AudioPlaybackState(speed = _state.value.speed)
    }
}
