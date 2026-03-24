package com.example.granitechat

import android.app.Application
import com.example.granitechat.data.MenuRepository

/**
 * Application class for Granite Chat.
 * Used for app-wide initialization.
 */
class GraniteChatApplication : Application() {

    override fun onCreate() {
        super.onCreate()
        // Initialize the menu repository with menu data from assets
        MenuRepository.initialize(this)
    }
}
