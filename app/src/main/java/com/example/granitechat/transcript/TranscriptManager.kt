package com.example.granitechat.transcript

import android.content.Context
import android.util.Log
import com.example.granitechat.data.model.Order
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

/**
 * Manages saving and loading conversation transcripts.
 * Transcripts are saved as JSON files in the app's files directory.
 */
class TranscriptManager(private val context: Context) {

    companion object {
        private const val TAG = "TranscriptManager"
        private const val TRANSCRIPTS_DIR = "transcripts"
        private const val FILE_EXTENSION = ".json"
        private const val VERSION = 1
    }

    private val mutex = Mutex()
    private val dateFormat = SimpleDateFormat("yyyy-MM-dd_HH-mm-ss", Locale.US)

    // Current session state
    private var currentSessionId: String? = null
    private var currentSessionFile: File? = null
    private val currentMessages = mutableListOf<TranscriptEntry>()
    private var sessionStartTime: Long = 0L

    /**
     * Starts a new transcript session.
     * @return The session ID
     */
    suspend fun startSession(): String = mutex.withLock {
        val sessionId = UUID.randomUUID().toString().take(8)
        val timestamp = dateFormat.format(Date())
        val fileName = "transcript_${timestamp}_$sessionId$FILE_EXTENSION"

        val dir = getTranscriptsDirectory()
        val file = File(dir, fileName)

        currentSessionId = sessionId
        currentSessionFile = file
        currentMessages.clear()
        sessionStartTime = System.currentTimeMillis()

        // Write initial session metadata
        saveCurrentSession()

        Log.i(TAG, "Started new session: $sessionId at ${file.absolutePath}")
        return sessionId
    }

    /**
     * Records a user message (from speech recognition).
     */
    suspend fun recordUserMessage(text: String, speechTimestamp: Long = System.currentTimeMillis()) {
        try {
            mutex.withLock {
                ensureSession()
                currentMessages.add(
                    TranscriptEntry(
                        role = "user",
                        content = text,
                        timestamp = speechTimestamp,
                        source = "speech"
                    )
                )
                saveCurrentSession()
                Log.d(TAG, "Recorded user message: ${text.take(50)}...")
            }
        } catch (e: Exception) {
            Log.e(TAG, "Failed to record user message, continuing without transcript", e)
        }
    }

    /**
     * Records an assistant message (LLM response).
     */
    suspend fun recordAssistantMessage(text: String, processingTimeMs: Long = 0) {
        try {
            mutex.withLock {
                ensureSession()
                currentMessages.add(
                    TranscriptEntry(
                        role = "assistant",
                        content = text,
                        timestamp = System.currentTimeMillis(),
                        processingTimeMs = processingTimeMs
                    )
                )
                saveCurrentSession()
                Log.d(TAG, "Recorded assistant message: ${text.take(50)}...")
            }
        } catch (e: Exception) {
            Log.e(TAG, "Failed to record assistant message, continuing without transcript", e)
        }
    }

    /**
     * Records the final order when session completes.
     */
    suspend fun recordFinalOrder(order: Order) {
        try {
            mutex.withLock {
                ensureSession()
                saveCurrentSession(finalOrder = order)
                Log.d(TAG, "Recorded final order: ${order.itemCount} items, total: ${order.total}")
            }
        } catch (e: Exception) {
            Log.e(TAG, "Failed to record final order", e)
        }
    }

    /**
     * Ends the current session.
     */
    suspend fun endSession() {
        mutex.withLock {
            if (currentSessionId != null) {
                saveCurrentSession(isComplete = true)
                Log.i(TAG, "Ended session: $currentSessionId")
                currentSessionId = null
                currentSessionFile = null
                currentMessages.clear()
            }
        }
    }

    /**
     * Lists all available transcripts.
     */
    suspend fun listTranscripts(): List<TranscriptSummary> = withContext(Dispatchers.IO) {
        val dir = getTranscriptsDirectory()
        val files = dir.listFiles { file -> file.extension == "json" } ?: emptyArray()

        files.mapNotNull { file ->
            try {
                val json = JSONObject(file.readText())
                TranscriptSummary(
                    sessionId = json.getString("sessionId"),
                    startTime = json.getLong("startTime"),
                    messageCount = json.getJSONArray("messages").length(),
                    isComplete = json.optBoolean("isComplete", false),
                    filePath = file.absolutePath,
                    orderTotal = json.optJSONObject("finalOrder")?.optDouble("total")
                )
            } catch (e: Exception) {
                Log.w(TAG, "Failed to parse transcript: ${file.name}", e)
                null
            }
        }.sortedByDescending { it.startTime }
    }

    /**
     * Loads a transcript by session ID.
     */
    suspend fun loadTranscript(sessionId: String): Transcript? = withContext(Dispatchers.IO) {
        val dir = getTranscriptsDirectory()
        val file = dir.listFiles { f -> f.name.contains(sessionId) }?.firstOrNull()
            ?: return@withContext null

        try {
            val json = JSONObject(file.readText())
            parseTranscript(json)
        } catch (e: Exception) {
            Log.e(TAG, "Failed to load transcript: $sessionId", e)
            null
        }
    }

    /**
     * Deletes a transcript by session ID.
     */
    suspend fun deleteTranscript(sessionId: String): Boolean = withContext(Dispatchers.IO) {
        val dir = getTranscriptsDirectory()
        val file = dir.listFiles { f -> f.name.contains(sessionId) }?.firstOrNull()
        val result = file?.delete() ?: false
        if (result) {
            Log.i(TAG, "Deleted transcript: $sessionId")
        }
        result
    }

    /**
     * Exports the current session as a formatted string.
     */
    suspend fun exportCurrentSession(): String = mutex.withLock {
        val sb = StringBuilder()
        sb.appendLine("=== Conversation Transcript ===")
        sb.appendLine("Session: $currentSessionId")
        sb.appendLine("Date: ${Date()}")
        sb.appendLine()

        currentMessages.forEach { entry ->
            val role = if (entry.role == "user") "Customer" else "Assistant"
            sb.appendLine("[$role] ${entry.content}")
            sb.appendLine()
        }

        sb.toString()
    }

    /**
     * Exports a transcript by session ID as a formatted string.
     */
    suspend fun exportTranscript(sessionId: String): String? {
        val transcript = loadTranscript(sessionId) ?: return null

        val sb = StringBuilder()
        sb.appendLine("=== Conversation Transcript ===")
        sb.appendLine("Session: ${transcript.sessionId}")
        sb.appendLine("Date: ${Date(transcript.startTime)}")
        sb.appendLine()

        transcript.entries.forEach { entry ->
            val role = if (entry.role == "user") "Customer" else "Assistant"
            sb.appendLine("[$role] ${entry.content}")
            sb.appendLine()
        }

        return sb.toString()
    }

    /**
     * Gets the current session ID, or null if no session is active.
     */
    fun getCurrentSessionId(): String? = currentSessionId

    // Private helper methods

    private suspend fun ensureSession() {
        if (currentSessionId == null) {
            // Auto-start session if not started
            Log.w(TAG, "No active session, auto-starting new session")
            startSessionInternal()
        }
    }

    private fun startSessionInternal() {
        val sessionId = UUID.randomUUID().toString().take(8)
        val timestamp = dateFormat.format(Date())
        val fileName = "transcript_${timestamp}_$sessionId$FILE_EXTENSION"

        val dir = getTranscriptsDirectory()
        val file = File(dir, fileName)

        currentSessionId = sessionId
        currentSessionFile = file
        currentMessages.clear()
        sessionStartTime = System.currentTimeMillis()

        Log.i(TAG, "Auto-started new session: $sessionId")
    }

    private suspend fun saveCurrentSession(
        isComplete: Boolean = false,
        finalOrder: Order? = null
    ) = withContext(Dispatchers.IO) {
        val file = currentSessionFile ?: return@withContext

        val json = JSONObject().apply {
            put("version", VERSION)
            put("sessionId", currentSessionId)
            put("startTime", sessionStartTime)
            put("endTime", if (isComplete) System.currentTimeMillis() else JSONObject.NULL)
            put("isComplete", isComplete)

            val messagesArray = JSONArray()
            currentMessages.forEach { entry ->
                messagesArray.put(entry.toJson())
            }
            put("messages", messagesArray)

            finalOrder?.let { order ->
                put("finalOrder", orderToJson(order))
            }
        }

        try {
            file.writeText(json.toString(2))
            Log.d(TAG, "Saved session to: ${file.absolutePath}")
        } catch (e: Exception) {
            Log.e(TAG, "Failed to save session", e)
        }
    }

    private fun getTranscriptsDirectory(): File {
        val dir = File(context.filesDir, TRANSCRIPTS_DIR)
        if (!dir.exists()) {
            dir.mkdirs()
        }
        return dir
    }

    private fun parseTranscript(json: JSONObject): Transcript {
        val messagesArray = json.getJSONArray("messages")
        val entries = (0 until messagesArray.length()).map { i ->
            val msgJson = messagesArray.getJSONObject(i)
            TranscriptEntry(
                role = msgJson.getString("role"),
                content = msgJson.getString("content"),
                timestamp = msgJson.getLong("timestamp"),
                source = msgJson.optString("source", "").takeIf { it.isNotEmpty() },
                processingTimeMs = msgJson.optLong("processingTimeMs", 0)
            )
        }

        return Transcript(
            sessionId = json.getString("sessionId"),
            startTime = json.getLong("startTime"),
            endTime = json.optLong("endTime").takeIf { it > 0 },
            isComplete = json.optBoolean("isComplete", false),
            entries = entries
        )
    }

    private fun orderToJson(order: Order): JSONObject {
        return JSONObject().apply {
            put("total", order.total)
            put("itemCount", order.itemCount)
            put("isComplete", order.isComplete)

            val itemsArray = JSONArray()
            order.items.forEach { item ->
                itemsArray.put(JSONObject().apply {
                    put("name", item.menuItem.name)
                    put("productId", item.menuItem.productId)
                    put("quantity", item.quantity)
                    put("price", item.totalPrice)
                    put("addedModifiers", JSONArray(item.addedModifiers))
                    put("removedModifiers", JSONArray(item.removedModifiers))
                })
            }
            put("items", itemsArray)
        }
    }
}

/**
 * A single entry in a transcript.
 */
data class TranscriptEntry(
    val role: String,
    val content: String,
    val timestamp: Long,
    val source: String? = null,
    val processingTimeMs: Long = 0
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("role", role)
        put("content", content)
        put("timestamp", timestamp)
        source?.let { put("source", it) }
        if (processingTimeMs > 0) put("processingTimeMs", processingTimeMs)
    }
}

/**
 * Summary of a transcript for listing.
 */
data class TranscriptSummary(
    val sessionId: String,
    val startTime: Long,
    val messageCount: Int,
    val isComplete: Boolean,
    val filePath: String,
    val orderTotal: Double? = null
)

/**
 * Full transcript data.
 */
data class Transcript(
    val sessionId: String,
    val startTime: Long,
    val endTime: Long?,
    val isComplete: Boolean,
    val entries: List<TranscriptEntry>
)
