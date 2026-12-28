package com.example.service

import android.content.Context
import com.example.R
import com.example.model.CardinalDirection
import com.example.model.GeoCoordinate
import com.example.model.ManeuverKind
import com.example.model.NavigationRoute
import com.example.model.NavigationStep
import com.example.model.PlaceSuggestion
import com.example.model.VehicleProfile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.util.Locale
import java.util.concurrent.TimeUnit
import kotlin.math.roundToInt

class OsmNavigationService {

    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .writeTimeout(12, TimeUnit.SECONDS)
        .build()

    /**
     * Searches Vietnamese places using Photon API (fast autocomplete with Vietnam bbox & bias),
     * falling back automatically to Nominatim API if Photon returns empty or errors.
     */
    suspend fun searchPlaces(
        query: String,
        biasCenter: GeoCoordinate
    ): Result<List<PlaceSuggestion>> = withContext(Dispatchers.IO) {
        val trimmed = query.trim()
        if (trimmed.length < 2) return@withContext Result.success(emptyList())

        val photonResult = runCatching { searchWithPhoton(trimmed, biasCenter) }
        val photonItems = photonResult.getOrNull().orEmpty()
        if (photonItems.isNotEmpty()) {
            return@withContext Result.success(photonItems)
        }

        runCatching { searchWithNominatim(trimmed) }
    }

    private fun searchWithPhoton(
        query: String,
        biasCenter: GeoCoordinate
    ): List<PlaceSuggestion> {
        // Vietnam bounding box: minLon, minLat, maxLon, maxLat
        val url = "https://photon.komoot.io/api/".toHttpUrl().newBuilder()
            .addQueryParameter("q", query)
            .addQueryParameter("limit", "6")
            .addQueryParameter("bbox", "102.14,8.18,109.47,23.39")
            .addQueryParameter("lat", String.format(Locale.US, "%.5f", biasCenter.lat))
            .addQueryParameter("lon", String.format(Locale.US, "%.5f", biasCenter.lng))
            .build()

        val body = executeGet(url.toString())
        val root = JSONObject(body)
        val features = root.optJSONArray("features") ?: return emptyList()

        val results = mutableListOf<PlaceSuggestion>()
        for (i in 0 until features.length()) {
            val feature = features.optJSONObject(i) ?: continue
            val geometry = feature.optJSONObject("geometry") ?: continue
            val coords = geometry.optJSONArray("coordinates") ?: continue
            if (coords.length() < 2) continue

            val lng = coords.optDouble(0, Double.NaN)
            val lat = coords.optDouble(1, Double.NaN)
            if (lat.isNaN() || lng.isNaN()) continue

            val props = feature.optJSONObject("properties") ?: continue
            val name = props.optString("name").trim()
            val street = props.optString("street").trim()
            val houseNumber = props.optString("housenumber").trim()
            val district = props.optString("district").trim()
            val city = props.optString("city").trim().ifEmpty { props.optString("county").trim() }
            val state = props.optString("state").trim()

            val streetFull = listOf(houseNumber, street).filter { it.isNotEmpty() }.joinToString(" ")
            val title = name.ifEmpty { streetFull }.ifEmpty { district }.ifEmpty { city }
            if (title.isEmpty()) continue

            val subtitleParts = listOf(streetFull, district, city, state)
                .filter { it.isNotEmpty() && !it.equals(title, ignoreCase = true) }
                .distinct()
            val subtitle = subtitleParts.joinToString(", ").ifEmpty { "Việt Nam" }

            val id = "${props.optString("osm_id", i.toString())}_$lat,$lng"
            results.add(
                PlaceSuggestion(
                    id = id,
                    title = title,
                    subtitle = subtitle,
                    coordinate = GeoCoordinate(lat = lat, lng = lng)
                )
            )
        }
        return results
    }

    private fun searchWithNominatim(query: String): List<PlaceSuggestion> {
        val url = "https://nominatim.openstreetmap.org/search".toHttpUrl().newBuilder()
            .addQueryParameter("q", query)
            .addQueryParameter("format", "json")
            .addQueryParameter("addressdetails", "1")
            .addQueryParameter("countrycodes", "vn")
            .addQueryParameter("accept-language", "vi")
            .addQueryParameter("limit", "6")
            .build()

        val body = executeGet(url.toString())
        val array = JSONArray(body)
        val results = mutableListOf<PlaceSuggestion>()

        for (i in 0 until array.length()) {
            val item = array.optJSONObject(i) ?: continue
            val lat = item.optString("lat").toDoubleOrNull() ?: continue
            val lng = item.optString("lon").toDoubleOrNull() ?: continue
            val displayName = item.optString("display_name").trim()
            val parts = displayName.split(",").map { it.trim() }.filter { it.isNotEmpty() }
            val title = item.optString("name").trim().ifEmpty { parts.firstOrNull().orEmpty() }
            if (title.isEmpty()) continue
            val subtitle = parts.drop(1).take(3).joinToString(", ").ifEmpty { displayName }

            results.add(
                PlaceSuggestion(
                    id = item.optString("place_id", "${i}_$lat,$lng"),
                    title = title,
                    subtitle = subtitle,
                    coordinate = GeoCoordinate(lat = lat, lng = lng)
                )
            )
        }
        return results
    }

    /**
     * Reverse geocodes a long-pressed map point via Nominatim to show a human-readable Vietnamese address.
     */
    suspend fun reverseGeocode(coordinate: GeoCoordinate): String? = withContext(Dispatchers.IO) {
        runCatching {
            val url = "https://nominatim.openstreetmap.org/reverse".toHttpUrl().newBuilder()
                .addQueryParameter("format", "json")
                .addQueryParameter("lat", String.format(Locale.US, "%.6f", coordinate.lat))
                .addQueryParameter("lon", String.format(Locale.US, "%.6f", coordinate.lng))
                .addQueryParameter("accept-language", "vi")
                .addQueryParameter("zoom", "18")
                .build()

            val body = executeGet(url.toString())
            val obj = JSONObject(body)
            val address = obj.optJSONObject("address")
            val road = address?.optString("road").orEmpty().trim()
            val house = address?.optString("house_number").orEmpty().trim()
            val suburb = address?.optString("suburb").orEmpty().trim()
                .ifEmpty { address?.optString("quarter").orEmpty().trim() }
            val city = address?.optString("city").orEmpty().trim()
                .ifEmpty { address?.optString("town").orEmpty().trim() }
                .ifEmpty { address?.optString("county").orEmpty().trim() }

            val primary = listOf(house, road).filter { it.isNotEmpty() }.joinToString(" ")
            val composed = listOf(primary, suburb, city).filter { it.isNotEmpty() }.joinToString(", ")
            composed.ifEmpty {
                obj.optString("display_name")
                    .split(",")
                    .take(2)
                    .joinToString(", ")
                    .trim()
            }.ifEmpty { null }
        }.getOrNull()
    }

    /**
     * Fetches up to 3 real turn-by-turn alternative routes from the free public OSRM Routing API.
     */
    suspend fun fetchRoutes(
        origin: GeoCoordinate,
        destination: GeoCoordinate,
        destinationName: String,
        vehicleProfile: VehicleProfile
    ): Result<List<NavigationRoute>> = withContext(Dispatchers.IO) {
        runCatching {
            val coordsPath = String.format(
                Locale.US,
                "%.6f,%.6f;%.6f,%.6f",
                origin.lng,
                origin.lat,
                destination.lng,
                destination.lat
            )
            val url = "https://router.project-osrm.org/route/v1/driving/$coordsPath".toHttpUrl()
                .newBuilder()
                .addQueryParameter("alternatives", "3")
                .addQueryParameter("overview", "full")
                .addQueryParameter("geometries", "geojson")
                .addQueryParameter("steps", "true")
                .addQueryParameter("annotations", "false")
                .build()

            val body = executeGet(url.toString())
            val root = JSONObject(body)
            val code = root.optString("code")
            if (code != "Ok") {
                throw IOException("OSRM routing failed: $code")
            }

            val routesArray = root.optJSONArray("routes")
                ?: throw IOException("No routes returned by OSRM")
            if (routesArray.length() == 0) {
                throw IOException("Empty routes list")
            }

            val maxRoutes = minOf(routesArray.length(), 3)
            val parsedRoutes = mutableListOf<NavigationRoute>()

            for (rIdx in 0 until maxRoutes) {
                val routeObj = routesArray.getJSONObject(rIdx)
                val totalDistance = routeObj.optDouble("distance", 0.0)
                val rawDuration = routeObj.optDouble("duration", 0.0)
                val calibratedDuration = when (vehicleProfile) {
                    VehicleProfile.MOTORBIKE -> rawDuration * 0.92
                    VehicleProfile.CAR -> rawDuration * 1.12
                }.coerceAtLeast(30.0)

                val geometry = routeObj.getJSONObject("geometry")
                val coordinatesArray = geometry.getJSONArray("coordinates")
                val polylinePoints = ArrayList<GeoCoordinate>(coordinatesArray.length())
                for (i in 0 until coordinatesArray.length()) {
                    val pt = coordinatesArray.getJSONArray(i)
                    polylinePoints.add(
                        GeoCoordinate(
                            lat = pt.getDouble(1),
                            lng = pt.getDouble(0)
                        )
                    )
                }

                val steps = mutableListOf<NavigationStep>()
                var summaryRoad = ""
                val legs = routeObj.optJSONArray("legs")
                if (legs != null && legs.length() > 0) {
                    val leg0 = legs.getJSONObject(0)
                    summaryRoad = leg0.optString("summary").trim()
                    val rawSteps = leg0.optJSONArray("steps")
                    if (rawSteps != null) {
                        for (i in 0 until rawSteps.length()) {
                            val stepObj = rawSteps.getJSONObject(i)
                            val maneuver = stepObj.getJSONObject("maneuver")
                            val type = maneuver.optString("type")
                            val modifier = maneuver.optString("modifier")
                            val exitNum = if (maneuver.has("exit")) maneuver.optInt("exit") else null
                            val locArr = maneuver.getJSONArray("location")
                            val roadName = stepObj.optString("name").trim()
                                .ifEmpty { stepObj.optString("ref").trim() }
                            val rawBearingAfter = if (maneuver.has("bearing_after")) {
                                maneuver.optDouble("bearing_after", Double.NaN)
                            } else {
                                Double.NaN
                            }
                            val bearingAfter = if (!rawBearingAfter.isNaN()) {
                                CardinalDirection.normalizeBearing(rawBearingAfter.toFloat())
                            } else {
                                null
                            }

                            steps.add(
                                NavigationStep(
                                    index = i,
                                    kind = mapOsrmManeuver(type, modifier),
                                    roadName = roadName,
                                    exitNumber = exitNum,
                                    distanceMeters = stepObj.optDouble("distance", 0.0),
                                    durationSeconds = stepObj.optDouble("duration", 0.0),
                                    maneuverLocation = GeoCoordinate(
                                        lat = locArr.getDouble(1),
                                        lng = locArr.getDouble(0)
                                    ),
                                    bearingAfterDegrees = bearingAfter
                                )
                            )
                        }
                    }
                }

                if (summaryRoad.isBlank()) {
                    summaryRoad = steps
                        .filter { it.roadName.isNotBlank() }
                        .maxByOrNull { it.distanceMeters }
                        ?.roadName
                        .orEmpty()
                }

                val enrichedSteps = steps.mapIndexed { idx, step ->
                    if (step.bearingAfterDegrees != null || step.kind == ManeuverKind.ARRIVE) {
                        step
                    } else {
                        val nextLoc = steps.getOrNull(idx + 1)?.maneuverLocation
                            ?: polylinePoints.getOrNull(1)
                        val computed = nextLoc?.let {
                            CardinalDirection.computeBearing(step.maneuverLocation, it)
                        }
                        step.copy(bearingAfterDegrees = computed)
                    }
                }

                parsedRoutes.add(
                    NavigationRoute(
                        routeIndex = rIdx,
                        summaryRoadName = summaryRoad,
                        destinationName = destinationName,
                        destination = destination,
                        vehicleProfile = vehicleProfile,
                        polylinePoints = polylinePoints,
                        steps = enrichedSteps,
                        totalDistanceMeters = totalDistance,
                        totalDurationSeconds = calibratedDuration
                    )
                )
            }

            parsedRoutes
                .sortedBy { it.totalDurationSeconds }
                .mapIndexed { idx, route -> route.copy(routeIndex = idx) }
        }
    }

    private fun executeGet(url: String): String {
        val request = Request.Builder()
            .url(url)
            .header("User-Agent", USER_AGENT)
            .header("Accept", "application/json")
            .get()
            .build()

        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) {
                throw IOException("HTTP ${response.code} for $url")
            }
            return response.body?.string() ?: throw IOException("Empty response body")
        }
    }

    private fun mapOsrmManeuver(type: String, modifier: String): ManeuverKind {
        return when (type) {
            "depart" -> ManeuverKind.DEPART
            "arrive" -> ManeuverKind.ARRIVE
            "roundabout", "rotary", "exit roundabout", "exit rotary" -> ManeuverKind.ROUNDABOUT
            "merge" -> ManeuverKind.MERGE
            else -> when (modifier) {
                "left" -> ManeuverKind.TURN_LEFT
                "right" -> ManeuverKind.TURN_RIGHT
                "slight left" -> ManeuverKind.SLIGHT_LEFT
                "slight right" -> ManeuverKind.SLIGHT_RIGHT
                "sharp left" -> ManeuverKind.SHARP_LEFT
                "sharp right" -> ManeuverKind.SHARP_RIGHT
                "uturn" -> ManeuverKind.UTURN
                else -> ManeuverKind.STRAIGHT
            }
        }
    }

    companion object {
        private const val USER_AGENT = "MapCanhBaoAndroid/1.0 (OpenStreetMap Traffic Alert App)"

        fun formatStepInstruction(
            context: Context,
            step: NavigationStep,
            forSpeech: Boolean = false
        ): String {
            val cardinalName = step.bearingAfterDegrees?.let { bearing ->
                context.getString(CardinalDirection.fromBearing(bearing).fullNameRes)
            }

            if (step.kind == ManeuverKind.ARRIVE) {
                return context.getString(R.string.maneuver_arrive)
            }

            if (step.kind == ManeuverKind.DEPART) {
                if (cardinalName != null) {
                    val distLabel = if (forSpeech) {
                        formatSpokenDistance(step.distanceMeters.roundToInt())
                    } else {
                        formatDistance(context, step.distanceMeters)
                    }
                    return if (step.roadName.isNotBlank()) {
                        context.getString(
                            R.string.maneuver_depart_cardinal_road,
                            cardinalName,
                            distLabel,
                            step.roadName
                        )
                    } else {
                        context.getString(
                            R.string.maneuver_depart_cardinal_only,
                            cardinalName,
                            distLabel
                        )
                    }
                }
                return if (step.roadName.isNotBlank()) {
                    context.getString(R.string.maneuver_depart, step.roadName)
                } else {
                    context.getString(R.string.maneuver_depart_generic)
                }
            }

            val baseAction = when (step.kind) {
                ManeuverKind.TURN_LEFT -> context.getString(R.string.maneuver_turn_left)
                ManeuverKind.TURN_RIGHT -> context.getString(R.string.maneuver_turn_right)
                ManeuverKind.SLIGHT_LEFT -> context.getString(R.string.maneuver_slight_left)
                ManeuverKind.SLIGHT_RIGHT -> context.getString(R.string.maneuver_slight_right)
                ManeuverKind.SHARP_LEFT -> context.getString(R.string.maneuver_sharp_left)
                ManeuverKind.SHARP_RIGHT -> context.getString(R.string.maneuver_sharp_right)
                ManeuverKind.UTURN -> context.getString(R.string.maneuver_uturn)
                ManeuverKind.STRAIGHT -> context.getString(R.string.maneuver_straight)
                ManeuverKind.MERGE -> context.getString(R.string.maneuver_merge)
                ManeuverKind.ROUNDABOUT -> if (step.exitNumber != null && step.exitNumber > 0) {
                    context.getString(R.string.maneuver_roundabout, step.exitNumber)
                } else {
                    context.getString(R.string.maneuver_roundabout_generic)
                }
                ManeuverKind.DEPART, ManeuverKind.ARRIVE -> ""
            }

            val includeCardinal = cardinalName != null && step.kind != ManeuverKind.UTURN
            return when {
                includeCardinal && step.roadName.isNotBlank() ->
                    context.getString(
                        R.string.maneuver_turn_cardinal_road,
                        baseAction,
                        cardinalName,
                        step.roadName
                    )
                includeCardinal ->
                    context.getString(
                        R.string.maneuver_turn_cardinal_only,
                        baseAction,
                        cardinalName
                    )
                step.roadName.isNotBlank() ->
                    context.getString(R.string.maneuver_onto_road, baseAction, step.roadName)
                else -> baseAction
            }
        }

        fun formatDistance(context: Context, meters: Double): String {
            return if (meters >= 1000.0) {
                context.getString(R.string.nav_distance_km, meters / 1000.0)
            } else {
                val rounded = ((meters / 10.0).roundToInt() * 10).coerceAtLeast(10)
                context.getString(R.string.nav_distance_m, rounded)
            }
        }

        fun formatSpokenDistance(meters: Int): String {
            return if (meters >= 1000) {
                val km = String.format(Locale.US, "%.1f", meters / 1000.0).replace(".", " phẩy ")
                "$km ki lô mét"
            } else {
                val rounded = ((meters / 10) * 10).coerceAtLeast(10)
                "$rounded mét"
            }
        }

        fun formatDuration(context: Context, seconds: Double): String {
            val totalMinutes = (seconds / 60.0).roundToInt().coerceAtLeast(1)
            return if (totalMinutes >= 60) {
                val hours = totalMinutes / 60
                val mins = totalMinutes % 60
                context.getString(R.string.nav_eta_hours_minutes, hours, mins)
            } else {
                context.getString(R.string.nav_eta_minutes, totalMinutes)
            }
        }
    }
}
