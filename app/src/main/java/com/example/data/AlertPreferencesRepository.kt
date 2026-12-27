package com.example.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.model.AlertPreferences
import com.example.model.AlertType
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.alertDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "map_canh_bao_prefs"
)

class AlertPreferencesRepository(private val context: Context) {

    private object Keys {
        val VOICE_ENABLED = booleanPreferencesKey("voice_alerts_enabled")
        val AUTO_PIP_ENABLED = booleanPreferencesKey("auto_pip_enabled")
        val DARK_MAP_ENABLED = booleanPreferencesKey("dark_map_enabled")
        val RADIUS_MULTIPLIER = floatPreferencesKey("radius_multiplier")
        val ENABLED_TYPES = stringSetPreferencesKey("enabled_alert_types")
    }

    val preferencesFlow: Flow<AlertPreferences> = context.alertDataStore.data.map { prefs ->
        val rawTypes = prefs[Keys.ENABLED_TYPES]
        val parsedTypes = if (rawTypes == null) {
            AlertType.entries.toSet()
        } else {
            rawTypes.mapNotNull { name ->
                AlertType.entries.firstOrNull { it.name == name }
            }.toSet()
        }

        AlertPreferences(
            voiceAlertsEnabled = prefs[Keys.VOICE_ENABLED] ?: true,
            autoPipEnabled = prefs[Keys.AUTO_PIP_ENABLED] ?: true,
            darkMapEnabled = prefs[Keys.DARK_MAP_ENABLED] ?: true,
            radiusMultiplier = (prefs[Keys.RADIUS_MULTIPLIER] ?: 1.0f).coerceIn(0.8f, 1.5f),
            enabledTypes = parsedTypes
        )
    }

    suspend fun setVoiceAlertsEnabled(enabled: Boolean) {
        context.alertDataStore.edit { it[Keys.VOICE_ENABLED] = enabled }
    }

    suspend fun setAutoPipEnabled(enabled: Boolean) {
        context.alertDataStore.edit { it[Keys.AUTO_PIP_ENABLED] = enabled }
    }

    suspend fun setDarkMapEnabled(enabled: Boolean) {
        context.alertDataStore.edit { it[Keys.DARK_MAP_ENABLED] = enabled }
    }

    suspend fun setRadiusMultiplier(multiplier: Float) {
        context.alertDataStore.edit {
            it[Keys.RADIUS_MULTIPLIER] = multiplier.coerceIn(0.8f, 1.5f)
        }
    }

    suspend fun toggleAlertType(type: AlertType) {
        context.alertDataStore.edit { prefs ->
            val current = prefs[Keys.ENABLED_TYPES]
                ?.mapNotNull { name -> AlertType.entries.firstOrNull { it.name == name } }
                ?.toMutableSet()
                ?: AlertType.entries.toMutableSet()

            if (current.contains(type)) {
                current.remove(type)
            } else {
                current.add(type)
            }
            prefs[Keys.ENABLED_TYPES] = current.map { it.name }.toSet()
        }
    }
}
