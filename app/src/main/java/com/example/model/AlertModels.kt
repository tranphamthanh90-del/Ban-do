package com.example.model

import androidx.annotation.StringRes
import com.example.R

enum class AlertType(
    @StringRes val titleRes: Int,
    val defaultTitle: String
) {
    SPEED_CAMERA(
        titleRes = R.string.alert_type_speed_camera,
        defaultTitle = "Camera phạt nguội"
    ),
    NO_STOPPING(
        titleRes = R.string.alert_type_no_stopping,
        defaultTitle = "Khu vực cấm dừng, cấm đỗ"
    ),
    SPEED_ZONE(
        titleRes = R.string.alert_type_speed_zone,
        defaultTitle = "Biển giới hạn tốc độ"
    )
}

data class GeoCoordinate(
    val lat: Double,
    val lng: Double
)

data class AlertPoint(
    val id: String,
    val name: String,
    val roadName: String,
    val lat: Double,
    val lng: Double,
    val type: AlertType,
    val speedLimitKmh: Int = 60,
    val alertRadiusMeters: Float = 300f
) {
    val coordinate: GeoCoordinate
        get() = GeoCoordinate(lat, lng)
}

data class ActiveAlert(
    val point: AlertPoint,
    val distanceMeters: Int,
    val effectiveRadiusMeters: Float
) {
    val proximityFraction: Float
        get() = (1f - (distanceMeters / effectiveRadiusMeters)).coerceIn(0f, 1f)
}

data class DrivingTelemetry(
    val coordinate: GeoCoordinate = GeoCoordinate(10.8015, 106.6524),
    val speedKmh: Int = 0,
    val bearing: Float = 45f,
    val hasGpsFix: Boolean = false,
    val isSimulated: Boolean = false
)

data class RouteOverlayState(
    val waypoints: List<GeoCoordinate> = emptyList(),
    val totalDistanceKm: Double = 0.0,
    val alertsOnRoute: Int = 0,
    val isVisible: Boolean = false
)

data class AlertPreferences(
    val voiceAlertsEnabled: Boolean = true,
    val autoPipEnabled: Boolean = true,
    val darkMapEnabled: Boolean = true,
    val radiusMultiplier: Float = 1.0f,
    val enabledTypes: Set<AlertType> = AlertType.entries.toSet()
)

data class CameraFocusTarget(
    val coordinate: GeoCoordinate,
    val zoom: Float = 16.8f,
    val bearing: Float = 0f,
    val requestId: Long = System.nanoTime()
)

data class VoiceAnnouncement(
    val key: String,
    val message: String,
    val timestampMs: Long = System.currentTimeMillis()
)
