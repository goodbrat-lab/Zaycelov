package ru.zaycelov.app.domain.model

import kotlinx.serialization.Serializable

/**
 * Geomorphological landform derived from DEM Topographic Position Index (TPI) and slope.
 */
@Serializable
enum class LandformType {
    /** Deep local depression, gully, ravine bottom, canal or ditch (балка, лощина, канава). */
    RAVINE,

    /** Gentle local depression or lower slope foot (низина, подножие). */
    LOWLAND,

    /** Flat plain with minimal slope (ровное поле / плакор). */
    PLAIN,

    /** Inclined hillside / gully wall (склон балки или увалов). */
    SLOPE,

    /** Local knoll or upper slope shoulder (бугор, возвышенность). */
    HILLTOP,

    /** Pronounced local crest or watershed ridge (гребень, водораздел). */
    RIDGE,
}

/**
 * Single raster cell of the Digital Elevation Model (DEM) with precomputed terrain derivatives.
 */
@Serializable
data class TerrainCell(
    val row: Int,
    val col: Int,
    val center: GeoPoint,
    /** Absolute elevation above sea level (meters). */
    val elevationM: Double,
    /** Elevation relative to the hunting ground mean elevation (meters). */
    val relativeElevationM: Double,
    /** Normalized elevation position inside the hunting ground [0.0 = lowest, 1.0 = highest]. */
    val normalizedRelief: Double,
    /** Terrain slope steepness in degrees [0..90]. */
    val slopeDegrees: Double,
    /** Downhill slope aspect in degrees clockwise from North [0..360). */
    val aspectDegrees: Double,
    /** Topographic Position Index: elevation minus local neighborhood mean (meters). */
    val tpiM: Double,
    /** Classified landform category. */
    val landform: LandformType,
    /** Distance in meters to the nearest hunting ground boundary or shelterbelt line. */
    val distanceToEdgeM: Double,
    /** Whether cell center lies inside the selected hunting ground polygon. */
    val insidePolygon: Boolean,
)

/**
 * Cached DEM elevation & geomorphology grid for a specific hunting ground.
 */
@Serializable
data class TerrainGrid(
    val spotId: String,
    val rows: Int,
    val cols: Int,
    val minLat: Double,
    val maxLat: Double,
    val minLon: Double,
    val maxLon: Double,
    val cellWidthM: Double,
    val cellHeightM: Double,
    val minElevationM: Double,
    val maxElevationM: Double,
    val meanElevationM: Double,
    val sourceName: String,
    val fetchedAtEpochMillis: Long,
    val cells: List<TerrainCell>,
) {
    fun cellAt(row: Int, col: Int): TerrainCell? {
        if (row !in 0 until rows || col !in 0 until cols) return null
        return cells[row * cols + col]
    }
}
