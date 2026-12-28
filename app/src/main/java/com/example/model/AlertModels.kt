package com.example.model

import androidx.annotation.StringRes
import com.example.R

/**
 * 5 filterable Vietnamese traffic alert groups for Settings & Sign Legend.
 */
enum class AlertFilterGroup(@StringRes val labelRes: Int) {
    CAMERA(R.string.group_camera),
    TRAFFIC_LIGHT(R.string.group_traffic_light),
    SPEED_RESIDENTIAL(R.string.group_speed_residential),
    PROHIBITION(R.string.group_prohibition),
    HAZARD_INFRA(R.string.group_hazard_infra)
}

/**
 * Which vehicle(s) an alert point applies to.
 */
enum class ApplicableVehicles(
    val serializedKey: String,
    @StringRes val labelRes: Int
) {
    ALL("all", R.string.applicable_all),
    CAR("car", R.string.applicable_car),
    MOTO("moto", R.string.applicable_moto);

    companion object {
        fun fromKey(key: String?): ApplicableVehicles = when (key?.lowercase()) {
            "car" -> CAR
            "moto" -> MOTO
            else -> ALL
        }
    }
}

/**
 * Default Vietnamese road speed baseline per Thông tư 38/2024/TT-BGTVT
 * when the vehicle is outside a specific speed-sign zone.
 */
enum class RoadEnvironment(
    @StringRes val labelRes: Int,
    val defaultCarKmh: Int,
    val defaultMotoKmh: Int
) {
    URBAN_TWO_WAY(R.string.road_env_urban_two_way, defaultCarKmh = 50, defaultMotoKmh = 50),
    URBAN_DUAL(R.string.road_env_urban_dual, defaultCarKmh = 60, defaultMotoKmh = 60),
    RURAL_TWO_WAY(R.string.road_env_rural_two_way, defaultCarKmh = 80, defaultMotoKmh = 60),
    RURAL_DUAL(R.string.road_env_rural_dual, defaultCarKmh = 90, defaultMotoKmh = 70);

    fun defaultSpeedFor(profile: VehicleProfile): Int = when (profile) {
        VehicleProfile.CAR -> defaultCarKmh
        VehicleProfile.MOTORBIKE -> defaultMotoKmh
    }
}

/**
 * Map visual style preference (Light / Dark / Auto by time 18:00–06:00).
 */
enum class MapThemeStyle(@StringRes val labelRes: Int) {
    LIGHT(R.string.map_style_light),
    DARK(R.string.map_style_dark),
    AUTO_BY_TIME(R.string.map_style_auto)
}

/**
 * Driving camera perspective preference.
 */
enum class MapCameraView(@StringRes val labelRes: Int) {
    VIEW_3D(R.string.map_view_3d),
    VIEW_2D(R.string.map_view_2d)
}

/**
 * Selectable map tile + data fusion source (OpenStreetMap + Google).
 */
enum class MapDataSource(@StringRes val labelRes: Int) {
    OSM_GOOGLE_HYBRID(R.string.map_source_osm_google),
    GOOGLE_SATELLITE_OSM(R.string.map_source_google_satellite),
    OSM_STANDARD(R.string.map_source_osm_only)
}

/**
 * Map QCVN 41 sign marker scale preference.
 */
enum class SignMarkerSize(
    @StringRes val labelRes: Int,
    val scaleFactor: Float
) {
    SMALL(R.string.sign_size_small, 0.82f),
    MEDIUM(R.string.sign_size_medium, 1.0f),
    LARGE(R.string.sign_size_large, 1.28f)
}

/**
 * Comprehensive QCVN 41 Vietnamese road sign & traffic alert taxonomy.
 */
enum class AlertType(
    val group: AlertFilterGroup,
    val qcvnCode: String,
    @StringRes val titleRes: Int,
    val defaultTitle: String,
    val descriptionVi: String,
    val isHighPriorityDanger: Boolean = false
) {
    // 1. Nhóm Camera & Phạt nguội
    SPEED_CAMERA(
        group = AlertFilterGroup.CAMERA,
        qcvnCode = "CAM-TĐ",
        titleRes = R.string.alert_type_speed_camera,
        defaultTitle = "Camera phạt nguội tốc độ",
        descriptionVi = "Camera tự động ghi hình xe chạy quá tốc độ cho phép",
        isHighPriorityDanger = true
    ),
    RED_LIGHT_CAMERA(
        group = AlertFilterGroup.CAMERA,
        qcvnCode = "CAM-ĐĐ",
        titleRes = R.string.alert_type_red_light_camera,
        defaultTitle = "Camera phạt nguội vượt đèn đỏ",
        descriptionVi = "Camera giám sát hành vi vượt đèn tín hiệu tại ngã tư",
        isHighPriorityDanger = true
    ),
    LANE_CAMERA(
        group = AlertFilterGroup.CAMERA,
        qcvnCode = "CAM-LÀN",
        titleRes = R.string.alert_type_lane_camera,
        defaultTitle = "Camera phạt nguội lấn làn",
        descriptionVi = "Giám sát lỗi đi sai làn đường, lấn vạch liền",
        isHighPriorityDanger = true
    ),
    NO_STOP_CAMERA(
        group = AlertFilterGroup.CAMERA,
        qcvnCode = "CAM-ĐỖ",
        titleRes = R.string.alert_type_no_stop_camera,
        defaultTitle = "Camera phạt nguội cấm dừng đỗ",
        descriptionVi = "Camera ghi hình phương tiện dừng hoặc đỗ sai quy định",
        isHighPriorityDanger = true
    ),
    MOBILE_RADAR(
        group = AlertFilterGroup.CAMERA,
        qcvnCode = "RADAR",
        titleRes = R.string.alert_type_mobile_radar,
        defaultTitle = "Điểm thường bắn tốc độ lưu động",
        descriptionVi = "Khu vực CSGT thường xuyên kiểm tra tốc độ lưu động",
        isHighPriorityDanger = true
    ),

    // 2. Nhóm Tốc độ & Khu dân cư
    SPEED_ZONE(
        group = AlertFilterGroup.SPEED_RESIDENTIAL,
        qcvnCode = "P.127",
        titleRes = R.string.alert_type_speed_zone,
        defaultTitle = "Biển giới hạn tốc độ",
        descriptionVi = "Tốc độ tối đa cho phép (30–120 km/h) theo quy định P.127"
    ),
    END_RESTRICTIONS(
        group = AlertFilterGroup.SPEED_RESIDENTIAL,
        qcvnCode = "DP.134",
        titleRes = R.string.alert_type_end_restrictions,
        defaultTitle = "Hết hạn chế tốc độ / mọi lệnh cấm",
        descriptionVi = "Biển DP.134 / DP.135 báo hết hiệu lực giới hạn tốc độ trước đó"
    ),
    RESIDENTIAL_ENTER(
        group = AlertFilterGroup.SPEED_RESIDENTIAL,
        qcvnCode = "R.420",
        titleRes = R.string.alert_type_residential_enter,
        defaultTitle = "Vào khu đông dân cư",
        descriptionVi = "Biển R.420 — giảm tốc độ theo quy định nội đô (50–60 km/h)"
    ),
    RESIDENTIAL_EXIT(
        group = AlertFilterGroup.SPEED_RESIDENTIAL,
        qcvnCode = "R.421",
        titleRes = R.string.alert_type_residential_exit,
        defaultTitle = "Hết khu đông dân cư",
        descriptionVi = "Biển R.421 — kết thúc đoạn đường trong khu đông dân cư"
    ),

    // 3. Nhóm Biển Cấm & Hiệu lệnh quan trọng
    NO_STOPPING(
        group = AlertFilterGroup.PROHIBITION,
        qcvnCode = "P.130",
        titleRes = R.string.alert_type_no_stopping,
        defaultTitle = "Cấm dừng và cấm đỗ xe",
        descriptionVi = "Biển P.130 — cấm tất cả xe cơ giới dừng và đỗ"
    ),
    NO_PARKING(
        group = AlertFilterGroup.PROHIBITION,
        qcvnCode = "P.131a",
        titleRes = R.string.alert_type_no_parking,
        defaultTitle = "Cấm đỗ xe",
        descriptionVi = "Biển P.131a — cấm đỗ xe nhưng được dừng nhanh đúng quy định"
    ),
    NO_OVERTAKING(
        group = AlertFilterGroup.PROHIBITION,
        qcvnCode = "P.125",
        titleRes = R.string.alert_type_no_overtaking,
        defaultTitle = "Cấm vượt",
        descriptionVi = "Biển P.125 — cấm các xe cơ giới vượt nhau trên đoạn đường này"
    ),
    NO_LEFT_TURN(
        group = AlertFilterGroup.PROHIBITION,
        qcvnCode = "P.123a",
        titleRes = R.string.alert_type_no_left_turn,
        defaultTitle = "Cấm rẽ trái",
        descriptionVi = "Biển P.123a — cấm rẽ trái tại giao lộ phía trước"
    ),
    NO_RIGHT_TURN(
        group = AlertFilterGroup.PROHIBITION,
        qcvnCode = "P.123b",
        titleRes = R.string.alert_type_no_right_turn,
        defaultTitle = "Cấm rẽ phải",
        descriptionVi = "Biển P.123b — cấm rẽ phải tại giao lộ phía trước"
    ),
    NO_UTURN(
        group = AlertFilterGroup.PROHIBITION,
        qcvnCode = "P.124a",
        titleRes = R.string.alert_type_no_uturn,
        defaultTitle = "Cấm quay đầu xe",
        descriptionVi = "Biển P.124a — cấm các loại xe quay đầu theo kiểu chữ U"
    ),
    NO_ENTRY(
        group = AlertFilterGroup.PROHIBITION,
        qcvnCode = "P.102",
        titleRes = R.string.alert_type_no_entry,
        defaultTitle = "Cấm đi ngược chiều",
        descriptionVi = "Biển P.102 — đường một chiều, cấm đi vào theo hướng đặt biển"
    ),
    NO_VEHICLE_BY_HOUR(
        group = AlertFilterGroup.PROHIBITION,
        qcvnCode = "P.103",
        titleRes = R.string.alert_type_no_vehicle_hour,
        defaultTitle = "Cấm xe máy / ô tô theo giờ",
        descriptionVi = "Đường hạn chế xe máy hoặc ô tô vào khung giờ cao điểm"
    ),
    ROAD_PROHIBITED(
        group = AlertFilterGroup.PROHIBITION,
        qcvnCode = "P.101",
        titleRes = R.string.alert_type_road_prohibited,
        defaultTitle = "Đường cấm",
        descriptionVi = "Biển P.101 — cấm tất cả các loại phương tiện đi vào theo cả hai hướng",
        isHighPriorityDanger = true
    ),
    NO_CAR(
        group = AlertFilterGroup.PROHIBITION,
        qcvnCode = "P.103a",
        titleRes = R.string.alert_type_no_car,
        defaultTitle = "Cấm ô tô",
        descriptionVi = "Biển P.103a — cấm các loại xe cơ giới kể cả mô tô 3 bánh có thùng đi qua"
    ),
    NO_MOTORBIKE(
        group = AlertFilterGroup.PROHIBITION,
        qcvnCode = "P.104",
        titleRes = R.string.alert_type_no_motorbike,
        defaultTitle = "Cấm xe mô tô / xe máy",
        descriptionVi = "Biển P.104 — cấm tất cả các loại xe mô tô, xe gắn máy đi qua"
    ),
    NO_TRUCK(
        group = AlertFilterGroup.PROHIBITION,
        qcvnCode = "P.106a",
        titleRes = R.string.alert_type_no_truck,
        defaultTitle = "Cấm xe tải",
        descriptionVi = "Biển P.106a — cấm các loại xe ô tô tải có khối lượng chuyên chở lớn"
    ),
    ONE_WAY_ROAD(
        group = AlertFilterGroup.PROHIBITION,
        qcvnCode = "I.407a",
        titleRes = R.string.alert_type_one_way_road,
        defaultTitle = "Đường một chiều",
        descriptionVi = "Biển I.407a — chỉ dẫn đoạn đường đi một chiều, chú ý không quay đầu ngược chiều"
    ),
    TWO_WAY_ROAD(
        group = AlertFilterGroup.HAZARD_INFRA,
        qcvnCode = "W.204",
        titleRes = R.string.alert_type_two_way_road,
        defaultTitle = "Đường hai chiều",
        descriptionVi = "Biển W.204 — báo trước sắp đến đoạn đường hai chiều, chú ý xe đi ngược chiều"
    ),

    // 4. Nhóm Đèn đỏ, Nguy hiểm & Hạ tầng
    TRAFFIC_LIGHT(
        group = AlertFilterGroup.TRAFFIC_LIGHT,
        qcvnCode = "W.209",
        titleRes = R.string.alert_type_traffic_light,
        defaultTitle = "Nút giao có đèn tín hiệu",
        descriptionVi = "Biển W.209 — chú ý giảm tốc độ khi đến gần ngã tư đèn đỏ"
    ),
    DANGEROUS_INTERSECTION(
        group = AlertFilterGroup.HAZARD_INFRA,
        qcvnCode = "W.207",
        titleRes = R.string.alert_type_intersection,
        defaultTitle = "Giao lộ nguy hiểm",
        descriptionVi = "Biển W.207 — giao nhau với đường không ưu tiên, cần quan sát kỹ"
    ),
    SHARP_CURVE(
        group = AlertFilterGroup.HAZARD_INFRA,
        qcvnCode = "W.201",
        titleRes = R.string.alert_type_sharp_curve,
        defaultTitle = "Khúc cua gấp nguy hiểm",
        descriptionVi = "Biển W.201 — đường cong vòng nguy hiểm, giảm tốc độ"
    ),
    SCHOOL_ZONE(
        group = AlertFilterGroup.HAZARD_INFRA,
        qcvnCode = "W.225",
        titleRes = R.string.alert_type_school_zone,
        defaultTitle = "Khu vực trường học / trẻ em",
        descriptionVi = "Biển W.225 — chú ý học sinh băng qua đường"
    ),
    TOLL_BOT(
        group = AlertFilterGroup.HAZARD_INFRA,
        qcvnCode = "BOT",
        titleRes = R.string.alert_type_toll_bot,
        defaultTitle = "Trạm thu phí BOT",
        descriptionVi = "Trạm thu phí không dừng ETC phía trước, chú ý tốc độ vào làn"
    ),
    TUNNEL_OVERPASS(
        group = AlertFilterGroup.HAZARD_INFRA,
        qcvnCode = "HẦM",
        titleRes = R.string.alert_type_tunnel_overpass,
        defaultTitle = "Hầm chui / Cầu vượt",
        descriptionVi = "Chú ý bật đèn chiếu gần và giữ tốc độ ổn định qua hầm / cầu vượt"
    ),
    CONGESTION_FLOOD(
        group = AlertFilterGroup.HAZARD_INFRA,
        qcvnCode = "CẢNH BÁO",
        titleRes = R.string.alert_type_congestion_flood,
        defaultTitle = "Điểm hay ùn tắc / ngập nước",
        descriptionVi = "Khu vực thường xuyên đông xe giờ cao điểm hoặc ngập khi mưa lớn"
    )
}

enum class AlertSource {
    DEFAULT,
    OVERPASS_OSM,
    USER_CUSTOM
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
    val routeIndex: Int = 0,
    val summaryRoadName: String = "",
    val destinationName: String,
    val destination: GeoCoordinate,
    val vehicleProfile: VehicleProfile,
    val polylinePoints: List<GeoCoordinate>,
    val steps: List<NavigationStep>,
    val totalDistanceMeters: Double,
    val totalDurationSeconds: Double,
    val corridorAlertIds: Set<String> = emptySet(),
    val corridorCameraCount: Int = 0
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
    val speedLimitCar: Int = speedLimitKmh,
    val speedLimitMoto: Int = speedLimitKmh.coerceAtMost(60),
    val applicableVehicles: ApplicableVehicles = ApplicableVehicles.ALL,
    val alertRadiusMeters: Float = 300f,
    val source: AlertSource = AlertSource.DEFAULT
) {
    val coordinate: GeoCoordinate
        get() = GeoCoordinate(lat, lng)

    fun speedLimitFor(profile: VehicleProfile): Int = when (profile) {
        VehicleProfile.CAR -> speedLimitCar
        VehicleProfile.MOTORBIKE -> speedLimitMoto
    }

    fun appliesTo(profile: VehicleProfile): Boolean = when (applicableVehicles) {
        ApplicableVehicles.ALL -> true
        ApplicableVehicles.CAR -> profile == VehicleProfile.CAR
        ApplicableVehicles.MOTO -> profile == VehicleProfile.MOTORBIKE
    }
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
    // Alert & Vehicle Settings
    val vehicleProfile: VehicleProfile = VehicleProfile.MOTORBIKE,
    val defaultRoadEnvironment: RoadEnvironment = RoadEnvironment.URBAN_TWO_WAY,
    val overspeedToleranceKmh: Int = 0,
    val voiceAlertsEnabled: Boolean = true,
    val beepAlertsEnabled: Boolean = true,
    val autoPipEnabled: Boolean = true,
    val overpassScanEnabled: Boolean = false,
    val radiusMultiplier: Float = 1.0f,
    val enabledGroups: Set<AlertFilterGroup> = AlertFilterGroup.entries.toSet(),
    // Map Settings (Ver 2.1)
    val mapDataSource: MapDataSource = MapDataSource.OSM_GOOGLE_HYBRID,
    val mapThemeStyle: MapThemeStyle = MapThemeStyle.DARK,
    val mapCameraView: MapCameraView = MapCameraView.VIEW_3D,
    val defaultOrientationMode: MapOrientationMode = MapOrientationMode.HEADING_UP,
    val autoZoomBySpeed: Boolean = true,
    val lockMapZoom: Boolean = false,
    val speedometerScale: Float = 1.0f,
    val signMarkerSize: SignMarkerSize = SignMarkerSize.MEDIUM,
    val autoDeclutterLowZoom: Boolean = true,
    val showCompassBeam: Boolean = true,
    val show3dBuildingsLayer: Boolean = false,
    val keepScreenOn: Boolean = true
) {
    fun isDarkMapActive(hourOfDay: Int): Boolean = when (mapThemeStyle) {
        MapThemeStyle.DARK -> true
        MapThemeStyle.LIGHT -> false
        MapThemeStyle.AUTO_BY_TIME -> hourOfDay >= 18 || hourOfDay < 6
    }
}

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

data class MapZoomCommand(
    val delta: Double,
    val requestId: Long = System.nanoTime()
)

data class VoiceAnnouncement(
    val key: String,
    val message: String,
    val playDangerBeep: Boolean = false,
    val priority: Int = 1,
    val timestampMs: Long = System.currentTimeMillis()
)
