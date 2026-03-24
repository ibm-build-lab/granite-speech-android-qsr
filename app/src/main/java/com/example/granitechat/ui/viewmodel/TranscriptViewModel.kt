package com.example.granitechat.ui.viewmodel

import android.app.Application
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.granitechat.transcript.Transcript
import com.example.granitechat.transcript.TranscriptManager
import com.example.granitechat.transcript.TranscriptSummary
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * ViewModel for the transcript list and detail screens.
 * Manages loading, deleting, and exporting transcripts.
 */
class TranscriptViewModel(application: Application) : AndroidViewModel(application) {

    companion object {
        private const val TAG = "TranscriptViewModel"
    }

    private val transcriptManager = TranscriptManager(application.applicationContext)

    private val _transcripts = MutableStateFlow<List<TranscriptSummary>>(emptyList())
    val transcripts: StateFlow<List<TranscriptSummary>> = _transcripts.asStateFlow()

    private val _isLoading = MutableStateFlow(false)
    val isLoading: StateFlow<Boolean> = _isLoading.asStateFlow()

    private val _selectedTranscript = MutableStateFlow<Transcript?>(null)
    val selectedTranscript: StateFlow<Transcript?> = _selectedTranscript.asStateFlow()

    private val _exportedText = MutableStateFlow<String?>(null)
    val exportedText: StateFlow<String?> = _exportedText.asStateFlow()

    private val _error = MutableStateFlow<String?>(null)
    val error: StateFlow<String?> = _error.asStateFlow()

    init {
        loadTranscripts()
    }

    /**
     * Loads all available transcripts.
     */
    fun loadTranscripts() {
        viewModelScope.launch {
            _isLoading.value = true
            _error.value = null

            try {
                val list = transcriptManager.listTranscripts()
                _transcripts.value = list
                Log.d(TAG, "Loaded ${list.size} transcripts")
            } catch (e: Exception) {
                Log.e(TAG, "Failed to load transcripts", e)
                _error.value = "Failed to load transcripts: ${e.message}"
            } finally {
                _isLoading.value = false
            }
        }
    }

    /**
     * Loads a specific transcript by session ID.
     */
    fun loadTranscript(sessionId: String) {
        viewModelScope.launch {
            _isLoading.value = true
            _error.value = null

            try {
                val transcript = transcriptManager.loadTranscript(sessionId)
                _selectedTranscript.value = transcript
                if (transcript == null) {
                    _error.value = "Transcript not found"
                } else {
                    Log.d(TAG, "Loaded transcript: $sessionId with ${transcript.entries.size} entries")
                }
            } catch (e: Exception) {
                Log.e(TAG, "Failed to load transcript: $sessionId", e)
                _error.value = "Failed to load transcript: ${e.message}"
            } finally {
                _isLoading.value = false
            }
        }
    }

    /**
     * Deletes a transcript by session ID.
     */
    fun deleteTranscript(sessionId: String) {
        viewModelScope.launch {
            try {
                val success = transcriptManager.deleteTranscript(sessionId)
                if (success) {
                    // Remove from local list
                    _transcripts.value = _transcripts.value.filterNot { it.sessionId == sessionId }
                    Log.d(TAG, "Deleted transcript: $sessionId")
                } else {
                    _error.value = "Failed to delete transcript"
                }
            } catch (e: Exception) {
                Log.e(TAG, "Failed to delete transcript: $sessionId", e)
                _error.value = "Failed to delete transcript: ${e.message}"
            }
        }
    }

    /**
     * Exports a transcript as formatted text.
     */
    fun exportTranscript(sessionId: String) {
        viewModelScope.launch {
            try {
                val text = transcriptManager.exportTranscript(sessionId)
                _exportedText.value = text
                if (text == null) {
                    _error.value = "Failed to export transcript"
                } else {
                    Log.d(TAG, "Exported transcript: $sessionId (${text.length} chars)")
                }
            } catch (e: Exception) {
                Log.e(TAG, "Failed to export transcript: $sessionId", e)
                _error.value = "Failed to export transcript: ${e.message}"
            }
        }
    }

    /**
     * Clears the exported text after it has been used.
     */
    fun clearExportedText() {
        _exportedText.value = null
    }

    /**
     * Clears the selected transcript.
     */
    fun clearSelectedTranscript() {
        _selectedTranscript.value = null
    }

    /**
     * Clears any error message.
     */
    fun clearError() {
        _error.value = null
    }
}
