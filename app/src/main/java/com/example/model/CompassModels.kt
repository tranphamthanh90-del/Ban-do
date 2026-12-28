package com.example.model

import androidx.annotation.StringRes
import com.example.R
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

enum class MapOrientationMode {
    NORTH_UP,
    HEADING_UP
}

enum class CardinalDirection(
    @StringRes val fullNameRes: Int,
    @StringRes val shortCodeRes: Int
) {
    NORTH(R.string.dir_north, R.string.dir_short_n),
    NORTH_EAST(R.string.dir_north_east, R.string.dir_short_ne),
    EAST(R.string.dir_east, R.string.dir_short_e),
    SOUTH_EAST(R.string.dir_south_east, R.string.dir_short_se),
    SOUTH(R.string.dir_south, R.string.dir_short_s),
    SOUTH_WEST(R.string.dir_south_west, R.string.dir_short_sw),
    WEST(R.string.dir_west, R.string.dir_short_w),
    NORTH_WEST(R.string.dir_north_west, R.string.dir_short_nw);

    companion object {
        fun fromBearing(bearingDegrees: Float): CardinalDirection {
            val normalized = normalizeBearing(bearingDegrees)
            val sector = (((normalized + 22.5f) % 360f) / 45f).toInt().coerceIn(0, 7)
            return entries[sector]
        }

        fun normalizeBearing(degrees: Float): Float {
            val mod = degrees % 360f
            return if (mod < 0f) mod + 360f else mod
        }

        fun roundedDegrees(bearingDegrees: Float): Int {
            return normalizeBearing(bearingDegrees).roundToInt() % 360
        }

        fun computeBearing(from: GeoCoordinate, to: GeoCoordinate): Float {
            val lat1 = Math.toRadians(from.lat)
            val lat2 = Math.toRadians(to.lat)
            val dLng = Math.toRadians(to.lng - from.lng)
            val y = sin(dLng) * cos(lat2)
            val x = cos(lat1) * sin(lat2) - sin(lat1) * cos(lat2) * cos(dLng)
            val raw = Math.toDegrees(atan2(y, x)).toFloat()
            return normalizeBearing(raw)
        }
    }
}
