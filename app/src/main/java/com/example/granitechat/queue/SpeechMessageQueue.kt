package com.example.granitechat.queue

import android.util.Log
import com.example.granitechat.data.model.SpeechItem
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Thread-safe unbounded queue for speech recognition results.
 * Uses Kotlin Channel with UNLIMITED capacity to ensure no messages are dropped.
 * Supports batching: waits for a pause in speech before processing combined utterances.
 */
class SpeechMessageQueue {

    companion object {
        private const val TAG = "SpeechMessageQueue"
        const val DEFAULT_BATCH_WINDOW_MS = 5000L // 5 second window for batching
    }

    // Unbounded channel - never blocks sender, stores all items
    private val channel = Channel<SpeechItem>(capacity = Channel.UNLIMITED)

    // Observable queue state
    private val _queueSize = MutableStateFlow(0)
    val queueSize: StateFlow<Int> = _queueSize.asStateFlow()

    private val _pendingItems = MutableStateFlow<List<SpeechItem>>(emptyList())
    val pendingItems: StateFlow<List<SpeechItem>> = _pendingItems.asStateFlow()

    private val _isProcessing = MutableStateFlow(false)
    val isProcessing: StateFlow<Boolean> = _isProcessing.asStateFlow()

    /**
     * Enqueues a speech item for processing.
     * Never blocks - items are buffered until consumed.
     */
    suspend fun enqueue(item: SpeechItem) {
        Log.d(TAG, "Enqueuing speech item: ${item.text.take(50)}...")
        channel.send(item)
        _pendingItems.value = _pendingItems.value + item
        _queueSize.value = _pendingItems.value.size
    }

    /**
     * Convenience method to enqueue raw text.
     */
    suspend fun enqueue(text: String) {
        enqueue(SpeechItem(text = text))
    }

    /**
     * Consumes items with batching support.
     * Waits for a pause in speech (batchWindowMs) before processing combined utterances.
     *
     * @param batchWindowMs Time to wait for more items before processing (default 5s)
     * @param onBatch Callback invoked with the batch of items and combined text
     */
    suspend fun consumeWithBatching(
        batchWindowMs: Long = DEFAULT_BATCH_WINDOW_MS,
        onBatch: suspend (batch: List<SpeechItem>, combinedText: String) -> Unit
    ) {
        while (true) {
            // Wait for first item
            val firstItem = channel.receive()
            val batch = mutableListOf(firstItem)

            Log.d(TAG, "Received first item, starting batch window: ${firstItem.text.take(30)}...")
            _isProcessing.value = true

            // Collect more items within the timeout window
            var lastReceiveTime = System.currentTimeMillis()
            while (true) {
                val remainingTime = batchWindowMs - (System.currentTimeMillis() - lastReceiveTime)
                if (remainingTime <= 0) break

                val nextItem = withTimeoutOrNull(remainingTime) {
                    channel.receive()
                }

                if (nextItem != null) {
                    batch.add(nextItem)
                    lastReceiveTime = System.currentTimeMillis()
                    Log.d(TAG, "Added to batch: ${nextItem.text.take(30)}... (batch size: ${batch.size})")
                } else {
                    // Timeout reached, no more items within window
                    break
                }
            }

            // Combine and process
            val combinedText = batch.joinToString(" ") { it.text }
            Log.d(TAG, "Processing batch of ${batch.size} items: ${combinedText.take(50)}...")

            try {
                onBatch(batch, combinedText)
            } finally {
                // Mark all items as processed
                batch.forEach { markProcessed(it) }
                _isProcessing.value = false
            }
        }
    }

    /**
     * Called when an item has been fully processed.
     */
    fun markProcessed(item: SpeechItem) {
        _pendingItems.value = _pendingItems.value.filterNot { it.id == item.id }
        _queueSize.value = _pendingItems.value.size
        Log.d(TAG, "Item processed. Queue size: ${_queueSize.value}")
    }

    /**
     * Clears all pending items tracking (channel items remain until consumed).
     */
    fun clear() {
        _pendingItems.value = emptyList()
        _queueSize.value = 0
        Log.d(TAG, "Queue tracking cleared")
    }

    /**
     * Closes the channel. Should be called when the ViewModel is cleared.
     */
    fun close() {
        channel.close()
        Log.d(TAG, "Queue closed")
    }
}
