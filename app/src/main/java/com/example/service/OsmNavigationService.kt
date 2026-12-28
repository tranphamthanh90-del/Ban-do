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
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.URLDecoder
import java.text.Normalizer
import java.util.Locale
import java.util.concurrent.TimeUnit
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sqrt

class OsmNavigationService {

    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .writeTimeout(12, TimeUnit.SECONDS)
        .followRedirects(true)
        .followSslRedirects(true)
        .build()

    /**
     * Multi-engine Vietnamese place search:
     * 1. Auto-detects direct coordinates or Google Maps links pasted into the search bar.
     * 2. Normalizes Vietnamese abbreviations (TP.HCM, Q.1, P.12, Đ., QL...) and queries
     *    BOTH Nominatim (Vietnam-prioritized) and Photon in parallel, merging & ranking results.
     * 3. Automatically retries with relaxed street-level query if a specific house/alley number
     *    (e.g. "123/45A Cộng Hòa") is not indexed in OSM.
     */
    suspend fun searchPlaces(
        query: String,
        biasCenter: GeoCoordinate
    ): Result<List<PlaceSuggestion>> = withContext(Dispatchers.IO) {
        val trimmed = query.trim()
        if (trimmed.length < 2) return@withContext Result.success(emptyList())

        // 1. Instant coordinate or Google Maps URL recognition right inside the search box
        if (looksLikeCoordinateOrGmapLink(trimmed)) {
            val resolved = resolveCoordinateOrGmapLink(trimmed).getOrNull()
            if (resolved != null) {
                return@withContext Result.success(listOf(resolved))
            }
        }

        val normalized = normalizeVietnameseQuery(trimmed)
        val merged = mutableListOf<PlaceSuggestion>()
        var anySuccess = false

        coroutineScope {
            val nominatimDeferred = async {
                runCatching { searchWithNominatim(normalized, biasCenter) }
            }
            val photonDeferred = async {
                runCatching { searchWithPhoton(normalized, biasCenter) }
            }

            val nomRes = nominatimDeferred.await()
            val phoRes = photonDeferred.await()

            nomRes.onSuccess {
                anySuccess = true
                merged.addAll(it)
            }
            phoRes.onSuccess {
                anySuccess = true
                merged.addAll(it)
            }
        }

        // 2. If normalized query differed from raw and yielded few results, also query raw string
        if (merged.size < 2 && !normalized.equals(trimmed, ignoreCase = true)) {
            runCatching { searchWithNominatim(trimmed, biasCenter) }.onSuccess {
                anySuccess = true
                merged.addAll(it)
            }
        }

        // 3. Relax Vietnamese house/alley numbers (e.g. "123/45A Lê Văn Sỹ, Q.3" -> "Lê Văn Sỹ, Quận 3")
        if (merged.isEmpty()) {
            val relaxed = stripLeadingHouseNumber(normalized)
            if (relaxed != null && relaxed.length >= 3) {
                coroutineScope {
                    val nomRelaxed = async { runCatching { searchWithNominatim(relaxed, biasCenter) } }
                    val phoRelaxed = async { runCatching { searchWithPhoton(relaxed, biasCenter) } }
                    nomRelaxed.await().onSuccess { list ->
                        anySuccess = true
                        merged.addAll(list.map { it.copy(subtitle = "Gần địa chỉ tìm • ${it.subtitle}") })
                    }
                    phoRelaxed.await().onSuccess { list ->
                        anySuccess = true
                        merged.addAll(list.map { it.copy(subtitle = "Gần địa chỉ tìm • ${it.subtitle}") })
                    }
                }
            }
        }

        // 4. Final fallback: strip Vietnamese diacritics if user/OSM mismatch occurred
        if (merged.isEmpty()) {
            val ascii = stripAccents(normalized)
            if (!ascii.equals(normalized, ignoreCase = true)) {
                runCatching { searchWithPhoton(ascii, biasCenter) }.onSuccess {
                    anySuccess = true
                    merged.addAll(it)
                }
            }
        }

        if (!anySuccess && merged.isEmpty()) {
            return@withContext Result.failure(IOException("Search services unreachable"))
        }

        val ranked = deduplicateAndRank(merged, normalized, biasCenter)
        Result.success(ranked.take(8))
    }

    /**
     * Resolves data received from Android Share Sheet (Google Maps Share -> Map Cảnh Báo)
     * or geo:/https: VIEW intents into an exact PlaceSuggestion.
     */
    suspend fun resolveSharedLocation(
        rawText: String?,
        subjectLabel: String?,
        dataUri: String?,
        biasCenter: GeoCoordinate
    ): Result<PlaceSuggestion> = withContext(Dispatchers.IO) {
        val combined = listOfNotNull(
            dataUri?.trim()?.takeIf { it.isNotEmpty() },
            rawText?.trim()?.takeIf { it.isNotEmpty() }
        ).joinToString("\n").trim()

        if (combined.isEmpty() && subjectLabel.isNullOrBlank()) {
            return@withContext Result.failure(IllegalArgumentException("Empty shared location"))
        }

        // Extract a friendly place title from EXTRA_SUBJECT, geo:(Label), or the non-URL text line
        val friendlyLabel = extractSharedLabel(
            subjectLabel = subjectLabel,
            rawText = rawText,
            dataUri = dataUri
        )

        // 1. Try direct coordinates, geo: URI, full Google Maps URL, or short link redirect
        val coordResult = resolveCoordinateOrGmapLink(combined, preferredTitle = friendlyLabel)
        if (coordResult.isSuccess) {
            return@withContext coordResult
        }

        // 2. Fallback: geocode geo:?q=<address>, friendlyLabel, or cleaned shared address text
        val geoQuery = dataUri?.let { extractGeoQueryText(it) }
        val textWithoutUrls = combined.replace(URL_REGEX, " ").trim()
        val searchCandidates = listOfNotNull(
            geoQuery?.takeIf { it.length >= 2 },
            friendlyLabel?.takeIf { it.length >= 2 },
            textWithoutUrls.takeIf { it.length >= 2 }
        ).distinct()

        for (candidate in searchCandidates) {
            val found = searchPlaces(candidate, biasCenter).getOrNull()?.firstOrNull()
            if (found != null) {
                val finalTitle = friendlyLabel?.takeIf { it.isNotBlank() } ?: found.title
                return@withContext Result.success(found.copy(title = finalTitle))
            }
        }

        Result.failure(IllegalArgumentException("Unable to resolve shared Google Maps location"))
    }

    /**
     * Resolves Google Maps coordinates or share links into an exact PlaceSuggestion:
     * - Decimal: "10.776889, 106.700806" or "10.776889 106.700806"
     * - DMS: "10°46'36.8\"N 106°42'02.9\"E"
     * - geo: URI: "geo:10.7768,106.7008?q=..."
     * - Full Google Maps URLs: "!3dlat!4dlng", "?q=lat,lng", "/@lat,lng"
     * - Short Google Maps links: "https://maps.app.goo.gl/...", "https://goo.gl/maps/..."
     */
    suspend fun resolveCoordinateOrGmapLink(
        rawInput: String,
        preferredTitle: String? = null
    ): Result<PlaceSuggestion> =
        withContext(Dispatchers.IO) {
            runCatching {
                val input = rawInput.trim()
                if (input.isEmpty()) throw IllegalArgumentException("Empty coordinate input")

                var coordinate = parseDirectCoordinate(input)
                var extractedPlaceName: String? = preferredTitle?.trim()?.takeIf { it.isNotEmpty() }
                    ?: extractPlaceNameFromGmapUrl(input)

                // Follow HTTP redirects for short links (maps.app.goo.gl / goo.gl/maps / g.co)
                if (coordinate == null) {
                    val urlMatch = URL_REGEX.find(input)?.value
                    if (urlMatch != null) {
                        val resolved = resolveUrlForCoordinate(urlMatch)
                        coordinate = resolved.first
                        if (extractedPlaceName.isNullOrBlank()) {
                            extractedPlaceName = resolved.second
                        }
                    }
                }

                // If link only resolved to a place name without coordinates, geocode that name
                if (coordinate == null && !extractedPlaceName.isNullOrBlank()) {
                    val geo = searchWithNominatim(
                        normalizeVietnameseQuery(extractedPlaceName),
                        GeoCoordinate(10.7769, 106.7009)
                    ).firstOrNull()
                    if (geo != null) {
                        return@runCatching geo
                    }
                }

                val finalCoord = coordinate
                    ?: throw IllegalArgumentException("Could not parse Google Maps coordinate or link")

                val addressLabel = reverseGeocode(finalCoord)
                val coordText = String.format(Locale.US, "%.6f, %.6f", finalCoord.lat, finalCoord.lng)
                val title = when {
                    !extractedPlaceName.isNullOrBlank() -> extractedPlaceName
                    !addressLabel.isNullOrBlank() -> addressLabel
                    else -> "Tọa độ Google Maps"
                }
                val subtitle = when {
                    !addressLabel.isNullOrBlank() && addressLabel != title -> "$coordText • $addressLabel"
                    else -> "Tọa độ GMap • $coordText"
                }

                PlaceSuggestion(
                    id = "gmap_${finalCoord.lat}_${finalCoord.lng}",
                    title = title,
                    subtitle = subtitle,
                    coordinate = finalCoord
                )
            }
        }

    private fun resolveUrlForCoordinate(rawUrl: String): Pair<GeoCoordinate?, String?> {
        val request = Request.Builder()
            .url(rawUrl)
            .header(
                "User-Agent",
                "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Mobile Safari/537.36"
            )
            .header("Accept", "text/html,application/xhtml+xml,*/*")
            .get()
            .build()

        return client.newCall(request).execute().use { response ->
            val finalUrl = response.request.url.toString()
            val decodedFinal = runCatching { URLDecoder.decode(finalUrl, "UTF-8") }.getOrDefault(finalUrl)
            val fromUrl = parseDirectCoordinate(decodedFinal) ?: parseDirectCoordinate(finalUrl)
            val nameFromUrl = extractPlaceNameFromGmapUrl(decodedFinal)
            if (fromUrl != null) {
                return@use Pair(fromUrl, nameFromUrl)
            }

            // Inspect HTML body for canonical/meta/embed Google Maps coordinates
            val body = response.body?.string().orEmpty().take(60_000)
            val decodedBody = body.replace("\\u0026", "&").replace("&amp;", "&")
            val fromBody = parseDirectCoordinate(decodedBody)
            val nameFromBody = nameFromUrl ?: extractPlaceNameFromGmapUrl(decodedBody)
            Pair(fromBody, nameFromBody)
        }
    }

    private fun searchWithPhoton(
        query: String,
        biasCenter: GeoCoordinate
    ): List<PlaceSuggestion> {
        val url = "https://photon.komoot.io/api/".toHttpUrl().newBuilder()
            .addQueryParameter("q", query)
            .addQueryParameter("limit", "7")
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

            val id = "pho_${props.optString("osm_id", i.toString())}_$lat,$lng"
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

    private fun searchWithNominatim(
        query: String,
        biasCenter: GeoCoordinate
    ): List<PlaceSuggestion> {
        // Soft viewbox (~45 km around current vehicle) improves local relevance without excluding nationwide results
        val dLng = 0.45
        val dLat = 0.40
        val viewbox = String.format(
            Locale.US,
            "%.4f,%.4f,%.4f,%.4f",
            biasCenter.lng - dLng,
            biasCenter.lat + dLat,
            biasCenter.lng + dLng,
            biasCenter.lat - dLat
        )

        val url = "https://nominatim.openstreetmap.org/search".toHttpUrl().newBuilder()
            .addQueryParameter("q", query)
            .addQueryParameter("format", "json")
            .addQueryParameter("addressdetails", "1")
            .addQueryParameter("countrycodes", "vn")
            .addQueryParameter("accept-language", "vi")
            .addQueryParameter("dedupe", "1")
            .addQueryParameter("viewbox", viewbox)
            .addQueryParameter("limit", "8")
            .build()

        val body = executeGet(url.toString())
        val array = JSONArray(body)
        val results = mutableListOf<PlaceSuggestion>()

        for (i in 0 until array.length()) {
            val item = array.optJSONObject(i) ?: continue
            val lat = item.optString("lat").toDoubleOrNull() ?: continue
            val lng = item.optString("lon").toDoubleOrNull() ?: continue
            val displayName = item.optString("display_name").trim()
            val address = item.optJSONObject("address")

            val parts = displayName.split(",").map { it.trim() }.filter { it.isNotEmpty() }
            val house = address?.optString("house_number").orEmpty().trim()
            val road = address?.optString("road").orEmpty().trim()
            val itemName = item.optString("name").trim()
            val streetCombined = listOf(house, road).filter { it.isNotEmpty() }.joinToString(" ")

            val title = when {
                itemName.isNotEmpty() -> itemName
                streetCombined.isNotEmpty() -> streetCombined
                else -> parts.firstOrNull().orEmpty()
            }
            if (title.isEmpty()) continue

            val subtitle = parts
                .filterNot { it.equals(title, ignoreCase = true) || it.equals("Việt Nam", ignoreCase = true) }
                .take(4)
                .joinToString(", ")
                .ifEmpty { displayName }

            results.add(
                PlaceSuggestion(
                    id = "nom_${item.optString("place_id", "${i}_$lat,$lng")}",
                    title = title,
                    subtitle = subtitle,
                    coordinate = GeoCoordinate(lat = lat, lng = lng)
                )
            )
        }
        return results
    }

    private fun deduplicateAndRank(
        items: List<PlaceSuggestion>,
        normalizedQuery: String,
        biasCenter: GeoCoordinate
    ): List<PlaceSuggestion> {
        val queryTokens = stripAccents(normalizedQuery)
            .lowercase(Locale.ROOT)
            .split(Regex("[\\s,./-]+"))
            .filter { it.length >= 2 }

        val deduped = mutableListOf<PlaceSuggestion>()
        for (candidate in items) {
            val isDup = deduped.any { existing ->
                approxDistanceMeters(existing.coordinate, candidate.coordinate) < 85.0 &&
                    stripAccents(existing.title).equals(stripAccents(candidate.title), ignoreCase = true)
            }
            if (!isDup) deduped.add(candidate)
        }

        return deduped.sortedByDescending { item ->
            val haystack = stripAccents("${item.title} ${item.subtitle}").lowercase(Locale.ROOT)
            val titleNorm = stripAccents(item.title).lowercase(Locale.ROOT)
            var score = 0.0
            if (queryTokens.isNotEmpty()) {
                val matched = queryTokens.count { haystack.contains(it) }
                score += (matched.toDouble() / queryTokens.size) * 60.0
                if (titleNorm.contains(stripAccents(normalizedQuery).lowercase(Locale.ROOT))) {
                    score += 25.0
                }
            }
            if (item.id.startsWith("nom_")) score += 8.0
            val distKm = approxDistanceMeters(biasCenter, item.coordinate) / 1000.0
            score += (35.0 / (1.0 + distKm / 12.0))
            score
        }
    }

    /**
     * Reverse geocodes a coordinate via Nominatim to show a human-readable Vietnamese address.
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
        private const val USER_AGENT = "MapCanhBaoAndroid/2.1 (OpenStreetMap Traffic Alert App)"

        private val URL_REGEX = Regex("""https?://[^\s<>"]+""", RegexOption.IGNORE_CASE)
        private val GEO_URI_REGEX = Regex("""geo:([-+]?\d{1,2}\.\d+)\s*,\s*([-+]?\d{1,3}\.\d+)""", RegexOption.IGNORE_CASE)
        private val GEO_LABEL_REGEX = Regex("""\(([^)]+)\)""")
        private val GEO_QUERY_REGEX = Regex("""[?&]q=([^&]+)""", RegexOption.IGNORE_CASE)
        private val GMAP_3D4D_REGEX = Regex("""!3d(-?\d{1,2}\.\d+)!4d(-?\d{1,3}\.\d+)""")
        private val GMAP_QUERY_PARAM_REGEX = Regex(
            """(?:[?&](?:q|query|ll|destination|daddr|center)=)([-+]?\d{1,2}\.\d+)\s*(?:,|%2C)\s*([-+]?\d{1,3}\.\d+)""",
            RegexOption.IGNORE_CASE
        )
        private val GMAP_AT_REGEX = Regex("""(?:/@|/place/|/search/)([-+]?\d{1,2}\.\d+)\s*,\s*([-+]?\d{1,3}\.\d+)""")
        private val DMS_REGEX = Regex(
            """(\d{1,2})\s*°\s*(\d{1,2})\s*['′]\s*(\d{1,2}(?:\.\d+)?)\s*["″]?\s*([NSns])\s*[,;\s]+\s*(\d{1,3})\s*°\s*(\d{1,2})\s*['′]\s*(\d{1,2}(?:\.\d+)?)\s*["″]?\s*([EWew])"""
        )
        private val DECIMAL_PAIR_REGEX = Regex(
            """(^|[^\d-])(-?\d{1,2}\.\d{3,})\s*[,;\s]+\s*(-?\d{1,3}\.\d{3,})([^\d]|$)"""
        )
        private val GMAP_PLACE_NAME_REGEX = Regex("""/maps/place/([^/@?]+)""", RegexOption.IGNORE_CASE)
        private val LEADING_HOUSE_NUMBER_REGEX = Regex("""^\s*(?:số\s+)?\d+[A-Za-z]?(?:[/.-]\d+[A-Za-z]?)*\s+""", RegexOption.IGNORE_CASE)

        private fun extractSharedLabel(
            subjectLabel: String?,
            rawText: String?,
            dataUri: String?
        ): String? {
            val cleanedSubject = subjectLabel?.trim()
                ?.takeIf { it.isNotEmpty() && !it.startsWith("http", ignoreCase = true) && parseDirectCoordinate(it) == null }
            if (cleanedSubject != null) return cleanedSubject

            // Check geo: URI "(Label)" or "?q=Address"
            if (!dataUri.isNullOrBlank()) {
                val decoded = runCatching { URLDecoder.decode(dataUri, "UTF-8") }.getOrDefault(dataUri)
                GEO_LABEL_REGEX.find(decoded)?.groupValues?.getOrNull(1)?.trim()
                    ?.takeIf { it.isNotEmpty() }
                    ?.let { return it }
            }

            // Google Maps Android Share text often puts the place title on the first line before the URL
            if (!rawText.isNullOrBlank()) {
                val lines = rawText.lines()
                    .map { it.trim() }
                    .filter { line ->
                        line.isNotEmpty() &&
                            !line.startsWith("http", ignoreCase = true) &&
                            !line.startsWith("geo:", ignoreCase = true) &&
                            parseDirectCoordinate(line) == null
                    }
                val candidate = lines.firstOrNull()
                    ?.removePrefix("Dropped pin")
                    ?.removePrefix("Ghim đã thả")
                    ?.trim()
                if (!candidate.isNullOrEmpty() && candidate.length <= 120) {
                    return candidate
                }
            }
            return null
        }

        private fun extractGeoQueryText(uriString: String): String? {
            val match = GEO_QUERY_REGEX.find(uriString) ?: return null
            val raw = match.groupValues[1]
            val decoded = runCatching { URLDecoder.decode(raw, "UTF-8") }.getOrDefault(raw)
                .replace('+', ' ')
                .trim()
            if (decoded.isEmpty() || parseDirectCoordinate(decoded) != null) return null
            return decoded
        }

        fun looksLikeCoordinateOrGmapLink(text: String): Boolean {
            val lower = text.lowercase(Locale.ROOT)
            if (lower.startsWith("geo:") ||
                lower.contains("maps.app.goo.gl") ||
                lower.contains("goo.gl/maps") ||
                lower.contains("google.com/maps") ||
                lower.contains("maps.google.") ||
                lower.contains("g.co/kgs")
            ) {
                return true
            }
            return parseDirectCoordinate(text) != null
        }

        fun parseDirectCoordinate(input: String): GeoCoordinate? {
            val text = input.trim()
            if (text.isEmpty()) return null

            // 1. Exact Google Maps pin (!3dlat!4dlng) — highest priority!
            GMAP_3D4D_REGEX.findAll(text).lastOrNull()?.let { match ->
                val lat = match.groupValues[1].toDoubleOrNull()
                val lng = match.groupValues[2].toDoubleOrNull()
                if (isValidLatLng(lat, lng)) return GeoCoordinate(lat!!, lng!!)
            }

            // 2. Google Maps query params (?q=lat,lng, ll=lat,lng, destination=lat,lng)
            GMAP_QUERY_PARAM_REGEX.find(text)?.let { match ->
                val lat = match.groupValues[1].toDoubleOrNull()
                val lng = match.groupValues[2].toDoubleOrNull()
                if (isValidLatLng(lat, lng)) return GeoCoordinate(lat!!, lng!!)
            }

            // 3. Android geo:lat,lng URI
            GEO_URI_REGEX.find(text)?.let { match ->
                val lat = match.groupValues[1].toDoubleOrNull()
                val lng = match.groupValues[2].toDoubleOrNull()
                if (isValidLatLng(lat, lng)) return GeoCoordinate(lat!!, lng!!)
            }

            // 4. Google Maps camera/place/search path (/@lat,lng)
            GMAP_AT_REGEX.find(text)?.let { match ->
                val lat = match.groupValues[1].toDoubleOrNull()
                val lng = match.groupValues[2].toDoubleOrNull()
                if (isValidLatLng(lat, lng)) return GeoCoordinate(lat!!, lng!!)
            }

            // 5. DMS format (e.g. 10°46'36.8"N 106°42'02.9"E)
            DMS_REGEX.find(text)?.let { m ->
                val latDeg = m.groupValues[1].toDouble() + m.groupValues[2].toDouble() / 60.0 + m.groupValues[3].toDouble() / 3600.0
                val latSigned = if (m.groupValues[4].equals("S", ignoreCase = true)) -latDeg else latDeg
                val lngDeg = m.groupValues[5].toDouble() + m.groupValues[6].toDouble() / 60.0 + m.groupValues[7].toDouble() / 3600.0
                val lngSigned = if (m.groupValues[8].equals("W", ignoreCase = true)) -lngDeg else lngDeg
                if (isValidLatLng(latSigned, lngSigned)) return GeoCoordinate(latSigned, lngSigned)
            }

            // 6. Plain decimal pair (e.g. "10.776889, 106.700806")
            DECIMAL_PAIR_REGEX.find(text)?.let { match ->
                val lat = match.groupValues[2].toDoubleOrNull()
                val lng = match.groupValues[3].toDoubleOrNull()
                if (isValidLatLng(lat, lng)) return GeoCoordinate(lat!!, lng!!)
            }

            return null
        }

        private fun extractPlaceNameFromGmapUrl(text: String): String? {
            val match = GMAP_PLACE_NAME_REGEX.find(text) ?: return null
            val raw = match.groupValues[1]
            val decoded = runCatching { URLDecoder.decode(raw, "UTF-8") }.getOrDefault(raw)
                .replace('+', ' ')
                .trim()
            if (decoded.isEmpty() || parseDirectCoordinate(decoded) != null) return null
            return decoded
        }

        private fun isValidLatLng(lat: Double?, lng: Double?): Boolean {
            if (lat == null || lng == null) return false
            if (lat.isNaN() || lng.isNaN()) return false
            if (abs(lat) < 0.0001 && abs(lng) < 0.0001) return false
            return lat in -90.0..90.0 && lng in -180.0..180.0
        }

        fun normalizeVietnameseQuery(raw: String): String {
            var q = raw.trim().replace(Regex("\\s+"), " ")
            q = q.replace(Regex("""(?i)\b(?:tp\.?\s*hcm|tphcm|hcm)\b"""), "Thành phố Hồ Chí Minh")
            q = q.replace(Regex("""(?i)\b(?:tp\.?\s*hn|tphn)\b"""), "Hà Nội")
            q = q.replace(Regex("""(?i)(?:,\s*|\s+)hn\b"""), ", Hà Nội")
            q = q.replace(Regex("""(?i)(?:,\s*|\s+)sg\b"""), ", Thành phố Hồ Chí Minh")
            q = q.replace(Regex("""(?i)\bq\.\s*(\d+|[A-Za-zÀ-ỹ]+)"""), "Quận $1")
            q = q.replace(Regex("""(?i)\bq\s+(\d+)\b"""), "Quận $1")
            q = q.replace(Regex("""(?i)\bp\.\s*(\d+|[A-Za-zÀ-ỹ]+)"""), "Phường $1")
            q = q.replace(Regex("""(?i)\bp\s+(\d+)\b"""), "Phường $1")
            q = q.replace(Regex("""(?i)\bđ\.\s*"""), "Đường ")
            q = q.replace(Regex("""(?i)\btx\.\s*"""), "Thị xã ")
            q = q.replace(Regex("""(?i)\btt\.\s*"""), "Thị trấn ")
            q = q.replace(Regex("""(?i)\btp\.\s*"""), "Thành phố ")
            q = q.replace(Regex("""(?i)\bql\s*(\d+[a-z]?)\b"""), "Quốc lộ $1")
            q = q.replace(Regex("""(?i)\bđt\s*(\d+[a-z]?)\b"""), "Đường tỉnh $1")
            return q.replace(Regex("\\s+"), " ").trim()
        }

        private fun stripLeadingHouseNumber(query: String): String? {
            val replaced = query.replaceFirst(LEADING_HOUSE_NUMBER_REGEX, "").trim()
            return if (replaced.length < query.length && replaced.isNotEmpty()) replaced else null
        }

        private fun stripAccents(input: String): String {
            val normalized = Normalizer.normalize(input, Normalizer.Form.NFD)
            return normalized
                .replace(Regex("\\p{InCombiningDiacriticalMarks}+"), "")
                .replace('đ', 'd')
                .replace('Đ', 'D')
        }

        private fun approxDistanceMeters(a: GeoCoordinate, b: GeoCoordinate): Double {
            val dLat = (a.lat - b.lat) * 111_320.0
            val dLng = (a.lng - b.lng) * 111_320.0 * cos(Math.toRadians((a.lat + b.lat) / 2.0))
            return sqrt(dLat * dLat + dLng * dLng)
        }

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
