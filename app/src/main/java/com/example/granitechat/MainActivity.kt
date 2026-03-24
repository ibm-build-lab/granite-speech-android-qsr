package com.example.granitechat

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.granitechat.ui.screens.ChatScreen
import com.example.granitechat.ui.screens.TranscriptDetailScreen
import com.example.granitechat.ui.screens.TranscriptListScreen
import com.example.granitechat.ui.theme.GraniteChatTheme
import com.example.granitechat.ui.viewmodel.TranscriptViewModel

/**
 * Navigation destinations for the app.
 */
sealed class Screen {
    data object Chat : Screen()
    data object TranscriptList : Screen()
    data class TranscriptDetail(val sessionId: String) : Screen()
}

/**
 * Main activity for the Granite QSR-K app.
 * Hosts the Jetpack Compose UI and handles microphone permission.
 */
class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        setContent {
            var hasAudioPermission by remember {
                mutableStateOf(
                    ContextCompat.checkSelfPermission(
                        this,
                        Manifest.permission.RECORD_AUDIO
                    ) == PackageManager.PERMISSION_GRANTED
                )
            }

            val permissionLauncher = rememberLauncherForActivityResult(
                contract = ActivityResultContracts.RequestPermission()
            ) { isGranted ->
                hasAudioPermission = isGranted
            }

            // Request permission on launch if not granted
            LaunchedEffect(Unit) {
                if (!hasAudioPermission) {
                    permissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                }
            }

            // Simple navigation state
            var currentScreen by remember { mutableStateOf<Screen>(Screen.Chat) }

            // Transcript ViewModel shared across transcript screens
            val transcriptViewModel: TranscriptViewModel = viewModel()

            // Context for sharing
            val context = LocalContext.current

            GraniteChatTheme {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background
                ) {
                    when (val screen = currentScreen) {
                        is Screen.Chat -> {
                            ChatScreen(
                                hasAudioPermission = hasAudioPermission,
                                onRequestPermission = {
                                    permissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                                },
                                onNavigateToTranscripts = {
                                    transcriptViewModel.loadTranscripts()
                                    currentScreen = Screen.TranscriptList
                                }
                            )
                        }
                        is Screen.TranscriptList -> {
                            TranscriptListScreen(
                                onBack = { currentScreen = Screen.Chat },
                                onTranscriptClick = { sessionId ->
                                    currentScreen = Screen.TranscriptDetail(sessionId)
                                },
                                onExport = { sessionId ->
                                    transcriptViewModel.exportTranscript(sessionId)
                                    // Share the exported text
                                    transcriptViewModel.exportedText.value?.let { text ->
                                        val shareIntent = Intent().apply {
                                            action = Intent.ACTION_SEND
                                            putExtra(Intent.EXTRA_TEXT, text)
                                            type = "text/plain"
                                        }
                                        context.startActivity(
                                            Intent.createChooser(shareIntent, "Share Transcript")
                                        )
                                        transcriptViewModel.clearExportedText()
                                    }
                                },
                                viewModel = transcriptViewModel
                            )
                        }
                        is Screen.TranscriptDetail -> {
                            TranscriptDetailScreen(
                                sessionId = screen.sessionId,
                                onBack = { currentScreen = Screen.TranscriptList },
                                onExport = {
                                    transcriptViewModel.exportTranscript(screen.sessionId)
                                    transcriptViewModel.exportedText.value?.let { text ->
                                        val shareIntent = Intent().apply {
                                            action = Intent.ACTION_SEND
                                            putExtra(Intent.EXTRA_TEXT, text)
                                            type = "text/plain"
                                        }
                                        context.startActivity(
                                            Intent.createChooser(shareIntent, "Share Transcript")
                                        )
                                        transcriptViewModel.clearExportedText()
                                    }
                                },
                                onDelete = { currentScreen = Screen.TranscriptList },
                                viewModel = transcriptViewModel
                            )
                        }
                    }
                }
            }
        }
    }
}
