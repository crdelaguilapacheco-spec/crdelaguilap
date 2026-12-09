package com.example.data

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.dataStore by preferencesDataStore(name = "theme_preferences")

class ThemePreferenceManager(
    private val context: Context
) {
    companion object {
        private val DARK_MODE_KEY = booleanPreferencesKey("dark_mode_enabled")
        private val DCIM_TREE_URI_KEY = stringPreferencesKey("dcim_tree_uri")
    }

    val darkModeFlow: Flow<Boolean> = context.dataStore.data
        .map { preferences ->
            preferences[DARK_MODE_KEY] ?: true // Default to dark mode (Obsidian Terminal theme)
        }

    val dcimTreeUriFlow: Flow<String?> = context.dataStore.data
        .map { preferences ->
            preferences[DCIM_TREE_URI_KEY]?.takeIf { it.isNotBlank() }
        }

    suspend fun setDarkMode(enabled: Boolean) {
        context.dataStore.edit { preferences ->
            preferences[DARK_MODE_KEY] = enabled
        }
    }

    suspend fun setDcimTreeUri(uriString: String?) {
        context.dataStore.edit { preferences ->
            if (uriString.isNullOrBlank()) {
                preferences.remove(DCIM_TREE_URI_KEY)
            } else {
                preferences[DCIM_TREE_URI_KEY] = uriString
            }
        }
    }
}
