package com.alice.assistant.ai

import android.annotation.SuppressLint
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioRecord
import android.media.AudioTrack
import android.media.MediaRecorder
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

class AudioEngine {

    companion object {
        private const val INPUT_SAMPLE_RATE = 16000
        private const val OUTPUT_SAMPLE_RATE = 24000
    }

    private val scope = CoroutineScope(Dispatchers.Default)
    private var recordJob: Job? = null
    private var recorder: AudioRecord? = null
    private var track: AudioTrack? = null

    var onPcmCaptured: ((ByteArray) -> Unit)? = null

    @SuppressLint("MissingPermission")
    fun startCapture() {
        if (recordJob != null) return

        val minBuf = AudioRecord.getMinBufferSize(
            INPUT_SAMPLE_RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT
        )
        val bufSize = if (minBuf > 0) minBuf * 2 else 4096

        recorder = AudioRecord(
            MediaRecorder.AudioSource.VOICE_COMMUNICATION,
            INPUT_SAMPLE_RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT, bufSize
        )

        recorder?.startRecording()
        recordJob = scope.launch {
            val chunk = ByteArray(1600)
            while (isActive) {
                val read = recorder?.read(chunk, 0, chunk.size) ?: -1
                if (read > 0) onPcmCaptured?.invoke(chunk.copyOf(read))
            }
        }
    }

    fun stopCapture() {
        recordJob?.cancel()
        recordJob = null
        recorder?.stop()
        recorder?.release()
        recorder = null
    }

    fun playPcm(pcm16: ByteArray) {
        val player = track ?: buildTrack().also { track = it }
        if (player.playState != AudioTrack.PLAYSTATE_PLAYING) player.play()
        player.write(pcm16, 0, pcm16.size)
    }

    fun stopPlayback() {
        track?.pause()
        track?.flush()
    }

    fun release() {
        stopCapture()
        track?.stop()
        track?.release()
        track = null
    }

    private fun buildTrack(): AudioTrack {
        val minBuf = AudioTrack.getMinBufferSize(
            OUTPUT_SAMPLE_RATE, AudioFormat.CHANNEL_OUT_MONO, AudioFormat.ENCODING_PCM_16BIT
        )
        return AudioTrack.Builder()
            .setAudioAttributes(
                android.media.AudioAttributes.Builder()
                    .setUsage(android.media.AudioAttributes.USAGE_VOICE_COMMUNICATION)
                    .setContentType(android.media.AudioAttributes.CONTENT_TYPE_SPEECH)
                    .build()
            )
            .setAudioFormat(
                AudioFormat.Builder()
                    .setSampleRate(OUTPUT_SAMPLE_RATE)
                    .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                    .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                    .build()
            )
            .setBufferSizeInBytes(if (minBuf > 0) minBuf * 2 else 8192)
            .setTransferMode(AudioTrack.MODE_STREAM)
            .build()
    }
}
