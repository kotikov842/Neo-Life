package com.example.data

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.neoDataStore by preferencesDataStore(name = "neo_life_local_prefs")

class LocalPreferencesStore(private val context: Context) {
    private val themeKey = stringPreferencesKey("theme_mode")
    private val densityKey = stringPreferencesKey("ui_density")

    val themeModeFlow: Flow<String> = context.neoDataStore.data.map { prefs ->
        prefs[themeKey] ?: ThemeMode.GRAPHITE.name
    }

    val uiDensityFlow: Flow<String> = context.neoDataStore.data.map { prefs ->
        prefs[densityKey] ?: UiDensity.COMFORTABLE.name
    }

    suspend fun saveAppearance(themeMode: String, uiDensity: String) {
        context.neoDataStore.edit { prefs ->
            prefs[themeKey] = themeMode
            prefs[densityKey] = uiDensity
        }
    }
}
