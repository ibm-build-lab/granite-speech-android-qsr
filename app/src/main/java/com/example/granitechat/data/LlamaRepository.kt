package com.example.granitechat.data

import android.content.Context
import android.util.Log
import androidx.core.content.FileProvider
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.transformWhile
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import org.nehuatl.llamacpp.LlamaHelper
import org.nehuatl.llamacpp.LlamaHelper.LLMEvent
import java.io.File
import java.io.FileOutputStream

/**
 * Repository for managing llama.cpp model operations.
 * Handles model loading, inference, and resource cleanup.
 */
class LlamaRepository(private val context: Context) {

    companion object {
        private const val TAG = "LlamaRepository"
        private const val MODEL_FILENAME = "granite-4.0-micro-Q4_K_M.gguf"
        private const val ASSETS_MODEL_PATH = "models/$MODEL_FILENAME"
        private const val PROMPT_FILENAME = "prompt.txt"

        // Optimized for Samsung Galaxy S25 Edge (Snapdragon 8 Elite)
        private const val CONTEXT_SIZE = 4096
    }

    private val repositoryJob = SupervisorJob()
    private val repositoryScope = CoroutineScope(Dispatchers.IO + repositoryJob)
    private val sharedFlow = MutableSharedFlow<LLMEvent>(replay = 0, extraBufferCapacity = 100)
    private var llamaHelper: LlamaHelper? = null
    private var isModelLoaded = false
    private var systemPrompt: String = ""

    /**
     * Loads the Granite model from assets into the app's cache directory
     * and initializes the llama.cpp runtime.
     */
    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    suspend fun loadModel(onProgress: (Float, String) -> Unit): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            onProgress(0f, "Loading system prompt...")

            // Load system prompt from assets
            systemPrompt = loadPromptFromAssets()
            Log.i(TAG, "System prompt loaded, length: ${systemPrompt.length}")

            onProgress(0.05f, "Preparing model...")

            // Copy model from assets to cache if not already there
            val modelFile = File(context.cacheDir, MODEL_FILENAME)

            if (!modelFile.exists()) {
                onProgress(0.1f, "Copying model to storage...")
                Log.i(TAG, "Model not in cache, copying from assets...")
                copyModelFromAssets(modelFile) { progress ->
                    onProgress(0.1f + progress * 0.6f, "Copying model: ${(progress * 100).toInt()}%")
                }
                Log.i(TAG, "Model copy complete. File size: ${modelFile.length()} bytes")
            } else {
                Log.i(TAG, "Model file found in cache: ${modelFile.absolutePath}, size: ${modelFile.length()} bytes")
                onProgress(0.7f, "Model file found in cache")
            }

            // Verify file exists and is readable
            if (!modelFile.exists() || !modelFile.canRead()) {
                throw Exception("Model file not accessible at ${modelFile.absolutePath}")
            }

            onProgress(0.75f, "Initializing inference engine...")

            // Initialize llama.cpp with the LlamaHelper
            llamaHelper = LlamaHelper(
                contentResolver = context.contentResolver,
                scope = repositoryScope,
                sharedFlow = sharedFlow
            )

            onProgress(0.8f, "Loading model weights...")

            // Get content URI using FileProvider
            val modelUri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                modelFile
            )
            Log.i(TAG, "Loading model from URI: $modelUri")

            // Use suspendCancellableCoroutine to wait for the load callback
            kotlinx.coroutines.suspendCancellableCoroutine<Unit> { continuation ->
                llamaHelper?.load(
                    path = modelUri.toString(),
                    contextLength = CONTEXT_SIZE
                ) { contextId ->
                    Log.i(TAG, "Model context loaded with ID: $contextId")
                    isModelLoaded = true
                    onProgress(1f, "Model ready!")
                    if (continuation.isActive) {
                        continuation.resume(Unit) {}
                    }
                }
            }

            Log.i(TAG, "Model loaded successfully")

            // Warm-up inference to initialize KV cache and buffers
            onProgress(1f, "Warming up...")
            Log.i(TAG, "Running warm-up inference...")
            try {
                warmUpModel()
                Log.i(TAG, "Warm-up complete")
            } catch (e: Exception) {
                Log.w(TAG, "Warm-up failed (non-fatal)", e)
            }

            Result.success(Unit)
        } catch (e: Exception) {
            Log.e(TAG, "Failed to load model", e)
            Result.failure(e)
        }
    }

    /**
     * Runs a warm-up inference with the full system prompt to initialize KV cache.
     * This reduces latency for the first real user interaction.
     */
    private suspend fun warmUpModel() = withContext(Dispatchers.IO) {
        val helper = llamaHelper ?: return@withContext

        // Use full system prompt with a simple greeting for proper warm-up
        val warmUpPrompt = buildGranitePrompt("Hello", emptyList())
        Log.d(TAG, "Warm-up prompt length: ${warmUpPrompt.length}")

        helper.predict(warmUpPrompt, partialCompletion = true)

        // Collect and discard warm-up tokens until done
        sharedFlow.first { event ->
            when (event) {
                is LLMEvent.Done -> {
                    Log.d(TAG, "Warm-up done: ${event.tokenCount} tokens")
                    true
                }
                is LLMEvent.Error -> {
                    Log.w(TAG, "Warm-up error: ${event.message}")
                    true
                }
                else -> false
            }
        }
    }

    /**
     * Generates a response for the given prompt, streaming tokens as they're produced.
     */
    fun generateResponse(
        userMessage: String,
        conversationHistory: List<Pair<String, String>> = emptyList()
    ): Flow<String> = flow {
        val helper = llamaHelper
        if (helper == null || !isModelLoaded) {
            throw IllegalStateException("Model not loaded. Call loadModel() first.")
        }

        // Build the prompt using Granite's chat format
        val fullPrompt = buildGranitePrompt(userMessage, conversationHistory)
        Log.d(TAG, "Generating response for prompt length: ${fullPrompt.length}")

        // Start prediction
        helper.predict(fullPrompt, partialCompletion = true)

        // Collect tokens from the shared flow until Done
        sharedFlow.transformWhile { event ->
            when (event) {
                is LLMEvent.Ongoing -> {
                    emit(event.word)
                    true // continue collecting
                }
                is LLMEvent.Done -> {
                    Log.d(TAG, "Generation complete: ${event.tokenCount} tokens in ${event.duration}ms")
                    false // stop collecting
                }
                is LLMEvent.Error -> {
                    throw Exception(event.message)
                }
                else -> true // continue for other events
            }
        }.collect { token ->
            emit(token) // re-emit to outer flow
        }
        Log.d(TAG, "Flow completed, exiting generateResponse")
    }.flowOn(Dispatchers.IO)

    /**
     * Loads the system prompt from assets/prompt.txt
     */
    private fun loadPromptFromAssets(): String {
        return try {
            context.assets.open(PROMPT_FILENAME).bufferedReader().use { it.readText() }
        } catch (e: Exception) {
            Log.e(TAG, "Failed to load prompt from assets, using fallback", e)
            // Fallback prompt in case file is missing
            """You are an order-taking assistant for CAB Kiosk restaurant.
Respond with ONLY valid JSON (no markdown, no extra text).
JSON FORMAT:
{"action":"ACTION","items":[{"product_id":"ID","name":"ITEM_NAME","quantity":1}],"message":"Friendly confirmation"}
ACTIONS: add_item, modify_item, remove_item, complete_order, none"""
        }
    }

    /**
     * Builds a prompt using Granite 4.0's chat template format for order-taking.
     */
    private fun buildGranitePrompt(
        userMessage: String,
        conversationHistory: List<Pair<String, String>>
    ): String {
        val sb = StringBuilder()

        // System prompt loaded from assets
        sb.append("<|start_of_role|>system<|end_of_role|>")
        sb.append(systemPrompt)
        sb.append("<|end_of_text|>\n")

        // Add conversation history
        for ((userMsg, assistantMsg) in conversationHistory) {
            sb.append("<|start_of_role|>user<|end_of_role|>")
            sb.append(userMsg)
            sb.append("<|end_of_text|>\n")
            sb.append("<|start_of_role|>assistant<|end_of_role|>")
            sb.append(assistantMsg)
            sb.append("<|end_of_text|>\n")
        }

        // Add current user message
        sb.append("<|start_of_role|>user<|end_of_role|>")
        sb.append(userMessage)
        sb.append("<|end_of_text|>\n")

        // Start assistant response
        sb.append("<|start_of_role|>assistant<|end_of_role|>")

        return sb.toString()
    }

    /**
     * Copies the model file from assets to the specified destination.
     */
    private suspend fun copyModelFromAssets(
        destination: File,
        onProgress: (Float) -> Unit
    ) = withContext(Dispatchers.IO) {
        context.assets.open(ASSETS_MODEL_PATH).use { input ->
            val totalSize = input.available().toLong()
            var copiedSize = 0L

            FileOutputStream(destination).use { output ->
                val buffer = ByteArray(8192)
                var bytesRead: Int

                while (input.read(buffer).also { bytesRead = it } != -1) {
                    output.write(buffer, 0, bytesRead)
                    copiedSize += bytesRead
                    if (totalSize > 0) {
                        onProgress(copiedSize.toFloat() / totalSize)
                    }
                }
            }
        }
        Log.i(TAG, "Model copied to: ${destination.absolutePath}")
    }

    /**
     * Stops any ongoing generation.
     */
    fun stopGeneration() {
        llamaHelper?.stopPrediction()
    }

    /**
     * Releases model resources. Should be called when the app is destroyed.
     */
    fun release() {
        llamaHelper?.abort()
        llamaHelper?.release()
        llamaHelper = null
        isModelLoaded = false
        repositoryJob.cancel()
        Log.i(TAG, "Model resources released")
    }

    /**
     * Returns whether the model is currently loaded and ready.
     */
    fun isReady(): Boolean = isModelLoaded
}
