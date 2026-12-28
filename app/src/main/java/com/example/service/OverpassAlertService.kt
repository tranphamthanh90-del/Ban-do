package com.example.service

import com.example.model.AlertPoint
import com.example.model.AlertSource
import com.example.model.AlertType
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
 * Fetches real traffic signals (highway=traffic_signals) and speed cameras
 * (highway=speed_camera) directly from OpenStreetMap via the free Overpass API,
 * with spatial & time caching to prevent redundant requests.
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
            val query = String.format(
                Locale.US,
                """
                [out:json][timeout:15];
                (
                  node["highway"="speed_camera"](around:%d,%.5f,%.5f);
                  node["highway"="traffic_signals"](around:%d,%.5f,%.5f);
                );
                out body 60;
                """.trimIndent(),
                radiusMeters, center.lat, center.lng,
                radiusMeters, center.lat, center.lng
            )

            val requestBody = "data=$query"
                .toRequestBody("application/x-www-form-urlencoded; charset=utf-8".toMediaType())

            val request = Request.Builder()
                .url("https://overpass-api.de/api/interpreter")
                .header("User-Agent", "MapCanhBaoAndroid/2.0 (OpenStreetMap Overpass Client)")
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
                val lat = el.optDouble("lat", Double.NaN)
                val lng = el.optDouble("lon", Double.NaN)
                if (lat.isNaN() || lng.isNaN()) continue

                val tags = el.optJSONObject("tags")
                val highway = tags?.optString("highway").orEmpty()
                val osmName = tags?.optString("name").orEmpty().trim()
                val maxSpeedRaw = tags?.optString("maxspeed").orEmpty()
                    .filter { it.isDigit() }
                    .toIntOrNull()

                val isCamera = highway == "speed_camera"
                val type = if (isCamera) AlertType.SPEED_CAMERA else AlertType.TRAFFIC_LIGHT
                val title = when {
                    osmName.isNotEmpty() -> osmName
                    isCamera -> "Camera tốc độ (OSM #$id)"
                    else -> "Đèn tín hiệu giao thông (OSM)"
                }

                results.add(
                    AlertPoint(
                        id = "osm_${highway}_$id",
                        name = title,
                        roadName = "Dữ liệu OpenStreetMap (Overpass)",
                        lat = lat,
                        lng = lng,
                        type = type,
                        speedLimitKmh = maxSpeedRaw?.coerceIn(30, 120) ?: if (isCamera) 50 else 40,
                        alertRadiusMeters = if (isCamera) 320f else 180f,
                        source = AlertSource.OVERPASS_OSM
                    )
                )
            }

            // De-duplicate traffic lights very close to each other (< 55m at same intersection)
            val deduped = mutableListOf<AlertPoint>()
            for (candidate in results) {
                val tooClose = deduped.any { existing ->
                    existing.type == candidate.type &&
                        TrafficAlertViewModel.distanceMeters(existing.coordinate, candidate.coordinate) < 55f
                }
                if (!tooClose) deduped.add(candidate)
            }

            cachedCenter = center
            cachedAtMs = now
            cachedPoints = deduped
            deduped
        }
    }

    companion object {
        private const val CACHE_TTL_MS = 5 * 60 * 1000L
        private const val CACHE_DISTANCE_METERS = 400f
    }
}
