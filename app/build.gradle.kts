plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
}

// Get current git branch name for dynamic applicationId (configuration cache compatible)
val gitBranch: Provider<String> = providers.exec {
    commandLine("git", "rev-parse", "--abbrev-ref", "HEAD")
}.standardOutput.asText.map { it.trim().replace(Regex("[^a-zA-Z0-9]"), "") }

android {
    namespace = "com.example.granitechat"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.globalpayments.granitespeechqsr"
        minSdk = 26
        targetSdk = 35
        versionCode = 1
        versionName = "1.0"

        // Add branch name as suffix (except for main/master)
        val branch = gitBranch.get()
        if (branch != "main" && branch != "master") {
            applicationIdSuffix = ".$branch"
        }
        versionNameSuffix = "-$branch"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"

        // Required for large native libraries
        ndk {
            abiFilters += listOf("arm64-v8a")
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlinOptions {
        jvmTarget = "17"
    }

    buildFeatures {
        compose = true
    }

    // Don't compress the GGUF model file
    androidResources {
        noCompress += listOf("gguf")
    }

    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
        // Keep native libraries uncompressed for faster loading
        jniLibs {
            useLegacyPackaging = true
        }
    }
}


dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.activity.compose)
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.ui)
    implementation(libs.androidx.ui.graphics)
    implementation(libs.androidx.ui.tooling.preview)
    implementation(libs.androidx.material3)
    implementation(libs.androidx.material.icons.extended)

    // LLama.cpp Kotlin bindings for on-device LLM inference
    implementation(libs.llamacpp.kotlin)

    debugImplementation(libs.androidx.ui.tooling)
}
