# Granite QSR-K App

A Hello World application that uses Google STT and IBM's Granite 4.0 Micro (3B) language model to handle ordering in a restaurant. The app is built for Samsung Galaxy S25 Edge and other high-end Android devices with Snapdragon 8 Elite or equivalent processors.

## Features

- **Speech Transcription**: User conversation displayed as it is transcribed
- **Streaming Responses**: View AI responses as they're generated
- **Order Building**: View order getting built
- **Modern UI**: Material 3 design with Jetpack Compose
- **Fully Offline**: No internet connection required after setup
- **Privacy**: All conversations stay on the device

## Requirements

### Build Requirements
- **Android Studio** Ladybug (2024.2.1) or later (recommended)
- Android SDK with API 35

### Device Requirements
- Android 8.0 (API 26) or higher
- ARM64 device (arm64-v8a)
- 12GB+ RAM recommended
- ~3GB storage for the model file

### Recommended Device

Samsung Galaxy S25 Edge with:
- Snapdragon 8 Elite for Galaxy
- 12GB RAM
- Adreno 830 GPU

## Setup Instructions

### 1. Download the Model

Download the Granite 4.0 Micro GGUF model from Hugging Face:
https://huggingface.co/ibm-granite/granite-4.0-micro-GGUF/tree/main

Choose the **Q4_K_M** quantization (~2.1 GB) for the best balance of quality and performance.

### 2. Add Model to Project

Copy the downloaded model file to the assets folder:

```bash
cp granite-4.0-micro-Q4_K_M.gguf app/src/main/assets/models/
```

The file structure should look like:
```
app/src/main/assets/
└── models/
    └── granite-4.0-micro-Q4_K_M.gguf
```

### 3. Build and Install

*** Using Android Studio ***

1. Open the project folder in Android Studio
2. Wait for Gradle sync to complete
3. Click Run (green play button) or press Shift+F10
4. Select your connected device


## Project Structure

```
app/src/main/java/com/example/granitechat/
├── MainActivity.kt                 # Main entry point
├── GraniteChatApplication.kt       # Application class
├── data/
│   ├── LlamaRepository.kt          # LLM inference management
│   └── model/
│       ├── Message.kt              # Chat message data class
│       └── ChatState.kt            # UI state
├── speech/
│   └── SpeechRecognizerManager.kt  # Speech to text management
└── ui/
    ├── screens/
    │   └── ChatScreen.kt           # Main chat screen
    ├── components/
    │   ├── MessageBubble.kt        # Chat bubble component
    │   └── ChatInput.kt            # Text input component
    ├── viewmodel/
    │   └── ChatViewModel.kt        # State management
    └── theme/
        ├── Theme.kt                # Material 3 theme
        ├── Color.kt                # Color definitions
        └── Type.kt                 # Typography
```

## Technical Details

### LLM Integration

This app uses [kotlinllamacpp](https://github.com/ljcamargo/kotlinllamacpp) for on-device inference, which wraps [llama.cpp](https://github.com/ggml-org/llama.cpp) with Kotlin bindings optimized for ARM processors.

### Model Configuration

- **Context Size**: 4096 tokens
- **Quantization**: Q4_K_M (4-bit quantization with k-quant method)
- **Architecture**: Dense transformer (3B parameters)

### Chat Template

The app uses Granite 4.0's chat template format:
```
<|start_of_role|>system<|end_of_role|>
{system_message}<|end_of_text|>
<|start_of_role|>user<|end_of_role|>
{user_message}<|end_of_text|>
<|start_of_role|>assistant<|end_of_role|>
```

## Performance

On Samsung Galaxy S25 Edge (Snapdragon 8 Elite):
- Model loading: ~40-60 seconds
- Token generation: 10-20 tokens/second
- Memory usage: ~4-5GB during inference

