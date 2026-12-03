package ru.zaycelov.app.data.spots

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import ru.zaycelov.app.data.local.LocalCacheDataSource
import ru.zaycelov.app.domain.model.FieldWaypoint
import ru.zaycelov.app.domain.model.FieldWaypointType
import ru.zaycelov.app.domain.model.GeoPoint
import ru.zaycelov.app.domain.model.HuntScenario
import ru.zaycelov.app.domain.model.HuntingSpot
import ru.zaycelov.app.domain.model.HuntingZonePolygon
import ru.zaycelov.app.domain.model.LandCoverHint
import ru.zaycelov.app.domain.model.LandCoverType
import ru.zaycelov.app.domain.model.RegionKrai
import ru.zaycelov.app.domain.model.ZoneLegalStatus
import java.util.UUID

/**
 * Repository managing preset Public Hunting Grounds (ООУ Юга России),
 * user-drawn polygons («Моё угодье»), and saved hunting scenarios.
 */
class SpotsRepository(
    private val localCache: LocalCacheDataSource,
    private val clockMillis: () -> Long = { System.currentTimeMillis() },
) {
    val presetSpots: List<HuntingSpot> = PresetSpotsCatalog.presets

    val customSpotsFlow: Flow<List<HuntingSpot>> = localCache.customSpotsFlow

    val allSpotsFlow: Flow<List<HuntingSpot>> = localCache.customSpotsFlow.map { custom ->
        custom + presetSpots
    }

    val scenariosFlow: Flow<List<HuntScenario>> = localCache.scenariosFlow

    val waypointsFlow: Flow<List<FieldWaypoint>> = localCache.waypointsFlow

    val regionalZonesFlow: Flow<List<HuntingZonePolygon>> = localCache.regionalZonesFlow.map { userZones ->
        PresetProhibitedZones.baselineProhibitedZones +
            PrivateHuntingGroundsCatalog.regionalLeasedGrounds +
            userZones
    }

    suspend fun createCustomSpot(
        name: String,
        polygon: List<GeoPoint>,
        dominantType: LandCoverType,
        hasEdgeShelterbelt: Boolean,
    ): HuntingSpot {
        require(polygon.size >= 3) { "Polygon must contain at least 3 vertices" }
        val cleanName = name.trim().ifEmpty { "Моё угодье" }
        val spot = HuntingSpot(
            id = "custom_${UUID.randomUUID().toString().take(8)}",
            name = cleanName,
            nameEn = cleanName,
            region = RegionKrai.CUSTOM,
            descriptionRu = "Пользовательский участок (${polygon.size} верш.)",
            descriptionEn = "User polygon (${polygon.size} vertices)",
            isPresetOou = false,
            polygon = polygon,
            landCoverHint = LandCoverHint(
                dominantType = dominantType,
                hasEdgeShelterbelt = hasEdgeShelterbelt,
            ),
            createdAtEpochMillis = clockMillis(),
        )
        localCache.saveCustomSpot(spot)
        return spot
    }

    suspend fun deleteCustomSpot(spotId: String) {
        localCache.deleteCustomSpot(spotId)
    }

    suspend fun updateCustomSpot(spot: HuntingSpot) {
        localCache.saveCustomSpot(spot)
    }

    suspend fun saveScenario(scenario: HuntScenario) {
        localCache.saveScenario(scenario)
    }

    suspend fun deleteScenario(scenarioId: String) {
        localCache.deleteScenario(scenarioId)
    }

    suspend fun addWaypoint(
        type: FieldWaypointType,
        title: String,
        location: GeoPoint,
        weatherNote: String,
        speciesId: String = "",
        notes: String = "",
        fieldCropOverride: LandCoverType? = null,
    ): FieldWaypoint {
        val wp = FieldWaypoint(
            id = if (type == FieldWaypointType.CAR_PARKING) {
                "car_parking_active"
            } else {
                "wp_${UUID.randomUUID().toString().take(8)}"
            },
            type = type,
            title = title,
            location = location,
            weatherNote = weatherNote,
            speciesId = speciesId,
            notes = notes,
            fieldCropOverride = fieldCropOverride,
            createdAtEpochMillis = clockMillis(),
        )
        localCache.saveWaypoint(wp)
        return wp
    }

    suspend fun deleteWaypoint(waypointId: String) {
        localCache.deleteWaypoint(waypointId)
    }

    suspend fun addRegionalZones(
        imported: List<ImportedPolygon>,
        status: ZoneLegalStatus,
    ): Int {
        val zones = imported.map { poly ->
            HuntingZonePolygon(
                id = "rz_${UUID.randomUUID().toString().take(8)}",
                name = poly.name,
                status = status,
                polygon = poly.vertices,
                holes = poly.holes,
                isAutoOsm = false,
            )
        }
        if (zones.isNotEmpty()) {
            localCache.saveRegionalZones(zones)
        }
        return zones.size
    }

    suspend fun deleteRegionalZone(zoneId: String) {
        localCache.deleteRegionalZone(zoneId)
    }
}
