package com.example.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.model.AlertFilterGroup
import com.example.model.AlertPoint
import com.example.model.AlertPreferences
import com.example.model.AlertSource
import com.example.model.AlertType
import com.example.model.ApplicableVehicles
import com.example.model.MapCameraView
import com.example.model.MapDataSource
import com.example.model.MapOrientationMode
import com.example.model.MapThemeStyle
import com.example.model.RoadEnvironment
import com.example.model.SignMarkerSize
import com.example.model.VehicleProfile
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import org.json.JSONArray
import org.json.JSONObject

private val Context.alertDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "map_canh_bao_prefs"
)

class AlertPreferencesRepository(private val context: Context) {

    private object Keys {
        val VEHICLE_PROFILE = stringPreferencesKey("vehicle_profile")
        val ROAD_ENVIRONMENT = stringPreferencesKey("default_road_environment")
        val OVERSPEED_TOLERANCE = intPreferencesKey("overspeed_tolerance_kmh")
        val VOICE_ENABLED = booleanPreferencesKey("voice_alerts_enabled")
        val BEEP_ENABLED = booleanPreferencesKey("beep_alerts_enabled")
        val AUTO_PIP_ENABLED = booleanPreferencesKey("auto_pip_enabled")
        val OVERPASS_SCAN_ENABLED = booleanPreferencesKey("overpass_scan_enabled")
        val RADIUS_MULTIPLIER = floatPreferencesKey("radius_multiplier")
        val ENABLED_GROUPS = stringSetPreferencesKey("enabled_alert_groups")
        val CUSTOM_POINTS_JSON = stringPreferencesKey("custom_alert_points_json")
        // Map Settings (Ver 2.1)
        val MAP_DATA_SOURCE = stringPreferencesKey("map_data_source")
        val MAP_THEME_STYLE = stringPreferencesKey("map_theme_style")
        val MAP_CAMERA_VIEW = stringPreferencesKey("map_camera_view")
        val DEFAULT_ORIENTATION_MODE = stringPreferencesKey("default_orientation_mode")
        val AUTO_ZOOM_BY_SPEED = booleanPreferencesKey("auto_zoom_by_speed")
        val LOCK_MAP_ZOOM = booleanPreferencesKey("lock_map_zoom")
        val SPEEDOMETER_SCALE = floatPreferencesKey("speedometer_scale")
        val SIGN_MARKER_SIZE = stringPreferencesKey("sign_marker_size")
        val AUTO_DECLUTTER_LOW_ZOOM = booleanPreferencesKey("auto_declutter_low_zoom")
        val SHOW_COMPASS_BEAM = booleanPreferencesKey("show_compass_beam")
        val SHOW_3D_BUILDINGS = booleanPreferencesKey("show_3d_buildings_layer")
        val KEEP_SCREEN_ON = booleanPreferencesKey("keep_screen_on")
        // Legacy fallback key
        val LEGACY_DARK_MAP = booleanPreferencesKey("dark_map_enabled")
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

        val vehicle = VehicleProfile.entries.firstOrNull { it.name == prefs[Keys.VEHICLE_PROFILE] }
            ?: VehicleProfile.MOTORBIKE
        val roadEnv = RoadEnvironment.entries.firstOrNull { it.name == prefs[Keys.ROAD_ENVIRONMENT] }
            ?: RoadEnvironment.URBAN_TWO_WAY
        val tolerance = (prefs[Keys.OVERSPEED_TOLERANCE] ?: 0).let {
            if (it in AlertPointsRepository.overspeedToleranceOptions) it else 0
        }

        val mapDataSource = MapDataSource.entries.firstOrNull {
            it.name == prefs[Keys.MAP_DATA_SOURCE]
        } ?: MapDataSource.OSM_GOOGLE_HYBRID
        val mapStyle = MapThemeStyle.entries.firstOrNull { it.name == prefs[Keys.MAP_THEME_STYLE] }
            ?: if (prefs[Keys.LEGACY_DARK_MAP] == false) MapThemeStyle.LIGHT else MapThemeStyle.DARK
        val cameraView = MapCameraView.entries.firstOrNull { it.name == prefs[Keys.MAP_CAMERA_VIEW] }
            ?: MapCameraView.VIEW_3D
        val defaultOrientation = MapOrientationMode.entries.firstOrNull {
            it.name == prefs[Keys.DEFAULT_ORIENTATION_MODE]
        } ?: MapOrientationMode.HEADING_UP
        val signSize = SignMarkerSize.entries.firstOrNull { it.name == prefs[Keys.SIGN_MARKER_SIZE] }
            ?: SignMarkerSize.MEDIUM

        AlertPreferences(
            vehicleProfile = vehicle,
            defaultRoadEnvironment = roadEnv,
            overspeedToleranceKmh = tolerance,
            voiceAlertsEnabled = prefs[Keys.VOICE_ENABLED] ?: true,
            beepAlertsEnabled = prefs[Keys.BEEP_ENABLED] ?: true,
            autoPipEnabled = prefs[Keys.AUTO_PIP_ENABLED] ?: true,
            overpassScanEnabled = prefs[Keys.OVERPASS_SCAN_ENABLED] ?: false,
            radiusMultiplier = (prefs[Keys.RADIUS_MULTIPLIER] ?: 1.0f).coerceIn(0.8f, 1.5f),
            enabledGroups = parsedGroups,
            mapDataSource = mapDataSource,
            mapThemeStyle = mapStyle,
            mapCameraView = cameraView,
            defaultOrientationMode = defaultOrientation,
            autoZoomBySpeed = prefs[Keys.AUTO_ZOOM_BY_SPEED] ?: true,
            lockMapZoom = prefs[Keys.LOCK_MAP_ZOOM] ?: false,
            speedometerScale = (prefs[Keys.SPEEDOMETER_SCALE] ?: 1.0f).coerceIn(0.70f, 1.45f),
            signMarkerSize = signSize,
            autoDeclutterLowZoom = prefs[Keys.AUTO_DECLUTTER_LOW_ZOOM] ?: true,
            showCompassBeam = prefs[Keys.SHOW_COMPASS_BEAM] ?: true,
            show3dBuildingsLayer = prefs[Keys.SHOW_3D_BUILDINGS] ?: false,
            keepScreenOn = prefs[Keys.KEEP_SCREEN_ON] ?: true
        )
    }

    val customPointsFlow: Flow<List<AlertPoint>> = context.alertDataStore.data.map { prefs ->
        val json = prefs[Keys.CUSTOM_POINTS_JSON].orEmpty()
        parseCustomPointsJson(json)
    }

    suspend fun setVehicleProfile(profile: VehicleProfile) {
        context.alertDataStore.edit { it[Keys.VEHICLE_PROFILE] = profile.name }
    }

    suspend fun setRoadEnvironment(environment: RoadEnvironment) {
        context.alertDataStore.edit { it[Keys.ROAD_ENVIRONMENT] = environment.name }
    }

    suspend fun setOverspeedToleranceKmh(tolerance: Int) {
        context.alertDataStore.edit { it[Keys.OVERSPEED_TOLERANCE] = tolerance.coerceIn(0, 10) }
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

    suspend fun setOverpassScanEnabled(enabled: Boolean) {
        context.alertDataStore.edit { it[Keys.OVERPASS_SCAN_ENABLED] = enabled }
    }

    suspend fun setRadiusMultiplier(multiplier: Float) {
        context.alertDataStore.edit {
            it[Keys.RADIUS_MULTIPLIER] = multiplier.coerceIn(0.8f, 1.5f)
        }
    }

    suspend fun setMapDataSource(source: MapDataSource) {
        context.alertDataStore.edit { it[Keys.MAP_DATA_SOURCE] = source.name }
    }

    suspend fun setMapThemeStyle(style: MapThemeStyle) {
        context.alertDataStore.edit { it[Keys.MAP_THEME_STYLE] = style.name }
    }

    suspend fun setMapCameraView(view: MapCameraView) {
        context.alertDataStore.edit { it[Keys.MAP_CAMERA_VIEW] = view.name }
    }

    suspend fun setDefaultOrientationMode(mode: MapOrientationMode) {
        context.alertDataStore.edit { it[Keys.DEFAULT_ORIENTATION_MODE] = mode.name }
    }

    suspend fun setAutoZoomBySpeed(enabled: Boolean) {
        context.alertDataStore.edit { it[Keys.AUTO_ZOOM_BY_SPEED] = enabled }
    }

    suspend fun setLockMapZoom(enabled: Boolean) {
        context.alertDataStore.edit { it[Keys.LOCK_MAP_ZOOM] = enabled }
    }

    suspend fun setSpeedometerScale(scale: Float) {
        context.alertDataStore.edit {
            it[Keys.SPEEDOMETER_SCALE] = scale.coerceIn(0.70f, 1.45f)
        }
    }

    suspend fun setSignMarkerSize(size: SignMarkerSize) {
        context.alertDataStore.edit { it[Keys.SIGN_MARKER_SIZE] = size.name }
    }

    suspend fun setAutoDeclutterLowZoom(enabled: Boolean) {
        context.alertDataStore.edit { it[Keys.AUTO_DECLUTTER_LOW_ZOOM] = enabled }
    }

    suspend fun setShowCompassBeam(enabled: Boolean) {
        context.alertDataStore.edit { it[Keys.SHOW_COMPASS_BEAM] = enabled }
    }

    suspend fun setShow3dBuildingsLayer(enabled: Boolean) {
        context.alertDataStore.edit { it[Keys.SHOW_3D_BUILDINGS] = enabled }
    }

    suspend fun setKeepScreenOn(enabled: Boolean) {
        context.alertDataStore.edit { it[Keys.KEEP_SCREEN_ON] = enabled }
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
                obj.put("speedLimitCar", p.speedLimitCar)
                obj.put("speedLimitMoto", p.speedLimitMoto)
                obj.put("applicableVehicles", p.applicableVehicles.serializedKey)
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
                    val carLimit = obj.optInt("speedLimitCar", limit).coerceIn(20, 120)
                    val motoLimit = obj.optInt("speedLimitMoto", limit.coerceAtMost(70)).coerceIn(20, 120)
                    val applicable = ApplicableVehicles.fromKey(obj.optString("applicableVehicles", "all"))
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
                            speedLimitCar = carLimit,
                            speedLimitMoto = motoLimit,
                            applicableVehicles = applicable,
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
