package com.alice.assistant.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.preference.PreferenceManager
import androidx.core.app.NotificationCompat
import com.alice.assistant.ai.AudioEngine
import com.alice.assistant.ai.GeminiLiveClient
import com.alice.assistant.ai.GeminiLiveListener

class WakeWordService : Service() {

    companion object {
        private const val CHANNEL_ID = "alice_wakeword"
        private const val NOTIFICATION_ID = 1401
        private const val IDLE_TIMEOUT_MS = 20_000L
    }

    private lateinit var geminiClient: GeminiLiveClient
    private val audioEngine = AudioEngine()
    private val idleHandler = Handler(Looper.getMainLooper())
    private val idleRunnable = Runnable { stopSelf() }

    override fun onCreate() {
        super.onCreate()
        createChannel()
        startForeground(NOTIFICATION_ID, buildNotification())

        val prefs = PreferenceManager.getDefaultSharedPreferences(this)
        geminiClient = GeminiLiveClient(prefs)
        geminiClient.listener = object : GeminiLiveListener {
            override fun onReady() {
                resetIdleTimer()
            }

            override fun onAudioChunk(pcm: ByteArray) {
                audioEngine.playPcm(pcm)
                resetIdleTimer()
            }

            override fun onTurnComplete() {
                resetIdleTimer()
            }
        }
        audioEngine.onPcmCaptured = { geminiClient.sendMic(it) }

        geminiClient.connect()
        audioEngine.startCapture()
        resetIdleTimer()
    }

    override fun onDestroy() {
        idleHandler.removeCallbacks(idleRunnable)
        audioEngine.release()
        geminiClient.disconnect()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun resetIdleTimer() {
        idleHandler.removeCallbacks(idleRunnable)
        idleHandler.postDelayed(idleRunnable, IDLE_TIMEOUT_MS)
    }

    private fun createChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(CHANNEL_ID, "Alice quick listen", NotificationManager.IMPORTANCE_LOW)
            (getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager).createNotificationChannel(channel)
        }
    }

    private fun buildNotification(): Notification =
        NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle("Alice")
            .setContentText("Listening for a command")
            .setSmallIcon(android.R.drawable.ic_btn_speak_now)
            .setOngoing(true)
            .build()
}
