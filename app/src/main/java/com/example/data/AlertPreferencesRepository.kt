package com.example.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.model.AlertFilterGroup
import com.example.model.AlertPoint
import com.example.model.AlertPreferences
import com.example.model.AlertSource
import com.example.model.AlertType
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import org.json.JSONArray
import org.json.JSONObject

private val Context.alertDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "map_canh_bao_prefs"
)

class AlertPreferencesRepository(private val context: Context) {

    private object Keys {
        val VOICE_ENABLED = booleanPreferencesKey("voice_alerts_enabled")
        val BEEP_ENABLED = booleanPreferencesKey("beep_alerts_enabled")
        val AUTO_PIP_ENABLED = booleanPreferencesKey("auto_pip_enabled")
        val DARK_MAP_ENABLED = booleanPreferencesKey("dark_map_enabled")
        val OVERPASS_SCAN_ENABLED = booleanPreferencesKey("overpass_scan_enabled")
        val RADIUS_MULTIPLIER = floatPreferencesKey("radius_multiplier")
        val ENABLED_GROUPS = stringSetPreferencesKey("enabled_alert_groups")
        val CUSTOM_POINTS_JSON = stringPreferencesKey("custom_alert_points_json")
    }

    val preferencesFlow: Flow<AlertPreferences> = context.alertDataStore.data.map { prefs ->
        val rawGroups = prefs[Keys.ENABLED_GROUPS]
        val parsedGroups = if (rawGroups == null) {
            AlertFilterGroup.entries.toSet()
        } else {
            rawGroups.mapNotNull { name ->
                AlertFilterGroup.entries.firstOrNull { it.name == name }
            }.toSet()
        }

        AlertPreferences(
            voiceAlertsEnabled = prefs[Keys.VOICE_ENABLED] ?: true,
            beepAlertsEnabled = prefs[Keys.BEEP_ENABLED] ?: true,
            autoPipEnabled = prefs[Keys.AUTO_PIP_ENABLED] ?: true,
            darkMapEnabled = prefs[Keys.DARK_MAP_ENABLED] ?: true,
            overpassScanEnabled = prefs[Keys.OVERPASS_SCAN_ENABLED] ?: false,
            radiusMultiplier = (prefs[Keys.RADIUS_MULTIPLIER] ?: 1.0f).coerceIn(0.8f, 1.5f),
            enabledGroups = parsedGroups
        )
    }

    val customPointsFlow: Flow<List<AlertPoint>> = context.alertDataStore.data.map { prefs ->
        val json = prefs[Keys.CUSTOM_POINTS_JSON].orEmpty()
        parseCustomPointsJson(json)
    }

    suspend fun setVoiceAlertsEnabled(enabled: Boolean) {
        context.alertDataStore.edit { it[Keys.VOICE_ENABLED] = enabled }
    }

    suspend fun setBeepAlertsEnabled(enabled: Boolean) {
        context.alertDataStore.edit { it[Keys.BEEP_ENABLED] = enabled }
    }

    suspend fun setAutoPipEnabled(enabled: Boolean) {
        context.alertDataStore.edit { it[Keys.AUTO_PIP_ENABLED] = enabled }
    }

    suspend fun setDarkMapEnabled(enabled: Boolean) {
        context.alertDataStore.edit { it[Keys.DARK_MAP_ENABLED] = enabled }
    }

    suspend fun setOverpassScanEnabled(enabled: Boolean) {
        context.alertDataStore.edit { it[Keys.OVERPASS_SCAN_ENABLED] = enabled }
    }

    suspend fun setRadiusMultiplier(multiplier: Float) {
        context.alertDataStore.edit {
            it[Keys.RADIUS_MULTIPLIER] = multiplier.coerceIn(0.8f, 1.5f)
        }
    }

    suspend fun toggleAlertGroup(group: AlertFilterGroup) {
        context.alertDataStore.edit { prefs ->
            val current = prefs[Keys.ENABLED_GROUPS]
                ?.mapNotNull { name -> AlertFilterGroup.entries.firstOrNull { it.name == name } }
                ?.toMutableSet()
                ?: AlertFilterGroup.entries.toMutableSet()

            if (current.contains(group)) {
                current.remove(group)
            } else {
                current.add(group)
            }
            prefs[Keys.ENABLED_GROUPS] = current.map { it.name }.toSet()
        }
    }

    suspend fun saveCustomPoints(points: List<AlertPoint>) {
        val serialized = serializeCustomPointsJson(points)
        context.alertDataStore.edit { it[Keys.CUSTOM_POINTS_JSON] = serialized }
    }

    companion object {
        fun serializeCustomPointsJson(points: List<AlertPoint>): String {
            val array = JSONArray()
            points.forEach { p ->
                val obj = JSONObject()
                obj.put("id", p.id)
                obj.put("name", p.name)
                obj.put("roadName", p.roadName)
                obj.put("lat", p.lat)
                obj.put("lng", p.lng)
                obj.put("type", p.type.name)
                obj.put("speedLimitKmh", p.speedLimitKmh)
                obj.put("alertRadiusMeters", p.alertRadiusMeters.toDouble())
                array.put(obj)
            }
            return array.toString(2)
        }

        fun parseCustomPointsJson(rawJson: String): List<AlertPoint> {
            val trimmed = rawJson.trim()
            if (trimmed.isEmpty()) return emptyList()
            return runCatching {
                val array = JSONArray(trimmed)
                val list = mutableListOf<AlertPoint>()
                for (i in 0 until array.length()) {
                    val obj = array.optJSONObject(i) ?: continue
                    val lat = obj.optDouble("lat", Double.NaN)
                    val lng = obj.optDouble("lng", Double.NaN)
                    if (lat.isNaN() || lng.isNaN()) continue
                    val typeName = obj.optString("type", AlertType.SPEED_CAMERA.name)
                    val type = AlertType.entries.firstOrNull { it.name == typeName }
                        ?: AlertType.SPEED_CAMERA
                    val id = obj.optString("id").ifBlank { "user_${System.nanoTime()}_$i" }
                    val name = obj.optString("name").ifBlank { type.defaultTitle }
                    val roadName = obj.optString("roadName").ifBlank { "Điểm báo cáo cá nhân" }
                    val limit = obj.optInt("speedLimitKmh", 50).coerceIn(20, 120)
                    val radius = obj.optDouble("alertRadiusMeters", 300.0).toFloat().coerceIn(100f, 800f)

                    list.add(
                        AlertPoint(
                            id = id,
                            name = name,
                            roadName = roadName,
                            lat = lat,
                            lng = lng,
                            type = type,
                            speedLimitKmh = limit,
                            alertRadiusMeters = radius,
                            source = AlertSource.USER_CUSTOM
                        )
                    )
                }
                list
            }.getOrDefault(emptyList())
        }
    }
}
