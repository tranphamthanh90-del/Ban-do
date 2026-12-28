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

enum class VehicleProfile(@StringRes val labelRes: Int) {
    MOTORBIKE(R.string.vehicle_motorbike),
    CAR(R.string.vehicle_car)
}

enum class ManeuverKind {
    DEPART,
    ARRIVE,
    TURN_LEFT,
    TURN_RIGHT,
    SLIGHT_LEFT,
    SLIGHT_RIGHT,
    SHARP_LEFT,
    SHARP_RIGHT,
    UTURN,
    STRAIGHT,
    ROUNDABOUT,
    MERGE
}

enum class NavigationPhase {
    IDLE,
    ROUTE_PREVIEW,
    NAVIGATING,
    ARRIVED
}

data class GeoCoordinate(
    val lat: Double,
    val lng: Double
)

data class PlaceSuggestion(
    val id: String,
    val title: String,
    val subtitle: String,
    val coordinate: GeoCoordinate
)

data class NavigationStep(
    val index: Int,
    val kind: ManeuverKind,
    val roadName: String,
    val exitNumber: Int? = null,
    val distanceMeters: Double,
    val durationSeconds: Double,
    val maneuverLocation: GeoCoordinate,
    val bearingAfterDegrees: Float? = null
)

data class NavigationRoute(
    val destinationName: String,
    val destination: GeoCoordinate,
    val vehicleProfile: VehicleProfile,
    val polylinePoints: List<GeoCoordinate>,
    val steps: List<NavigationStep>,
    val totalDistanceMeters: Double,
    val totalDurationSeconds: Double,
    val corridorAlertIds: Set<String> = emptySet()
)

data class ActiveTurnInstruction(
    val currentStep: NavigationStep,
    val nextStep: NavigationStep?,
    val distanceToManeuverMeters: Int,
    val remainingDistanceMeters: Double,
    val remainingDurationSeconds: Double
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
    val effectiveRadiusMeters: Float,
    val isOnRouteCorridor: Boolean = false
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

data class CameraBoundsTarget(
    val points: List<GeoCoordinate>,
    val requestId: Long = System.nanoTime()
)

data class VoiceAnnouncement(
    val key: String,
    val message: String,
    val priority: Int = 1,
    val timestampMs: Long = System.currentTimeMillis()
)
