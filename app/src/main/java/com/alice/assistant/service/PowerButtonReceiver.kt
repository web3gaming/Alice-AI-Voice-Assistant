package com.alice.assistant.service

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build

class PowerButtonReceiver : BroadcastReceiver() {

    companion object {
        private const val DOUBLE_PRESS_WINDOW_MS = 700L
        private var lastScreenOnAt = 0L
        private var overlayShowing = false
    }

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_SCREEN_ON) return

        val now = System.currentTimeMillis()
        val isDoublePress = now - lastScreenOnAt in 1..DOUBLE_PRESS_WINDOW_MS
        lastScreenOnAt = now
        if (!isDoublePress) return

        val serviceIntent = Intent(context, AliceOverlayService::class.java)
        if (overlayShowing) {
            context.stopService(serviceIntent)
            overlayShowing = false
        } else {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(serviceIntent)
            } else {
                context.startService(serviceIntent)
            }
            overlayShowing = true
        }
    }
}
