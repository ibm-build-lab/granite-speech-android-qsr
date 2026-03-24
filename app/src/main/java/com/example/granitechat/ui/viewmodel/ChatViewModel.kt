package com.example.granitechat.ui.viewmodel

import android.app.Application
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.granitechat.data.LlamaRepository
import com.example.granitechat.data.MenuRepository
import com.example.granitechat.data.model.ChatState
import com.example.granitechat.data.model.Message
import com.example.granitechat.data.model.ModelLoadingStatus
import com.example.granitechat.data.model.Order
import com.example.granitechat.data.model.OrderItem
import com.example.granitechat.data.model.SpeechItem
import com.example.granitechat.queue.SpeechMessageQueue
import com.example.granitechat.speech.SpeechRecognizerManager
import com.example.granitechat.speech.SpeechStatus
import com.example.granitechat.transcript.TranscriptManager
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.json.JSONObject

/**
 * ViewModel for the chat screen.
 * Manages chat state, model loading, speech recognition, and message generation.
 * Uses an async queue for STT-to-LLM communication with batching support.
 */
class ChatViewModel(application: Application) : AndroidViewModel(application) {

    companion object {
        private const val TAG = "ChatViewModel"
        private const val DEBOUNCE_INTERVAL_MS = 50L // Update UI every 50ms during streaming
        private const val BATCH_WINDOW_MS = 2500L // Wait 2.5s for more speech before processing
    }

    private val repository = LlamaRepository(application.applicationContext)

    // Lazy initialization of speech manager to avoid early context issues
    private val speechManager: SpeechRecognizerManager by lazy {
        SpeechRecognizerManager(application.applicationContext).also { manager ->
            observeSpeechResults(manager)
        }
    }

    // Queue for buffering speech results (async STT-to-LLM)
    private val speechQueue = SpeechMessageQueue()

    // Transcript manager for saving conversations
    private val transcriptManager = TranscriptManager(application.applicationContext)

    private val _chatState = MutableStateFlow(ChatState())
    val chatState: StateFlow<ChatState> = _chatState.asStateFlow()

    private val _modelStatus = MutableStateFlow<ModelLoadingStatus>(ModelLoadingStatus.NotLoaded)
    val modelStatus: StateFlow<ModelLoadingStatus> = _modelStatus.asStateFlow()

    // Expose queue size for UI feedback
    val queueSize: StateFlow<Int> = speechQueue.queueSize

    // Speech recognition state - these need default StateFlows until speechManager is initialized
    private val _isListening = MutableStateFlow(false)
    val isListening: StateFlow<Boolean> = _isListening.asStateFlow()

    private val _speechStatus = MutableStateFlow(SpeechStatus.IDLE)
    val speechStatus: StateFlow<SpeechStatus> = _speechStatus.asStateFlow()

    private val _partialResult = MutableStateFlow("")
    val partialResult: StateFlow<String> = _partialResult.asStateFlow()

    private val _speechError = MutableStateFlow<String?>(null)
    val speechError: StateFlow<String?> = _speechError.asStateFlow()

    private val _audioLevel = MutableStateFlow(0f)
    val audioLevel: StateFlow<Float> = _audioLevel.asStateFlow()

    // Transcript buffer for waiter mode - accumulates speech until Stop Order
    private val _transcriptBuffer = MutableStateFlow<List<String>>(emptyList())
    val transcriptBuffer: StateFlow<List<String>> = _transcriptBuffer.asStateFlow()

    private var generationJob: Job? = null
    private var queueConsumerJob: Job? = null
    private var speechManagerInitialized = false
    private val streamingMutex = Mutex() // Protects streaming state updates

    init {
        loadModel()
        startQueueConsumer()
        startTranscriptSession()
    }

    private fun observeSpeechResults(manager: SpeechRecognizerManager) {
        viewModelScope.launch {
            try {
                // Forward speech manager states to our state flows
                launch {
                    manager.isListening.collect { _isListening.value = it }
                }
                launch {
                    manager.status.collect { _speechStatus.value = it }
                }
                launch {
                    manager.partialResult.collect { _partialResult.value = it }
                }
                launch {
                    manager.error.collect { _speechError.value = it }
                }
                launch {
                    manager.audioLevel.collect { _audioLevel.value = it }
                }
                launch {
                    manager.finalResult.collect { result ->
                        if (!result.isNullOrBlank()) {
                            Log.d(TAG, "Speech result received, enqueueing: $result")
                            // Enqueue instead of direct sendMessage - queue handles sequencing
                            speechQueue.enqueue(result.trim())
                            manager.clearFinalResult()
                        }
                    }
                }
            } catch (e: Exception) {
                Log.e(TAG, "Error observing speech results", e)
            }
        }
        speechManagerInitialized = true
    }

    /**
     * Starts the queue consumer coroutine with batching.
     * In waiter mode: accumulates speech and displays in real-time, processes when Stop Order is pressed.
     */
    private fun startQueueConsumer() {
        queueConsumerJob = viewModelScope.launch {
            Log.i(TAG, "Queue consumer started with ${BATCH_WINDOW_MS}ms batch window (waiter mode)")

            speechQueue.consumeWithBatching(batchWindowMs = BATCH_WINDOW_MS) { batch, combinedText ->
                Log.d(TAG, "Received batch of ${batch.size} items: ${combinedText.take(50)}...")

                // Append to transcript buffer
                _transcriptBuffer.value = _transcriptBuffer.value + combinedText

                // Display in chat panel in real-time
                val userMessage = Message(
                    content = combinedText,
                    isFromUser = true
                )
                _chatState.update { state ->
                    state.copy(messages = state.messages + userMessage)
                }

                // Record in transcript manager
                transcriptManager.recordUserMessage(combinedText, batch.first().timestamp)

                Log.d(TAG, "Added to transcript buffer. Total segments: ${_transcriptBuffer.value.size}")
            }
        }
    }

    /**
     * Waits for the model to be ready.
     */
    private suspend fun waitForModelReady() {
        while (_chatState.value.isModelLoading) {
            Log.d(TAG, "Waiting for model to load...")
            delay(100)
        }
    }

    /**
     * Waits for current generation to complete.
     */
    private suspend fun waitForGenerationComplete() {
        while (_chatState.value.isGenerating) {
            delay(50)
        }
    }

    /**
     * Starts a new transcript session.
     */
    private fun startTranscriptSession() {
        viewModelScope.launch {
            try {
                val sessionId = transcriptManager.startSession()
                Log.i(TAG, "Started transcript session: $sessionId")
            } catch (e: Exception) {
                Log.e(TAG, "Failed to start transcript session", e)
            }
        }
    }

    /**
     * Ends the current transcript session and records the final order.
     */
    fun endTranscriptSession() {
        viewModelScope.launch {
            try {
                transcriptManager.recordFinalOrder(_chatState.value.order)
                transcriptManager.endSession()
                Log.i(TAG, "Ended transcript session")
            } catch (e: Exception) {
                Log.e(TAG, "Failed to end transcript session", e)
            }
        }
    }

    /**
     * Gets the transcript manager for external access (e.g., TranscriptViewModel).
     */
    fun getTranscriptManager(): TranscriptManager = transcriptManager

    fun startListening() {
        // Allow listening even while generating - queue will buffer the results
        try {
            speechManager.startListening()
        } catch (e: Exception) {
            Log.e(TAG, "Error starting speech recognition", e)
        }
    }

    fun stopListening() {
        try {
            if (speechManagerInitialized) {
                speechManager.stopListening()
            }

            // In waiter mode: process the full transcript when Stop Order is pressed
            viewModelScope.launch {
                // Wait a moment for any final speech to be processed
                delay(500)

                if (_transcriptBuffer.value.isNotEmpty()) {
                    Log.d(TAG, "Processing full transcript with ${_transcriptBuffer.value.size} segments")
                    val fullTranscript = _transcriptBuffer.value.joinToString("\n")
                    _transcriptBuffer.value = emptyList()
                    processFullTranscript(fullTranscript)
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error stopping speech recognition", e)
        }
    }

    /**
     * Processes the full conversation transcript through the LLM.
     * Called when Stop Order is pressed in waiter mode.
     */
    private fun processFullTranscript(transcript: String) {
        if (transcript.isBlank()) return
        if (_chatState.value.isModelLoading) return

        Log.d(TAG, "Processing full transcript: ${transcript.take(100)}...")

        // Create placeholder for assistant response
        val assistantMessage = Message(
            content = "",
            isFromUser = false,
            isStreaming = true
        )

        _chatState.update { state ->
            state.copy(
                messages = state.messages + assistantMessage,
                isGenerating = true,
                errorMessage = null
            )
        }

        // Generate response with debounced UI updates
        generationJob = viewModelScope.launch {
            val responseBuilder = StringBuilder()
            var pendingUpdate = false
            Log.d(TAG, "Starting generation for full transcript")

            // Launch a separate coroutine for debounced updates
            val updateJob = launch {
                while (true) {
                    delay(DEBOUNCE_INTERVAL_MS)
                    if (pendingUpdate) {
                        streamingMutex.withLock {
                            updateStreamingMessage(responseBuilder.toString())
                            pendingUpdate = false
                        }
                    }
                }
            }

            try {
                // Pass empty history since the transcript contains the full conversation
                repository.generateResponse(transcript, emptyList())
                    .catch { error ->
                        Log.e(TAG, "Generation error", error)
                        updateJob.cancel()
                        _chatState.update { state ->
                            val updatedMessages = state.messages.toMutableList()
                            val lastIndex = updatedMessages.lastIndex
                            if (lastIndex >= 0) {
                                updatedMessages[lastIndex] = updatedMessages[lastIndex].copy(
                                    content = "Error: ${error.message}",
                                    isStreaming = false
                                )
                            }
                            state.copy(
                                messages = updatedMessages,
                                isGenerating = false,
                                errorMessage = error.message
                            )
                        }
                    }
                    .collect { token ->
                        responseBuilder.append(token)
                        pendingUpdate = true
                    }
            } finally {
                updateJob.cancel()
            }

            // Final update with complete response
            streamingMutex.withLock {
                Log.d(TAG, "=== TRANSCRIPT PROCESSING COMPLETED ===")
                val finalResponse = responseBuilder.toString()
                Log.d(TAG, "Final response: $finalResponse")

                _chatState.update { state ->
                    val updatedMessages = state.messages.toMutableList()
                    val lastIndex = updatedMessages.lastIndex
                    if (lastIndex >= 0) {
                        updatedMessages[lastIndex] = updatedMessages[lastIndex].copy(
                            content = finalResponse,
                            isStreaming = false
                        )
                    }

                    // Parse JSON response and update order
                    val updatedOrder = processOrderResponse(finalResponse, Order())
                    Log.d(TAG, "Order after processing: ${updatedOrder.items.size} items, total: ${updatedOrder.total}")

                    // Record assistant response
                    transcriptManager.recordAssistantMessage(finalResponse, 0)

                    // End transcript session with final order
                    if (updatedOrder.items.isNotEmpty()) {
                        transcriptManager.recordFinalOrder(updatedOrder)
                    }

                    state.copy(
                        messages = updatedMessages,
                        order = updatedOrder,
                        isGenerating = false
                    )
                }
            }

            Log.i(TAG, "Transcript processing complete. Total tokens: ${responseBuilder.length}")
        }
    }

    /**
     * Loads the Granite model asynchronously.
     */
    private fun loadModel() {
        viewModelScope.launch {
            _modelStatus.value = ModelLoadingStatus.Loading(0f, "Starting...")
            _chatState.update { it.copy(isModelLoading = true) }

            repository.loadModel { progress, statusText ->
                _modelStatus.value = ModelLoadingStatus.Loading(progress, statusText)
                _chatState.update { it.copy(modelLoadProgress = progress) }
            }.fold(
                onSuccess = {
                    _modelStatus.value = ModelLoadingStatus.Ready
                    _chatState.update {
                        it.copy(
                            isModelLoading = false,
                            errorMessage = null
                        )
                    }
                    Log.i(TAG, "Model loaded successfully")
                },
                onFailure = { error ->
                    val errorMsg = error.message ?: "Unknown error loading model"
                    _modelStatus.value = ModelLoadingStatus.Error(errorMsg)
                    _chatState.update {
                        it.copy(
                            isModelLoading = false,
                            errorMessage = errorMsg
                        )
                    }
                    Log.e(TAG, "Failed to load model", error)
                }
            )
        }
    }

    /**
     * Public method to send a message.
     * If currently generating, enqueues the message for later processing.
     */
    fun sendMessage(userInput: String) {
        if (userInput.isBlank()) return
        if (_chatState.value.isModelLoading) return

        if (_chatState.value.isGenerating) {
            // Enqueue for later processing instead of dropping
            Log.d(TAG, "Currently generating, enqueueing message: ${userInput.take(50)}...")
            viewModelScope.launch {
                speechQueue.enqueue(userInput.trim())
            }
            return
        }

        // Not generating, process directly
        viewModelScope.launch {
            transcriptManager.recordUserMessage(userInput.trim())
        }
        sendMessageInternal(userInput)
    }

    /**
     * Internal method to send a message and generate an AI response.
     * Called by queue consumer or directly when not generating.
     */
    private fun sendMessageInternal(userInput: String) {
        if (userInput.isBlank()) return
        if (_chatState.value.isModelLoading) return

        // Build conversation history BEFORE adding new messages
        // Filter out any incomplete/streaming messages to ensure clean history
        val conversationHistory = buildConversationHistory()
        Log.d(TAG, "Built conversation history with ${conversationHistory.size} exchanges")

        // Add user message
        val userMessage = Message(
            content = userInput.trim(),
            isFromUser = true
        )

        // Create placeholder for assistant response
        val assistantMessage = Message(
            content = "",
            isFromUser = false,
            isStreaming = true
        )

        _chatState.update { state ->
            state.copy(
                messages = state.messages + userMessage + assistantMessage,
                isGenerating = true,
                errorMessage = null
            )
        }

        // Generate response with debounced UI updates
        generationJob = viewModelScope.launch {
            val responseBuilder = StringBuilder()
            var pendingUpdate = false
            Log.d(TAG, "Starting generation for: $userInput")

            // Launch a separate coroutine for debounced updates
            val updateJob = launch {
                while (true) {
                    delay(DEBOUNCE_INTERVAL_MS)
                    if (pendingUpdate) {
                        streamingMutex.withLock {
                            updateStreamingMessage(responseBuilder.toString())
                            pendingUpdate = false
                        }
                    }
                }
            }

            try {
                repository.generateResponse(userInput.trim(), conversationHistory)
                    .catch { error ->
                        Log.e(TAG, "Generation error", error)
                        updateJob.cancel()
                        _chatState.update { state ->
                            val updatedMessages = state.messages.toMutableList()
                            val lastIndex = updatedMessages.lastIndex
                            if (lastIndex >= 0) {
                                updatedMessages[lastIndex] = updatedMessages[lastIndex].copy(
                                    content = "Error: ${error.message}",
                                    isStreaming = false
                                )
                            }
                            state.copy(
                                messages = updatedMessages,
                                isGenerating = false,
                                errorMessage = error.message
                            )
                        }
                    }
                    .collect { token ->
                        responseBuilder.append(token)
                        pendingUpdate = true
                        Log.v(TAG, "Received token, total length: ${responseBuilder.length}")
                    }
            } finally {
                updateJob.cancel()
            }

            // Final update with complete response
            streamingMutex.withLock {
                Log.d(TAG, "=== COLLECT COMPLETED - Processing order now ===")
                val finalResponse = responseBuilder.toString()
                Log.d(TAG, "Final response for order processing: $finalResponse")

                _chatState.update { state ->
                    val updatedMessages = state.messages.toMutableList()
                    val lastIndex = updatedMessages.lastIndex
                    if (lastIndex >= 0) {
                        updatedMessages[lastIndex] = updatedMessages[lastIndex].copy(
                            content = finalResponse,
                            isStreaming = false
                        )
                    }

                    // Parse JSON response and update order
                    val updatedOrder = processOrderResponse(finalResponse, state.order)
                    Log.d(TAG, "Order after processing: ${updatedOrder.items.size} items, total: ${updatedOrder.total}")

                    state.copy(
                        messages = updatedMessages,
                        order = updatedOrder,
                        isGenerating = false
                    )
                }
            }

            // Verify state was updated
            Log.d(TAG, "State order items after update: ${_chatState.value.order.items.size}")
            Log.i(TAG, "Generation complete. Total tokens: ${responseBuilder.length}")
        }
    }

    /**
     * Builds conversation history from completed messages only.
     * Filters out streaming/incomplete messages to ensure clean context.
     */
    private fun buildConversationHistory(): List<Pair<String, String>> {
        val messages = _chatState.value.messages
            .filter { !it.isStreaming && it.content.isNotBlank() }

        val history = mutableListOf<Pair<String, String>>()
        var i = 0

        while (i < messages.size - 1) {
            val current = messages[i]
            val next = messages[i + 1]

            if (current.isFromUser && !next.isFromUser) {
                history.add(current.content to next.content)
                i += 2
            } else {
                // Skip orphaned messages
                Log.w(TAG, "Skipping orphaned message at index $i: ${current.content.take(50)}")
                i += 1
            }
        }

        return history
    }

    /**
     * Updates the streaming message content with debouncing.
     */
    private fun updateStreamingMessage(content: String) {
        _chatState.update { state ->
            val updatedMessages = state.messages.toMutableList()
            val lastIndex = updatedMessages.lastIndex
            if (lastIndex >= 0 && updatedMessages[lastIndex].isStreaming) {
                updatedMessages[lastIndex] = updatedMessages[lastIndex].copy(
                    content = content
                )
            }
            state.copy(messages = updatedMessages)
        }
    }

    /**
     * Parses the LLM JSON response and updates the order.
     * Supports new format with items array and multiple modifier types.
     */
    private fun processOrderResponse(response: String, currentOrder: Order): Order {
        Log.d(TAG, "Processing order response: $response")
        try {
            // Extract JSON from response (handle potential extra text)
            val jsonString = extractJson(response)
            if (jsonString == null) {
                Log.w(TAG, "No JSON found in response")
                return currentOrder
            }
            Log.d(TAG, "Extracted JSON: $jsonString")

            val json = JSONObject(jsonString)
            val action = json.optString("action", "none")
            Log.d(TAG, "Action: $action")

            when (action) {
                "add_item" -> {
                    // Handle new format with items array
                    val itemsArray = json.optJSONArray("items")
                    if (itemsArray != null && itemsArray.length() > 0) {
                        return processItemsArray(itemsArray, currentOrder, isAdd = true)
                    }

                    // Fallback to old format with single item
                    val itemName = normalizeItemName(json.optString("item", ""))
                    val quantity = json.optInt("quantity", 1)
                    Log.d(TAG, "Adding item (legacy format): '$itemName', quantity: $quantity")

                    val addModifiers = parseModifierArray(json, "add_toppings")
                        .ifEmpty { parseModifierArray(json, "add_modifiers") }
                    val removeModifiers = parseModifierArray(json, "remove_toppings")
                        .ifEmpty { parseModifierArray(json, "remove_modifiers") }

                    val menuItem = MenuRepository.findByName(itemName)
                        ?: MenuRepository.findByPartialName(itemName)

                    if (menuItem != null) {
                        Log.d(TAG, "Found menu item: ${menuItem.name}")
                        val orderItem = OrderItem(
                            menuItem = menuItem,
                            quantity = quantity,
                            addedModifiers = addModifiers,
                            removedModifiers = removeModifiers
                        )
                        val newOrder = Order(items = currentOrder.items + orderItem)
                        Log.d(TAG, "New order has ${newOrder.items.size} items")
                        return newOrder
                    } else {
                        Log.w(TAG, "Menu item not found for: '$itemName'")
                    }
                }
                "remove_item" -> {
                    // Handle new format with items array
                    val itemsArray = json.optJSONArray("items")
                    if (itemsArray != null && itemsArray.length() > 0) {
                        return processItemsArray(itemsArray, currentOrder, isAdd = false)
                    }

                    // Fallback to old format
                    val itemName = normalizeItemName(json.optString("item", ""))
                    val updatedItems = currentOrder.items.filterNot {
                        it.menuItem.name.equals(itemName, ignoreCase = true)
                    }
                    return Order(items = updatedItems)
                }
                "modify_item" -> {
                    // Handle new format with items array
                    val itemsArray = json.optJSONArray("items")
                    if (itemsArray != null && itemsArray.length() > 0) {
                        return processModifyItems(itemsArray, currentOrder)
                    }

                    // Fallback to old format
                    val itemName = normalizeItemName(json.optString("item", ""))
                    Log.d(TAG, "Modifying item: '$itemName'")

                    val addModifiers = parseModifierArray(json, "add_toppings")
                        .ifEmpty { parseModifierArray(json, "add_modifiers") }
                    val removeModifiers = parseModifierArray(json, "remove_toppings")
                        .ifEmpty { parseModifierArray(json, "remove_modifiers") }

                    val updatedItems = currentOrder.items.map { orderItem ->
                        if (orderItem.menuItem.name.equals(itemName, ignoreCase = true)) {
                            Log.d(TAG, "Found matching item to modify: ${orderItem.menuItem.name}")
                            val removeModifiersLower = removeModifiers.map { it.lowercase() }.toSet()
                            val filteredAddedModifiers = (orderItem.addedModifiers + addModifiers)
                                .filter { it.lowercase() !in removeModifiersLower }
                                .distinct()
                            orderItem.copy(
                                addedModifiers = filteredAddedModifiers,
                                removedModifiers = (orderItem.removedModifiers + removeModifiers).distinct()
                            )
                        } else {
                            orderItem
                        }
                    }
                    return Order(items = updatedItems)
                }
                "complete_order" -> {
                    Log.d(TAG, "Order complete")
                    // Process items array if present (waiter mode returns complete order)
                    val itemsArray = json.optJSONArray("items")
                    val orderWithItems = if (itemsArray != null && itemsArray.length() > 0) {
                        processItemsArray(itemsArray, currentOrder, isAdd = true)
                    } else {
                        currentOrder
                    }
                    // End transcript session when order completes
                    endTranscriptSession()
                    return orderWithItems.copy(isComplete = true)
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "Failed to parse order response: ${e.message}", e)
        }
        return currentOrder
    }

    /**
     * Processes an items array from the JSON response.
     */
    private fun processItemsArray(itemsArray: org.json.JSONArray, currentOrder: Order, isAdd: Boolean): Order {
        var updatedOrder = currentOrder
        for (i in 0 until itemsArray.length()) {
            val itemJson = itemsArray.getJSONObject(i)
            val productId = itemJson.optString("product_id", "")
            val itemName = normalizeItemName(itemJson.optString("name", ""))
            val quantity = itemJson.optInt("quantity", 1)
            val size = itemJson.optString("size", "").takeIf { it.isNotBlank() }

            Log.d(TAG, "Processing item: name='$itemName', productId='$productId', quantity=$quantity, size=$size")

            if (isAdd) {
                // Find menu item by product ID first, then by name
                val menuItem = if (productId.isNotBlank()) {
                    MenuRepository.findByProductId(productId)
                } else if (size != null) {
                    MenuRepository.findDrinkByNameAndSize(itemName, size)
                        ?: MenuRepository.findByPartialName(itemName, size)
                } else {
                    MenuRepository.findByName(itemName)
                        ?: MenuRepository.findByPartialName(itemName)
                }

                if (menuItem != null) {
                    Log.d(TAG, "Found menu item: ${menuItem.name} (${menuItem.productId})")

                    val orderItem = OrderItem(
                        menuItem = menuItem,
                        quantity = quantity,
                        size = size ?: menuItem.size,
                        addedModifiers = parseModifierArray(itemJson, "add_modifiers"),
                        removedModifiers = parseModifierArray(itemJson, "remove_modifiers"),
                        extraModifiers = parseModifierArray(itemJson, "extra_modifiers"),
                        lightModifiers = parseModifierArray(itemJson, "light_modifiers"),
                        sideModifiers = parseModifierArray(itemJson, "side_modifiers")
                    )
                    updatedOrder = Order(items = updatedOrder.items + orderItem)
                    Log.d(TAG, "Added item. Order now has ${updatedOrder.items.size} items")
                } else {
                    Log.w(TAG, "Menu item not found for: '$itemName' (productId: $productId)")
                }
            } else {
                // Remove item
                updatedOrder = Order(items = updatedOrder.items.filterNot {
                    (productId.isNotBlank() && it.menuItem.productId == productId) ||
                    it.menuItem.name.equals(itemName, ignoreCase = true)
                })
            }
        }
        return updatedOrder
    }

    /**
     * Processes modify_item action with items array.
     */
    private fun processModifyItems(itemsArray: org.json.JSONArray, currentOrder: Order): Order {
        var updatedItems = currentOrder.items.toMutableList()

        for (i in 0 until itemsArray.length()) {
            val itemJson = itemsArray.getJSONObject(i)
            val productId = itemJson.optString("product_id", "")
            val itemName = normalizeItemName(itemJson.optString("name", ""))

            val addModifiers = parseModifierArray(itemJson, "add_modifiers")
            val removeModifiers = parseModifierArray(itemJson, "remove_modifiers")
            val extraModifiers = parseModifierArray(itemJson, "extra_modifiers")
            val lightModifiers = parseModifierArray(itemJson, "light_modifiers")
            val sideModifiers = parseModifierArray(itemJson, "side_modifiers")

            Log.d(TAG, "Modifying item: name='$itemName', productId='$productId'")

            updatedItems = updatedItems.map { orderItem ->
                val matches = (productId.isNotBlank() && orderItem.menuItem.productId == productId) ||
                        orderItem.menuItem.name.equals(itemName, ignoreCase = true)

                if (matches) {
                    Log.d(TAG, "Found matching item to modify: ${orderItem.menuItem.name}")
                    val removeModifiersLower = removeModifiers.map { it.lowercase() }.toSet()
                    val filteredAddedModifiers = (orderItem.addedModifiers + addModifiers)
                        .filter { it.lowercase() !in removeModifiersLower }
                        .distinct()

                    orderItem.copy(
                        addedModifiers = filteredAddedModifiers,
                        removedModifiers = (orderItem.removedModifiers + removeModifiers).distinct(),
                        extraModifiers = (orderItem.extraModifiers + extraModifiers).distinct(),
                        lightModifiers = (orderItem.lightModifiers + lightModifiers).distinct(),
                        sideModifiers = (orderItem.sideModifiers + sideModifiers).distinct()
                    )
                } else {
                    orderItem
                }
            }.toMutableList()
        }

        return Order(items = updatedItems)
    }

    /**
     * Parses a modifier array from JSON.
     */
    private fun parseModifierArray(json: JSONObject, key: String): List<String> {
        return json.optJSONArray(key)?.let { arr ->
            (0 until arr.length()).map { arr.getString(it) }
        } ?: emptyList()
    }

    /**
     * Extracts JSON object from a string that may contain additional text.
     * Also cleans up line breaks that the LLM may insert within JSON strings.
     */
    private fun extractJson(text: String): String? {
        val startIndex = text.indexOf('{')
        val endIndex = text.lastIndexOf('}')
        if (startIndex == -1 || endIndex == -1 || endIndex <= startIndex) {
            return null
        }

        // Extract JSON and clean up line breaks within string values
        val rawJson = text.substring(startIndex, endIndex + 1)

        // Remove line breaks and extra whitespace that may appear in the middle of values
        return rawJson
            .replace("\n", " ")
            .replace("\r", " ")
            .replace(Regex("\\s+"), " ")
            .trim()
    }

    /**
     * Normalizes an item name by cleaning up whitespace.
     */
    private fun normalizeItemName(name: String): String {
        return name
            .replace("\n", " ")
            .replace("\r", " ")
            .replace(Regex("\\s+"), " ")
            .trim()
    }

    /**
     * Clears the current order.
     */
    fun clearOrder() {
        _chatState.update { it.copy(order = Order()) }
    }

    /**
     * Stops the current generation.
     */
    fun stopGeneration() {
        generationJob?.cancel()
        repository.stopGeneration()

        _chatState.update { state ->
            val updatedMessages = state.messages.toMutableList()
            val lastIndex = updatedMessages.lastIndex
            if (lastIndex >= 0 && updatedMessages[lastIndex].isStreaming) {
                updatedMessages[lastIndex] = updatedMessages[lastIndex].copy(
                    isStreaming = false
                )
            }
            state.copy(isGenerating = false)
        }
    }

    /**
     * Clears the conversation history and starts a new session.
     */
    fun clearChat() {
        stopGeneration()
        speechQueue.clear()
        _transcriptBuffer.value = emptyList()
        _chatState.update { it.copy(messages = emptyList(), order = Order()) }

        // End current transcript session and start a new one
        viewModelScope.launch {
            try {
                transcriptManager.endSession()
                transcriptManager.startSession()
                Log.i(TAG, "Started new transcript session after chat clear")
            } catch (e: Exception) {
                Log.e(TAG, "Error managing transcript session", e)
            }
        }
    }

    /**
     * Retries loading the model after an error.
     */
    fun retryLoadModel() {
        _chatState.update { it.copy(errorMessage = null) }
        loadModel()
    }

    override fun onCleared() {
        super.onCleared()

        // Cancel queue consumer
        queueConsumerJob?.cancel()

        // Close the queue
        speechQueue.close()

        // End transcript session
        viewModelScope.launch {
            try {
                transcriptManager.recordFinalOrder(_chatState.value.order)
                transcriptManager.endSession()
            } catch (e: Exception) {
                Log.e(TAG, "Error ending transcript session", e)
            }
        }

        if (speechManagerInitialized) {
            try {
                speechManager.release()
            } catch (e: Exception) {
                Log.e(TAG, "Error releasing speech manager", e)
            }
        }
        repository.release()
        Log.i(TAG, "ViewModel cleared, resources released")
    }
}
