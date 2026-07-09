package com.alice.assistant.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.graphics.PixelFormat
import android.os.Build
import android.os.IBinder
import android.preference.PreferenceManager
import android.view.Gravity
import android.view.LayoutInflater
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import androidx.core.app.NotificationCompat
import com.alice.assistant.R
import com.alice.assistant.ai.AudioEngine
import com.alice.assistant.ai.GeminiLiveClient
import com.alice.assistant.ai.GeminiLiveListener

class AliceOverlayService : Service() {

    companion object {
        private const val CHANNEL_ID = "alice_overlay"
        private const val NOTIFICATION_ID = 1301
    }

    private lateinit var windowManager: WindowManager
    private var orbView: View? = null
    private lateinit var prefs: SharedPreferences
    private lateinit var geminiClient: GeminiLiveClient
    private val audioEngine = AudioEngine()

    override fun onCreate() {
        super.onCreate()
        createChannel()
        startForeground(NOTIFICATION_ID, buildNotification())

        windowManager = getSystemService(Context.WINDOW_SERVICE) as WindowManager
        prefs = PreferenceManager.getDefaultSharedPreferences(this)
        geminiClient = GeminiLiveClient(prefs)
        geminiClient.listener = object : GeminiLiveListener {
            override fun onAudioChunk(pcm: ByteArray) {
                audioEngine.playPcm(pcm)
            }
        }
        audioEngine.onPcmCaptured = { geminiClient.sendMic(it) }

        showOrb()
        geminiClient.connect()
        audioEngine.startCapture()
    }

    override fun onDestroy() {
        audioEngine.release()
        geminiClient.disconnect()
        removeOrb()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun showOrb() {
        if (orbView != null) return
        val view = LayoutInflater.from(this).inflate(R.layout.overlay_orb, null)

        val type = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O)
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        else
            @Suppress("DEPRECATION") WindowManager.LayoutParams.TYPE_PHONE

        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            type,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
            PixelFormat.TRANSLUCENT
        )
        params.gravity = Gravity.TOP or Gravity.START
        params.x = 0
        params.y = 200

        view.setOnTouchListener(object : View.OnTouchListener {
            var startX = 0
            var startY = 0
            var touchX = 0f
            var touchY = 0f

            override fun onTouch(v: View, event: MotionEvent): Boolean {
                when (event.action) {
                    MotionEvent.ACTION_DOWN -> {
                        startX = params.x
                        startY = params.y
                        touchX = event.rawX
                        touchY = event.rawY
                    }
                    MotionEvent.ACTION_MOVE -> {
                        params.x = startX + (event.rawX - touchX).toInt()
                        params.y = startY + (event.rawY - touchY).toInt()
                        windowManager.updateViewLayout(view, params)
                    }
                    MotionEvent.ACTION_UP -> {
                        geminiClient.interruptAssistant()
                    }
                }
                return true
            }
        })

        windowManager.addView(view, params)
        orbView = view
    }

    private fun removeOrb() {
        orbView?.let { windowManager.removeView(it) }
        orbView = null
    }

    private fun createChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(CHANNEL_ID, "Alice overlay", NotificationManager.IMPORTANCE_LOW)
            (getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager).createNotificationChannel(channel)
        }
    }

    private fun buildNotification(): Notification =
        NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle("Alice")
            .setContentText("Listening")
            .setSmallIcon(android.R.drawable.ic_btn_speak_now)
            .setOngoing(true)
            .build()
}
