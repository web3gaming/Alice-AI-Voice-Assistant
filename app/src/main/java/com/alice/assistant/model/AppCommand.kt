package com.alice.assistant.model

sealed class AppCommand {
    data class OpenApp(val target: String) : AppCommand()
    data class CloseApp(val target: String) : AppCommand()
    data class Call(val target: String) : AppCommand()
    data class SendSms(val target: String, val message: String) : AppCommand()
    data class WhatsApp(val target: String, val message: String) : AppCommand()
    object VolumeUp : AppCommand()
    object VolumeDown : AppCommand()
    object TorchOn : AppCommand()
    object TorchOff : AppCommand()
    object WifiOn : AppCommand()
    object WifiOff : AppCommand()
    object GoBack : AppCommand()
    object GoHome : AppCommand()
    object ScrollDown : AppCommand()
    object ScrollUp : AppCommand()
    object None : AppCommand()
}
