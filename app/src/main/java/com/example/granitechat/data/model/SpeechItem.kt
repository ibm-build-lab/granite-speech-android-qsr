package com.example.granitechat.data.model

import java.util.UUID

/**
 * Represents a speech recognition result queued for LLM processing.
 */
data class SpeechItem(
    val id: String = UUID.randomUUID().toString(),
    val text: String,
    val timestamp: Long = System.currentTimeMillis()
)
