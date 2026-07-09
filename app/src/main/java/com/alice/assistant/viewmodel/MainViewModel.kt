package com.alice.assistant.viewmodel

import android.app.Application
import android.content.ContentResolver
import android.content.Context
import android.content.Intent
import android.database.Cursor
import android.media.AudioManager
import android.net.Uri
import android.net.wifi.WifiManager
import android.provider.ContactsContract
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.LiveData
import androidx.lifecycle.MutableLiveData
import com.alice.assistant.ai.CommandParser
import com.alice.assistant.model.AppCommand
import com.alice.assistant.service.AccessibilityHelperService

class MainViewModel(application: Application) : AndroidViewModel(application) {

    private val _statusMessage = MutableLiveData<String>()
    val statusMessage: LiveData<String> = _statusMessage

    fun execute(command: AppCommand) {
        val context = getApplication<Application>()
        when (command) {
            is AppCommand.OpenApp -> openApp(context, command.target)
            is AppCommand.CloseApp -> closeApp(command.target)
            is AppCommand.Call -> placeCall(context, command.target)
            is AppCommand.SendSms -> composeSms(context, command.target)
            is AppCommand.WhatsApp -> sendWhatsApp(context, command.target, command.message)
            AppCommand.VolumeUp -> adjustVolume(context, raise = true)
            AppCommand.VolumeDown -> adjustVolume(context, raise = false)
            AppCommand.WifiOn -> setWifi(context, true)
            AppCommand.WifiOff -> setWifi(context, false)
            AppCommand.TorchOn -> {}
            AppCommand.TorchOff -> {}
            AppCommand.GoBack -> AccessibilityHelperService.instance?.pressBack()
            AppCommand.GoHome -> AccessibilityHelperService.instance?.pressHome()
            AppCommand.ScrollDown -> AccessibilityHelperService.instance?.scroll(forward = true)
            AppCommand.ScrollUp -> AccessibilityHelperService.instance?.scroll(forward = false)
            AppCommand.None -> {}
        }
    }

    private fun openApp(context: Context, spokenName: String) {
        val packageName = CommandParser.resolvePackage(spokenName)
        if (packageName == null) {
            _statusMessage.postValue("I don't know an app called \"$spokenName\"")
            return
        }
        val launchIntent = context.packageManager.getLaunchIntentForPackage(packageName)
        if (launchIntent != null) {
            launchIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(launchIntent)
        } else {
            _statusMessage.postValue("$spokenName isn't installed")
        }
    }

    private fun closeApp(spokenName: String) {
        AccessibilityHelperService.instance?.pressHome()
    }

    private fun placeCall(context: Context, spokenName: String) {
        val number = resolveContactNumber(context, spokenName) ?: spokenName
        val intent = Intent(Intent.ACTION_CALL, Uri.parse("tel:${Uri.encode(number)}"))
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        try {
            context.startActivity(intent)
        } catch (_: SecurityException) {
            _statusMessage.postValue("I need call permission to do that")
        }
    }

    private fun composeSms(context: Context, spokenName: String) {
        val number = resolveContactNumber(context, spokenName) ?: spokenName
        val intent = Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:$number"))
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(intent)
    }

    private fun sendWhatsApp(context: Context, spokenName: String, message: String) {
        val number = resolveContactNumber(context, spokenName) ?: spokenName
        val cleanNumber = number.filter { it.isDigit() || it == '+' }
        val url = "https://wa.me/$cleanNumber?text=${Uri.encode(message)}"
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url))
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(intent)
    }

    private fun adjustVolume(context: Context, raise: Boolean) {
        val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        val direction = if (raise) AudioManager.ADJUST_RAISE else AudioManager.ADJUST_LOWER
        audioManager.adjustStreamVolume(AudioManager.STREAM_MUSIC, direction, AudioManager.FLAG_SHOW_UI)
    }

    private fun setWifi(context: Context, enabled: Boolean) {
        try {
            @Suppress("DEPRECATION")
            val wifiManager = context.applicationContext.getSystemService(Context.WIFI_SERVICE) as WifiManager
            @Suppress("DEPRECATION")
            wifiManager.isWifiEnabled = enabled
        } catch (_: SecurityException) {
            _statusMessage.postValue("I can't change WiFi on this Android version")
        }
    }

    private fun resolveContactNumber(context: Context, spokenName: String): String? {
        val resolver: ContentResolver = context.contentResolver
        var cursor: Cursor? = null
        return try {
            cursor = resolver.query(
                ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
                arrayOf(ContactsContract.CommonDataKinds.Phone.NUMBER, ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME),
                "${ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME} LIKE ?",
                arrayOf("%$spokenName%"),
                null
            )
            if (cursor != null && cursor.moveToFirst()) {
                cursor.getString(cursor.getColumnIndexOrThrow(ContactsContract.CommonDataKinds.Phone.NUMBER))
            } else null
        } catch (_: SecurityException) {
            null
        } finally {
            cursor?.close()
        }
    }
}
