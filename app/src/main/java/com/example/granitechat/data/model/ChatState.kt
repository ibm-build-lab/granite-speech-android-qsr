package com.example.granitechat.data.model

/**
 * Represents the current state of the chat UI.
 */
data class ChatState(
    val messages: List<Message> = emptyList(),
    val order: Order = Order(),
    val isModelLoading: Boolean = true,
    val isGenerating: Boolean = false,
    val modelLoadProgress: Float = 0f,
    val errorMessage: String? = null
)

/**
 * Model loading status for detailed progress tracking.
 */
sealed class ModelLoadingStatus {
    data object NotLoaded : ModelLoadingStatus()
    data class Loading(val progress: Float, val statusText: String) : ModelLoadingStatus()
    data object Ready : ModelLoadingStatus()
    data class Error(val message: String) : ModelLoadingStatus()
}
