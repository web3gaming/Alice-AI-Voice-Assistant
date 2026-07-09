package com.alice.assistant.model

data class ChatMessage(
    val text: String,
    val fromUser: Boolean,
    val timestamp: Long
)
