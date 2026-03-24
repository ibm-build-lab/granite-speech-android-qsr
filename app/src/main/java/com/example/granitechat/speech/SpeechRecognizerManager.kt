package com.example.granitechat.speech

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.util.Log
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Locale

enum class SpeechStatus {
    IDLE,
    LISTENING,
    PROCESSING,
    ERROR
}

class SpeechRecognizerManager(private val context: Context) {

    companion object {
        private const val TAG = "SpeechRecognizerManager"
    }

    private var speechRecognizer: SpeechRecognizer? = null
    private val mainHandler = Handler(Looper.getMainLooper())

    private val _isListening = MutableStateFlow(false)
    val isListening: StateFlow<Boolean> = _isListening.asStateFlow()

    private val _status = MutableStateFlow(SpeechStatus.IDLE)
    val status: StateFlow<SpeechStatus> = _status.asStateFlow()

    private val _partialResult = MutableStateFlow("")
    val partialResult: StateFlow<String> = _partialResult.asStateFlow()

    private val _finalResult = MutableStateFlow<String?>(null)
    val finalResult: StateFlow<String?> = _finalResult.asStateFlow()

    private val _error = MutableStateFlow<String?>(null)
    val error: StateFlow<String?> = _error.asStateFlow()

    private val _audioLevel = MutableStateFlow(0f)
    val audioLevel: StateFlow<Float> = _audioLevel.asStateFlow()

    private var isInitialized = false
    private var isAvailable = true

    init {
        // Check availability early but don't create recognizer yet
        try {
            isAvailable = SpeechRecognizer.isRecognitionAvailable(context)
            if (!isAvailable) {
                Log.w(TAG, "Speech recognition not available on this device")
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error checking speech recognition availability", e)
            isAvailable = false
        }
    }

    private fun initialize(): Boolean {
        if (isInitialized) return true

        if (!isAvailable) {
            _error.value = "Speech recognition is not available on this device"
            return false
        }

        return try {
            speechRecognizer = SpeechRecognizer.createSpeechRecognizer(context)
            speechRecognizer?.setRecognitionListener(createRecognitionListener())
            isInitialized = true
            Log.d(TAG, "Speech recognizer initialized successfully")
            true
        } catch (e: Exception) {
            Log.e(TAG, "Failed to initialize speech recognizer", e)
            _error.value = "Failed to initialize speech recognition: ${e.message}"
            false
        }
    }

    private fun createRecognitionListener(): RecognitionListener {
        return object : RecognitionListener {
            override fun onReadyForSpeech(params: Bundle?) {
                Log.d(TAG, "onReadyForSpeech")
                _status.value = SpeechStatus.LISTENING
                _error.value = null
            }

            override fun onBeginningOfSpeech() {
                Log.d(TAG, "onBeginningOfSpeech")
            }

            override fun onRmsChanged(rmsdB: Float) {
                val normalizedLevel = ((rmsdB + 2) / 12).coerceIn(0f, 1f)
                _audioLevel.value = normalizedLevel
            }

            override fun onBufferReceived(buffer: ByteArray?) {}

            override fun onEndOfSpeech() {
                Log.d(TAG, "onEndOfSpeech")
                _status.value = SpeechStatus.PROCESSING
            }

            override fun onError(error: Int) {
                val errorMessage = getErrorMessage(error)
                Log.e(TAG, "onError: $error - $errorMessage")

                // Auto-restart if still in listening mode (except for critical errors)
                if (_isListening.value &&
                    error != SpeechRecognizer.ERROR_CLIENT &&
                    error != SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS
                ) {
                    // Don't show error for no speech detected, just restart
                    if (error != SpeechRecognizer.ERROR_NO_MATCH &&
                        error != SpeechRecognizer.ERROR_SPEECH_TIMEOUT
                    ) {
                        _error.value = errorMessage
                    }
                    restartListening()
                } else {
                    _error.value = errorMessage
                    _status.value = SpeechStatus.ERROR
                    _isListening.value = false
                }
            }

            override fun onResults(results: Bundle?) {
                val matches = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                Log.d(TAG, "onResults: ${matches?.joinToString()}")

                if (!matches.isNullOrEmpty()) {
                    val recognizedText = matches[0]
                    _finalResult.value = recognizedText
                    _partialResult.value = ""
                }

                // Auto-restart for continuous listening
                if (_isListening.value) {
                    restartListening()
                }
            }

            override fun onPartialResults(partialResults: Bundle?) {
                val matches = partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                Log.d(TAG, "onPartialResults: ${matches?.joinToString()}")

                if (!matches.isNullOrEmpty()) {
                    _partialResult.value = matches[0]
                }
            }

            override fun onEvent(eventType: Int, params: Bundle?) {}
        }
    }

    private fun getErrorMessage(errorCode: Int): String {
        return when (errorCode) {
            SpeechRecognizer.ERROR_AUDIO -> "Audio recording error"
            SpeechRecognizer.ERROR_CLIENT -> "Client side error"
            SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> "Microphone permission required"
            SpeechRecognizer.ERROR_NETWORK -> "Network error"
            SpeechRecognizer.ERROR_NETWORK_TIMEOUT -> "Network timeout"
            SpeechRecognizer.ERROR_NO_MATCH -> "No speech detected"
            SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> "Recognition service busy"
            SpeechRecognizer.ERROR_SERVER -> "Server error"
            SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> "No speech input"
            else -> "Unknown error"
        }
    }

    private fun createSpeechIntent(): Intent {
        return Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, Locale.getDefault())
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, false)
            // Longer silence thresholds for order taking
            putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 3000L)
            putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS, 3000L)
            putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_MINIMUM_LENGTH_MILLIS, 1000L)
        }
    }

    fun startListening() {
        // Must run on main thread
        if (Looper.myLooper() != Looper.getMainLooper()) {
            mainHandler.post { startListening() }
            return
        }

        try {
            if (!isInitialized) {
                if (!initialize()) return
            }

            Log.d(TAG, "startListening called")
            _isListening.value = true
            _partialResult.value = ""
            _finalResult.value = null
            _error.value = null
            _status.value = SpeechStatus.LISTENING

            speechRecognizer?.startListening(createSpeechIntent())
        } catch (e: Exception) {
            Log.e(TAG, "Error starting speech recognition", e)
            _error.value = "Error starting speech recognition: ${e.message}"
            _isListening.value = false
            _status.value = SpeechStatus.ERROR
        }
    }

    fun stopListening() {
        // Must run on main thread
        if (Looper.myLooper() != Looper.getMainLooper()) {
            mainHandler.post { stopListening() }
            return
        }

        try {
            Log.d(TAG, "stopListening called")
            _isListening.value = false
            speechRecognizer?.stopListening()
            _status.value = SpeechStatus.IDLE
            _partialResult.value = ""
            _audioLevel.value = 0f
        } catch (e: Exception) {
            Log.e(TAG, "Error stopping speech recognition", e)
        }
    }

    private fun restartListening() {
        mainHandler.postDelayed({
            if (_isListening.value && isInitialized) {
                try {
                    speechRecognizer?.startListening(createSpeechIntent())
                } catch (e: Exception) {
                    Log.e(TAG, "Error restarting speech recognition", e)
                }
            }
        }, 100)
    }

    fun clearFinalResult() {
        _finalResult.value = null
    }

    fun clearError() {
        _error.value = null
    }

    fun release() {
        // Must run on main thread
        if (Looper.myLooper() != Looper.getMainLooper()) {
            mainHandler.post { release() }
            return
        }

        try {
            Log.d(TAG, "Releasing speech recognizer")
            _isListening.value = false
            speechRecognizer?.destroy()
            speechRecognizer = null
            isInitialized = false
        } catch (e: Exception) {
            Log.e(TAG, "Error releasing speech recognizer", e)
        }
    }
}
