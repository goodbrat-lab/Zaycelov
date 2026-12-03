package ru.zaycelov.app.domain.model

import kotlinx.serialization.Serializable
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Geographic coordinate in WGS84 degrees.
 */
@Serializable
data class GeoPoint(
    val lat: Double,
    val lon: Double,
) {
    /**
     * Haversine distance to [other] in meters.
     */
    fun distanceMetersTo(other: GeoPoint): Double {
        val dLat = Math.toRadians(other.lat - lat)
        val dLon = Math.toRadians(other.lon - lon)
        val radLat1 = Math.toRadians(lat)
        val radLat2 = Math.toRadians(other.lat)
        val a = sin(dLat / 2.0) * sin(dLat / 2.0) +
            cos(radLat1) * cos(radLat2) * sin(dLon / 2.0) * sin(dLon / 2.0)
        val c = 2.0 * atan2(sqrt(a), sqrt(max(0.0, 1.0 - a)))
        return EARTH_RADIUS_METERS * c
    }

    /**
     * Initial forward compass bearing to [other] in degrees clockwise from North [0..360).
     */
    fun bearingDegreesTo(other: GeoPoint): Double {
        val lat1 = Math.toRadians(lat)
        val lat2 = Math.toRadians(other.lat)
        val dLon = Math.toRadians(other.lon - lon)
        val y = sin(dLon) * cos(lat2)
        val x = cos(lat1) * sin(lat2) - sin(lat1) * cos(lat2) * cos(dLon)
        val deg = Math.toDegrees(atan2(y, x))
        return ((deg % 360.0) + 360.0) % 360.0
    }

    companion object {
        const val EARTH_RADIUS_METERS = 6_371_000.0
        private const val METERS_PER_DEGREE_LAT = 111_320.0

        /**
         * Computes arithmetic centroid of a polygon (excluding duplicate closing vertex if present).
         */
        fun centroid(polygon: List<GeoPoint>): GeoPoint {
            if (polygon.isEmpty()) return GeoPoint(45.05, 40.50)
            val pts = if (polygon.size > 1 && polygon.first() == polygon.last()) {
                polygon.dropLast(1)
            } else {
                polygon
            }
            val avgLat = pts.sumOf { it.lat } / pts.size
            val avgLon = pts.sumOf { it.lon } / pts.size
            return GeoPoint(avgLat, avgLon)
        }

        /**
         * Ray-casting point-in-polygon check. Returns true if [point] lies inside [polygon].
         */
        fun isPointInPolygon(point: GeoPoint, polygon: List<GeoPoint>): Boolean {
            if (polygon.size < 3) return true
            var inside = false
            var j = polygon.lastIndex
            for (i in polygon.indices) {
                val xi = polygon[i].lon
                val yi = polygon[i].lat
                val xj = polygon[j].lon
                val yj = polygon[j].lat
                val intersect = ((yi > point.lat) != (yj > point.lat)) &&
                    (point.lon < (xj - xi) * (point.lat - yi) / ((yj - yi).takeIf { it != 0.0 } ?: 1e-12) + xi)
                if (intersect) inside = !inside
                j = i
            }
            return inside
        }

        /**
         * Minimum metric distance from [point] to any segment of [polyline] (closed if [closed] is true).
         */
        fun distanceToPolylineMeters(
            point: GeoPoint,
            polyline: List<GeoPoint>,
            closed: Boolean = true,
        ): Double {
            if (polyline.isEmpty()) return Double.MAX_VALUE
            if (polyline.size == 1) return point.distanceMetersTo(polyline.first())

            val cosLat = cos(point.lat * PI / 180.0)
            val metersPerDegLon = METERS_PER_DEGREE_LAT * cosLat

            fun toLocalMeters(p: GeoPoint): Pair<Double, Double> {
                val x = (p.lon - point.lon) * metersPerDegLon
                val y = (p.lat - point.lat) * METERS_PER_DEGREE_LAT
                return x to y
            }

            var minDist = Double.MAX_VALUE
            val segmentCount = if (closed) polyline.size else polyline.size - 1
            for (i in 0 until segmentCount) {
                val a = toLocalMeters(polyline[i])
                val b = toLocalMeters(polyline[(i + 1) % polyline.size])
                val dx = b.first - a.first
                val dy = b.second - a.second
                val lenSq = dx * dx + dy * dy
                val dist = if (lenSq < 1e-9) {
                    hypot(a.first, a.second)
                } else {
                    val t = ((-a.first * dx - a.second * dy) / lenSq).coerceIn(0.0, 1.0)
                    val projX = a.first + t * dx
                    val projY = a.second + t * dy
                    hypot(projX, projY)
                }
                minDist = min(minDist, dist)
            }
            return minDist
        }

        /**
         * Ray-casting point-in-polygon check supporting inner cutout rings (holes such as OOPT/ZOOR/villages).
         */
        fun isPointInPolygonWithHoles(
            point: GeoPoint,
            outer: List<GeoPoint>,
            holes: List<List<GeoPoint>> = emptyList(),
        ): Boolean {
            if (!isPointInPolygon(point, outer)) return false
            for (hole in holes) {
                if (hole.size >= 3 && isPointInPolygon(point, hole)) {
                    return false
                }
            }
            return true
        }

        /**
         * Ramer-Douglas-Peucker geometric polyline simplification in metric space,
         * preserving river bends and road corners without cutting across boundaries.
         */
        fun simplifyDouglasPeucker(
            points: List<GeoPoint>,
            toleranceMeters: Double = 12.0,
            maxPoints: Int = 450,
        ): List<GeoPoint> {
            if (points.size <= 3) return points
            val kept = BooleanArray(points.size)
            kept[0] = true
            kept[points.lastIndex] = true

            fun dp(start: Int, end: Int, tol: Double) {
                if (end <= start + 1) return
                var maxDist = -1.0
                var maxIdx = -1
                val seg = listOf(points[start], points[end])
                for (i in (start + 1) until end) {
                    val d = distanceToPolylineMeters(points[i], seg, closed = false)
                    if (d > maxDist) {
                        maxDist = d
                        maxIdx = i
                    }
                }
                if (maxDist > tol && maxIdx != -1) {
                    kept[maxIdx] = true
                    dp(start, maxIdx, tol)
                    dp(maxIdx, end, tol)
                }
            }

            var tol = toleranceMeters
            var result: List<GeoPoint>
            do {
                kept.fill(false)
                kept[0] = true
                kept[points.lastIndex] = true
                dp(0, points.lastIndex, tol)
                result = points.indices.filter { kept[it] }.map { points[it] }
                tol *= 1.6
            } while (result.size > maxPoints && tol < 500.0)
            return if (result.size >= 3) result else points.take(3)
        }

        /**
         * Computes approximate polygon area in hectares (1 ha = 10,000 m²) via local equirectangular shoelace.
         */
        fun polygonAreaHectares(polygon: List<GeoPoint>): Double {
            if (polygon.size < 3) return 0.0
            val c = centroid(polygon)
            val cosLat = cos(c.lat * PI / 180.0)
            val metersPerDegLon = METERS_PER_DEGREE_LAT * cosLat
            var sum = 0.0
            for (i in polygon.indices) {
                val p1 = polygon[i]
                val p2 = polygon[(i + 1) % polygon.size]
                val x1 = (p1.lon - c.lon) * metersPerDegLon
                val y1 = (p1.lat - c.lat) * METERS_PER_DEGREE_LAT
                val x2 = (p2.lon - c.lon) * metersPerDegLon
                val y2 = (p2.lat - c.lat) * METERS_PER_DEGREE_LAT
                sum += (x1 * y2 - x2 * y1)
            }
            val areaSqMeters = kotlin.math.abs(sum) * 0.5
            return areaSqMeters / 10_000.0
        }
    }
}
