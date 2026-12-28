package com.example.service

import android.content.Context
import android.location.Address
import android.location.Geocoder
import android.os.Build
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
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.URLDecoder
import java.text.Normalizer
import java.util.Locale
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sqrt

class OsmNavigationService(context: Context) {

    private val appContext: Context = context.applicationContext

    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .writeTimeout(12, TimeUnit.SECONDS)
        .followRedirects(true)
        .followSslRedirects(true)
        .build()

    // Non-redirecting client so we can inspect EVERY hop of maps.app.goo.gl / goo.gl/maps redirects
    private val noRedirectClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .writeTimeout(12, TimeUnit.SECONDS)
        .followRedirects(false)
        .followSslRedirects(false)
        .build()

    /**
     * Multi-engine Vietnamese place search synced with Google Maps data:
     * 1. Auto-detects direct coordinates, geo: URIs, or Google Maps share links.
     * 2. Queries Android's built-in Google Geocoder (exact Vietnamese house numbers & alleys)
     *    in parallel with Nominatim + Photon, ranking exact Google Geocoder matches first.
     * 3. Automatically retries with relaxed street-level queries if needed.
     */
    suspend fun searchPlaces(
        query: String,
        biasCenter: GeoCoordinate
    ): Result<List<PlaceSuggestion>> = withContext(Dispatchers.IO) {
        val trimmed = query.trim()
        if (trimmed.length < 2) return@withContext Result.success(emptyList())

        // 1. Instant coordinate or Google Maps URL recognition right inside the search box
        if (looksLikeCoordinateOrGmapLink(trimmed)) {
            val resolved = resolveCoordinateOrGmapLink(trimmed, biasCenter = biasCenter).getOrNull()
            if (resolved != null) {
                return@withContext Result.success(listOf(resolved))
            }
        }

        val normalized = normalizeVietnameseQuery(trimmed)
        val merged = mutableListOf<PlaceSuggestion>()
        var anySuccess = false

        coroutineScope {
            val googleGeoDeferred = async {
                runCatching { searchWithAndroidGeocoder(trimmed, normalized, biasCenter) }
            }
            val nominatimDeferred = async {
                runCatching { searchWithNominatim(normalized, biasCenter) }
            }
            val photonDeferred = async {
                runCatching { searchWithPhoton(normalized, biasCenter) }
            }

            googleGeoDeferred.await().onSuccess {
                if (it.isNotEmpty()) anySuccess = true
                merged.addAll(it)
            }
            nominatimDeferred.await().onSuccess {
                anySuccess = true
                merged.addAll(it)
            }
            photonDeferred.await().onSuccess {
                anySuccess = true
                merged.addAll(it)
            }
        }

        // 2. If normalized query differed from raw and yielded few results, also query raw Nominatim
        if (merged.size < 2 && !normalized.equals(trimmed, ignoreCase = true)) {
            runCatching { searchWithNominatim(trimmed, biasCenter) }.onSuccess {
                anySuccess = true
                merged.addAll(it)
            }
        }

        // 3. Relax Vietnamese house/alley numbers ONLY if Google Geocoder + OSM both returned empty
        if (merged.isEmpty()) {
            val relaxed = stripLeadingHouseNumber(normalized)
            if (relaxed != null && relaxed.length >= 3) {
                coroutineScope {
                    val geoRelaxed = async { runCatching { searchWithAndroidGeocoder(relaxed, relaxed, biasCenter) } }
                    val nomRelaxed = async { runCatching { searchWithNominatim(relaxed, biasCenter) } }
                    val phoRelaxed = async { runCatching { searchWithPhoton(relaxed, biasCenter) } }
                    geoRelaxed.await().onSuccess { list ->
                        if (list.isNotEmpty()) anySuccess = true
                        merged.addAll(list)
                    }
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
     * or geo:/https: VIEW intents with 100% Google Maps coordinate fidelity.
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

        val friendlyLabel = extractSharedLabel(
            subjectLabel = subjectLabel,
            rawText = rawText,
            dataUri = dataUri
        )

        // 1. Try direct coordinates, geo: URI, full Google Maps URL, or exact short-link extraction
        val coordResult = resolveCoordinateOrGmapLink(
            rawInput = combined,
            preferredTitle = friendlyLabel,
            biasCenter = biasCenter
        )
        if (coordResult.isSuccess) {
            return@withContext coordResult
        }

        // 2. Fallback: geocode geo:?q=<address>, friendlyLabel, or cleaned shared address text
        //    using Android's Google Geocoder FIRST for exact Google Maps house-number accuracy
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
     * - Decimal: "10.776889, 106.700806"
     * - DMS: "10°46'36.8\"N 106°42'02.9\"E"
     * - geo: URI: "geo:10.7768,106.7008?q=..."
     * - Full Google Maps URLs: "!3dlat!4dlng", "?q=lat,lng", "/@lat,lng"
     * - Short Google Maps links: "https://maps.app.goo.gl/...", "https://goo.gl/maps/..."
     */
    suspend fun resolveCoordinateOrGmapLink(
        rawInput: String,
        preferredTitle: String? = null,
        biasCenter: GeoCoordinate = GeoCoordinate(10.7769, 106.7009)
    ): Result<PlaceSuggestion> =
        withContext(Dispatchers.IO) {
            runCatching {
                val input = rawInput.trim()
                if (input.isEmpty()) throw IllegalArgumentException("Empty coordinate input")

                var coordinate = parseDirectCoordinate(input)
                var extractedPlaceName: String? = preferredTitle?.trim()?.takeIf { it.isNotEmpty() }
                    ?: extractPlaceNameFromGmapUrl(input)

                // Follow Google Maps short links step-by-step and inspect exact pin metadata
                if (coordinate == null) {
                    val urlMatch = URL_REGEX.find(input)?.value
                    if (urlMatch != null) {
                        val resolved = resolveGoogleMapsUrl(urlMatch)
                        coordinate = resolved.coordinate
                        if (extractedPlaceName.isNullOrBlank()) {
                            extractedPlaceName = resolved.placeName
                        } else if (!resolved.placeName.isNullOrBlank() &&
                            resolved.placeName.length > extractedPlaceName.length &&
                            resolved.placeName.contains(extractedPlaceName, ignoreCase = true)
                        ) {
                            // Prefer the fuller Google Maps address string when it contains the short label
                            extractedPlaceName = resolved.placeName
                        }
                    }
                }

                // If link only resolved to a place name without embedded coordinates,
                // geocode using Android's built-in Google Geocoder FIRST (matches Google Maps 1:1)
                if (coordinate == null && !extractedPlaceName.isNullOrBlank()) {
                    val norm = normalizeVietnameseQuery(extractedPlaceName)
                    val googleHit = searchWithAndroidGeocoder(extractedPlaceName, norm, biasCenter)
                        .firstOrNull()
                    if (googleHit != null) {
                        return@runCatching googleHit.copy(title = extractedPlaceName)
                    }
                    val nomHit = searchWithNominatim(norm, biasCenter).firstOrNull()
                    if (nomHit != null) {
                        return@runCatching nomHit.copy(title = extractedPlaceName)
                    }
                }

                val finalCoord = coordinate
                    ?: throw IllegalArgumentException("Could not parse Google Maps coordinate or link")

                // Only reverse geocode if we don't already have a clear Google Maps address name,
                // or to enrich the subtitle (using Google Geocoder first so OSM never replaces the name!)
                val addressLabel = reverseGeocode(finalCoord)
                val coordText = String.format(Locale.US, "%.6f, %.6f", finalCoord.lat, finalCoord.lng)
                val title = when {
                    !extractedPlaceName.isNullOrBlank() -> extractedPlaceName
                    !addressLabel.isNullOrBlank() -> addressLabel
                    else -> "Tọa độ Google Maps"
                }
                val subtitle = when {
                    !addressLabel.isNullOrBlank() && !addressLabel.equals(title, ignoreCase = true) ->
                        "$coordText • $addressLabel"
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

    private data class ResolvedGmapLink(
        val coordinate: GeoCoordinate?,
        val placeName: String?
    )

    /**
     * Resolves Google Maps short/full URLs with maximum pin fidelity:
     * 1. Manually walks every HTTP redirect hop so intermediate URLs containing !3d...!4d... or
     *    ?q=lat,lng are never lost, and unwraps consent.google.com?continue=... automatically.
     * 2. Fetches the destination page with Desktop Chrome headers so Google returns the full
     *    og:image / itemprop="image" staticmap URL (which holds the EXACT pin markers/center)
     *    and itemprop="name" / og:title (which holds the EXACT Google Maps address).
     * 3. NEVER runs loose plain-number regexes on raw HTML (avoiding nearby-POI mismatches).
     */
    private fun resolveGoogleMapsUrl(rawUrl: String): ResolvedGmapLink {
        var currentUrl = rawUrl
        var fallbackAtCoord: GeoCoordinate? = null
        var discoveredName: String? = extractPlaceNameFromGmapUrl(rawUrl)

        for (hop in 0 until 10) {
            val request = Request.Builder()
                .url(currentUrl)
                .header("User-Agent", DESKTOP_CHROME_UA)
                .header("Accept", "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8")
                .header("Accept-Language", "vi-VN,vi;q=0.9,en-US;q=0.8,en;q=0.7")
                .header("Cookie", GOOGLE_CONSENT_COOKIE)
                .get()
                .build()

            noRedirectClient.newCall(request).execute().use { response ->
                val reqUrl = response.request.url.toString()
                val decodedReq = decodeUrlSafely(reqUrl)

                if (discoveredName.isNullOrBlank()) {
                    discoveredName = extractPlaceNameFromGmapUrl(decodedReq)
                }

                // Check exact pin in the current URL first (!3d...!4d... or ?q=lat,lng)
                val exactInUrl = parseExactUrlPinCoordinate(decodedReq) ?: parseExactUrlPinCoordinate(reqUrl)
                if (exactInUrl != null) {
                    return ResolvedGmapLink(exactInUrl, discoveredName)
                }
                if (fallbackAtCoord == null) {
                    fallbackAtCoord = parseAtCoordinate(decodedReq)
                }

                // Handle HTTP 3xx redirect manually
                val locationHeader = response.header("Location")
                if (response.code in 300..399 && !locationHeader.isNullOrBlank()) {
                    val resolvedNext = response.request.url.resolve(locationHeader)?.toString()
                        ?: locationHeader
                    val unwrappedNext = unwrapConsentContinueUrl(resolvedNext) ?: resolvedNext
                    val decodedNext = decodeUrlSafely(unwrappedNext)

                    if (discoveredName.isNullOrBlank()) {
                        discoveredName = extractPlaceNameFromGmapUrl(decodedNext)
                    }
                    val exactInNext = parseExactUrlPinCoordinate(decodedNext)
                        ?: parseExactUrlPinCoordinate(unwrappedNext)
                    if (exactInNext != null) {
                        return ResolvedGmapLink(exactInNext, discoveredName)
                    }
                    if (fallbackAtCoord == null) {
                        fallbackAtCoord = parseAtCoordinate(decodedNext)
                    }
                    currentUrl = unwrappedNext
                    return@use
                }

                // Final HTTP 200 response: parse strict Google Maps metadata from HTML (up to 450KB)
                val html = readResponseTextUpTo(response.body?.charStream(), maxChars = 450_000)
                val cleanedHtml = html
                    .replace("\\u0026", "&")
                    .replace("&amp;", "&")
                    .replace("\\/", "/")

                val metaName = extractGoogleMapsMetaTitle(cleanedHtml)
                if (!metaName.isNullOrBlank()) {
                    discoveredName = metaName
                }

                val htmlCoord = parseStrictGoogleMapsHtmlCoordinate(cleanedHtml)
                return ResolvedGmapLink(
                    coordinate = htmlCoord ?: fallbackAtCoord,
                    placeName = discoveredName
                )
            }
        }

        return ResolvedGmapLink(fallbackAtCoord, discoveredName)
    }

    /**
     * Queries Android's built-in Google Geocoder (uses Google Play Services' exact Vietnamese
     * house-number, alley, and POI database for free with zero API key).
     */
    private suspend fun searchWithAndroidGeocoder(
        rawQuery: String,
        normalizedQuery: String,
        biasCenter: GeoCoordinate
    ): List<PlaceSuggestion> {
        if (!Geocoder.isPresent()) return emptyList()
        val geocoder = Geocoder(appContext, Locale("vi", "VN"))

        val results = mutableListOf<PlaceSuggestion>()

        // 1. Local bounding box (~50km around current vehicle) for immediate city-accurate house numbers
        val localAddresses = geocodeNameBounded(
            geocoder = geocoder,
            query = rawQuery,
            maxResults = 5,
            minLat = (biasCenter.lat - 0.45).coerceIn(-89.0, 89.0),
            minLng = (biasCenter.lng - 0.45).coerceIn(-179.0, 179.0),
            maxLat = (biasCenter.lat + 0.45).coerceIn(-89.0, 89.0),
            maxLng = (biasCenter.lng + 0.45).coerceIn(-179.0, 179.0)
        )
        results.addAll(localAddresses.mapIndexedNotNull { i, addr -> addressToSuggestion(addr, "loc_$i") })

        // 2. Also query normalized form locally if raw gave < 2 hits
        if (results.size < 2 && !normalizedQuery.equals(rawQuery, ignoreCase = true)) {
            val normLocal = geocodeNameBounded(
                geocoder = geocoder,
                query = normalizedQuery,
                maxResults = 4,
                minLat = (biasCenter.lat - 0.45).coerceIn(-89.0, 89.0),
                minLng = (biasCenter.lng - 0.45).coerceIn(-179.0, 179.0),
                maxLat = (biasCenter.lat + 0.45).coerceIn(-89.0, 89.0),
                maxLng = (biasCenter.lng + 0.45).coerceIn(-179.0, 179.0)
            )
            results.addAll(normLocal.mapIndexedNotNull { i, addr -> addressToSuggestion(addr, "nloc_$i") })
        }

        // 3. Nationwide Vietnam bounding box fallback if local box returned empty
        if (results.isEmpty()) {
            val vnQuery = if (normalizedQuery.contains("Việt Nam", ignoreCase = true)) {
                normalizedQuery
            } else {
                "$normalizedQuery, Việt Nam"
            }
            val vnAddresses = geocodeNameBounded(
                geocoder = geocoder,
                query = vnQuery,
                maxResults = 5,
                minLat = 8.18,
                minLng = 102.14,
                maxLat = 23.39,
                maxLng = 109.47
            )
            results.addAll(vnAddresses.mapIndexedNotNull { i, addr -> addressToSuggestion(addr, "vn_$i") })
        }

        return results
    }

    private suspend fun geocodeNameBounded(
        geocoder: Geocoder,
        query: String,
        maxResults: Int,
        minLat: Double,
        minLng: Double,
        maxLat: Double,
        maxLng: Double
    ): List<Address> {
        return withTimeoutOrNull(4_000L) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                suspendCancellableCoroutine { cont ->
                    try {
                        geocoder.getFromLocationName(
                            query,
                            maxResults,
                            minLat,
                            minLng,
                            maxLat,
                            maxLng,
                            object : Geocoder.GeocodeListener {
                                override fun onGeocode(addresses: MutableList<Address>) {
                                    if (cont.isActive) cont.resume(addresses)
                                }

                                override fun onError(errorMessage: String?) {
                                    if (cont.isActive) cont.resume(emptyList())
                                }
                            }
                        )
                    } catch (_: Exception) {
                        if (cont.isActive) cont.resume(emptyList())
                    }
                }
            } else {
                runCatching {
                    @Suppress("DEPRECATION")
                    geocoder.getFromLocationName(query, maxResults, minLat, minLng, maxLat, maxLng)
                        .orEmpty()
                }.getOrDefault(emptyList())
            }
        }.orEmpty()
    }

    private suspend fun reverseGeocodeWithAndroidGeocoder(coordinate: GeoCoordinate): String? {
        if (!Geocoder.isPresent()) return null
        val geocoder = Geocoder(appContext, Locale("vi", "VN"))
        val addresses = withTimeoutOrNull(3_500L) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                suspendCancellableCoroutine { cont ->
                    try {
                        geocoder.getFromLocation(
                            coordinate.lat,
                            coordinate.lng,
                            1,
                            object : Geocoder.GeocodeListener {
                                override fun onGeocode(list: MutableList<Address>) {
                                    if (cont.isActive) cont.resume(list)
                                }

                                override fun onError(errorMessage: String?) {
                                    if (cont.isActive) cont.resume(emptyList())
                                }
                            }
                        )
                    } catch (_: Exception) {
                        if (cont.isActive) cont.resume(emptyList())
                    }
                }
            } else {
                runCatching {
                    @Suppress("DEPRECATION")
                    geocoder.getFromLocation(coordinate.lat, coordinate.lng, 1).orEmpty()
                }.getOrDefault(emptyList())
            }
        }.orEmpty()

        val first = addresses.firstOrNull() ?: return null
        val line0 = first.getAddressLine(0)?.trim()
        if (!line0.isNullOrEmpty()) {
            return line0
                .removeSuffix(", Việt Nam")
                .removeSuffix(", Vietnam")
                .trim()
        }
        val parts = listOfNotNull(
            first.featureName?.trim(),
            first.thoroughfare?.trim(),
            first.subLocality?.trim(),
            first.subAdminArea?.trim(),
            first.adminArea?.trim()
        ).filter { it.isNotEmpty() }.distinct()
        return parts.joinToString(", ").ifEmpty { null }
    }

    private fun addressToSuggestion(address: Address, suffix: String): PlaceSuggestion? {
        if (!address.hasLatitude() || !address.hasLongitude()) return null
        val lat = address.latitude
        val lng = address.longitude
        if (!isValidLatLng(lat, lng)) return null

        val fullLine = address.getAddressLine(0)
            ?.trim()
            ?.removeSuffix(", Việt Nam")
            ?.removeSuffix(", Vietnam")
            ?.trim()
            .orEmpty()

        val parts = fullLine.split(",").map { it.trim() }.filter { it.isNotEmpty() }
        val streetPrimary = listOfNotNull(
            address.subThoroughfare?.trim()?.takeIf { it.isNotEmpty() },
            address.thoroughfare?.trim()?.takeIf { it.isNotEmpty() }
        ).joinToString(" ")

        val title = when {
            parts.isNotEmpty() -> parts.first()
            streetPrimary.isNotEmpty() -> streetPrimary
            !address.featureName.isNullOrBlank() -> address.featureName.trim()
            else -> return null
        }
        val subtitle = when {
            parts.size > 1 -> parts.drop(1).joinToString(", ")
            else -> listOfNotNull(
                address.subLocality?.trim(),
                address.subAdminArea?.trim(),
                address.adminArea?.trim()
            ).filter { it.isNotEmpty() && !it.equals(title, ignoreCase = true) }
                .distinct()
                .joinToString(", ")
                .ifEmpty { "Việt Nam" }
        }

        return PlaceSuggestion(
            id = "ggeo_${suffix}_${lat}_$lng",
            title = title,
            subtitle = subtitle,
            coordinate = GeoCoordinate(lat = lat, lng = lng)
        )
    }

    private fun searchWithPhoton(
        query: String,
        biasCenter: GeoCoordinate
    ): List<PlaceSuggestion> {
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
            .filter { it.isNotEmpty() }

        val deduped = mutableListOf<PlaceSuggestion>()
        for (candidate in items) {
            val isDup = deduped.any { existing ->
                approxDistanceMeters(existing.coordinate, candidate.coordinate) < 60.0 &&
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
            // Strongly prioritize Android Google Geocoder results (exact Google Maps Vietnamese house numbers!)
            when {
                item.id.startsWith("ggeo_") -> score += 45.0
                item.id.startsWith("nom_") -> score += 8.0
            }
            val distKm = approxDistanceMeters(biasCenter, item.coordinate) / 1000.0
            score += (35.0 / (1.0 + distKm / 12.0))
            score
        }
    }

    /**
     * Reverse geocodes a coordinate using Android's Google Geocoder FIRST (exact Vietnamese
     * street/house-number alignment with Google Maps), falling back to Nominatim if unavailable.
     */
    suspend fun reverseGeocode(coordinate: GeoCoordinate): String? = withContext(Dispatchers.IO) {
        val googleLabel = reverseGeocodeWithAndroidGeocoder(coordinate)
        if (!googleLabel.isNullOrBlank()) {
            return@withContext googleLabel
        }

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
     * When [originBearingDegrees] is provided (e.g. live wrong-way / off-route rerouting),
     * passes OSRM's `bearings` + `continue_straight=true` so navigation flexibly continues along
     * the vehicle's actual forward direction instead of forcing an awkward U-turn, with automatic
     * unconstrained fallback if no forward segment exists.
     */
    suspend fun fetchRoutes(
        origin: GeoCoordinate,
        destination: GeoCoordinate,
        destinationName: String,
        vehicleProfile: VehicleProfile,
        originBearingDegrees: Float? = null,
        preferContinueStraight: Boolean = false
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

            val parsedRoutes = if (originBearingDegrees != null) {
                val bearingInt = CardinalDirection.normalizeBearing(originBearingDegrees)
                    .roundToInt()
                    .coerceIn(0, 359)
                runCatching {
                    requestAndParseOsrmRoutes(
                        coordsPath = coordsPath,
                        destination = destination,
                        destinationName = destinationName,
                        vehicleProfile = vehicleProfile,
                        bearingsParam = "$bearingInt,65;",
                        continueStraight = true
                    )
                }.getOrElse {
                    // Graceful fallback without strict bearing constraint (e.g., dead-end street)
                    requestAndParseOsrmRoutes(
                        coordsPath = coordsPath,
                        destination = destination,
                        destinationName = destinationName,
                        vehicleProfile = vehicleProfile,
                        bearingsParam = null,
                        continueStraight = preferContinueStraight
                    )
                }
            } else {
                requestAndParseOsrmRoutes(
                    coordsPath = coordsPath,
                    destination = destination,
                    destinationName = destinationName,
                    vehicleProfile = vehicleProfile,
                    bearingsParam = null,
                    continueStraight = preferContinueStraight
                )
            }

            if (originBearingDegrees != null && parsedRoutes.size > 1) {
                val fastestSec = parsedRoutes.minOf { it.totalDurationSeconds }
                parsedRoutes
                    .sortedBy { route ->
                        val firstTurn = route.steps.getOrNull(1) ?: route.steps.firstOrNull()
                        val startsWithUturn = firstTurn?.kind == ManeuverKind.UTURN
                        val stepBearing = route.steps.firstOrNull()?.bearingAfterDegrees
                        val headingPenaltySec = if (stepBearing != null) {
                            val diff = angularDifferenceDegrees(originBearingDegrees, stepBearing)
                            when {
                                diff <= 55f -> 0.0
                                diff <= 105f -> 35.0
                                else -> 110.0
                            }
                        } else {
                            0.0
                        }
                        val uturnPenaltySec = if (startsWithUturn) 95.0 else 0.0
                        val withinFlexibleWindow = route.totalDurationSeconds <= fastestSec * 1.25 + 60.0
                        if (withinFlexibleWindow) {
                            route.totalDurationSeconds + headingPenaltySec + uturnPenaltySec
                        } else {
                            route.totalDurationSeconds + 180.0
                        }
                    }
                    .mapIndexed { idx, route -> route.copy(routeIndex = idx) }
            } else {
                parsedRoutes
                    .sortedBy { it.totalDurationSeconds }
                    .mapIndexed { idx, route -> route.copy(routeIndex = idx) }
            }
        }
    }

    private fun requestAndParseOsrmRoutes(
        coordsPath: String,
        destination: GeoCoordinate,
        destinationName: String,
        vehicleProfile: VehicleProfile,
        bearingsParam: String?,
        continueStraight: Boolean
    ): List<NavigationRoute> {
        val urlBuilder = "https://router.project-osrm.org/route/v1/driving/$coordsPath".toHttpUrl()
            .newBuilder()
            .addQueryParameter("alternatives", "3")
            .addQueryParameter("overview", "full")
            .addQueryParameter("geometries", "geojson")
            .addQueryParameter("steps", "true")
            .addQueryParameter("annotations", "false")
        if (bearingsParam != null) {
            urlBuilder.addQueryParameter("bearings", bearingsParam)
        }
        if (continueStraight) {
            urlBuilder.addQueryParameter("continue_straight", "true")
        }

        val body = executeGet(urlBuilder.build().toString())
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

        return parsedRoutes
    }

    private fun angularDifferenceDegrees(a: Float, b: Float): Float {
        var diff = abs(CardinalDirection.normalizeBearing(a) - CardinalDirection.normalizeBearing(b)) % 360f
        if (diff > 180f) diff = 360f - diff
        return diff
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
        private const val DESKTOP_CHROME_UA =
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Safari/537.36"
        private const val GOOGLE_CONSENT_COOKIE =
            "CONSENT=YES+cb.20210720-07-p0.en+FX+410; SOCS=CAESHAgBEhJnd3NfMjAyNDA1MjktMF9SQzIaAnZpIAEaBgiA_5uyBg"

        private val URL_REGEX = Regex("""https?://[^\s<>"]+""", RegexOption.IGNORE_CASE)
        private val GEO_URI_REGEX = Regex("""geo:([-+]?\d{1,2}\.\d+)\s*,\s*([-+]?\d{1,3}\.\d+)""", RegexOption.IGNORE_CASE)
        private val GEO_LABEL_REGEX = Regex("""\(([^)]+)\)""")
        private val GEO_QUERY_REGEX = Regex("""[?&]q=([^&]+)""", RegexOption.IGNORE_CASE)
        private val GMAP_3D4D_REGEX = Regex("""!3d(-?\d{1,2}\.\d+)!4d(-?\d{1,3}\.\d+)""")
        private val GMAP_QUERY_PARAM_REGEX = Regex(
            """(?:[?&](?:q|query|ll|destination|daddr|center)=)([-+]?\d{1,2}\.\d+)\s*(?:,|%2C)\s*([-+]?\d{1,3}\.\d+)""",
            RegexOption.IGNORE_CASE
        )
        private val GMAP_STATICMAP_MARKERS_REGEX = Regex(
            """staticmap\?[^"'\s>]*markers=[^"'\s>&]*?([-+]?\d{1,2}\.\d+)(?:,|%2C)([-+]?\d{1,3}\.\d+)""",
            RegexOption.IGNORE_CASE
        )
        private val GMAP_STATICMAP_CENTER_REGEX = Regex(
            """staticmap\?[^"'\s>]*center=([-+]?\d{1,2}\.\d+)(?:,|%2C)([-+]?\d{1,3}\.\d+)""",
            RegexOption.IGNORE_CASE
        )
        private val GMAP_APP_INIT_PIN_REGEX = Regex(
            """\[null\s*,\s*null\s*,\s*(-?\d{1,2}\.\d{4,})\s*,\s*(-?\d{1,3}\.\d{4,})\s*]"""
        )
        private val GMAP_META_NAME_REGEX = Regex(
            """<meta[^>]+(?:itemprop="name"|property="og:title")[^>]+content="([^"]+)"|<meta[^>]+content="([^"]+)"[^>]+(?:itemprop="name"|property="og:title")""",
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

        private fun decodeUrlSafely(url: String): String =
            runCatching { URLDecoder.decode(url, "UTF-8") }.getOrDefault(url)

        private fun unwrapConsentContinueUrl(url: String): String? {
            if (!url.contains("consent.google.", ignoreCase = true)) return null
            val httpUrl = url.toHttpUrlOrNull() ?: return null
            return httpUrl.queryParameter("continue")?.takeIf { it.startsWith("http", ignoreCase = true) }
        }

        private fun readResponseTextUpTo(reader: java.io.Reader?, maxChars: Int): String {
            if (reader == null) return ""
            val sb = StringBuilder()
            val buf = CharArray(8192)
            while (sb.length < maxChars) {
                val read = reader.read(buf, 0, minOf(buf.size, maxChars - sb.length))
                if (read <= 0) break
                sb.append(buf, 0, read)
            }
            return sb.toString()
        }

        private fun parseExactUrlPinCoordinate(url: String): GeoCoordinate? {
            // In a single Google Maps URL, !3d...!4d... is ALWAYS the exact pin (even when /@ is viewport)
            GMAP_3D4D_REGEX.findAll(url).lastOrNull()?.let { match ->
                val lat = match.groupValues[1].toDoubleOrNull()
                val lng = match.groupValues[2].toDoubleOrNull()
                if (isValidLatLng(lat, lng)) return GeoCoordinate(lat!!, lng!!)
            }
            GMAP_QUERY_PARAM_REGEX.find(url)?.let { match ->
                val lat = match.groupValues[1].toDoubleOrNull()
                val lng = match.groupValues[2].toDoubleOrNull()
                if (isValidLatLng(lat, lng)) return GeoCoordinate(lat!!, lng!!)
            }
            return null
        }

        private fun parseAtCoordinate(url: String): GeoCoordinate? {
            GMAP_AT_REGEX.find(url)?.let { match ->
                val lat = match.groupValues[1].toDoubleOrNull()
                val lng = match.groupValues[2].toDoubleOrNull()
                if (isValidLatLng(lat, lng)) return GeoCoordinate(lat!!, lng!!)
            }
            return null
        }

        /**
         * Strict Google Maps HTML pin extractor:
         * Priority 1: staticmap?markers=... (the exact red pin Google Maps draws on the preview card!)
         * Priority 2: staticmap?center=... (the exact center of the Google Maps share preview card!)
         * Priority 3: First !3d...!4d... match (the primary place, NEVER .lastOrNull() which hits nearby POIs!)
         * Priority 4: First APP_INITIALIZATION_STATE [null,null,lat,lng] pin tuple
         * Priority 5: /@lat,lng inside canonical/og:url
         */
        private fun parseStrictGoogleMapsHtmlCoordinate(html: String): GeoCoordinate? {
            GMAP_STATICMAP_MARKERS_REGEX.find(html)?.let { m ->
                val lat = m.groupValues[1].toDoubleOrNull()
                val lng = m.groupValues[2].toDoubleOrNull()
                if (isValidLatLng(lat, lng)) return GeoCoordinate(lat!!, lng!!)
            }

            GMAP_STATICMAP_CENTER_REGEX.find(html)?.let { m ->
                val lat = m.groupValues[1].toDoubleOrNull()
                val lng = m.groupValues[2].toDoubleOrNull()
                if (isValidLatLng(lat, lng)) return GeoCoordinate(lat!!, lng!!)
            }

            // Use FIRST match in HTML (primary target place — NOT last match which can be a nearby POI!)
            GMAP_3D4D_REGEX.find(html)?.let { m ->
                val lat = m.groupValues[1].toDoubleOrNull()
                val lng = m.groupValues[2].toDoubleOrNull()
                if (isValidLatLng(lat, lng)) return GeoCoordinate(lat!!, lng!!)
            }

            GMAP_APP_INIT_PIN_REGEX.find(html)?.let { m ->
                val lat = m.groupValues[1].toDoubleOrNull()
                val lng = m.groupValues[2].toDoubleOrNull()
                if (isValidLatLng(lat, lng)) return GeoCoordinate(lat!!, lng!!)
            }

            GMAP_AT_REGEX.find(html)?.let { m ->
                val lat = m.groupValues[1].toDoubleOrNull()
                val lng = m.groupValues[2].toDoubleOrNull()
                if (isValidLatLng(lat, lng)) return GeoCoordinate(lat!!, lng!!)
            }

            return null
        }

        private fun extractGoogleMapsMetaTitle(html: String): String? {
            val match = GMAP_META_NAME_REGEX.find(html) ?: return null
            val raw = match.groupValues[1].ifEmpty { match.groupValues[2] }
                .replace("&#39;", "'")
                .replace("&quot;", "\"")
                .replace("· Google Maps", "")
                .replace("- Google Maps", "")
                .replace("Google Maps", "")
                .trim()
                .trim('·', '-', ' ')
            return raw.takeIf { it.length >= 2 }
        }

        private fun extractSharedLabel(
            subjectLabel: String?,
            rawText: String?,
            dataUri: String?
        ): String? {
            val cleanedSubject = subjectLabel?.trim()
                ?.takeIf {
                    it.isNotEmpty() &&
                        !it.startsWith("http", ignoreCase = true) &&
                        !it.equals("Google Maps", ignoreCase = true) &&
                        parseDirectCoordinate(it) == null
                }
            if (cleanedSubject != null) return cleanedSubject

            if (!dataUri.isNullOrBlank()) {
                val decoded = decodeUrlSafely(dataUri)
                GEO_LABEL_REGEX.find(decoded)?.groupValues?.getOrNull(1)?.trim()
                    ?.takeIf { it.isNotEmpty() }
                    ?.let { return it }
            }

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
            val decoded = decodeUrlSafely(raw).replace('+', ' ').trim()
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

            // 1. Exact Google Maps pin (!3dlat!4dlng) — highest priority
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
            val decoded = decodeUrlSafely(raw)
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
