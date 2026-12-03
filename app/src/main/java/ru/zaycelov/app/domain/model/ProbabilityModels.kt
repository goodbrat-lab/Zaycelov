package ru.zaycelov.app.domain.model

import kotlinx.serialization.Serializable

@Serializable
enum class ConfidenceLevel {
    HIGH,
    MEDIUM,
    LOW,
}

@Serializable
enum class WeatherRegime {
    DRY_WARM,
    RAIN_DAMP,
    STRONG_WIND,
    FROST_SNOW,
    MILD_TRANSITION,
}

/**
 * Configurable weights for [ru.zaycelov.app.domain.logic.HareBeddingProbabilityEngine].
 * Every multiplier is user-editable in Settings and defaults to field-validated values
 * from Southern Russia (Kuban & Stavropol) hunting literature.
 */
@Serializable
data class HeuristicWeights(
    /** Weight for lowland/ravine shade preference in dry & warm weather (Section 3.2). */
    val dryWarmLowlandWeight: Double = DEFAULT_DRY_WARM_LOWLAND_WEIGHT,
    /** Weight for shifting from wet gullies onto dry knolls, slopes, and shelterbelts in rain/dampness (Section 3.2). */
    val rainHighGroundWeight: Double = DEFAULT_RAIN_HIGH_GROUND_WEIGHT,
    /** Weight for leeward slope & wind-shadow shelter during strong wind (Section 3.2). */
    val strongWindLeewardWeight: Double = DEFAULT_STRONG_WIND_LEEWARD_WEIGHT,
    /** Weight for deep thermal shelter (ditches, ravines, tall weeds) during frost & snow (Section 3.2). */
    val frostShelterWeight: Double = DEFAULT_FROST_SHELTER_WEIGHT,
    /** Weight for weathered old plowed soil at 80–150 m from shelterbelt/field edge (Section 3.3). */
    val oldPlowedOptimalBandWeight: Double = DEFAULT_OLD_PLOWED_BAND_WEIGHT,
    /** Weight for shelterbelt edges, dams, canals, and tall weeds cover (Section 3.3). */
    val coverAndEdgeWeight: Double = DEFAULT_COVER_AND_EDGE_WEIGHT,
    /** Penalty strength for open feeding fields (winter crops, stubble) away from cover (Section 3.3). */
    val openFeedingFieldPenaltyWeight: Double = DEFAULT_FEEDING_FIELD_PENALTY_WEIGHT,
) {
    companion object {
        /** Default multiplier (1.0 = calibrated baseline, adjustable 0.0..2.5 in UI). */
        const val DEFAULT_DRY_WARM_LOWLAND_WEIGHT = 1.0
        const val DEFAULT_RAIN_HIGH_GROUND_WEIGHT = 1.0
        const val DEFAULT_STRONG_WIND_LEEWARD_WEIGHT = 1.0
        const val DEFAULT_FROST_SHELTER_WEIGHT = 1.0
        const val DEFAULT_OLD_PLOWED_BAND_WEIGHT = 1.0
        const val DEFAULT_COVER_AND_EDGE_WEIGHT = 1.0
        const val DEFAULT_FEEDING_FIELD_PENALTY_WEIGHT = 1.0

        const val MIN_USER_WEIGHT = 0.0
        const val MAX_USER_WEIGHT = 2.0
    }
}

/**
 * Calculated bedding probability [0.0..1.0] for a single DEM grid cell.
 */
data class ProbabilityCell(
    val row: Int,
    val col: Int,
    val center: GeoPoint,
    val probability: Double,
    val insidePolygon: Boolean,
    val dominantFactorRu: String,
    val dominantFactorEn: String,
)

/**
 * One of the top spatially separated priority bedding zones (① ② ③) in a hunting ground.
 */
data class HotspotZone(
    val rank: Int,
    val center: GeoPoint,
    val probability: Double,
    val dominantFactorRu: String,
    val dominantFactorEn: String,
)

/**
 * Output of [ru.zaycelov.app.domain.logic.HareBeddingProbabilityEngine] for a hunting ground and hour slice.
 */
data class ProbabilityGrid(
    val spotId: String,
    val hourOffset: Int,
    val rows: Int,
    val cols: Int,
    val minLat: Double,
    val maxLat: Double,
    val minLon: Double,
    val maxLon: Double,
    val cells: List<ProbabilityCell>,
    val maxProbability: Double,
    val meanProbability: Double,
    val hotspotCenter: GeoPoint?,
    val topHotspots: List<HotspotZone> = emptyList(),
    val regime: WeatherRegime,
    val confidence: ConfidenceLevel,
    val explanationRu: String,
    val explanationEn: String,
    val tacticalAdviceRu: String,
    val tacticalAdviceEn: String,
) {
    fun cellAt(row: Int, col: Int): ProbabilityCell? {
        if (row !in 0 until rows || col !in 0 until cols) return null
        return cells[row * cols + col]
    }
}
