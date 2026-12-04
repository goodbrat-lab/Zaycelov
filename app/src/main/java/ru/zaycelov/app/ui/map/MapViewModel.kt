package ru.zaycelov.app.ui.map

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import ru.zaycelov.app.AppContainer
import ru.zaycelov.app.data.knowledge.GameSpeciesCatalog
import ru.zaycelov.app.data.local.AppLanguage
import ru.zaycelov.app.data.local.HuntingMethod
import ru.zaycelov.app.data.local.SettingsDataStore
import ru.zaycelov.app.data.local.UserSettings
import ru.zaycelov.app.data.local.WindSpeedUnit
import ru.zaycelov.app.data.maps.InstalledLocalMap
import ru.zaycelov.app.data.maps.LocalMapFormat
import ru.zaycelov.app.data.maps.LocalMapsRepository
import ru.zaycelov.app.data.spots.BoundaryFileImporter
import ru.zaycelov.app.data.spots.Mpr26OfficialStatus
import ru.zaycelov.app.data.spots.Mpr26RasterZoneSampler
import ru.zaycelov.app.data.spots.OfficialOverlayMode
import ru.zaycelov.app.data.spots.PresetProhibitedZones
import ru.zaycelov.app.data.spots.PresetSpotsCatalog
import ru.zaycelov.app.data.spots.SpotsRepository
import ru.zaycelov.app.data.terrain.OfflineTilePrefetcher
import ru.zaycelov.app.data.terrain.TerrainRepository
import ru.zaycelov.app.data.weather.WeatherRepository
import ru.zaycelov.app.domain.logic.GeofenceSafetyChecker
import ru.zaycelov.app.domain.logic.HareBeddingProbabilityEngine
import ru.zaycelov.app.domain.logic.NavigationRouteState
import ru.zaycelov.app.domain.logic.RouteNavigationEngine
import ru.zaycelov.app.domain.logic.RouteWaypoint
import ru.zaycelov.app.domain.logic.SolarLunarCalculator
import ru.zaycelov.app.domain.logic.SolarLunarInfo
import ru.zaycelov.app.domain.model.FieldWaypoint
import ru.zaycelov.app.domain.model.FieldWaypointType
import ru.zaycelov.app.domain.model.GeofenceSafetyAlert
import ru.zaycelov.app.domain.model.GeofenceSafetyStatus
import ru.zaycelov.app.domain.model.GeoPoint
import ru.zaycelov.app.domain.model.HuntScenario
import ru.zaycelov.app.domain.model.HuntingSpot
import ru.zaycelov.app.domain.model.HuntingZonePolygon
import ru.zaycelov.app.domain.model.LandCoverType
import ru.zaycelov.app.domain.model.LandformType
import ru.zaycelov.app.domain.model.ProbabilityGrid
import ru.zaycelov.app.domain.model.TerrainGrid
import ru.zaycelov.app.domain.model.WeatherSnapshot
import ru.zaycelov.app.domain.model.ZoneLegalStatus
import java.util.UUID
import kotlin.math.roundToInt

enum class LayerDisplayMode {
    HEATMAP_AND_ISOLINES,
    HEATMAP_ONLY,
    ISOLINES_ONLY,
    NONE,
}

enum class BaseMapStyle {
    TOPO_HILLSHADE_RU,
    SATELLITE,
    OSM_STANDARD,
    LOCAL_OFFLINE,
}

enum class CompareSlot {
    SLOT_A,
    SLOT_B,
}

data class InspectedCellInfo(
    val point: GeoPoint,
    val probability: Double,
    val elevationM: Double,
    val slopeDegrees: Double,
    val aspectDegrees: Double,
    val landform: LandformType,
    val distanceToEdgeM: Double,
    val dominantFactorRu: String,
    val dominantFactorEn: String,
    val officialCellStatus: Mpr26OfficialStatus = Mpr26OfficialStatus.UNKNOWN,
)

data class MapUiState(
    val allSpots: List<HuntingSpot> = PresetSpotsCatalog.presets,
    val selectedSpot: HuntingSpot = PresetSpotsCatalog.presets.first(),
    val terrainGrid: TerrainGrid? = null,
    val hourlyForecast: List<WeatherSnapshot> = emptyList(),
    val hourlyPeakProbabilities: List<Double> = emptyList(),
    val selectedHourOffset: Int = 0,
    val compareModeEnabled: Boolean = false,
    val compareHourA: Int = 0,
    val compareHourB: Int = 12,
    val activeCompareSlot: CompareSlot = CompareSlot.SLOT_A,
    val activeProbabilityGrid: ProbabilityGrid? = null,
    val compareGridA: ProbabilityGrid? = null,
    val compareGridB: ProbabilityGrid? = null,
    val heatmapGeoJson: String = ProbabilityGeoJsonBuilder.buildHeatmapGeoJson(null),
    val isolinesGeoJson: String = ProbabilityGeoJsonBuilder.buildIsolinesGeoJson(null),
    val regionalZones: List<HuntingZonePolygon> = PresetProhibitedZones.baselineProhibitedZones,
    val selectedMacroZone: HuntingZonePolygon? = null,
    val osmRestrictedZones: List<HuntingZonePolygon> = emptyList(),
    val localOsmZones: List<HuntingZonePolygon> = emptyList(),
    val localTopoVectorGeoJson: String = LocalMapsRepository.EMPTY_FEATURE_COLLECTION,
    val zonesGeoJson: String = ProbabilityGeoJsonBuilder.buildHuntingZonesGeoJson(
        PresetProhibitedZones.baselineProhibitedZones,
    ),
    val geofenceAlert: GeofenceSafetyAlert? = null,
    val boundaryGeoJson: String = ProbabilityGeoJsonBuilder.buildSpotBoundaryGeoJson(
        PresetSpotsCatalog.presets.first(),
        emptyList(),
        null,
    ),
    val layerDisplayMode: LayerDisplayMode = LayerDisplayMode.HEATMAP_AND_ISOLINES,
    val baseMapStyle: BaseMapStyle = BaseMapStyle.TOPO_HILLSHADE_RU,
    val isDrawingPolygon: Boolean = false,
    val isFourPointMode: Boolean = false,
    val draftVertices: List<GeoPoint> = emptyList(),
    val showSaveSpotDialog: Boolean = false,
    val inspectedCell: InspectedCellInfo? = null,
    val selectedWaypoint: FieldWaypoint? = null,
    val waypoints: List<FieldWaypoint> = emptyList(),
    val installedLocalMaps: List<InstalledLocalMap> = emptyList(),
    val isPrefetchingOffline: Boolean = false,
    val prefetchProgressText: String? = null,
    val isOfflineCache: Boolean = false,
    val staleHours: Long = 0L,
    val isLoading: Boolean = false,
    val errorMessage: String? = null,
    val snackbarMessage: String? = null,
    val cameraTarget: GeoPoint = PresetSpotsCatalog.presets.first().center,
    val cameraZoom: Double = 13.0,
    val cameraMoveVersion: Int = 1,
    val liveCameraCenter: GeoPoint = PresetSpotsCatalog.presets.first().center,
    val liveCameraZoom: Double = 13.0,
    val solarLunarInfo: SolarLunarInfo = SolarLunarCalculator.calculate(
        PresetSpotsCatalog.presets.first().center.lat,
        PresetSpotsCatalog.presets.first().center.lon,
    ),
    val userLocation: GeoPoint? = null,
    val isLiveGpsTracking: Boolean = false,
    val isLocating: Boolean = false,
    val routeState: NavigationRouteState = NavigationRouteState(),
    val routeGeoJson: String = LocalMapsRepository.EMPTY_FEATURE_COLLECTION,
    val userSettings: UserSettings = UserSettings(),
) {
    val activeWeather: WeatherSnapshot?
        get() {
            if (hourlyForecast.isEmpty()) return null
            val targetHour = if (compareModeEnabled) {
                if (activeCompareSlot == CompareSlot.SLOT_A) compareHourA else compareHourB
            } else {
                selectedHourOffset
            }
            return hourlyForecast.getOrNull(targetHour.coerceIn(0, hourlyForecast.lastIndex))
        }

    val weatherSliceA: WeatherSnapshot?
        get() = hourlyForecast.getOrNull(compareHourA.coerceIn(0, (hourlyForecast.size - 1).coerceAtLeast(0)))

    val weatherSliceB: WeatherSnapshot?
        get() = hourlyForecast.getOrNull(compareHourB.coerceIn(0, (hourlyForecast.size - 1).coerceAtLeast(0)))

    val carParkingWaypoint: FieldWaypoint?
        get() = waypoints.firstOrNull { it.type == FieldWaypointType.CAR_PARKING }

    val activeZones: List<HuntingZonePolygon>
        get() = regionalZones + osmRestrictedZones + localOsmZones
}

class MapViewModel(
    private val spotsRepository: SpotsRepository,
    private val weatherRepository: WeatherRepository,
    private val terrainRepository: TerrainRepository,
    private val offlineTilePrefetcher: OfflineTilePrefetcher,
    private val mpr26ZoneSampler: Mpr26RasterZoneSampler,
    private val localMapsRepository: LocalMapsRepository,
    private val settingsDataStore: SettingsDataStore,
    private val probabilityEngine: HareBeddingProbabilityEngine,
) : ViewModel() {

    private val _uiState = MutableStateFlow(MapUiState())
    val uiState: StateFlow<MapUiState> = _uiState.asStateFlow()

    private var loadSpotJob: Job? = null
    private var recalcJob: Job? = null
    private var sparklineJob: Job? = null
    private var prefetchJob: Job? = null
    private var hasAppliedInitialDefaultSpot = false

    init {
        viewModelScope.launch {
            spotsRepository.allSpotsFlow.collectLatest { spots ->
                _uiState.update { it.copy(allSpots = spots) }
                if (!hasAppliedInitialDefaultSpot) {
                    val defId = _uiState.value.userSettings.defaultSpotId
                    if (defId.isNotBlank()) {
                        val match = spots.firstOrNull { it.id == defId }
                        if (match != null) {
                            hasAppliedInitialDefaultSpot = true
                            selectSpot(match)
                        }
                    }
                }
            }
        }
        viewModelScope.launch {
            spotsRepository.waypointsFlow.collectLatest { waypoints ->
                _uiState.update { state ->
                    state.copy(
                        waypoints = waypoints,
                        boundaryGeoJson = ProbabilityGeoJsonBuilder.buildSpotBoundaryGeoJson(
                            spot = state.selectedSpot,
                            draftVertices = state.draftVertices,
                            hotspot = state.activeProbabilityGrid?.hotspotCenter,
                            topHotspots = state.activeProbabilityGrid?.topHotspots.orEmpty(),
                            userLocation = state.userLocation,
                            waypoints = waypoints,
                            inspectedPoint = state.inspectedCell?.point,
                        ),
                    )
                }
                recalculateProbabilityLayers(debounceMs = 0L)
                recompute48hSparkline()
            }
        }
        viewModelScope.launch {
            spotsRepository.regionalZonesFlow.collectLatest { zones ->
                _uiState.update { state ->
                    val combined = zones + state.osmRestrictedZones
                    val updatedAlert = state.userLocation?.let { loc ->
                        GeofenceSafetyChecker.evaluateHunterPosition(loc, state.selectedSpot, combined)
                    } ?: state.geofenceAlert
                    state.copy(
                        regionalZones = zones,
                        zonesGeoJson = ProbabilityGeoJsonBuilder.buildHuntingZonesGeoJson(combined),
                        geofenceAlert = updatedAlert,
                    )
                }
                recalculateProbabilityLayers(debounceMs = 0L)
                recompute48hSparkline()
            }
        }
        viewModelScope.launch {
            localMapsRepository.installedMapsFlow.collectLatest { maps ->
                _uiState.update { it.copy(installedLocalMaps = maps) }
            }
        }
        viewModelScope.launch {
            localMapsRepository.localVectorGeoJsonFlow.collectLatest { geo ->
                _uiState.update { it.copy(localTopoVectorGeoJson = geo) }
            }
        }
        viewModelScope.launch {
            localMapsRepository.localOsmZonesFlow.collectLatest { lZones ->
                _uiState.update { state ->
                    val combined = state.regionalZones + state.osmRestrictedZones + lZones
                    state.copy(
                        localOsmZones = lZones,
                        zonesGeoJson = ProbabilityGeoJsonBuilder.buildHuntingZonesGeoJson(combined),
                    )
                }
                recalculateProbabilityLayers(debounceMs = 0L)
            }
        }
        viewModelScope.launch {
            settingsDataStore.settingsFlow.collectLatest { settings ->
                _uiState.update { it.copy(userSettings = settings) }
                if (!hasAppliedInitialDefaultSpot && settings.defaultSpotId.isNotBlank()) {
                    val match = _uiState.value.allSpots.firstOrNull { it.id == settings.defaultSpotId }
                    if (match != null) {
                        hasAppliedInitialDefaultSpot = true
                        selectSpot(match)
                        return@collectLatest
                    }
                }
                recalculateProbabilityLayers(debounceMs = 0L)
                recompute48hSparkline()
            }
        }
        loadSpotData(_uiState.value.selectedSpot, forceRefresh = false, moveCamera = true)
    }

    fun setDefaultSpot(spot: HuntingSpot) {
        viewModelScope.launch {
            settingsDataStore.setDefaultSpotId(spot.id)
            _uiState.update {
                it.copy(
                    snackbarMessage = "★ Угодье по умолчанию: ${spot.name}",
                )
            }
        }
    }

    fun selectSpot(spot: HuntingSpot) {
        _uiState.update {
            it.copy(
                selectedSpot = spot,
                isDrawingPolygon = false,
                draftVertices = emptyList(),
                showSaveSpotDialog = false,
                inspectedCell = null,
                errorMessage = null,
                solarLunarInfo = SolarLunarCalculator.calculate(spot.center.lat, spot.center.lon),
            )
        }
        loadSpotData(spot, forceRefresh = false, moveCamera = true)
    }

    fun onCameraChanged(center: GeoPoint, zoom: Double) {
        _uiState.update {
            it.copy(
                liveCameraCenter = center,
                liveCameraZoom = zoom,
            )
        }
    }

    fun setHuntingMethod(method: HuntingMethod) {
        viewModelScope.launch {
            settingsDataStore.setHuntingMethod(method)
        }
    }

    fun setTargetSpeciesId(speciesId: String) {
        viewModelScope.launch {
            settingsDataStore.setTargetSpeciesId(speciesId)
        }
    }

    fun refreshCurrentSpot() {
        loadSpotData(_uiState.value.selectedSpot, forceRefresh = true, moveCamera = false)
    }

    fun setForecastHour(hourOffset: Int) {
        val clamped = hourOffset.coerceIn(0, 48)
        _uiState.update { state ->
            if (state.compareModeEnabled) {
                if (state.activeCompareSlot == CompareSlot.SLOT_A) {
                    state.copy(compareHourA = clamped)
                } else {
                    state.copy(compareHourB = clamped)
                }
            } else {
                state.copy(selectedHourOffset = clamped)
            }
        }
        recalculateProbabilityLayers(debounceMs = 45L)
    }

    fun toggleCompareMode() {
        _uiState.update { state ->
            val enabling = !state.compareModeEnabled
            val baseHour = state.selectedHourOffset
            val secondHour = (baseHour + 12).coerceAtMost(48).let {
                if (it == baseHour) (baseHour - 12).coerceAtLeast(0) else it
            }
            state.copy(
                compareModeEnabled = enabling,
                compareHourA = if (enabling) baseHour else state.compareHourA,
                compareHourB = if (enabling) secondHour else state.compareHourB,
                activeCompareSlot = CompareSlot.SLOT_A,
            )
        }
        recalculateProbabilityLayers(debounceMs = 0L)
    }

    fun toggleActiveCompareSlot() {
        _uiState.update { state ->
            val nextSlot = if (state.activeCompareSlot == CompareSlot.SLOT_A) {
                CompareSlot.SLOT_B
            } else {
                CompareSlot.SLOT_A
            }
            state.copy(activeCompareSlot = nextSlot)
        }
        recalculateProbabilityLayers(debounceMs = 0L)
    }

    fun selectCompareSlot(slot: CompareSlot) {
        _uiState.update { it.copy(activeCompareSlot = slot) }
        recalculateProbabilityLayers(debounceMs = 0L)
    }

    fun cycleLayerDisplayMode() {
        _uiState.update { state ->
            val next = when (state.layerDisplayMode) {
                LayerDisplayMode.HEATMAP_AND_ISOLINES -> LayerDisplayMode.ISOLINES_ONLY
                LayerDisplayMode.ISOLINES_ONLY -> LayerDisplayMode.NONE
                LayerDisplayMode.NONE -> LayerDisplayMode.HEATMAP_AND_ISOLINES
                LayerDisplayMode.HEATMAP_ONLY -> LayerDisplayMode.HEATMAP_AND_ISOLINES
            }
            state.copy(layerDisplayMode = next)
        }
    }

    fun setLayerDisplayMode(mode: LayerDisplayMode) {
        _uiState.update { it.copy(layerDisplayMode = mode) }
    }

    fun setBaseMapStyle(style: BaseMapStyle) {
        _uiState.update { it.copy(baseMapStyle = style) }
    }

    fun cycleBaseMapStyle() {
        _uiState.update { state ->
            val next = when (state.baseMapStyle) {
                BaseMapStyle.TOPO_HILLSHADE_RU -> BaseMapStyle.SATELLITE
                BaseMapStyle.SATELLITE -> BaseMapStyle.OSM_STANDARD
                BaseMapStyle.OSM_STANDARD -> BaseMapStyle.LOCAL_OFFLINE
                BaseMapStyle.LOCAL_OFFLINE -> BaseMapStyle.TOPO_HILLSHADE_RU
            }
            state.copy(baseMapStyle = next)
        }
    }

    fun openLocalOfflineMap(map: InstalledLocalMap) {
        val spanDeg = maxOf(
            kotlin.math.abs(map.maxLat - map.minLat),
            kotlin.math.abs(map.maxLon - map.minLon),
        ).coerceAtLeast(0.01)
        val idealZoom = (kotlin.math.ln(360.0 / spanDeg) / kotlin.math.ln(2.0) - 0.8).coerceIn(7.5, 14.5)
        val useLocalRaster = map.format == LocalMapFormat.MBTILES || map.format == LocalMapFormat.SQLITEDB
        _uiState.update { state ->
            state.copy(
                baseMapStyle = if (useLocalRaster) BaseMapStyle.LOCAL_OFFLINE else BaseMapStyle.TOPO_HILLSHADE_RU,
                // Switch off dense heatmap fill when opening a custom Garmin .img / .osm map so roads & contours shine clearly
                layerDisplayMode = if (map.format == LocalMapFormat.GARMIN_IMG || map.format == LocalMapFormat.OSM_XML) {
                    LayerDisplayMode.ISOLINES_ONLY
                } else {
                    state.layerDisplayMode
                },
                cameraTarget = map.center,
                cameraZoom = idealZoom,
                cameraMoveVersion = state.cameraMoveVersion + 1,
                snackbarMessage = "Открыта карта [${map.format.badge}]: ${map.title}",
            )
        }
    }

    fun openLocalOfflineMapAt(center: GeoPoint, switchToLocalStyle: Boolean) {
        _uiState.update { state ->
            state.copy(
                baseMapStyle = if (switchToLocalStyle) BaseMapStyle.LOCAL_OFFLINE else state.baseMapStyle,
                cameraTarget = center,
                cameraZoom = 11.2,
                cameraMoveVersion = state.cameraMoveVersion + 1,
            )
        }
    }

    fun startDrawingPolygon() {
        _uiState.update { state ->
            state.copy(
                isDrawingPolygon = true,
                isFourPointMode = false,
                draftVertices = emptyList(),
                showSaveSpotDialog = false,
                inspectedCell = null,
                boundaryGeoJson = ProbabilityGeoJsonBuilder.buildSpotBoundaryGeoJson(
                    spot = null,
                    draftVertices = emptyList(),
                    hotspot = null,
                    userLocation = state.userLocation,
                    waypoints = state.waypoints,
                ),
            )
        }
    }

    /**
     * Fast 4-point tactical hunting sector mode: single tap places corners 1..4
     * and auto-opens save/calculate on the 4th corner (ideal for gloves in the field).
     */
    fun startFourPointSectorMode() {
        _uiState.update { state ->
            state.copy(
                isDrawingPolygon = true,
                isFourPointMode = true,
                draftVertices = emptyList(),
                showSaveSpotDialog = false,
                inspectedCell = null,
                boundaryGeoJson = ProbabilityGeoJsonBuilder.buildSpotBoundaryGeoJson(
                    spot = null,
                    draftVertices = emptyList(),
                    hotspot = null,
                    userLocation = state.userLocation,
                    waypoints = state.waypoints,
                ),
            )
        }
    }

    /**
     * Drops an instant 4-point tactical sector (~2.2 x 2.2 km) centered at the current map crosshair
     * inside the selected Macro Hunting Ground and starts 25-30m DEM & probability calculation immediately.
     */
    fun createInstantFourPointSectorAtCrosshair() {
        val state = _uiState.value
        val c = state.liveCameraCenter
        val halfLat = 0.010
        val halfLon = 0.014
        val quad = listOf(
            GeoPoint(c.lat + halfLat, c.lon - halfLon),
            GeoPoint(c.lat + halfLat, c.lon + halfLon),
            GeoPoint(c.lat - halfLat, c.lon + halfLon),
            GeoPoint(c.lat - halfLat, c.lon - halfLon),
        )
        val macroPrefix = state.selectedMacroZone?.name?.take(22)?.let { "Квадрат • $it" }
            ?: "Квадрат 4 точки"
        viewModelScope.launch {
            val savedSpot = spotsRepository.createCustomSpot(
                name = macroPrefix,
                polygon = quad,
                dominantType = state.selectedSpot.landCoverHint.dominantType,
                hasEdgeShelterbelt = true,
            )
            _uiState.update {
                it.copy(
                    selectedSpot = savedSpot,
                    isDrawingPolygon = false,
                    isFourPointMode = false,
                    draftVertices = emptyList(),
                    showSaveSpotDialog = false,
                )
            }
            loadSpotData(savedSpot, forceRefresh = false, moveCamera = true)
        }
    }

    fun selectMacroZone(zone: HuntingZonePolygon?) {
        _uiState.update { state ->
            val combined = state.activeZones
            val alert = state.userLocation?.let { loc ->
                GeofenceSafetyChecker.evaluateHunterPosition(loc, state.selectedSpot, combined, zone)
            }
            val target = zone?.let { GeoPoint.centroid(it.polygon) } ?: state.cameraTarget
            state.copy(
                selectedMacroZone = zone,
                zonesGeoJson = ProbabilityGeoJsonBuilder.buildHuntingZonesGeoJson(combined, zone?.id),
                geofenceAlert = alert,
                cameraTarget = target,
                cameraZoom = if (zone != null) 11.4 else state.cameraZoom,
                cameraMoveVersion = if (zone != null) state.cameraMoveVersion + 1 else state.cameraMoveVersion,
            )
        }
    }

    fun setLiveGpsTracking(enabled: Boolean) {
        _uiState.update { it.copy(isLiveGpsTracking = enabled) }
    }

    fun onLiveLocationUpdate(point: GeoPoint) {
        _uiState.update { state ->
            val alert = GeofenceSafetyChecker.evaluateHunterPosition(
                userLocation = point,
                activeSpot = state.selectedSpot,
                zones = state.activeZones,
                activeMacroZone = state.selectedMacroZone,
            )
            val updatedRoute = if (state.routeState.isNavigating) {
                RouteNavigationEngine.updateNavigationProgress(
                    state = state.routeState,
                    currentLocation = point,
                    headingDeg = null,
                )
            } else {
                state.routeState
            }
            val updatedRouteGeoJson = if (updatedRoute.hasRoute || updatedRoute.breadcrumbTrack.isNotEmpty()) {
                RouteNavigationEngine.buildRouteGeoJson(updatedRoute, point)
            } else {
                state.routeGeoJson
            }
            state.copy(
                userLocation = point,
                geofenceAlert = alert,
                routeState = updatedRoute,
                routeGeoJson = updatedRouteGeoJson,
                boundaryGeoJson = ProbabilityGeoJsonBuilder.buildSpotBoundaryGeoJson(
                    spot = state.selectedSpot,
                    draftVertices = state.draftVertices,
                    hotspot = state.activeProbabilityGrid?.hotspotCenter,
                    topHotspots = state.activeProbabilityGrid?.topHotspots.orEmpty(),
                    userLocation = point,
                    waypoints = state.waypoints,
                    inspectedPoint = state.inspectedCell?.point,
                ),
            )
        }
    }

    /**
     * Guarded against accidental long-press: only adds vertices when drawing mode is active.
     */
    fun onMapLongPress(point: GeoPoint) {
        val current = _uiState.value
        if (!current.isDrawingPolygon) return
        _uiState.update { state ->
            val updatedVertices = state.draftVertices + point
            state.copy(
                draftVertices = updatedVertices,
                boundaryGeoJson = ProbabilityGeoJsonBuilder.buildSpotBoundaryGeoJson(
                    spot = state.selectedSpot,
                    draftVertices = updatedVertices,
                    hotspot = null,
                    userLocation = state.userLocation,
                    waypoints = state.waypoints,
                ),
            )
        }
    }

    /**
     * Single tap on the map inspects the nearest DEM/Probability cell inside the active hunting ground.
     */
    fun onMapTap(point: GeoPoint) {
        val state = _uiState.value
        if (state.routeState.isBuildingRoute) {
            addRouteWaypoint(point)
            return
        }
        if (state.isDrawingPolygon && state.isFourPointMode) {
            val updated = (state.draftVertices + point).take(4)
            _uiState.update { cur ->
                cur.copy(
                    draftVertices = updated,
                    showSaveSpotDialog = updated.size == 4,
                    boundaryGeoJson = ProbabilityGeoJsonBuilder.buildSpotBoundaryGeoJson(
                        spot = cur.selectedSpot,
                        draftVertices = updated,
                        hotspot = null,
                        userLocation = cur.userLocation,
                        waypoints = cur.waypoints,
                    ),
                )
            }
            return
        }
        if (state.isDrawingPolygon) return

        // Check if hunter tapped on or near a saved Waypoint pin first!
        val tapHitRadiusM = (40_000_000.0 / Math.pow(2.0, state.liveCameraZoom)) * 0.045
        val hitWp = state.waypoints.minByOrNull { it.location.distanceMetersTo(point) }
            ?.takeIf { it.location.distanceMetersTo(point) <= tapHitRadiusM.coerceIn(35.0, 900.0) }
        if (hitWp != null) {
            _uiState.update { it.copy(selectedWaypoint = hitWp, inspectedCell = null) }
            return
        } else if (state.selectedWaypoint != null) {
            _uiState.update { it.copy(selectedWaypoint = null) }
        }

        val terrain = state.terrainGrid ?: return
        val probGrid = state.activeProbabilityGrid ?: return

        val nearestIndex = terrain.cells.indices
            .filter { terrain.cells[it].insidePolygon }
            .minByOrNull { terrain.cells[it].center.distanceMetersTo(point) }
            ?: return

        val tCell = terrain.cells[nearestIndex]
        val pCell = probGrid.cells.getOrNull(nearestIndex) ?: return

        val maxTapDistM = maxOf(terrain.cellWidthM, terrain.cellHeightM) * 2.2
        if (tCell.center.distanceMetersTo(point) > maxTapDistM) {
            clearInspectedCell()
            return
        }

        val info = InspectedCellInfo(
            point = tCell.center,
            probability = pCell.probability,
            elevationM = tCell.elevationM,
            slopeDegrees = tCell.slopeDegrees,
            aspectDegrees = tCell.aspectDegrees,
            landform = tCell.landform,
            distanceToEdgeM = tCell.distanceToEdgeM,
            dominantFactorRu = pCell.dominantFactorRu,
            dominantFactorEn = pCell.dominantFactorEn,
        )
        _uiState.update { cur ->
            cur.copy(
                inspectedCell = info,
                boundaryGeoJson = ProbabilityGeoJsonBuilder.buildSpotBoundaryGeoJson(
                    spot = cur.selectedSpot,
                    draftVertices = cur.draftVertices,
                    hotspot = cur.activeProbabilityGrid?.hotspotCenter,
                    topHotspots = cur.activeProbabilityGrid?.topHotspots.orEmpty(),
                    userLocation = cur.userLocation,
                    waypoints = cur.waypoints,
                    inspectedPoint = info.point,
                ),
            )
        }
        viewModelScope.launch {
            val mprStatus = mpr26ZoneSampler.samplePoint(info.point)
            if (mprStatus != Mpr26OfficialStatus.UNKNOWN) {
                _uiState.update { cur ->
                    val activeCell = cur.inspectedCell
                    if (activeCell != null && activeCell.point == info.point) {
                        cur.copy(inspectedCell = activeCell.copy(officialCellStatus = mprStatus))
                    } else {
                        cur
                    }
                }
            }
        }
    }

    fun clearInspectedCell() {
        _uiState.update { cur ->
            cur.copy(
                inspectedCell = null,
                boundaryGeoJson = ProbabilityGeoJsonBuilder.buildSpotBoundaryGeoJson(
                    spot = cur.selectedSpot,
                    draftVertices = cur.draftVertices,
                    hotspot = cur.activeProbabilityGrid?.hotspotCenter,
                    topHotspots = cur.activeProbabilityGrid?.topHotspots.orEmpty(),
                    userLocation = cur.userLocation,
                    waypoints = cur.waypoints,
                    inspectedPoint = null,
                ),
            )
        }
    }

    fun undoDraftVertex() {
        _uiState.update { state ->
            val updated = state.draftVertices.dropLast(1)
            state.copy(
                draftVertices = updated,
                boundaryGeoJson = ProbabilityGeoJsonBuilder.buildSpotBoundaryGeoJson(
                    spot = state.selectedSpot,
                    draftVertices = updated,
                    hotspot = null,
                    userLocation = state.userLocation,
                    waypoints = state.waypoints,
                ),
            )
        }
    }

    fun cancelDrawingPolygon() {
        _uiState.update { state ->
            state.copy(
                isDrawingPolygon = false,
                isFourPointMode = false,
                draftVertices = emptyList(),
                showSaveSpotDialog = false,
                boundaryGeoJson = ProbabilityGeoJsonBuilder.buildSpotBoundaryGeoJson(
                    spot = state.selectedSpot,
                    draftVertices = emptyList(),
                    hotspot = state.activeProbabilityGrid?.hotspotCenter,
                    topHotspots = state.activeProbabilityGrid?.topHotspots.orEmpty(),
                    userLocation = state.userLocation,
                    waypoints = state.waypoints,
                ),
            )
        }
    }

    fun requestClosePolygon() {
        if (_uiState.value.draftVertices.size >= 3) {
            _uiState.update { it.copy(showSaveSpotDialog = true) }
        }
    }

    fun dismissSaveSpotDialog() {
        _uiState.update { it.copy(showSaveSpotDialog = false) }
    }

    fun confirmSaveCustomSpot(
        name: String,
        landCoverType: LandCoverType,
        hasEdgeShelterbelt: Boolean,
    ) {
        val vertices = _uiState.value.draftVertices
        if (vertices.size < 3) return

        viewModelScope.launch {
            val savedSpot = spotsRepository.createCustomSpot(
                name = name,
                polygon = vertices,
                dominantType = landCoverType,
                hasEdgeShelterbelt = hasEdgeShelterbelt,
            )
            _uiState.update {
                it.copy(
                    selectedSpot = savedSpot,
                    isDrawingPolygon = false,
                    draftVertices = emptyList(),
                    showSaveSpotDialog = false,
                )
            }
            loadSpotData(savedSpot, forceRefresh = false, moveCamera = true)
        }
    }

    /**
     * Allows changing land cover type on any selected hunting ground (especially imported KML/GeoJSON).
     */
    fun updateSelectedSpotLandCover(
        landCoverType: LandCoverType,
        hasEdgeShelterbelt: Boolean,
    ) {
        val current = _uiState.value.selectedSpot
        val updated = current.copy(
            landCoverHint = current.landCoverHint.copy(
                dominantType = landCoverType,
                hasEdgeShelterbelt = hasEdgeShelterbelt,
            ),
        )
        _uiState.update { it.copy(selectedSpot = updated) }
        if (!updated.isPresetOou) {
            viewModelScope.launch { spotsRepository.updateCustomSpot(updated) }
        }
        recalculateProbabilityLayers(debounceMs = 0L)
        recompute48hSparkline()
    }

    fun importBoundaryFile(fileName: String, bytes: ByteArray) {
        viewModelScope.launch {
            val isEn = _uiState.value.userSettings.language == AppLanguage.EN
            val parsed = withContext(Dispatchers.Default) {
                runCatching { BoundaryFileImporter.parseBytes(fileName, bytes) }
            }
            val polygons = parsed.getOrNull().orEmpty()
            if (polygons.isEmpty()) {
                val err = if (isEn) {
                    "Could not find valid polygons (3+ points) in $fileName"
                } else {
                    "В файле $fileName не найдены полигоны границ (минимум 3 точки)"
                }
                _uiState.update { it.copy(snackbarMessage = err) }
                return@launch
            }

            var firstSpot: HuntingSpot? = null
            for (poly in polygons) {
                val created = spotsRepository.createCustomSpot(
                    name = poly.name,
                    polygon = poly.vertices,
                    dominantType = LandCoverType.MIXED_AGRO_STEPPE,
                    hasEdgeShelterbelt = true,
                )
                if (firstSpot == null) firstSpot = created
            }

            val msg = if (isEn) {
                "Imported ${polygons.size} hunting ground(s)"
            } else {
                "Импортировано угодий: ${polygons.size}"
            }
            _uiState.update { it.copy(snackbarMessage = msg) }
            firstSpot?.let { selectSpot(it) }
        }
    }

    fun clearSelectedWaypoint() {
        _uiState.update { it.copy(selectedWaypoint = null) }
    }

    fun focusWaypointOnMap(wp: FieldWaypoint) {
        _uiState.update {
            it.copy(
                selectedWaypoint = wp,
                cameraTarget = wp.location,
                cameraZoom = maxOf(it.liveCameraZoom, 14.2),
                cameraMoveVersion = it.cameraMoveVersion + 1,
            )
        }
    }

    fun addFieldWaypoint(
        type: FieldWaypointType,
        speciesId: String = _uiState.value.userSettings.targetSpeciesId,
        notes: String = "",
        fieldCropOverride: LandCoverType? = null,
        useGpsLocation: Boolean = false,
    ) {
        val state = _uiState.value
        val isEn = state.userSettings.language == AppLanguage.EN
        // Default strictly to the visible map crosshair / tapped cell so pins NEVER vanish off-screen at stale GPS!
        val targetPoint = if (useGpsLocation && state.userLocation != null) {
            state.userLocation
        } else {
            state.inspectedCell?.point ?: state.liveCameraCenter
        }

        val sp = GameSpeciesCatalog.byId(speciesId)
        val spName = if (isEn) sp.nameEn else sp.nameRu
        val title = when (type) {
            FieldWaypointType.CAR_PARKING -> if (isEn) "Car Parking" else "Машина (парковка)"
            FieldWaypointType.HARE_FLUSH -> if (isEn) "Sighted: $spName" else "Видел / подъём: $spName"
            FieldWaypointType.GAME_HARVESTED -> if (isEn) "Harvested: $spName" else "Добыл: $spName"
            FieldWaypointType.TRACKS_FEEDING -> if (isEn) "Tracks / Feeding: $spName" else "Следы / жировка: $spName"
            FieldWaypointType.PREDATOR_DEN -> if (isEn) "Predator / Den: $spName" else "Хищник / нора: $spName"
            FieldWaypointType.FIELD_NOTE -> notes.trim().ifEmpty { if (isEn) "Field Note" else "Примечание по полю" }
        }
        val weatherNote = state.activeWeather?.let { w ->
            val dir = if (isEn) w.windCompassEn() else w.windCompassRu()
            "${w.temperatureC.roundToInt()}°C, ${"%.1f".format(java.util.Locale.US, w.windSpeedMs)} $dir"
        } ?: ""

        viewModelScope.launch {
            spotsRepository.addWaypoint(
                type = type,
                title = title,
                location = targetPoint,
                weatherNote = weatherNote,
                speciesId = if (type == FieldWaypointType.CAR_PARKING) "" else speciesId,
                notes = notes.trim(),
                fieldCropOverride = fieldCropOverride,
            )
            val msg = if (isEn) "Pin added on map: $title" else "Метка поставлена на карту: $title"
            _uiState.update {
                it.copy(
                    snackbarMessage = msg,
                    inspectedCell = null,
                    cameraTarget = targetPoint,
                    cameraZoom = maxOf(it.liveCameraZoom, 13.5),
                    cameraMoveVersion = it.cameraMoveVersion + 1,
                )
            }
        }
    }

    fun deleteWaypoint(id: String) {
        viewModelScope.launch {
            spotsRepository.deleteWaypoint(id)
        }
    }

    fun setShowHuntingZonesLayer(visible: Boolean) {
        viewModelScope.launch {
            settingsDataStore.setShowHuntingZonesLayer(visible)
        }
    }

    fun setOfficialOverlayMode(mode: OfficialOverlayMode) {
        viewModelScope.launch {
            settingsDataStore.setOfficialOverlayMode(mode)
        }
    }

    fun setOfficialOverlayOpacity(opacity: Float) {
        viewModelScope.launch {
            settingsDataStore.setOfficialOverlayOpacity(opacity)
        }
    }

    fun dismissGeofenceAlert() {
        _uiState.update { it.copy(geofenceAlert = null) }
    }

    fun importRegionalZonesFile(
        fileName: String,
        bytes: ByteArray,
        status: ZoneLegalStatus,
    ) {
        viewModelScope.launch {
            val isEn = _uiState.value.userSettings.language == AppLanguage.EN
            val parsed = withContext(Dispatchers.Default) {
                runCatching { BoundaryFileImporter.parseBytes(fileName, bytes) }
            }
            val polygons = parsed.getOrNull().orEmpty()
            if (polygons.isEmpty()) {
                val err = if (isEn) {
                    "Could not find valid polygons (3+ points) in $fileName"
                } else {
                    "В файле $fileName не найдены полигоны границ (минимум 3 точки)"
                }
                _uiState.update { it.copy(snackbarMessage = err) }
                return@launch
            }
            val added = spotsRepository.addRegionalZones(polygons, status)
            val msg = if (isEn) {
                "Added $added zone boundary polygon(s) to map layer"
            } else {
                "Добавлено контуров границ в слой: $added"
            }
            _uiState.update { it.copy(snackbarMessage = msg) }
        }
    }

    fun deleteRegionalZone(zoneId: String) {
        viewModelScope.launch {
            spotsRepository.deleteRegionalZone(zoneId)
        }
    }

    fun prefetchCurrentSpotOffline() {
        val state = _uiState.value
        if (state.isPrefetchingOffline) return
        val isEn = state.userSettings.language == AppLanguage.EN

        prefetchJob?.cancel()
        prefetchJob = viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isPrefetchingOffline = true,
                    prefetchProgressText = if (isEn) "Caching tiles…" else "Загрузка тайлов…",
                )
            }
            val result = offlineTilePrefetcher.prefetchSpotTiles(
                spot = state.selectedSpot,
                style = state.baseMapStyle,
            ) { done, total ->
                _uiState.update {
                    it.copy(
                        prefetchProgressText = if (isEn) {
                            "Offline map: $done/$total"
                        } else {
                            "Офлайн-карта: $done/$total"
                        },
                    )
                }
            }
            val doneMsg = if (isEn) {
                "Cached ${result.downloadedTiles}/${result.totalTiles} map tiles for offline use"
            } else {
                "Сохранено ${result.downloadedTiles}/${result.totalTiles} тайлов карты для офлайна"
            }
            _uiState.update {
                it.copy(
                    isPrefetchingOffline = false,
                    prefetchProgressText = null,
                    snackbarMessage = doneMsg,
                )
            }
        }
    }

    fun setLocating(locating: Boolean) {
        _uiState.update { it.copy(isLocating = locating) }
    }

    fun showTransientMessage(message: String) {
        _uiState.update { it.copy(snackbarMessage = message) }
    }

    fun centerOnLocation(point: GeoPoint) {
        _uiState.update { state ->
            val alert = GeofenceSafetyChecker.evaluateHunterPosition(
                userLocation = point,
                activeSpot = state.selectedSpot,
                zones = state.activeZones,
                activeMacroZone = state.selectedMacroZone,
            )
            state.copy(
                userLocation = point,
                geofenceAlert = alert,
                isLocating = false,
                cameraTarget = point,
                cameraZoom = 13.4,
                cameraMoveVersion = state.cameraMoveVersion + 1,
                boundaryGeoJson = ProbabilityGeoJsonBuilder.buildSpotBoundaryGeoJson(
                    spot = state.selectedSpot,
                    draftVertices = state.draftVertices,
                    hotspot = state.activeProbabilityGrid?.hotspotCenter,
                    topHotspots = state.activeProbabilityGrid?.topHotspots.orEmpty(),
                    userLocation = point,
                    waypoints = state.waypoints,
                    inspectedPoint = state.inspectedCell?.point,
                ),
            )
        }
        viewModelScope.launch {
            val mprStatus = mpr26ZoneSampler.samplePoint(point)
            if (mprStatus != Mpr26OfficialStatus.UNKNOWN) {
                _uiState.update { cur ->
                    val existing = cur.geofenceAlert
                    val mergedAlert = when {
                        mprStatus.isProhibited -> GeofenceSafetyAlert(
                            status = GeofenceSafetyStatus.INSIDE_PROHIBITED,
                            zoneName = mprStatus.labelRu,
                            distanceMeters = 0.0,
                            messageRu = "СТОП! ${mprStatus.labelRu}",
                            messageEn = "STOP! ${mprStatus.labelEn}",
                        )
                        existing?.isDanger == true -> existing
                        mprStatus == Mpr26OfficialStatus.LEASED_GROUND && cur.selectedSpot.isPresetOou -> GeofenceSafetyAlert(
                            status = GeofenceSafetyStatus.OUTSIDE_PERMITTED_SPOT,
                            zoneName = mprStatus.labelRu,
                            distanceMeters = 0.0,
                            messageRu = "ВНИМАНИЕ: ${mprStatus.labelRu}",
                            messageEn = "WARNING: ${mprStatus.labelEn}",
                        )
                        existing != null -> existing.copy(
                            messageRu = "${existing.messageRu} • ${mprStatus.labelRu}",
                            messageEn = "${existing.messageEn} • ${mprStatus.labelEn}",
                        )
                        else -> null
                    }
                    cur.copy(geofenceAlert = mergedAlert)
                }
            }
        }
    }

    fun saveCurrentScenario(customTitle: String? = null) {
        val state = _uiState.value
        val grid = state.activeProbabilityGrid ?: return
        val weather = state.activeWeather ?: return
        val activeHour = if (state.compareModeEnabled) {
            if (state.activeCompareSlot == CompareSlot.SLOT_A) state.compareHourA else state.compareHourB
        } else {
            state.selectedHourOffset
        }

        val title = customTitle?.takeIf { it.isNotBlank() }
            ?: "${state.selectedSpot.name} (+${activeHour}ч)"

        val scenario = HuntScenario(
            id = "sc_${UUID.randomUUID().toString().take(8)}",
            title = title,
            spot = state.selectedSpot,
            hourOffset = activeHour,
            weather = weather,
            maxProbability = grid.maxProbability,
            meanProbability = grid.meanProbability,
            confidenceLevel = grid.confidence,
            explanationRu = grid.explanationRu,
            explanationEn = grid.explanationEn,
            savedAtEpochMillis = System.currentTimeMillis(),
        )

        viewModelScope.launch {
            spotsRepository.saveScenario(scenario)
            val msg = if (state.userSettings.language == AppLanguage.EN) {
                "Scenario saved: $title"
            } else {
                "Сценарий сохранён: $title"
            }
            _uiState.update { it.copy(snackbarMessage = msg) }
        }
    }

    fun openScenario(scenario: HuntScenario) {
        _uiState.update {
            it.copy(
                selectedSpot = scenario.spot,
                selectedHourOffset = scenario.hourOffset.coerceIn(0, 48),
                compareModeEnabled = false,
                isDrawingPolygon = false,
                draftVertices = emptyList(),
                inspectedCell = null,
                cameraTarget = scenario.spot.center,
                cameraZoom = 13.0,
                cameraMoveVersion = it.cameraMoveVersion + 1,
            )
        }
        loadSpotData(
            spot = scenario.spot,
            forceRefresh = false,
            moveCamera = true,
            fallbackSnapshot = scenario.weather,
        )
    }

    fun clearSnackbar() {
        _uiState.update { it.copy(snackbarMessage = null) }
    }

    private fun loadSpotData(
        spot: HuntingSpot,
        forceRefresh: Boolean,
        moveCamera: Boolean,
        fallbackSnapshot: WeatherSnapshot? = null,
    ) {
        loadSpotJob?.cancel()
        loadSpotJob = viewModelScope.launch {
            _uiState.update { state ->
                state.copy(
                    isLoading = true,
                    errorMessage = null,
                    cameraTarget = if (moveCamera) spot.center else state.cameraTarget,
                    cameraZoom = if (moveCamera) 13.0 else state.cameraZoom,
                    cameraMoveVersion = if (moveCamera) state.cameraMoveVersion + 1 else state.cameraMoveVersion,
                )
            }

            val terrainResult = terrainRepository.getTerrainForSpot(spot, forceRefresh = forceRefresh)
            val weatherResult = weatherRepository.getForecastForSpot(spot, forceRefresh = forceRefresh)

            val terrainLoad = terrainResult.getOrNull()
            val terrain = terrainLoad?.grid
            val forecastRes = weatherResult.getOrNull()

            // Merge real OSM shelterbelt/canal lines if discovered
            val enrichedSpot = if (terrainLoad != null && terrainLoad.discoveredShelterLines.isNotEmpty()) {
                val updated = spot.copy(
                    landCoverHint = spot.landCoverHint.copy(
                        shelterLines = terrainLoad.discoveredShelterLines,
                        hasEdgeShelterbelt = true,
                    ),
                )
                if (!updated.isPresetOou) {
                    spotsRepository.updateCustomSpot(updated)
                }
                updated
            } else {
                spot
            }

            val osmZones = terrainLoad?.osmRestrictedZones.orEmpty()

            if (terrain != null && forecastRes != null) {
                _uiState.update { state ->
                    val combinedZones = state.regionalZones + osmZones
                    val updatedAlert = state.userLocation?.let { loc ->
                        GeofenceSafetyChecker.evaluateHunterPosition(loc, enrichedSpot, combinedZones)
                    }
                    state.copy(
                        selectedSpot = enrichedSpot,
                        terrainGrid = terrain,
                        osmRestrictedZones = osmZones,
                        zonesGeoJson = ProbabilityGeoJsonBuilder.buildHuntingZonesGeoJson(combinedZones),
                        geofenceAlert = updatedAlert,
                        hourlyForecast = forecastRes.snapshots,
                        isOfflineCache = forecastRes.isFromOfflineCache,
                        staleHours = forecastRes.staleHours,
                        isLoading = false,
                        errorMessage = null,
                    )
                }
                recalculateProbabilityLayers(debounceMs = 0L)
                recompute48hSparkline()
            } else if (terrain != null && fallbackSnapshot != null) {
                _uiState.update { state ->
                    val combinedZones = state.regionalZones + osmZones
                    val updatedAlert = state.userLocation?.let { loc ->
                        GeofenceSafetyChecker.evaluateHunterPosition(loc, enrichedSpot, combinedZones)
                    }
                    state.copy(
                        selectedSpot = enrichedSpot,
                        terrainGrid = terrain,
                        osmRestrictedZones = osmZones,
                        zonesGeoJson = ProbabilityGeoJsonBuilder.buildHuntingZonesGeoJson(combinedZones),
                        geofenceAlert = updatedAlert,
                        hourlyForecast = List(49) { idx -> fallbackSnapshot.copy(hourOffset = idx) },
                        isOfflineCache = true,
                        staleHours = 1L,
                        isLoading = false,
                    )
                }
                recalculateProbabilityLayers(debounceMs = 0L)
                recompute48hSparkline()
            } else {
                val errMsg = if (_uiState.value.userSettings.language == AppLanguage.EN) {
                    "Network unavailable and no cached layer found for this ground."
                } else {
                    "Нет сети и отсутствует сохранённый офлайн-кеш для выбранного участка."
                }
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        errorMessage = errMsg,
                        boundaryGeoJson = ProbabilityGeoJsonBuilder.buildSpotBoundaryGeoJson(
                            spot = spot,
                            draftVertices = emptyList(),
                            hotspot = null,
                            userLocation = it.userLocation,
                            waypoints = it.waypoints,
                        ),
                    )
                }
            }
        }
    }

    private fun recompute48hSparkline() {
        sparklineJob?.cancel()
        sparklineJob = viewModelScope.launch {
            val state = _uiState.value
            val terrain = state.terrainGrid ?: return@launch
            val forecast = state.hourlyForecast
            if (forecast.isEmpty()) return@launch
            val weights = state.userSettings.weights
            val hint = state.selectedSpot.landCoverHint
            val zones = state.activeZones
            val speciesId = state.userSettings.targetSpeciesId
            val waypoints = state.waypoints

            val peaks = withContext(Dispatchers.Default) {
                forecast.map { snapshot ->
                    probabilityEngine.evaluate(snapshot, terrain, hint, weights, zones, speciesId, waypoints).maxProbability
                }
            }
            _uiState.update { it.copy(hourlyPeakProbabilities = peaks) }
        }
    }

    private fun recalculateProbabilityLayers(debounceMs: Long) {
        recalcJob?.cancel()
        recalcJob = viewModelScope.launch {
            if (debounceMs > 0L) delay(debounceMs)
            val state = _uiState.value
            val terrain = state.terrainGrid ?: return@launch
            val forecast = state.hourlyForecast
            if (forecast.isEmpty()) return@launch

            val weights = state.userSettings.weights
            val hint = state.selectedSpot.landCoverHint
            val zones = state.activeZones
            val speciesId = state.userSettings.targetSpeciesId
            val waypoints = state.waypoints

            val computed = withContext(Dispatchers.Default) {
                if (state.compareModeEnabled) {
                    val wA = forecast[state.compareHourA.coerceIn(0, forecast.lastIndex)]
                    val wB = forecast[state.compareHourB.coerceIn(0, forecast.lastIndex)]
                    val gA = probabilityEngine.evaluate(wA, terrain, hint, weights, zones, speciesId, waypoints)
                    val gB = probabilityEngine.evaluate(wB, terrain, hint, weights, zones, speciesId, waypoints)
                    val active = if (state.activeCompareSlot == CompareSlot.SLOT_A) gA else gB
                    val heatmapJson = ProbabilityGeoJsonBuilder.buildHeatmapGeoJson(active)
                    val isolinesJson = ProbabilityGeoJsonBuilder.buildIsolinesGeoJson(active)
                    val boundaryJson = ProbabilityGeoJsonBuilder.buildSpotBoundaryGeoJson(
                        spot = state.selectedSpot,
                        draftVertices = state.draftVertices,
                        hotspot = active.hotspotCenter,
                        topHotspots = active.topHotspots,
                        userLocation = state.userLocation,
                        waypoints = state.waypoints,
                        inspectedPoint = state.inspectedCell?.point,
                    )
                    ComputedLayerBundle(active, gA, gB, heatmapJson, isolinesJson, boundaryJson)
                } else {
                    val w = forecast[state.selectedHourOffset.coerceIn(0, forecast.lastIndex)]
                    val g = probabilityEngine.evaluate(w, terrain, hint, weights, zones, speciesId, waypoints)
                    val heatmapJson = ProbabilityGeoJsonBuilder.buildHeatmapGeoJson(g)
                    val isolinesJson = ProbabilityGeoJsonBuilder.buildIsolinesGeoJson(g)
                    val boundaryJson = ProbabilityGeoJsonBuilder.buildSpotBoundaryGeoJson(
                        spot = state.selectedSpot,
                        draftVertices = state.draftVertices,
                        hotspot = g.hotspotCenter,
                        topHotspots = g.topHotspots,
                        userLocation = state.userLocation,
                        waypoints = state.waypoints,
                        inspectedPoint = state.inspectedCell?.point,
                    )
                    ComputedLayerBundle(g, null, null, heatmapJson, isolinesJson, boundaryJson)
                }
            }

            _uiState.update { current ->
                current.copy(
                    activeProbabilityGrid = computed.active,
                    compareGridA = computed.slotA,
                    compareGridB = computed.slotB,
                    heatmapGeoJson = computed.heatmapGeoJson,
                    isolinesGeoJson = computed.isolinesGeoJson,
                    boundaryGeoJson = computed.boundaryGeoJson,
                )
            }
        }
    }

    // ==================== CLASSIC ROUTE NAVIGATION & VOICE GUIDANCE ====================

    fun toggleRouteBuilder() {
        _uiState.update { state ->
            val nextBuilding = !state.routeState.isBuildingRoute
            val nextRoute = state.routeState.copy(
                isBuildingRoute = nextBuilding,
                isNavigating = if (nextBuilding) false else state.routeState.isNavigating,
            )
            state.copy(
                routeState = nextRoute,
                routeGeoJson = RouteNavigationEngine.buildRouteGeoJson(nextRoute, state.userLocation),
            )
        }
    }

    fun addRouteWaypoint(point: GeoPoint? = null, customLabel: String? = null) {
        _uiState.update { state ->
            val targetPt = point ?: state.liveCameraCenter
            val idx = state.routeState.waypoints.size + 1
            val wp = RouteWaypoint(
                id = "wp_${UUID.randomUUID().toString().take(8)}",
                label = customLabel?.takeIf { it.isNotBlank() } ?: "Точка $idx",
                location = targetPt,
            )
            val updatedWps = state.routeState.waypoints + wp
            val totalM = RouteNavigationEngine.totalRouteDistanceM(updatedWps, state.userLocation)
            val nextRoute = state.routeState.copy(
                isBuildingRoute = true,
                waypoints = updatedWps,
                totalRemainingM = totalM,
            )
            state.copy(
                routeState = nextRoute,
                routeGeoJson = RouteNavigationEngine.buildRouteGeoJson(nextRoute, state.userLocation),
            )
        }
    }

    fun undoLastRouteWaypoint() {
        _uiState.update { state ->
            val updatedWps = state.routeState.waypoints.dropLast(1)
            val totalM = RouteNavigationEngine.totalRouteDistanceM(updatedWps, state.userLocation)
            val nextRoute = state.routeState.copy(
                waypoints = updatedWps,
                totalRemainingM = totalM,
            )
            state.copy(
                routeState = nextRoute,
                routeGeoJson = RouteNavigationEngine.buildRouteGeoJson(nextRoute, state.userLocation),
            )
        }
    }

    fun buildAutoHuntingRoute() {
        _uiState.update { state ->
            val start = state.userLocation ?: state.selectedSpot.center
            val hotspots = state.activeProbabilityGrid?.topHotspots.orEmpty()
                .take(3)
                .mapIndexed { idx, zone ->
                    "Топ-точка #${idx + 1} (${(zone.probability * 100.0).roundToInt()}%)" to zone.center
                }
            val candidates = hotspots.ifEmpty {
                listOf("Центр угодья" to state.selectedSpot.center)
            }
            val loop = RouteNavigationEngine.buildAutoHuntingLoop(
                startPoint = start,
                topHotspots = candidates,
                carParking = state.carParkingWaypoint?.location,
            )
            val totalM = RouteNavigationEngine.totalRouteDistanceM(loop, start)
            val nextRoute = state.routeState.copy(
                isBuildingRoute = true,
                isNavigating = false,
                waypoints = loop,
                currentTargetIndex = 0,
                totalRemainingM = totalM,
                spokenMilestones = emptySet(),
            )
            state.copy(
                routeState = nextRoute,
                routeGeoJson = RouteNavigationEngine.buildRouteGeoJson(nextRoute, state.userLocation),
                snackbarMessage = "Авто-маршрут: ${loop.size} т., ${RouteNavigationEngine.formatDistanceRu(totalM)}",
            )
        }
    }

    fun startRouteNavigation() {
        _uiState.update { state ->
            val wps = state.routeState.waypoints
            if (wps.isEmpty()) {
                return@update state.copy(snackbarMessage = "Сначала добавьте точки маршрута или нажмите «Авто-обход»")
            }
            val startPos = state.userLocation ?: state.liveCameraCenter
            val firstWp = wps.first()
            val firstDist = RouteNavigationEngine.distanceMeters(startPos, firstWp.location)
            val firstBearing = RouteNavigationEngine.bearingDegrees(startPos, firstWp.location)
            val totalM = RouteNavigationEngine.totalRouteDistanceM(wps, startPos)
            val eta = (totalM / 0.97 / 60.0).roundToInt().coerceAtLeast(1)
            val startSpeech = "Маршрут начат! Всего точек: ${wps.size}, дистанция ${RouteNavigationEngine.formatDistanceSpokenRu(totalM)}. Первая цель — ${firstWp.label}, ${RouteNavigationEngine.cardinalDirectionRu(firstBearing)}, ${RouteNavigationEngine.formatDistanceSpokenRu(firstDist)}."

            val nextRoute = state.routeState.copy(
                isBuildingRoute = false,
                isNavigating = true,
                waypoints = wps.map { it.copy(isReached = false) },
                currentTargetIndex = 0,
                breadcrumbTrack = state.userLocation?.let { listOf(it) } ?: emptyList(),
                distanceToNextM = firstDist,
                totalRemainingM = totalM,
                bearingToNextDeg = firstBearing,
                relativeTurnRu = RouteNavigationEngine.cardinalDirectionRu(firstBearing).replaceFirstChar { it.uppercase() },
                etaMinutes = eta,
                lastAnnouncement = startSpeech,
                announcementSeq = state.routeState.announcementSeq + 1,
                spokenMilestones = emptySet(),
            )
            state.copy(
                isLiveGpsTracking = true,
                routeState = nextRoute,
                routeGeoJson = RouteNavigationEngine.buildRouteGeoJson(nextRoute, state.userLocation),
            )
        }
    }

    fun skipToNextRouteWaypoint() {
        _uiState.update { state ->
            val rs = state.routeState
            if (!rs.isNavigating || rs.waypoints.isEmpty()) return@update state
            val nextIdx = (rs.currentTargetIndex + 1).coerceAtMost(rs.waypoints.lastIndex)
            val wps = rs.waypoints.mapIndexed { i, wp -> if (i < nextIdx) wp.copy(isReached = true) else wp }
            val nextWp = wps[nextIdx]
            val pos = state.userLocation ?: state.liveCameraCenter
            val dist = RouteNavigationEngine.distanceMeters(pos, nextWp.location)
            val bearing = RouteNavigationEngine.bearingDegrees(pos, nextWp.location)
            val speech = "Переключаюсь на точку ${nextWp.label}, ${RouteNavigationEngine.cardinalDirectionRu(bearing)}, ${RouteNavigationEngine.formatDistanceSpokenRu(dist)}."
            val nextRoute = rs.copy(
                waypoints = wps,
                currentTargetIndex = nextIdx,
                distanceToNextM = dist,
                bearingToNextDeg = bearing,
                relativeTurnRu = RouteNavigationEngine.cardinalDirectionRu(bearing).replaceFirstChar { it.uppercase() },
                lastAnnouncement = speech,
                announcementSeq = rs.announcementSeq + 1,
            )
            state.copy(
                routeState = nextRoute,
                routeGeoJson = RouteNavigationEngine.buildRouteGeoJson(nextRoute, state.userLocation),
            )
        }
    }

    fun stopRouteNavigation() {
        _uiState.update { state ->
            val nextRoute = state.routeState.copy(
                isNavigating = false,
                isBuildingRoute = false,
                lastAnnouncement = "Навигация по маршруту остановлена.",
                announcementSeq = state.routeState.announcementSeq + 1,
            )
            state.copy(
                routeState = nextRoute,
                routeGeoJson = RouteNavigationEngine.buildRouteGeoJson(nextRoute, state.userLocation),
            )
        }
    }

    fun clearRoute() {
        _uiState.update { state ->
            state.copy(
                routeState = NavigationRouteState(voiceEnabled = state.routeState.voiceEnabled),
                routeGeoJson = LocalMapsRepository.EMPTY_FEATURE_COLLECTION,
            )
        }
    }

    fun toggleRouteVoiceGuidance() {
        _uiState.update { state ->
            val nextEnabled = !state.routeState.voiceEnabled
            state.copy(
                routeState = state.routeState.copy(voiceEnabled = nextEnabled),
                snackbarMessage = if (nextEnabled) "🔊 Голосовой помощник включён" else "🔇 Голосовой помощник выключен",
            )
        }
    }

    private data class ComputedLayerBundle(
        val active: ProbabilityGrid,
        val slotA: ProbabilityGrid?,
        val slotB: ProbabilityGrid?,
        val heatmapGeoJson: String,
        val isolinesGeoJson: String,
        val boundaryGeoJson: String,
    )

    companion object {
        fun factory(container: AppContainer): ViewModelProvider.Factory =
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T {
                    return MapViewModel(
                        spotsRepository = container.spotsRepository,
                        weatherRepository = container.weatherRepository,
                        terrainRepository = container.terrainRepository,
                        offlineTilePrefetcher = container.offlineTilePrefetcher,
                        mpr26ZoneSampler = container.mpr26ZoneSampler,
                        localMapsRepository = container.localMapsRepository,
                        settingsDataStore = container.settingsDataStore,
                        probabilityEngine = container.probabilityEngine,
                    ) as T
                }
            }
    }
}

fun formatWindSpeed(ms: Double, unit: WindSpeedUnit, lang: AppLanguage): String {
    return when (unit) {
        WindSpeedUnit.MS -> {
            val u = if (lang == AppLanguage.EN) "m/s" else "м/с"
            "${"%.1f".format(java.util.Locale.US, ms)} $u"
        }
        WindSpeedUnit.KMH -> {
            val u = if (lang == AppLanguage.EN) "km/h" else "км/ч"
            "${"%.0f".format(java.util.Locale.US, ms * 3.6)} $u"
        }
    }
}
