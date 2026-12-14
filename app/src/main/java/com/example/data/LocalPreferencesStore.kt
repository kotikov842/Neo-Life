package com.example.data

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.neoDataStore by preferencesDataStore(name = "neo_life_local_prefs")

data class CachedAiPrefs(
    val autoModelRouting: Boolean = true,
    val manualModelId: String = "gemini-4-hydrogen",
    val memoryEnabled: Boolean = true,
    val activeStudyMode: String = StudyMode.GENERAL.name
)

class LocalPreferencesStore(private val context: Context) {
    private val themeKey = stringPreferencesKey("theme_mode")
    private val densityKey = stringPreferencesKey("ui_density")
    private val autoRoutingKey = booleanPreferencesKey("ai_auto_routing")
    private val manualModelKey = stringPreferencesKey("ai_manual_model")
    private val memoryEnabledKey = booleanPreferencesKey("ai_memory_enabled")
    private val studyModeKey = stringPreferencesKey("ai_study_mode")

    val themeModeFlow: Flow<String> = context.neoDataStore.data.map { prefs ->
        prefs[themeKey] ?: ThemeMode.GRAPHITE.name
    }

    val uiDensityFlow: Flow<String> = context.neoDataStore.data.map { prefs ->
        prefs[densityKey] ?: UiDensity.COMFORTABLE.name
    }

    val cachedAiPrefsFlow: Flow<CachedAiPrefs> = context.neoDataStore.data.map { prefs ->
        CachedAiPrefs(
            autoModelRouting = prefs[autoRoutingKey] ?: true,
            manualModelId = prefs[manualModelKey] ?: "gemini-4-hydrogen",
            memoryEnabled = prefs[memoryEnabledKey] ?: true,
            activeStudyMode = prefs[studyModeKey] ?: StudyMode.GENERAL.name
        )
    }

    suspend fun saveAppearance(themeMode: String, uiDensity: String) {
        context.neoDataStore.edit { prefs ->
            prefs[themeKey] = themeMode
            prefs[densityKey] = uiDensity
        }
    }

    suspend fun saveAiPrefs(
        autoModelRouting: Boolean,
        manualModelId: String,
        memoryEnabled: Boolean,
        activeStudyMode: String
    ) {
        context.neoDataStore.edit { prefs ->
            prefs[autoRoutingKey] = autoModelRouting
            prefs[manualModelKey] = manualModelId
            prefs[memoryEnabledKey] = memoryEnabled
            prefs[studyModeKey] = activeStudyMode
        }
    }
}
