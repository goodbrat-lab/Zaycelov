package ru.zaycelov.app.domain.logic

import ru.zaycelov.app.domain.model.FieldWaypoint
import ru.zaycelov.app.domain.model.FieldWaypointType
import ru.zaycelov.app.domain.model.GeoPoint
import ru.zaycelov.app.domain.model.LandCoverType
import kotlin.math.exp

/**
 * Incorporates the hunter's real-world field observations (POIs: harvested game, sightings,
 * tracks, predator dens, and actual crop-state notes) directly into probability cell scoring.
 */
object FieldFeedbackEngine {

    private const val SIGHTING_RADIUS_M = 300.0
    private const val PREDATOR_RADIUS_M = 320.0
    private const val CROP_OVERRIDE_RADIUS_M = 240.0

    private val PREDATOR_SPECIES_IDS = setOf("fox_red", "fox_corsac", "jackal", "wolf")

    /**
     * Checks whether any hunter [FieldWaypoint] with a [FieldWaypoint.fieldCropOverride]
     * overrides the map's assumed land cover at [point].
     */
    fun resolveCropOverride(
        point: GeoPoint,
        waypoints: List<FieldWaypoint>,
    ): LandCoverType? {
        var bestDist = CROP_OVERRIDE_RADIUS_M
        var overrideType: LandCoverType? = null
        for (wp in waypoints) {
            val crop = wp.fieldCropOverride ?: continue
            val d = point.distanceMetersTo(wp.location)
            if (d <= bestDist) {
                bestDist = d
                overrideType = crop
            }
        }
        return overrideType
    }

    /**
     * Computes a signed probability adjustment (`-0.25..+0.25`) at [point] for [targetSpeciesId]
     * based on nearby hunter field POIs.
     */
    fun computeProbabilityDelta(
        point: GeoPoint,
        targetSpeciesId: String,
        waypoints: List<FieldWaypoint>,
    ): Pair<Double, String?> {
        if (waypoints.isEmpty()) return 0.0 to null
        val huntingPredator = targetSpeciesId in PREDATOR_SPECIES_IDS
        var delta = 0.0
        var noteRu: String? = null

        for (wp in waypoints) {
            if (wp.type == FieldWaypointType.CAR_PARKING) continue
            val dist = point.distanceMetersTo(wp.location)
            if (dist > 450.0) continue

            val wpSpecies = wp.speciesId.ifBlank { "hare_european" }
            val matchesTarget = wpSpecies == targetSpeciesId
            val isPredatorPoi = wp.type == FieldWaypointType.PREDATOR_DEN || wpSpecies in PREDATOR_SPECIES_IDS

            when (wp.type) {
                FieldWaypointType.GAME_HARVESTED,
                FieldWaypointType.HARE_FLUSH,
                -> {
                    if (matchesTarget && dist <= SIGHTING_RADIUS_M) {
                        val kernel = exp(-(dist * dist) / (2.0 * 140.0 * 140.0))
                        val boost = (if (wp.type == FieldWaypointType.GAME_HARVESTED) 0.22 else 0.16) * kernel
                        delta += boost
                        if (boost > 0.06) noteRu = "Ваша точка: ${wp.title}"
                    } else if (isPredatorPoi && !huntingPredator && dist <= PREDATOR_RADIUS_M) {
                        val kernel = exp(-(dist * dist) / (2.0 * 150.0 * 150.0))
                        delta -= 0.16 * kernel
                    }
                }

                FieldWaypointType.TRACKS_FEEDING -> {
                    if (matchesTarget && dist <= 380.0) {
                        val kernel = exp(-(dist * dist) / (2.0 * 180.0 * 180.0))
                        val boost = 0.13 * kernel
                        delta += boost
                        if (boost > 0.05 && noteRu == null) noteRu = "Следы/жировка: ${wp.title}"
                    }
                }

                FieldWaypointType.PREDATOR_DEN -> {
                    if (dist <= PREDATOR_RADIUS_M) {
                        val kernel = exp(-(dist * dist) / (2.0 * 150.0 * 150.0))
                        if (huntingPredator) {
                            delta += 0.20 * kernel
                            noteRu = "Подтверждённая нора/хищник"
                        } else {
                            delta -= 0.22 * kernel
                            noteRu = "Фактор хищника / беспокойства"
                        }
                    }
                }

                else -> Unit
            }
        }
        return delta.coerceIn(-0.26, 0.26) to noteRu
    }
}
