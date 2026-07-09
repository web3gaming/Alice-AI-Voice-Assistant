package com.alice.assistant.ai

import com.alice.assistant.model.AppCommand

object CommandParser {

    val APP_PACKAGE_MAP = mapOf(
        "youtube" to "com.google.android.youtube",
        "whatsapp" to "com.whatsapp",
        "instagram" to "com.instagram.android",
        "facebook" to "com.facebook.katana",
        "chrome" to "com.android.chrome",
        "gmail" to "com.google.android.gm",
        "maps" to "com.google.android.apps.maps",
        "spotify" to "com.spotify.music",
        "netflix" to "com.netflix.mediaclient",
        "telegram" to "org.telegram.messenger",
        "settings" to "com.android.settings",
        "calculator" to "com.google.android.calculator",
        "calendar" to "com.google.android.calendar",
        "clock" to "com.google.android.deskclock",
        "camera" to "com.android.camera"
    )

    private val OPEN_PATTERN = Regex("(?:open|launch|start)\\s+([a-z ]+)", RegexOption.IGNORE_CASE)
    private val CLOSE_PATTERN = Regex("(?:close|quit|exit)\\s+([a-z ]+)", RegexOption.IGNORE_CASE)
    private val CALL_PATTERN = Regex("call\\s+([a-z ]+)", RegexOption.IGNORE_CASE)
    private val SMS_PATTERN = Regex("(?:text|sms|message)\\s+([a-z ]+?)\\s+(?:saying|that says|:)\\s*(.+)", RegexOption.IGNORE_CASE)
    private val WHATSAPP_PATTERN = Regex("whatsapp\\s+([a-z ]+?)\\s+(?:saying|that says|:)\\s*(.+)", RegexOption.IGNORE_CASE)

    fun parse(text: String): AppCommand {
        val lower = text.trim().lowercase()

        WHATSAPP_PATTERN.find(lower)?.let {
            return AppCommand.WhatsApp(it.groupValues[1].trim(), it.groupValues[2].trim())
        }
        SMS_PATTERN.find(lower)?.let {
            return AppCommand.SendSms(it.groupValues[1].trim(), it.groupValues[2].trim())
        }
        CALL_PATTERN.find(lower)?.let {
            return AppCommand.Call(it.groupValues[1].trim())
        }
        CLOSE_PATTERN.find(lower)?.let {
            return AppCommand.CloseApp(it.groupValues[1].trim())
        }
        OPEN_PATTERN.find(lower)?.let {
            return AppCommand.OpenApp(it.groupValues[1].trim())
        }

        return when {
            lower.contains("volume up") -> AppCommand.VolumeUp
            lower.contains("volume down") -> AppCommand.VolumeDown
            lower.contains("torch on") || lower.contains("flashlight on") -> AppCommand.TorchOn
            lower.contains("torch off") || lower.contains("flashlight off") -> AppCommand.TorchOff
            lower.contains("wifi on") -> AppCommand.WifiOn
            lower.contains("wifi off") -> AppCommand.WifiOff
            lower.contains("go back") -> AppCommand.GoBack
            lower.contains("go home") -> AppCommand.GoHome
            lower.contains("scroll down") -> AppCommand.ScrollDown
            lower.contains("scroll up") -> AppCommand.ScrollUp
            else -> AppCommand.None
        }
    }

    fun resolvePackage(spokenName: String): String? {
        val key = spokenName.trim().lowercase()
        APP_PACKAGE_MAP[key]?.let { return it }
        return APP_PACKAGE_MAP.entries.firstOrNull { key.contains(it.key) }?.value
    }
}
