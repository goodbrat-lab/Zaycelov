package ru.zaycelov.app.data.terrain

import ru.zaycelov.app.domain.model.GeoPoint
import ru.zaycelov.app.domain.model.HuntingSpot
import ru.zaycelov.app.domain.model.LandformType
import ru.zaycelov.app.domain.model.TerrainCell
import ru.zaycelov.app.domain.model.TerrainGrid
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min

/**
 * Computes geomorphological derivatives from a raw DEM elevation matrix:
 * - Absolute & relative elevation
 * - Slope steepness (degrees) & downhill aspect (degrees clockwise from North) via Horn's 3x3 method
 * - Topographic Position Index (TPI) for local lowlands/ravines vs hilltops/ridges
 * - Distance to polygon boundaries and shelterbelt lines.
 */
object TerrainAnalyzer {

    private const val METERS_PER_DEG_LAT = 111_320.0

    /** TPI threshold (meters below local neighborhood) for deep ravine / gully bottom. */
    const val TPI_RAVINE_THRESHOLD_M = -2.2

    /** TPI threshold (meters below local neighborhood) for gentle lowland / hollow. */
    const val TPI_LOWLAND_THRESHOLD_M = -0.65

    /** TPI threshold (meters above local neighborhood) for local knoll / hilltop. */
    const val TPI_HILLTOP_THRESHOLD_M = 0.65

    /** TPI threshold (meters above local neighborhood) for pronounced ridge / crest. */
    const val TPI_RIDGE_THRESHOLD_M = 2.2

    /** Minimum slope in degrees to classify a mid-elevation cell as an inclined slope rather than plain. */
    const val SLOPE_INCLINED_THRESHOLD_DEG = 2.0

    /** Target metric radius for TPI local relief neighborhood (~260 m gully/knoll scale). */
    private const val TPI_TARGET_RADIUS_M = 260.0

    /** Neutral open-field distance used when no real shelterbelt lines exist inside the sector. */
    const val OPEN_FIELD_NEUTRAL_EDGE_DIST_M = 220.0

    fun buildTerrainGrid(
        spot: HuntingSpot,
        rawElevations: Array<DoubleArray>,
        minLat: Double,
        maxLat: Double,
        minLon: Double,
        maxLon: Double,
        sourceName: String,
        fetchedAtEpochMillis: Long,
    ): TerrainGrid {
        val rows = rawElevations.size
        require(rows >= 3) { "DEM grid requires at least 3 rows" }
        val cols = rawElevations[0].size
        require(cols >= 3) { "DEM grid requires at least 3 cols" }

        val midLatRad = ((minLat + maxLat) * 0.5) * PI / 180.0
        val cellHeightM = (((maxLat - minLat) / (rows - 1)) * METERS_PER_DEG_LAT).coerceAtLeast(5.0)
        val cellWidthM = (((maxLon - minLon) / (cols - 1)) * METERS_PER_DEG_LAT * cos(midLatRad)).coerceAtLeast(5.0)

        val insideFlags = Array(rows) { BooleanArray(cols) }
        var sumElev = 0.0
        var minElev = Double.POSITIVE_INFINITY
        var maxElev = Double.NEGATIVE_INFINITY
        var countInside = 0

        for (r in 0 until rows) {
            val lat = maxLat - (r.toDouble() / (rows - 1)) * (maxLat - minLat)
            for (c in 0 until cols) {
                val lon = minLon + (c.toDouble() / (cols - 1)) * (maxLon - minLon)
                val pt = GeoPoint(lat, lon)
                val inside = GeoPoint.isPointInPolygon(pt, spot.polygon)
                insideFlags[r][c] = inside
                if (inside) {
                    val z = rawElevations[r][c]
                    sumElev += z
                    minElev = min(minElev, z)
                    maxElev = max(maxElev, z)
                    countInside++
                }
            }
        }

        if (countInside == 0) {
            for (r in 0 until rows) {
                for (c in 0 until cols) {
                    val z = rawElevations[r][c]
                    sumElev += z
                    minElev = min(minElev, z)
                    maxElev = max(maxElev, z)
                    countInside++
                }
            }
        }

        val meanElev = sumElev / countInside.coerceAtLeast(1)
        val reliefSpan = (maxElev - minElev).coerceAtLeast(1.0)

        val avgCellM = ((cellWidthM + cellHeightM) * 0.5).coerceAtLeast(10.0)
        val tpiRadiusCells = (TPI_TARGET_RADIUS_M / avgCellM).toInt().coerceIn(1, 5)

        val cells = ArrayList<TerrainCell>(rows * cols)
        for (r in 0 until rows) {
            val lat = maxLat - (r.toDouble() / (rows - 1)) * (maxLat - minLat)
            for (c in 0 until cols) {
                val lon = minLon + (c.toDouble() / (cols - 1)) * (maxLon - minLon)
                val point = GeoPoint(lat, lon)
                val z = rawElevations[r][c]

                val (slopeDeg, aspectDeg) = computeSlopeAndAspectHorn(
                    elev = rawElevations,
                    row = r,
                    col = c,
                    dxM = cellWidthM,
                    dyM = cellHeightM,
                )
                val tpi = computeLocalTpi(rawElevations, r, c, tpiRadiusCells)
                val landform = classifyLandform(tpi, slopeDeg)

                val shelterLineDist = spot.landCoverHint.shelterLines.minOfOrNull { line ->
                    GeoPoint.distanceToPolylineMeters(point, line, closed = false)
                }
                // Only real physical shelterbelts/canals count as cover edges; never treat an arbitrary
                // drawn polygon frame in bare steppe as a fake windbreak edge.
                val distToEdge = shelterLineDist ?: OPEN_FIELD_NEUTRAL_EDGE_DIST_M

                cells.add(
                    TerrainCell(
                        row = r,
                        col = c,
                        center = point,
                        elevationM = z,
                        relativeElevationM = z - meanElev,
                        normalizedRelief = ((z - minElev) / reliefSpan).coerceIn(0.0, 1.0),
                        slopeDegrees = slopeDeg,
                        aspectDegrees = aspectDeg,
                        tpiM = tpi,
                        landform = landform,
                        distanceToEdgeM = distToEdge,
                        insidePolygon = insideFlags[r][c],
                    ),
                )
            }
        }

        return TerrainGrid(
            spotId = spot.id,
            rows = rows,
            cols = cols,
            minLat = minLat,
            maxLat = maxLat,
            minLon = minLon,
            maxLon = maxLon,
            cellWidthM = cellWidthM,
            cellHeightM = cellHeightM,
            minElevationM = minElev,
            maxElevationM = maxElev,
            meanElevationM = meanElev,
            sourceName = sourceName,
            fetchedAtEpochMillis = fetchedAtEpochMillis,
            cells = cells,
        )
    }

    /**
     * Horn's 3x3 finite-difference slope & aspect algorithm.
     * Row 0 is North (`maxLat`), Row `rows - 1` is South (`minLat`).
     * Returns `(slopeDegrees, downhillAspectDegreesClockwiseFromNorth)`.
     */
    fun computeSlopeAndAspectHorn(
        elev: Array<DoubleArray>,
        row: Int,
        col: Int,
        dxM: Double,
        dyM: Double,
    ): Pair<Double, Double> {
        val rows = elev.size
        val cols = elev[0].size

        fun z(r: Int, c: Int): Double {
            val rr = r.coerceIn(0, rows - 1)
            val cc = c.coerceIn(0, cols - 1)
            return elev[rr][cc]
        }

        // East minus West elevation derivative (positive = rises eastward)
        val dzDx = (
            (z(row - 1, col + 1) + 2.0 * z(row, col + 1) + z(row + 1, col + 1)) -
                (z(row - 1, col - 1) + 2.0 * z(row, col - 1) + z(row + 1, col - 1))
            ) / (8.0 * dxM)

        // North minus South elevation derivative (row - 1 is North, row + 1 is South)
        val dzDy = (
            (z(row - 1, col - 1) + 2.0 * z(row - 1, col) + z(row - 1, col + 1)) -
                (z(row + 1, col - 1) + 2.0 * z(row + 1, col) + z(row + 1, col + 1))
            ) / (8.0 * dyM)

        val gradMag = hypot(dzDx, dzDy)
        val slopeDeg = Math.toDegrees(atan2(gradMag, 1.0))

        if (gradMag < 1e-6) {
            return slopeDeg to 0.0
        }

        // Downhill vector points along (-dzDx, -dzDy) in (East, North) coordinates
        val downhillEast = -dzDx
        val downhillNorth = -dzDy
        val rawDeg = Math.toDegrees(atan2(downhillEast, downhillNorth))
        val aspectDeg = ((rawDeg % 360.0) + 360.0) % 360.0
        return slopeDeg to aspectDeg
    }

    private fun computeLocalTpi(
        elev: Array<DoubleArray>,
        row: Int,
        col: Int,
        radius: Int,
    ): Double {
        val rows = elev.size
        val cols = elev[0].size
        var sum = 0.0
        var count = 0
        for (r in max(0, row - radius)..min(rows - 1, row + radius)) {
            for (c in max(0, col - radius)..min(cols - 1, col + radius)) {
                if (r == row && c == col) continue
                sum += elev[r][c]
                count++
            }
        }
        if (count == 0) return 0.0
        return elev[row][col] - (sum / count)
    }

    fun classifyLandform(tpiM: Double, slopeDegrees: Double): LandformType {
        return when {
            tpiM <= TPI_RAVINE_THRESHOLD_M -> LandformType.RAVINE
            tpiM <= TPI_LOWLAND_THRESHOLD_M -> LandformType.LOWLAND
            tpiM >= TPI_RIDGE_THRESHOLD_M -> LandformType.RIDGE
            tpiM >= TPI_HILLTOP_THRESHOLD_M -> LandformType.HILLTOP
            slopeDegrees >= SLOPE_INCLINED_THRESHOLD_DEG -> LandformType.SLOPE
            else -> LandformType.PLAIN
        }
    }
}
