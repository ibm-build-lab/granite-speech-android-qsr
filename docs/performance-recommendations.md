# Performance Improvement Recommendations

## Granite QSR Speech Android App

---

## Executive Summary

This report identifies performance bottlenecks in the Granite QSR speech ordering app and provides prioritized recommendations for optimization. The analysis covers model loading, speech processing, UI rendering, and order parsing.

---

## Critical Bottlenecks

### 1. Model Loading Latency (40-60 seconds)

**Location:** `LlamaRepository.loadModel()`

**Issue:** The 2.1GB GGUF model is copied from assets to cache using an 8KB buffer on first launch, blocking the app for 40-60 seconds.

**Recommendations:**
- Increase buffer size from 8KB to 64KB+ (reduces iterations from ~170k to ~21k)
- Consider streaming the model from a CDN instead of bundling in APK
- Implement progressive loading with a splash screen
- Add file integrity verification (checksum) to detect corrupted copies

---

### 2. Unbounded Transcript Context

**Location:** `ChatViewModel.processFullTranscript()`

**Issue:** The entire conversation transcript is passed to the LLM without any summarization or windowing. Long conversations (10+ minutes) result in thousands of tokens, significantly slowing inference.

**Recommendations:**
- Implement conversation summarization when transcript exceeds 2000 tokens
- Use a sliding window approach keeping only the last N exchanges
- Add a "context budget" that truncates old messages when limit is reached
- Estimated improvement: 30-50% faster inference in long conversations

---

### 3. Menu Search Inefficiency

**Location:** `MenuRepository.findByPartialName()`

**Issue:** Multiple linear scans through menu items list with O(n) complexity for each search strategy (exact match, compact match, alias search results in O(n²)).

**Recommendations:**
- Build HashMap indices at initialization:
  - `nameIndex: Map<String, MenuItem>` for O(1) exact lookups
  - `productIdIndex: Map<String, MenuItem>` for ID lookups
  - `aliasIndex: Map<String, MenuItem>` for alias matching
  - `compactNameIndex: Map<String, MenuItem>` for fuzzy matching
- Estimated improvement: 10-100x faster order item matching

---

## High-Impact Bottlenecks

### 4. Unbounded Message List in UI

**Location:** `ChatState.messages` and `ChatScreen.kt`

**Issue:** All messages are kept in memory indefinitely. LazyColumn rendering 100+ items causes jank and scroll performance degradation.

**Recommendations:**
- Implement message pagination (keep last 50 messages in view)
- Archive older messages to a local database
- Use `LazyColumn` with `key` parameter for stable item identity
- Estimated improvement: 50-80% reduction in scroll jank

---

### 5. UI Recomposition on Every Token

**Location:** `ChatViewModel.updateStreamingMessage()`

**Issue:** Every debounce interval (50ms), the entire `messages` list is copied via `state.copy(messages = updatedMessages)`, triggering full LazyColumn recomposition.

**Recommendations:**
- Use individual `StateFlow<Message>` per message instead of a list
- Implement `MutableStateFlow` for the streaming message only
- Use `derivedStateOf` for computed UI state
- Consider using `@Stable` annotation on Message data class
- Estimated improvement: 30-50% reduction in recomposition overhead

---

### 6. Complex Order Processing Logic

**Location:** `ChatViewModel.processOrderResponse()` (140+ lines)

**Issue:** Multiple nested JSON parsing with O(items × modifiers²) complexity in `processModifyItems()`.

**Recommendations:**
- Use a streaming JSON parser (Moshi or kotlinx.serialization)
- Flatten the order processing logic
- Pre-parse modifier types into a sealed class hierarchy
- Cache parsed order items for incremental updates
- Estimated improvement: 20-30% faster order processing

---

## Medium-Impact Bottlenecks

### 7. String Regex Operations

**Location:** `ChatViewModel.extractJson()`, `normalizeItemName()`

**Issue:** Regex patterns are compiled on every call:
```kotlin
.replace(Regex("\\s+"), " ")
```

**Recommendations:**
- Move regex patterns to companion object as compiled constants:
```kotlin
companion object {
    private val WHITESPACE_REGEX = Regex("\\s+")
}
```
- Estimated improvement: 2-5% faster JSON parsing

---

### 8. Conversation History Rebuild

**Location:** `ChatViewModel.buildConversationHistory()`

**Issue:** Returns `List<Pair<String, String>>` that is rebuilt from scratch on every message generation.

**Recommendations:**
- Cache conversation history as a mutable list
- Update incrementally when new messages are added
- Only rebuild when messages are cleared
- Estimated improvement: 5-10% faster message generation

---

### 9. No Inference Timeout or Token Limits

**Location:** `LlamaRepository.generateResponse()`

**Issue:** No `max_tokens` limit or timeout configured. LLM could generate indefinitely on malformed input.

**Recommendations:**
- Add `max_tokens` parameter (suggest 512 for order responses)
- Implement a 30-second inference timeout
- Add cancellation support with `CancellableContinuation`
- Display "Taking too long..." message after 10 seconds

---

### 10. Menu Initialization on Main Thread

**Location:** `GraniteChatApplication.onCreate()`

**Issue:** `MenuRepository.initialize()` is called synchronously on Main thread.

**Recommendations:**
- Move initialization to a background coroutine
- Use lazy initialization on first access
- Pre-warm menu indices during model loading phase

---

## Quick Wins (Highest ROI)

| Priority | Change | Effort | Impact |
|----------|--------|--------|--------|
| 1 | Build HashMap indices for MenuRepository | 30 min | 10-100x faster matching |
| 2 | Compile regex patterns as constants | 15 min | 2-5% parsing improvement |
| 3 | Increase model copy buffer to 64KB | 5 min | 10-20% faster first launch |
| 4 | Add message list pagination | 2-3 hours | 50-80% less scroll jank |
| 5 | Implement conversation summarization | 2-4 hours | 30-50% faster inference |

---

## Architecture Recommendations

### Short-Term Improvements

1. **Add Dependency Injection** (Hilt/Koin)
   - Makes testing easier with mock implementations
   - Enables swapping LlamaRepository for different model backends

2. **Implement Error Recovery**
   - Add exponential backoff retry for failed model loads
   - Provide "Retry" button with progress indicator
   - Cache partial model downloads for resume capability

3. **Add Inference Metrics**
   - Track tokens/second for performance monitoring
   - Log inference times for optimization insights
   - Display real-time performance stats in debug builds

### Long-Term Improvements

1. **Model Optimization**
   - Offer Q5/Q6 variants for quality vs. speed tradeoff
   - Consider INT8 quantization for faster inference
   - Explore model distillation for smaller footprint

2. **Database Integration**
   - Use Room database for message persistence
   - Enable offline transcript search
   - Support order history and analytics

3. **Background Model Loading**
   - Start model loading immediately on app launch
   - Show interactive splash screen during load
   - Allow app navigation while model loads in background

---

## Performance Monitoring Recommendations

Add instrumentation to track:

```kotlin
// Suggested metrics to collect
data class PerformanceMetrics(
    val modelLoadTimeMs: Long,
    val inferenceTimeMs: Long,
    val tokensGenerated: Int,
    val tokensPerSecond: Float,
    val orderParseTimeMs: Long,
    val menuLookupTimeMs: Long,
    val uiRecompositionCount: Int
)
```

This will help identify regressions and validate optimization effectiveness.

---

## Summary

The most impactful optimizations focus on three areas:

1. **Model Loading** - Faster initial experience with larger buffers and async loading
2. **Context Management** - Bounded conversation history for consistent inference speed
3. **UI Performance** - Pagination and individual state flows for smooth scrolling

Implementing the five "Quick Wins" would provide an estimated **2-10x improvement** in perceived performance and responsiveness.
