package com.example.data

import android.content.Context
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey

/**
 * Stores only the SkillForge gateway URL and the user's private gateway access token.
 * Provider API keys remain on the backend and are never stored in the APK.
 */
class VideoGatewayPreferences(context: Context) {
    private val preferences = run {
        val appContext = context.applicationContext
        val masterKey = MasterKey.Builder(appContext)
            .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
            .build()
        @Suppress("DEPRECATION")
        EncryptedSharedPreferences.create(
            appContext,
            "skillforge_video_gateway",
            masterKey,
            EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
            EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
        )
    }

    val baseUrl: String
        get() = preferences.getString(KEY_BASE_URL, "").orEmpty()

    val accessToken: String
        get() = preferences.getString(KEY_ACCESS_TOKEN, "").orEmpty()

    fun save(baseUrl: String, accessToken: String) {
        preferences.edit()
            .putString(KEY_BASE_URL, baseUrl.trim().trimEnd('/'))
            .putString(KEY_ACCESS_TOKEN, accessToken.trim())
            .apply()
    }

    companion object {
        private const val KEY_BASE_URL = "base_url"
        private const val KEY_ACCESS_TOKEN = "access_token"
    }
}
