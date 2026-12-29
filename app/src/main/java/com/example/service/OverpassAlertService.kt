package com.example.service

import com.example.model.AlertPoint
import com.example.model.AlertSource
import com.example.model.AlertType
import com.example.model.ApplicableVehicles
import com.example.model.GeoCoordinate
import com.example.viewmodel.TrafficAlertViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.io.IOException
import java.util.Locale
import java.util.concurrent.TimeUnit

/**
 * Fetches live OpenStreetMap road attributes & traffic signs around the vehicle via Overpass API:
 * - Speed cameras (highway=speed_camera)
 * - Traffic signals (highway=traffic_signals)
 * - Mapped QCVN / OSM traffic_sign nodes (R.420/R.421 residential, P.130/P.131 no-stop/no-park, etc.)
 * - One-way roads (oneway=yes)
 * - No-stopping / no-parking road segments
 * - Prohibition ways (motorcar=no, motorcycle=no, hgv=no, motor_vehicle=no)
 */
class OverpassAlertService {

    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .build()

    private var cachedCenter: GeoCoordinate? = null
    private var cachedAtMs: Long = 0L
    private var cachedPoints: List<AlertPoint> = emptyList()

    suspend fun fetchNearbySignalsAndCameras(
        center: GeoCoordinate,
        radiusMeters: Int = 1800,
        forceRefresh: Boolean = false
    ): Result<List<AlertPoint>> = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        val prevCenter = cachedCenter
        if (!forceRefresh &&
            prevCenter != null &&
            (now - cachedAtMs) < CACHE_TTL_MS &&
            TrafficAlertViewModel.distanceMeters(prevCenter, center) < CACHE_DISTANCE_METERS
        ) {
            return@withContext Result.success(cachedPoints)
        }

        runCatching {
            val wayRadius = radiusMeters.coerceAtMost(1400)
            val query = String.format(
                Locale.US,
                """
                [out:json][timeout:18];
                (
                  node["highway"="speed_camera"](around:%d,%.5f,%.5f);
                  node["enforcement"~"maxspeed|speed|traffic_signals|red_light"](around:%d,%.5f,%.5f);
                  node["highway"="traffic_signals"](around:%d,%.5f,%.5f);
                  node["traffic_sign"](around:%d,%.5f,%.5f);
                  way["highway"~"^(primary|secondary|tertiary|trunk|residential|unclassified)$"]["oneway"="yes"](around:%d,%.5f,%.5f);
                  way["highway"]["parking:both"="no"](around:%d,%.5f,%.5f);
                  way["highway"]["parking:lane:both"~"no_stopping|no_parking"](around:%d,%.5f,%.5f);
                  way["highway"]["overtaking"="no"](around:%d,%.5f,%.5f);
                  way["highway"]["motorcar"="no"](around:%d,%.5f,%.5f);
                  way["highway"]["motorcycle"="no"](around:%d,%.5f,%.5f);
                  way["highway"]["hgv"="no"](around:%d,%.5f,%.5f);
                  way["highway"]["motor_vehicle"="no"](around:%d,%.5f,%.5f);
                );
                out center 95;
                """.trimIndent(),
                radiusMeters, center.lat, center.lng,
                radiusMeters, center.lat, center.lng,
                radiusMeters, center.lat, center.lng,
                radiusMeters, center.lat, center.lng,
                wayRadius, center.lat, center.lng,
                wayRadius, center.lat, center.lng,
                wayRadius, center.lat, center.lng,
                wayRadius, center.lat, center.lng,
                wayRadius, center.lat, center.lng,
                wayRadius, center.lat, center.lng,
                wayRadius, center.lat, center.lng,
                wayRadius, center.lat, center.lng
            )

            val requestBody = "data=$query"
                .toRequestBody("application/x-www-form-urlencoded; charset=utf-8".toMediaType())

            val request = Request.Builder()
                .url("https://overpass-api.de/api/interpreter")
                .header("User-Agent", "MapChiDuongCanhBaoAndroid/2.2 (OpenStreetMap Overpass Client)")
                .post(requestBody)
                .build()

            val body = client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    throw IOException("Overpass HTTP ${response.code}")
                }
                response.body?.string() ?: throw IOException("Empty Overpass response")
            }

            val root = JSONObject(body)
            val elements = root.optJSONArray("elements") ?: return@runCatching emptyList()
            val results = mutableListOf<AlertPoint>()

            for (i in 0 until elements.length()) {
                val el = elements.optJSONObject(i) ?: continue
                val id = el.optLong("id", i.toLong())
                val elType = el.optString("type", "node")

                val centerObj = el.optJSONObject("center")
                val lat = if (el.has("lat")) el.optDouble("lat", Double.NaN) else centerObj?.optDouble("lat", Double.NaN) ?: Double.NaN
                val lng = if (el.has("lon")) el.optDouble("lon", Double.NaN) else centerObj?.optDouble("lon", Double.NaN) ?: Double.NaN
                if (lat.isNaN() || lng.isNaN()) continue

                val tags = el.optJSONObject("tags") ?: continue
                val mapped = mapOsmElementToAlert(id, elType, lat, lng, tags) ?: continue
                results.add(mapped)
            }

            // Spatial deduplication & balanced per-type capping so the map stays crisp & uncluttered
            val deduped = mutableListOf<AlertPoint>()
            val countByType = mutableMapOf<AlertType, Int>()
            for (candidate in results) {
                val typeCap = when (candidate.type) {
                    AlertType.ONE_WAY_ROAD -> 12
                    AlertType.TRAFFIC_LIGHT -> 20
                    else -> 16
                }
                if ((countByType[candidate.type] ?: 0) >= typeCap) continue

                val minSpacing = when (candidate.type) {
                    AlertType.ONE_WAY_ROAD,
                    AlertType.NO_STOPPING,
                    AlertType.NO_PARKING,
                    AlertType.NO_CAR,
                    AlertType.NO_MOTORBIKE,
                    AlertType.NO_TRUCK,
                    AlertType.ROAD_PROHIBITED -> 140f
                    else -> 55f
                }
                val tooClose = deduped.any { existing ->
                    existing.type == candidate.type &&
                        TrafficAlertViewModel.distanceMeters(existing.coordinate, candidate.coordinate) < minSpacing
                }
                if (!tooClose) {
                    deduped.add(candidate)
                    countByType[candidate.type] = (countByType[candidate.type] ?: 0) + 1
                }
            }

            cachedCenter = center
            cachedAtMs = now
            cachedPoints = deduped
            deduped
        }
    }

    private fun mapOsmElementToAlert(
        id: Long,
        elType: String,
        lat: Double,
        lng: Double,
        tags: JSONObject
    ): AlertPoint? {
        val highway = tags.optString("highway").orEmpty().lowercase(Locale.ROOT)
        val enforcement = tags.optString("enforcement").orEmpty().lowercase(Locale.ROOT)
        val trafficSign = tags.optString("traffic_sign").orEmpty().lowercase(Locale.ROOT)
        val osmName = tags.optString("name").orEmpty().trim()
        val oneway = tags.optString("oneway").orEmpty().lowercase(Locale.ROOT)
        val overtaking = tags.optString("overtaking").orEmpty().lowercase(Locale.ROOT)
        val parkingBoth = tags.optString("parking:both").orEmpty().lowercase(Locale.ROOT)
        val parkingLane = tags.optString("parking:lane:both").orEmpty().lowercase(Locale.ROOT)
        val motorcar = tags.optString("motorcar").orEmpty().lowercase(Locale.ROOT)
        val motorcycle = tags.optString("motorcycle").orEmpty().lowercase(Locale.ROOT)
        val hgv = tags.optString("hgv").orEmpty().lowercase(Locale.ROOT)
        val motorVehicle = tags.optString("motor_vehicle").orEmpty().lowercase(Locale.ROOT)
        val maxSpeedRaw = tags.optString("maxspeed").orEmpty()
            .filter { it.isDigit() }
            .toIntOrNull()
            ?.coerceIn(30, 120)

        val roadLabel = if (osmName.isNotEmpty()) "$osmName (OSM)" else "Dữ liệu OpenStreetMap (Overpass)"

        var alertType: AlertType? = null
        var applicable = ApplicableVehicles.ALL
        var defaultTitle = ""
        var radius = 200f

        when {
            highway == "speed_camera" || enforcement.contains("speed") -> {
                alertType = AlertType.SPEED_CAMERA
                defaultTitle = if (osmName.isNotEmpty()) osmName else "Camera phạt nguội tốc độ (OSM #$id)"
                radius = 340f
            }
            enforcement.contains("traffic_signals") || enforcement.contains("red_light") -> {
                alertType = AlertType.RED_LIGHT_CAMERA
                defaultTitle = if (osmName.isNotEmpty()) "Camera vượt đèn đỏ $osmName" else "Camera phạt nguội vượt đèn đỏ (OSM)"
                radius = 320f
            }
            highway == "traffic_signals" -> {
                alertType = AlertType.TRAFFIC_LIGHT
                defaultTitle = if (osmName.isNotEmpty()) "Đèn đỏ $osmName" else "Đèn tín hiệu giao thông (OSM)"
                radius = 180f
            }
            trafficSign.isNotEmpty() -> {
                val (parsedType, parsedVehicles) = parseTrafficSignTag(trafficSign)
                if (parsedType != null) {
                    alertType = parsedType
                    applicable = parsedVehicles
                    defaultTitle = if (osmName.isNotEmpty()) {
                        "${parsedType.defaultTitle} — $osmName"
                    } else {
                        "${parsedType.defaultTitle} (OSM)"
                    }
                    radius = 230f
                }
            }
            parkingLane.contains("no_stopping") || parkingBoth == "no" -> {
                alertType = AlertType.NO_STOPPING
                defaultTitle = if (osmName.isNotEmpty()) "Cấm dừng đỗ $osmName" else "Đoạn đường cấm dừng đỗ (OSM)"
                radius = 200f
            }
            parkingLane.contains("no_parking") -> {
                alertType = AlertType.NO_PARKING
                defaultTitle = if (osmName.isNotEmpty()) "Cấm đỗ xe $osmName" else "Đoạn đường cấm đỗ xe (OSM)"
                radius = 200f
            }
            overtaking == "no" -> {
                alertType = AlertType.NO_OVERTAKING
                defaultTitle = if (osmName.isNotEmpty()) "Cấm vượt $osmName" else "Đoạn đường cấm vượt (OSM)"
                radius = 230f
            }
            motorVehicle == "no" -> {
                alertType = AlertType.ROAD_PROHIBITED
                defaultTitle = if (osmName.isNotEmpty()) "Đường cấm xe cơ giới $osmName" else "Đường cấm xe cơ giới (OSM)"
                radius = 210f
            }
            motorcycle == "no" -> {
                alertType = AlertType.NO_MOTORBIKE
                applicable = ApplicableVehicles.MOTO
                defaultTitle = if (osmName.isNotEmpty()) "Cấm xe máy $osmName" else "Đoạn đường cấm xe máy (OSM)"
                radius = 220f
            }
            motorcar == "no" -> {
                alertType = AlertType.NO_CAR
                applicable = ApplicableVehicles.CAR
                defaultTitle = if (osmName.isNotEmpty()) "Cấm ô tô $osmName" else "Đoạn đường cấm ô tô (OSM)"
                radius = 220f
            }
            hgv == "no" -> {
                alertType = AlertType.NO_TRUCK
                applicable = ApplicableVehicles.CAR
                defaultTitle = if (osmName.isNotEmpty()) "Cấm xe tải $osmName" else "Đoạn đường cấm xe tải (OSM)"
                radius = 220f
            }
            oneway == "yes" -> {
                alertType = AlertType.ONE_WAY_ROAD
                defaultTitle = if (osmName.isNotEmpty()) "Đường một chiều $osmName" else "Đường một chiều (OSM)"
                radius = 190f
            }
        }

        val resolvedType = alertType ?: return null
        val limit = maxSpeedRaw ?: when (resolvedType) {
            AlertType.SPEED_CAMERA, AlertType.RESIDENTIAL_ENTER, AlertType.ONE_WAY_ROAD -> 50
            AlertType.TRAFFIC_LIGHT, AlertType.NO_STOPPING, AlertType.NO_PARKING -> 40
            AlertType.ROAD_PROHIBITED, AlertType.NO_CAR -> 30
            else -> 50
        }

        return AlertPoint(
            id = "osm_${elType}_${resolvedType.name.lowercase(Locale.ROOT)}_$id",
            name = defaultTitle,
            roadName = roadLabel,
            lat = lat,
            lng = lng,
            type = resolvedType,
            speedLimitKmh = limit,
            speedLimitCar = limit,
            speedLimitMoto = limit.coerceAtMost(60),
            applicableVehicles = applicable,
            alertRadiusMeters = radius,
            source = AlertSource.OVERPASS_OSM
        )
    }

    private fun parseTrafficSignTag(raw: String): Pair<AlertType?, ApplicableVehicles> {
        return when {
            raw.contains("r.420") || raw.contains("city_limit") && !raw.contains("end") ->
                AlertType.RESIDENTIAL_ENTER to ApplicableVehicles.ALL
            raw.contains("r.421") || raw.contains("city_limit_end") ->
                AlertType.RESIDENTIAL_EXIT to ApplicableVehicles.ALL
            raw.contains("p.130") || raw.contains("no_stopping") ->
                AlertType.NO_STOPPING to ApplicableVehicles.ALL
            raw.contains("p.131") || raw.contains("no_parking") ->
                AlertType.NO_PARKING to ApplicableVehicles.ALL
            raw.contains("p.101") ->
                AlertType.ROAD_PROHIBITED to ApplicableVehicles.ALL
            raw.contains("p.102") || raw.contains("no_entry") ->
                AlertType.NO_ENTRY to ApplicableVehicles.ALL
            raw.contains("p.103") ->
                AlertType.NO_CAR to ApplicableVehicles.CAR
            raw.contains("p.104") ->
                AlertType.NO_MOTORBIKE to ApplicableVehicles.MOTO
            raw.contains("p.106") ->
                AlertType.NO_TRUCK to ApplicableVehicles.CAR
            raw.contains("i.407") || raw.contains("oneway") ->
                AlertType.ONE_WAY_ROAD to ApplicableVehicles.ALL
            raw.contains("w.204") || raw.contains("two_way") ->
                AlertType.TWO_WAY_ROAD to ApplicableVehicles.ALL
            raw.contains("p.123a") || raw.contains("no_left_turn") ->
                AlertType.NO_LEFT_TURN to ApplicableVehicles.ALL
            raw.contains("p.123b") || raw.contains("no_right_turn") ->
                AlertType.NO_RIGHT_TURN to ApplicableVehicles.ALL
            raw.contains("p.124") || raw.contains("no_u_turn") ->
                AlertType.NO_UTURN to ApplicableVehicles.ALL
            raw.contains("p.125") || raw.contains("no_overtaking") ->
                AlertType.NO_OVERTAKING to ApplicableVehicles.ALL
            raw.contains("p.127") || raw.contains("maxspeed") ->
                AlertType.SPEED_ZONE to ApplicableVehicles.ALL
            else -> null to ApplicableVehicles.ALL
        }
    }

    companion object {
        private const val CACHE_TTL_MS = 5 * 60 * 1000L
        private const val CACHE_DISTANCE_METERS = 400f
    }
}
