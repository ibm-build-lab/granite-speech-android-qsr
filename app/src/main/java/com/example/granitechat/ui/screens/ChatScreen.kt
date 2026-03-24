package com.example.granitechat.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.granitechat.data.model.ModelLoadingStatus
import com.example.granitechat.ui.components.MessageBubble
import com.example.granitechat.ui.components.OrderPanel
import com.example.granitechat.ui.components.OrderTab
import com.example.granitechat.ui.components.OrderTabBar
import com.example.granitechat.ui.components.SpeechInput
import com.example.granitechat.ui.viewmodel.ChatViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChatScreen(
    hasAudioPermission: Boolean = false,
    onRequestPermission: () -> Unit = {},
    onNavigateToTranscripts: () -> Unit = {},
    viewModel: ChatViewModel = viewModel()
) {
    val chatState by viewModel.chatState.collectAsState()
    val modelStatus by viewModel.modelStatus.collectAsState()
    val isListening by viewModel.isListening.collectAsState()
    val speechStatus by viewModel.speechStatus.collectAsState()
    val partialResult by viewModel.partialResult.collectAsState()
    val audioLevel by viewModel.audioLevel.collectAsState()
    val queueSize by viewModel.queueSize.collectAsState()

    val listState = rememberLazyListState()
    var showMenu by remember { mutableStateOf(false) }
    var selectedTab by remember { mutableStateOf(OrderTab.ORDER) }

    // Auto-scroll to bottom when new messages arrive
    LaunchedEffect(chatState.messages.size, chatState.messages.lastOrNull()?.content) {
        if (chatState.messages.isNotEmpty()) {
            listState.animateScrollToItem(chatState.messages.lastIndex)
        }
    }

    Scaffold(
        topBar = {
            Column {
                TopAppBar(
                    title = {
                        Column {
                            Text(
                                text = "Granite QSR-W",
                                style = MaterialTheme.typography.titleLarge
                            )
                            when (val status = modelStatus) {
                                is ModelLoadingStatus.Loading -> {
                                    Text(
                                        text = status.statusText,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                is ModelLoadingStatus.Ready -> {
                                    Text(
                                        text = "Ready to take your order",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                is ModelLoadingStatus.Error -> {
                                    Text(
                                        text = "Error loading model",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.error
                                    )
                                }
                                else -> {}
                            }
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.surface
                    ),
                    actions = {
                        Box {
                            IconButton(onClick = { showMenu = true }) {
                                Icon(
                                    imageVector = Icons.Default.MoreVert,
                                    contentDescription = "More options"
                                )
                            }
                            DropdownMenu(
                                expanded = showMenu,
                                onDismissRequest = { showMenu = false }
                            ) {
                                DropdownMenuItem(
                                    text = { Text("Clear chat") },
                                    onClick = {
                                        viewModel.clearChat()
                                        showMenu = false
                                    },
                                    leadingIcon = {
                                        Icon(Icons.Default.Delete, contentDescription = null)
                                    },
                                    enabled = chatState.messages.isNotEmpty()
                                )
                                DropdownMenuItem(
                                    text = { Text("Clear order") },
                                    onClick = {
                                        viewModel.clearOrder()
                                        showMenu = false
                                    },
                                    leadingIcon = {
                                        Icon(Icons.Default.Delete, contentDescription = null)
                                    },
                                    enabled = !chatState.order.isEmpty
                                )
                                DropdownMenuItem(
                                    text = { Text("View transcripts") },
                                    onClick = {
                                        onNavigateToTranscripts()
                                        showMenu = false
                                    },
                                    leadingIcon = {
                                        Icon(Icons.AutoMirrored.Filled.List, contentDescription = null)
                                    }
                                )
                                if (modelStatus is ModelLoadingStatus.Error) {
                                    DropdownMenuItem(
                                        text = { Text("Retry loading") },
                                        onClick = {
                                            viewModel.retryLoadModel()
                                            showMenu = false
                                        },
                                        leadingIcon = {
                                            Icon(Icons.Default.Refresh, contentDescription = null)
                                        }
                                    )
                                }
                            }
                        }
                    }
                )
                // Tab bar
                OrderTabBar(
                    selectedTab = selectedTab,
                    onTabSelected = { selectedTab = it },
                    orderItemCount = chatState.order.itemCount
                )
            }
        },
        bottomBar = {
            Column(
                modifier = Modifier
                    .navigationBarsPadding()
            ) {
                SpeechInput(
                    isListening = isListening,
                    speechStatus = speechStatus,
                    partialResult = partialResult,
                    audioLevel = audioLevel,
                    isModelReady = modelStatus is ModelLoadingStatus.Ready,
                    isGenerating = chatState.isGenerating,
                    hasPermission = hasAudioPermission,
                    queuedCount = queueSize,
                    onStartListening = viewModel::startListening,
                    onStopListening = viewModel::stopListening,
                    onRequestPermission = onRequestPermission
                )
            }
        }
    ) { paddingValues ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
        ) {
            // Loading overlay
            AnimatedVisibility(
                visible = modelStatus is ModelLoadingStatus.Loading,
                enter = fadeIn(),
                exit = fadeOut()
            ) {
                LoadingContent(
                    status = modelStatus as? ModelLoadingStatus.Loading
                )
            }

            // Error state
            AnimatedVisibility(
                visible = modelStatus is ModelLoadingStatus.Error,
                enter = fadeIn(),
                exit = fadeOut()
            ) {
                ErrorContent(
                    error = (modelStatus as? ModelLoadingStatus.Error)?.message ?: "Unknown error",
                    onRetry = viewModel::retryLoadModel
                )
            }

            // Content based on selected tab
            AnimatedVisibility(
                visible = modelStatus is ModelLoadingStatus.Ready,
                enter = fadeIn(),
                exit = fadeOut()
            ) {
                when (selectedTab) {
                    OrderTab.CHAT -> {
                        if (chatState.messages.isEmpty()) {
                            EmptyStateContent()
                        } else {
                            LazyColumn(
                                state = listState,
                                modifier = Modifier.fillMaxSize(),
                                contentPadding = PaddingValues(vertical = 8.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                items(
                                    items = chatState.messages,
                                    key = { it.id }
                                ) { message ->
                                    MessageBubble(message = message)
                                }
                            }
                        }
                    }
                    OrderTab.ORDER -> {
                        OrderPanel(order = chatState.order)
                    }
                }
            }
        }
    }
}

@Composable
private fun LoadingContent(status: ModelLoadingStatus.Loading?) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        CircularProgressIndicator(
            modifier = Modifier.size(64.dp),
            strokeWidth = 4.dp
        )

        Spacer(modifier = Modifier.height(24.dp))

        Text(
            text = "Loading Granite Model",
            style = MaterialTheme.typography.headlineSmall,
            textAlign = TextAlign.Center
        )

        Spacer(modifier = Modifier.height(8.dp))

        Text(
            text = status?.statusText ?: "Please wait...",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )

        Spacer(modifier = Modifier.height(24.dp))

        status?.progress?.let { progress ->
            LinearProgressIndicator(
                progress = { progress },
                modifier = Modifier.fillMaxWidth(0.8f)
            )
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = "${(progress * 100).toInt()}%",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun ErrorContent(
    error: String,
    onRetry: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Text(
            text = "Failed to Load Model",
            style = MaterialTheme.typography.headlineSmall,
            color = MaterialTheme.colorScheme.error,
            textAlign = TextAlign.Center
        )

        Spacer(modifier = Modifier.height(16.dp))

        Text(
            text = error,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )

        Spacer(modifier = Modifier.height(24.dp))

        TextButton(onClick = onRetry) {
            Icon(
                imageVector = Icons.Default.Refresh,
                contentDescription = null,
                modifier = Modifier.padding(end = 8.dp)
            )
            Text("Retry")
        }
    }
}

@Composable
private fun EmptyStateContent() {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Text(
            text = "Welcome to Granite QSR-W",
            style = MaterialTheme.typography.headlineSmall,
            textAlign = TextAlign.Center
        )

        Spacer(modifier = Modifier.height(8.dp))

        Text(
            text = "Record the waiter-customer conversation",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )

        Spacer(modifier = Modifier.height(24.dp))

        Text(
            text = "Press \"Start Order\" and say:",
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        Spacer(modifier = Modifier.height(8.dp))

        listOf(
            "\"I'd like a cheeseburger\"",
            "\"Two mushroom swiss burgers, no onion\"",
            "\"Can I get a California burger?\""
        ).forEach { suggestion ->
            Text(
                text = suggestion,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(vertical = 4.dp)
            )
        }
    }
}
