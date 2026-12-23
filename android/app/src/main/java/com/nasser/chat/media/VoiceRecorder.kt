package com.nasser.chat.media

import android.content.Context
import android.media.MediaRecorder
import android.os.Build
import java.io.File
import java.util.UUID

class VoiceRecorder(private val context: Context) {
    private var recorder: MediaRecorder? = null
    private var outputFile: File? = null
    private var startTimeMs: Long = 0L

    fun startRecording(): File? {
        stopAndRelease()
        return try {
            val dir = File(context.filesDir, "voice_notes").apply { mkdirs() }
            val file = File(dir, "voice_${UUID.randomUUID()}.m4a")
            val mediaRecorder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                MediaRecorder(context)
            } else {
                @Suppress("DEPRECATION")
                MediaRecorder()
            }
            mediaRecorder.apply {
                setAudioSource(MediaRecorder.AudioSource.MIC)
                setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
                setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
                setAudioEncodingBitRate(96000)
                setAudioSamplingRate(44100)
                setOutputFile(file.absolutePath)
                prepare()
                start()
            }
            recorder = mediaRecorder
            outputFile = file
            startTimeMs = System.currentTimeMillis()
            file
        } catch (_: Exception) {
            stopAndRelease()
            null
        }
    }

    fun getMaxAmplitudeNormalized(): Float {
        return try {
            val amp = recorder?.maxAmplitude ?: 0
            (amp / 22000f).coerceIn(0.08f, 1f)
        } catch (_: Exception) {
            0.1f
        }
    }

    fun stopRecording(): Pair<File, Long>? {
        val file = outputFile ?: return null
        val duration = (System.currentTimeMillis() - startTimeMs).coerceAtLeast(1000L)
        return try {
            recorder?.stop()
            recorder?.release()
            recorder = null
            outputFile = null
            if (file.exists() && file.length() > 0) file to duration else null
        } catch (_: Exception) {
            stopAndRelease()
            null
        }
    }

    fun cancelRecording() {
        val file = outputFile
        stopAndRelease()
        file?.delete()
    }

    private fun stopAndRelease() {
        try {
            recorder?.release()
        } catch (_: Exception) {
        }
        recorder = null
        outputFile = null
    }
}
