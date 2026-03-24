package com.example.granitechat.data.model

import java.util.UUID

/**
 * Represents a single chat message in the conversation.
 */
data class Message(
    val id: String = UUID.randomUUID().toString(),
    val content: String,
    val isFromUser: Boolean,
    val timestamp: Long = System.currentTimeMillis(),
    val isStreaming: Boolean = false
)
