package ru.zaycelov.app.data.terrain

import ru.zaycelov.app.data.local.LocalCacheDataSource
import ru.zaycelov.app.data.spots.OsmShelterbeltDataSource
import ru.zaycelov.app.domain.model.GeoPoint
import ru.zaycelov.app.domain.model.HuntingSpot
import ru.zaycelov.app.domain.model.HuntingZonePolygon
import ru.zaycelov.app.domain.model.TerrainGrid

data class TerrainLoadResult(
    val grid: TerrainGrid,
    val isFromCache: Boolean,
    val discoveredShelterLines: List<List<GeoPoint>> = emptyList(),
    val osmRestrictedZones: List<HuntingZonePolygon> = emptyList(),
)

/**
 * Offline-first repository for Digital Elevation Models (DEM).
 * Caches computed [TerrainGrid] permanently per hunting ground so changing forecast hours (0–48h)
 * or working offline never re-requests DEM tiles.
 */
class TerrainRepository(
    private val demDataSource: DemDataSource,
    private val localCache: LocalCacheDataSource,
    private val osmShelterbeltSource: OsmShelterbeltDataSource? = null,
    private val clockMillis: () -> Long = { System.currentTimeMillis() },
) {
    suspend fun getTerrainForSpot(
        spot: HuntingSpot,
        forceRefresh: Boolean = false,
        gridResolution: Int? = null,
    ): Result<TerrainLoadResult> {
        val cached = localCache.getDemCache(spot.id)
        val cachedZones = localCache.getOsmZonesCache(spot.id)
        val cachedShelters = localCache.getOsmSheltersCache(spot.id)
        if (!forceRefresh && cached != null) {
            val zones = if (cachedZones != null) {
                cachedZones
            } else if (osmShelterbeltSource != null) {
                val fetched = osmShelterbeltSource.fetchRestrictedZones(
                    cached.minLat,
                    cached.maxLat,
                    cached.minLon,
                    cached.maxLon,
                )
                localCache.saveOsmZonesCache(spot.id, fetched)
                fetched
            } else {
                emptyList()
            }
            val shelters = if (cachedShelters != null) {
                cachedShelters
            } else if (spot.landCoverHint.shelterLines.isEmpty() && osmShelterbeltSource != null) {
                val fetched = osmShelterbeltSource.fetchShelterLines(
                    cached.minLat,
                    cached.maxLat,
                    cached.minLon,
                    cached.maxLon,
                )
                localCache.saveOsmSheltersCache(spot.id, fetched)
                fetched
            } else {
                spot.landCoverHint.shelterLines
            }
            return Result.success(
                TerrainLoadResult(
                    grid = cached,
                    isFromCache = true,
                    discoveredShelterLines = shelters,
                    osmRestrictedZones = zones,
                ),
            )
        }

        return runCatching {
            val lats = spot.polygon.map { it.lat }
            val lons = spot.polygon.map { it.lon }
            val latSpan = (lats.max() - lats.min()).coerceAtLeast(MIN_BBOX_SPAN_DEG)
            val lonSpan = (lons.max() - lons.min()).coerceAtLeast(MIN_BBOX_SPAN_DEG)
            val padLat = latSpan * BBOX_PADDING_RATIO
            val padLon = lonSpan * BBOX_PADDING_RATIO

            val minLat = lats.min() - padLat
            val maxLat = lats.max() + padLat
            val minLon = lons.min() - padLon
            val maxLon = lons.max() + padLon

            val areaHa = GeoPoint.polygonAreaHectares(spot.polygon)
            val targetResolution = gridResolution ?: when {
                areaHa > 4_000.0 -> LARGE_SPOT_GRID_RESOLUTION
                areaHa > 1_200.0 -> MEDIUM_SPOT_GRID_RESOLUTION
                else -> DEFAULT_GRID_RESOLUTION
            }

            // Enrich spots with real OSM shelterbelts & canals when none are defined
            val osmLines = if (spot.landCoverHint.shelterLines.isEmpty() && osmShelterbeltSource != null) {
                osmShelterbeltSource.fetchShelterLines(minLat, maxLat, minLon, maxLon).also {
                    localCache.saveOsmSheltersCache(spot.id, it)
                }
            } else {
                spot.landCoverHint.shelterLines
            }
            val effectiveSpot = if (osmLines.isNotEmpty()) {
                spot.copy(
                    landCoverHint = spot.landCoverHint.copy(
                        shelterLines = osmLines,
                        hasEdgeShelterbelt = true,
                    ),
                )
            } else {
                spot
            }

            val osmZones = osmShelterbeltSource?.fetchRestrictedZones(minLat, maxLat, minLon, maxLon)
                .orEmpty()
            localCache.saveOsmZonesCache(spot.id, osmZones)

            val (rawMatrix, sourceName) = demDataSource.fetchElevationMatrix(
                spot = effectiveSpot,
                rows = targetResolution,
                cols = targetResolution,
                minLat = minLat,
                maxLat = maxLat,
                minLon = minLon,
                maxLon = maxLon,
            )

            val grid = TerrainAnalyzer.buildTerrainGrid(
                spot = effectiveSpot,
                rawElevations = rawMatrix,
                minLat = minLat,
                maxLat = maxLat,
                minLon = minLon,
                maxLon = maxLon,
                sourceName = sourceName,
                fetchedAtEpochMillis = clockMillis(),
            )
            localCache.saveDemCache(grid)
            TerrainLoadResult(
                grid = grid,
                isFromCache = false,
                discoveredShelterLines = osmLines,
                osmRestrictedZones = osmZones,
            )
        }.recoverCatching { err ->
            if (cached != null) {
                TerrainLoadResult(
                    grid = cached,
                    isFromCache = true,
                    osmRestrictedZones = cachedZones.orEmpty(),
                )
            } else {
                throw err
            }
        }
    }

    companion object {
        const val DEFAULT_GRID_RESOLUTION = 24
        const val MEDIUM_SPOT_GRID_RESOLUTION = 30
        const val LARGE_SPOT_GRID_RESOLUTION = 36
        private const val MIN_BBOX_SPAN_DEG = 0.008
        private const val BBOX_PADDING_RATIO = 0.08
    }
}
