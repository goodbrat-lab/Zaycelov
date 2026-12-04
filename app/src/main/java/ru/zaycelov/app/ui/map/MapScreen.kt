package ru.zaycelov.app.ui.map

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.OpenableColumns
import android.view.HapticFeedbackConstants
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.CompareArrows
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.AddLocationAlt
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.BookmarkAdd
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.FileOpen
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.Navigation
import androidx.compose.material.icons.filled.Pets
import androidx.compose.material.icons.filled.PinDrop
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Route
import androidx.compose.material.icons.filled.SatelliteAlt
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarBorder
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Terrain
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SmallFloatingActionButton
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.launch
import ru.zaycelov.app.R
import ru.zaycelov.app.data.knowledge.GameSpeciesCatalog
import ru.zaycelov.app.data.local.AppLanguage
import ru.zaycelov.app.data.local.HuntingMethod
import ru.zaycelov.app.data.maps.InstalledLocalMap
import ru.zaycelov.app.data.maps.LocalMapFormat
import ru.zaycelov.app.data.spots.Mpr26OfficialStatus
import ru.zaycelov.app.data.spots.OfficialOverlayMode
import ru.zaycelov.app.domain.model.ConfidenceLevel
import ru.zaycelov.app.domain.model.FieldWaypoint
import ru.zaycelov.app.domain.model.FieldWaypointType
import ru.zaycelov.app.domain.model.GeofenceSafetyAlert
import ru.zaycelov.app.domain.model.GeofenceSafetyStatus
import ru.zaycelov.app.domain.model.GeoPoint
import ru.zaycelov.app.domain.model.HuntingSpot
import ru.zaycelov.app.domain.model.HuntingZonePolygon
import ru.zaycelov.app.domain.model.LandCoverType
import ru.zaycelov.app.domain.model.ProbabilityGrid
import ru.zaycelov.app.domain.model.RegionKrai
import ru.zaycelov.app.domain.model.WeatherSnapshot
import ru.zaycelov.app.domain.model.ZoneLegalStatus
import ru.zaycelov.app.ui.compass.evaluateWindApproachZone
import ru.zaycelov.app.ui.compass.rememberLiveCompassReading
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MapScreen(
    viewModel: MapViewModel,
    onDeleteCustomSpot: (String) -> Unit,
    onOpenOfflineMaps: () -> Unit = {},
    onOpenScenarios: () -> Unit = {},
    onOpenSettings: () -> Unit = {},
    onOpenCompassFull: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val localView = LocalView.current
    val snackbarHostState = remember { SnackbarHostState() }
    val coroutineScope = rememberCoroutineScope()

    var showSpotSelectorSheet by rememberSaveable { mutableStateOf(false) }
    var showMapLayersSheet by rememberSaveable { mutableStateOf(false) }
    var showWaypointsSheet by rememberSaveable { mutableStateOf(false) }
    var showZonesGuardSheet by rememberSaveable { mutableStateOf(false) }
    var showQuickSpeciesSheet by rememberSaveable { mutableStateOf(false) }
    var pendingZoneImportStatus by rememberSaveable { mutableStateOf(ZoneLegalStatus.PROHIBITED_OOPT_ZOOR) }
    var showEditLandCoverDialog by rememberSaveable { mutableStateOf(false) }
    var isDeckExpanded by rememberSaveable { mutableStateOf(false) }

    val isEn = uiState.userSettings.language == AppLanguage.EN
    val gpsDisabledMsg = stringResource(R.string.gps_disabled_hint)
    val gpsDeniedMsg = stringResource(R.string.gps_permission_denied)
    val gpsFixFailedMsg = stringResource(R.string.gps_fix_failed)
    val noNavigatorMsg = stringResource(R.string.no_navigator_app)

    val spotAreaHa = remember(uiState.selectedSpot.polygon) {
        GeoPoint.polygonAreaHectares(uiState.selectedSpot.polygon)
    }

    val voiceAssistant = remember(context) { VoiceNavigationAssistant(context) }
    DisposableEffect(voiceAssistant) {
        onDispose { voiceAssistant.shutdown() }
    }
    LaunchedEffect(uiState.routeState.announcementSeq) {
        val speech = uiState.routeState.lastAnnouncement
        if (uiState.routeState.announcementSeq > 0 && uiState.routeState.voiceEnabled && !speech.isNullOrBlank()) {
            voiceAssistant.speak(speech)
        }
    }

    fun triggerLocationFix() {
        if (!LocationHelper.isLocationEnabled(context)) {
            viewModel.showTransientMessage(gpsDisabledMsg)
            return
        }
        LocationHelper.getBestLastKnownLocation(context)?.let(viewModel::centerOnLocation)
        viewModel.setLocating(true)
        coroutineScope.launch {
            val fresh = LocationHelper.requestFreshLocation(context)
            viewModel.setLocating(false)
            if (fresh != null) {
                viewModel.centerOnLocation(fresh)
            } else if (uiState.userLocation == null) {
                viewModel.showTransientMessage(gpsFixFailedMsg)
            }
        }
    }

    LaunchedEffect(uiState.snackbarMessage) {
        val msg = uiState.snackbarMessage ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(msg)
        viewModel.clearSnackbar()
    }

    val locationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions(),
    ) { grants ->
        val granted = grants[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
            grants[Manifest.permission.ACCESS_COARSE_LOCATION] == true
        if (granted) {
            triggerLocationFix()
        } else {
            viewModel.showTransientMessage(gpsDeniedMsg)
        }
    }

    LaunchedEffect(uiState.geofenceAlert?.status, uiState.geofenceAlert?.zoneName) {
        if (uiState.geofenceAlert?.isDanger == true) {
            localView.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
        }
    }

    LaunchedEffect(uiState.isLiveGpsTracking) {
        if (!uiState.isLiveGpsTracking) return@LaunchedEffect
        val hasPerm = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
        if (!hasPerm || !LocationHelper.isLocationEnabled(context)) {
            viewModel.setLiveGpsTracking(false)
            return@LaunchedEffect
        }
        LocationHelper.observeForegroundLocation(context).collect { pt ->
            viewModel.onLiveLocationUpdate(pt)
        }
    }

    val importFileLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri != null) {
            showSpotSelectorSheet = false
            val fileName = resolveDisplayName(context, uri) ?: "boundary.kml"
            val bytes = runCatching {
                context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
            }.getOrNull()
            if (bytes != null) {
                viewModel.importBoundaryFile(fileName, bytes)
            }
        }
    }

    val importZonesLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri != null) {
            val fileName = resolveDisplayName(context, uri) ?: "zones.kml"
            val bytes = runCatching {
                context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
            }.getOrNull()
            if (bytes != null) {
                viewModel.importRegionalZonesFile(fileName, bytes, pendingZoneImportStatus)
            }
        }
    }

    Box(modifier = modifier.fillMaxSize()) {
        MapLibreView(
            baseMapStyle = uiState.baseMapStyle,
            officialOverlayMode = uiState.userSettings.officialOverlayMode,
            officialOverlayOpacity = uiState.userSettings.officialOverlayOpacity,
            wmsOverlayUrl = uiState.userSettings.customWmsOverlayUrl,
            showZonesLayer = uiState.userSettings.showHuntingZonesLayer,
            layerDisplayMode = uiState.layerDisplayMode,
            localTopoGeoJson = uiState.localTopoVectorGeoJson,
            zonesGeoJson = uiState.zonesGeoJson,
            heatmapGeoJson = uiState.heatmapGeoJson,
            isolinesGeoJson = uiState.isolinesGeoJson,
            boundaryGeoJson = uiState.boundaryGeoJson,
            routeGeoJson = uiState.routeGeoJson,
            cameraTarget = uiState.cameraTarget,
            cameraZoom = uiState.cameraZoom,
            cameraMoveVersion = uiState.cameraMoveVersion,
            onMapClick = viewModel::onMapTap,
            onMapLongPress = viewModel::onMapLongPress,
            onCameraChanged = { center, zoom, _ -> viewModel.onCameraChanged(center, zoom) },
            modifier = Modifier.fillMaxSize(),
        )

        // Subtle center reticle so hunters know the exact crosshair target for waypoints & measurements
        MapCenterCrosshair(modifier = Modifier.align(Alignment.Center))

        // Top overlays: Spot Selector, Polygon Drawing, Offline Banner, Live Wind Compass
        Column(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Surface(
                    onClick = { showSpotSelectorSheet = true },
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.94f),
                    tonalElevation = 4.dp,
                    modifier = Modifier.weight(1f),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (isEn) uiState.selectedSpot.nameEn else uiState.selectedSpot.name,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            val areaLabel = formatArea(spotAreaHa, isEn)
                            Text(
                                text = "${landCoverLabel(uiState.selectedSpot.landCoverHint.dominantType)} • $areaLabel",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        IconButton(
                            onClick = { showEditLandCoverDialog = true },
                            modifier = Modifier.size(30.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Default.Edit,
                                contentDescription = stringResource(R.string.edit_land_cover),
                                modifier = Modifier.size(16.dp),
                            )
                        }
                        Icon(
                            imageVector = Icons.Default.ExpandMore,
                            contentDescription = stringResource(R.string.select_spot),
                        )
                    }
                }

                FilledTonalIconButton(
                    onClick = { viewModel.toggleRouteBuilder() },
                ) {
                    Icon(
                        imageVector = Icons.Default.Route,
                        contentDescription = if (isEn) "Route Navigation" else "Маршрут",
                        tint = if (uiState.routeState.isBuildingRoute || uiState.routeState.isNavigating) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                    )
                }

                FilledTonalButton(
                    onClick = {
                        if (uiState.isDrawingPolygon) {
                            viewModel.cancelDrawingPolygon()
                        } else {
                            viewModel.startFourPointSectorMode()
                        }
                    },
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                ) {
                    Icon(
                        imageVector = if (uiState.isDrawingPolygon) Icons.Default.Close else Icons.Default.AddLocationAlt,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = if (uiState.isDrawingPolygon) {
                            stringResource(R.string.cancel_drawing)
                        } else if (isEn) {
                            "4-Pt Box"
                        } else {
                            "4 точки"
                        },
                        style = MaterialTheme.typography.labelMedium,
                    )
                }
            }

            AnimatedVisibility(visible = uiState.routeState.isBuildingRoute) {
                RouteBuilderBar(
                    routeState = uiState.routeState,
                    onAddCrosshairPoint = { viewModel.addRouteWaypoint() },
                    onBuildAutoLoop = viewModel::buildAutoHuntingRoute,
                    onStartNavigation = {
                        val hasPerm = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED ||
                            ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
                        if (!hasPerm) {
                            locationPermissionLauncher.launch(
                                arrayOf(
                                    Manifest.permission.ACCESS_FINE_LOCATION,
                                    Manifest.permission.ACCESS_COARSE_LOCATION,
                                ),
                            )
                        }
                        viewModel.startRouteNavigation()
                    },
                    onUndo = viewModel::undoLastRouteWaypoint,
                    onClear = viewModel::clearRoute,
                    onClose = viewModel::toggleRouteBuilder,
                )
            }

            AnimatedVisibility(visible = uiState.routeState.isNavigating) {
                ActiveRouteNavigationHud(
                    routeState = uiState.routeState,
                    onToggleVoice = viewModel::toggleRouteVoiceGuidance,
                    onSkipNext = viewModel::skipToNextRouteWaypoint,
                    onStop = {
                        voiceAssistant.stop()
                        viewModel.stopRouteNavigation()
                    },
                )
            }

            AnimatedVisibility(visible = uiState.selectedMacroZone != null) {
                uiState.selectedMacroZone?.let { macro ->
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = Color(0xFF004D40).copy(alpha = 0.94f),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "${if (isEn) "Active Zone:" else "Зона охоты:"} ${macro.name}",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = Color.White,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                if (macro.operatorName.isNotBlank()) {
                                    Text(
                                        text = "${macro.operatorName} • ${macro.permitContact}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = Color(0xFFB2DFDB),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                            IconButton(
                                onClick = { viewModel.selectMacroZone(null) },
                                modifier = Modifier.size(26.dp),
                            ) {
                                Icon(Icons.Default.Close, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
                            }
                        }
                    }
                }
            }

            AnimatedVisibility(visible = uiState.geofenceAlert != null) {
                uiState.geofenceAlert?.let { alert ->
                    GeofenceSafetyBanner(
                        alert = alert,
                        isEn = isEn,
                        onDismiss = viewModel::dismissGeofenceAlert,
                    )
                }
            }

            AnimatedVisibility(visible = uiState.isOfflineCache) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = Color(0xFF5C3D00).copy(alpha = 0.95f),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Default.WarningAmber,
                            contentDescription = null,
                            tint = Color(0xFFFFD54F),
                            modifier = Modifier.size(18.dp),
                        )
                        val bannerText = if (uiState.staleHours >= 1L) {
                            stringResource(R.string.offline_stale_banner, uiState.staleHours)
                        } else {
                            stringResource(R.string.offline_stale_less_than_hour)
                        }
                        Text(
                            text = bannerText,
                            style = MaterialTheme.typography.labelMedium,
                            color = Color(0xFFFFF8E1),
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                }
            }

            AnimatedVisibility(visible = uiState.isDrawingPolygon) {
                PolygonDrawingBar(
                    vertexCount = uiState.draftVertices.size,
                    isFourPointMode = uiState.isFourPointMode,
                    isEn = isEn,
                    onUndo = viewModel::undoDraftVertex,
                    onInstantBox = viewModel::createInstantFourPointSectorAtCrosshair,
                    onClosePolygon = viewModel::requestClosePolygon,
                )
            }

            // Floating top-left Live Wind Compass + Solar/Twilight + Prefetch Status
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top,
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    val activeSp = remember(uiState.userSettings.targetSpeciesId) {
                        GameSpeciesCatalog.byId(uiState.userSettings.targetSpeciesId)
                    }
                    val refPt = uiState.userLocation ?: uiState.liveCameraCenter
                    val liveCompass by rememberLiveCompassReading(refPt.lat, refPt.lon)
                    WindCompassBadge(
                        weather = uiState.activeWeather,
                        deviceHeadingDeg = liveCompass.azimuthDeg,
                        windUnit = uiState.userSettings.windUnit,
                        lang = uiState.userSettings.language,
                        onClick = onOpenCompassFull,
                    )
                    Surface(
                        onClick = { showQuickSpeciesSheet = true },
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.94f),
                    ) {
                        Text(
                            text = "🎯 ${if (isEn) activeSp.nameEn else activeSp.nameRu} ▾",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp),
                        )
                    }
                    MetricScaleBarBadge(
                        latitude = uiState.liveCameraCenter.lat,
                        zoom = uiState.liveCameraZoom,
                        isEn = isEn,
                    )
                }

                Column(
                    horizontalAlignment = Alignment.End,
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    ActiveMapStatusButton(
                        baseMapStyle = uiState.baseMapStyle,
                        installedMaps = uiState.installedLocalMaps,
                        officialOverlayMode = uiState.userSettings.officialOverlayMode,
                        layerDisplayMode = uiState.layerDisplayMode,
                        isEn = isEn,
                        onClick = { showMapLayersSheet = true },
                    )
                    if (uiState.isLoading) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surface.copy(alpha = 0.92f),
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 2.dp)
                                Text(
                                    text = stringResource(R.string.loading_terrain_weather),
                                    style = MaterialTheme.typography.labelSmall,
                                )
                            }
                        }
                    }

                    uiState.prefetchProgressText?.let { progress ->
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.94f),
                        ) {
                            Text(
                                text = progress,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            )
                        }
                    }
                }
            }

            uiState.errorMessage?.let { err ->
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.errorContainer,
                ) {
                    Text(
                        text = err,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        modifier = Modifier.padding(10.dp),
                    )
                }
            }
        }

        // Right-side clean 3-button field toolbar (decluttered: GPS, Add POI Pin, Hunting Grounds)
        Column(
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .padding(end = 10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            SmallFloatingActionButton(
                onClick = {
                    val hasFine = ContextCompat.checkSelfPermission(
                        context,
                        Manifest.permission.ACCESS_FINE_LOCATION,
                    ) == PackageManager.PERMISSION_GRANTED
                    val hasCoarse = ContextCompat.checkSelfPermission(
                        context,
                        Manifest.permission.ACCESS_COARSE_LOCATION,
                    ) == PackageManager.PERMISSION_GRANTED
                    if (hasFine || hasCoarse) {
                        triggerLocationFix()
                    } else {
                        locationPermissionLauncher.launch(
                            arrayOf(
                                Manifest.permission.ACCESS_FINE_LOCATION,
                                Manifest.permission.ACCESS_COARSE_LOCATION,
                            ),
                        )
                    }
                },
                containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.94f),
            ) {
                if (uiState.isLocating) {
                    CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                } else {
                    Icon(
                        imageVector = Icons.Default.MyLocation,
                        contentDescription = stringResource(R.string.center_my_location),
                        tint = if (uiState.userLocation != null) Color(0xFF29B6F6) else MaterialTheme.colorScheme.onSurface,
                    )
                }
            }

            SmallFloatingActionButton(
                onClick = { showWaypointsSheet = true },
                containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.94f),
            ) {
                Icon(
                    imageVector = Icons.Default.PinDrop,
                    contentDescription = stringResource(R.string.field_waypoints_title),
                    tint = if (uiState.waypoints.isNotEmpty()) Color(0xFFFFB300) else MaterialTheme.colorScheme.onSurface,
                )
            }

            SmallFloatingActionButton(
                onClick = { showZonesGuardSheet = true },
                containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.94f),
            ) {
                val shieldTint = when {
                    uiState.geofenceAlert?.isDanger == true -> Color(0xFFFF5252)
                    uiState.userSettings.showHuntingZonesLayer -> Color(0xFF69F0AE)
                    else -> MaterialTheme.colorScheme.onSurface
                }
                Icon(
                    imageVector = Icons.Default.Security,
                    contentDescription = stringResource(R.string.zones_sheet_title),
                    tint = shieldTint,
                )
            }
        }

        // Bottom Tactical Deck: Cell Inspector + Collapsible Legend/Sparkline/Compare + Time Slider
        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            SnackbarHost(hostState = snackbarHostState)

            AnimatedVisibility(visible = uiState.selectedWaypoint != null) {
                uiState.selectedWaypoint?.let { wp ->
                    SelectedWaypointPopupCard(
                        wp = wp,
                        userLocation = uiState.userLocation,
                        isEn = isEn,
                        onNavigate = {
                            val opened = LocationHelper.openExternalNavigation(context, wp.location, wp.title)
                            if (!opened) viewModel.showTransientMessage(noNavigatorMsg)
                        },
                        onDelete = {
                            viewModel.deleteWaypoint(wp.id)
                            viewModel.clearSelectedWaypoint()
                        },
                        onDismiss = viewModel::clearSelectedWaypoint,
                    )
                }
            }

            AnimatedVisibility(visible = uiState.inspectedCell != null) {
                uiState.inspectedCell?.let { cell ->
                    InspectedCellCard(
                        info = cell,
                        isEn = isEn,
                        onDismiss = viewModel::clearInspectedCell,
                    )
                }
            }

            if (uiState.compareModeEnabled && isDeckExpanded) {
                CompareSlicesPanel(
                    slotAHour = uiState.compareHourA,
                    slotBHour = uiState.compareHourB,
                    activeSlot = uiState.activeCompareSlot,
                    weatherA = uiState.weatherSliceA,
                    weatherB = uiState.weatherSliceB,
                    gridA = uiState.compareGridA,
                    gridB = uiState.compareGridB,
                    isEn = isEn,
                    windUnit = uiState.userSettings.windUnit,
                    onSelectSlot = viewModel::selectCompareSlot,
                    onSwapTap = viewModel::toggleActiveCompareSlot,
                )
            }

            // Unified Collapsible Tactical Deck
            CollapsibleTacticalDeck(
                uiState = uiState,
                isEn = isEn,
                isExpanded = isDeckExpanded,
                onToggleExpanded = { isDeckExpanded = !isDeckExpanded },
                onHourChanged = viewModel::setForecastHour,
                onSelectHuntingMethod = viewModel::setHuntingMethod,
                onToggleCompare = {
                    viewModel.toggleCompareMode()
                    if (!uiState.compareModeEnabled) isDeckExpanded = true
                },
                onSaveScenario = { viewModel.saveCurrentScenario() },
                onOpenNavigation = { target, label ->
                    val opened = LocationHelper.openExternalNavigation(context, target, label)
                    if (!opened) viewModel.showTransientMessage(noNavigatorMsg)
                },
            )
        }
    }

    if (showSpotSelectorSheet) {
        ModalBottomSheet(onDismissRequest = { showSpotSelectorSheet = false }) {
            SpotSelectorSheetContent(
                allSpots = uiState.allSpots,
                selectedSpotId = uiState.selectedSpot.id,
                defaultSpotId = uiState.userSettings.defaultSpotId,
                isEn = isEn,
                onSelectSpot = { spot ->
                    showSpotSelectorSheet = false
                    viewModel.selectSpot(spot)
                },
                onSetDefaultSpot = { spot ->
                    viewModel.setDefaultSpot(spot)
                },
                onDeleteCustomSpot = onDeleteCustomSpot,
                onImportBoundaryClick = {
                    importFileLauncher.launch(arrayOf("*/*"))
                },
            )
        }
    }

    if (showMapLayersSheet) {
        ModalBottomSheet(onDismissRequest = { showMapLayersSheet = false }) {
            MapLayersAndMenuSheetContent(
                baseMapStyle = uiState.baseMapStyle,
                layerDisplayMode = uiState.layerDisplayMode,
                installedMaps = uiState.installedLocalMaps,
                isPrefetching = uiState.isPrefetchingOffline,
                isEn = isEn,
                onSelectBaseStyle = { style ->
                    viewModel.setBaseMapStyle(style)
                },
                onSelectLayerMode = { mode ->
                    viewModel.setLayerDisplayMode(mode)
                },
                onFocusInstalledMap = { map ->
                    showMapLayersSheet = false
                    viewModel.openLocalOfflineMap(map)
                },
                onOpenOfflineMapsManager = {
                    showMapLayersSheet = false
                    onOpenOfflineMaps()
                },
                onPrefetchSpotCache = viewModel::prefetchCurrentSpotOffline,
                onRefreshWeather = viewModel::refreshCurrentSpot,
                onOpenScenarios = {
                    showMapLayersSheet = false
                    onOpenScenarios()
                },
                onOpenSettings = {
                    showMapLayersSheet = false
                    onOpenSettings()
                },
            )
        }
    }

    if (showWaypointsSheet) {
        ModalBottomSheet(onDismissRequest = { showWaypointsSheet = false }) {
            FieldWaypointsSheetContent(
                waypoints = uiState.waypoints,
                activeSpeciesId = uiState.userSettings.targetSpeciesId,
                userLocation = uiState.userLocation,
                isEn = isEn,
                onAddWaypoint = { type, spId, note, crop, useGps ->
                    viewModel.addFieldWaypoint(type, spId, note, crop, useGps)
                    showWaypointsSheet = false
                },
                onFocusOnMap = { wp ->
                    showWaypointsSheet = false
                    viewModel.focusWaypointOnMap(wp)
                },
                onDeleteWaypoint = viewModel::deleteWaypoint,
                onNavigateTo = { wp ->
                    showWaypointsSheet = false
                    val opened = LocationHelper.openExternalNavigation(context, wp.location, wp.title)
                    if (!opened) viewModel.showTransientMessage(noNavigatorMsg)
                },
            )
        }
    }

    if (showQuickSpeciesSheet) {
        ModalBottomSheet(onDismissRequest = { showQuickSpeciesSheet = false }) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = if (isEn) "Target Game Species" else "Целевой вид охоты (пушные и птицы)",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                )
                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                    contentPadding = PaddingValues(bottom = 24.dp),
                ) {
                    items(GameSpeciesCatalog.allSpecies, key = { it.id }) { sp ->
                        val selected = sp.id == uiState.userSettings.targetSpeciesId
                        Card(
                            onClick = {
                                showQuickSpeciesSheet = false
                                viewModel.setTargetSpeciesId(sp.id)
                            },
                            colors = CardDefaults.cardColors(
                                containerColor = if (selected) {
                                    MaterialTheme.colorScheme.primaryContainer
                                } else {
                                    MaterialTheme.colorScheme.surfaceVariant
                                },
                            ),
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 8.dp),
                            ) {
                                Text(
                                    text = if (isEn) sp.nameEn else sp.nameRu,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                )
                                Text(
                                    text = "${sp.subGroup.titleRu} • ${sp.shotSizeRu}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showZonesGuardSheet) {
        ModalBottomSheet(onDismissRequest = { showZonesGuardSheet = false }) {
            ZonesGuardSheetContent(
                showZonesLayer = uiState.userSettings.showHuntingZonesLayer,
                isLiveGpsTracking = uiState.isLiveGpsTracking,
                selectedMacroZoneId = uiState.selectedMacroZone?.id,
                officialOverlayMode = uiState.userSettings.officialOverlayMode,
                officialOverlayOpacity = uiState.userSettings.officialOverlayOpacity,
                regionalZones = uiState.regionalZones,
                osmRestrictedCount = uiState.osmRestrictedZones.size,
                isEn = isEn,
                onToggleLayer = viewModel::setShowHuntingZonesLayer,
                onToggleLiveGps = { enabled ->
                    viewModel.setLiveGpsTracking(enabled)
                    if (enabled) triggerLocationFix()
                },
                onSelectMacroZone = { zone ->
                    showZonesGuardSheet = false
                    viewModel.selectMacroZone(zone)
                },
                onSelectOfficialMode = viewModel::setOfficialOverlayMode,
                onChangeOfficialOpacity = viewModel::setOfficialOverlayOpacity,
                onImportStatusClick = { status ->
                    pendingZoneImportStatus = status
                    importZonesLauncher.launch(arrayOf("*/*"))
                },
                onDeleteZone = viewModel::deleteRegionalZone,
            )
        }
    }

    if (showEditLandCoverDialog) {
        EditLandCoverDialog(
            initialType = uiState.selectedSpot.landCoverHint.dominantType,
            initialHasShelter = uiState.selectedSpot.landCoverHint.hasEdgeShelterbelt,
            onDismiss = { showEditLandCoverDialog = false },
            onConfirm = { type, hasShelter ->
                showEditLandCoverDialog = false
                viewModel.updateSelectedSpotLandCover(type, hasShelter)
            },
        )
    }

    if (uiState.showSaveSpotDialog) {
        SaveCustomSpotDialog(
            defaultName = stringResource(R.string.my_spot_default_name),
            onDismiss = viewModel::dismissSaveSpotDialog,
            onConfirm = viewModel::confirmSaveCustomSpot,
        )
    }
}

@Composable
private fun GeofenceSafetyBanner(
    alert: GeofenceSafetyAlert,
    isEn: Boolean,
    onDismiss: () -> Unit,
) {
    val bgColor = when (alert.status) {
        GeofenceSafetyStatus.INSIDE_PROHIBITED -> Color(0xFFB71C1C).copy(alpha = 0.96f)
        GeofenceSafetyStatus.APPROACHING_PROHIBITED,
        GeofenceSafetyStatus.OUTSIDE_PERMITTED_SPOT,
        -> Color(0xFFE65100).copy(alpha = 0.95f)
        GeofenceSafetyStatus.SAFE_INSIDE_SPOT -> Color(0xFF1B5E20).copy(alpha = 0.94f)
    }

    Surface(
        shape = RoundedCornerShape(12.dp),
        color = bgColor,
        tonalElevation = 6.dp,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Icon(
                imageVector = if (alert.isDanger) Icons.Default.WarningAmber else Icons.Default.Security,
                contentDescription = null,
                tint = Color.White,
                modifier = Modifier.size(20.dp),
            )
            Text(
                text = if (isEn) alert.messageEn else alert.messageRu,
                style = MaterialTheme.typography.labelMedium,
                color = Color.White,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.weight(1f),
            )
            if (!alert.isDanger) {
                IconButton(onClick = onDismiss, modifier = Modifier.size(26.dp)) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(16.dp),
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ZonesGuardSheetContent(
    showZonesLayer: Boolean,
    isLiveGpsTracking: Boolean,
    selectedMacroZoneId: String?,
    officialOverlayMode: OfficialOverlayMode,
    officialOverlayOpacity: Float,
    regionalZones: List<HuntingZonePolygon>,
    osmRestrictedCount: Int,
    isEn: Boolean,
    onToggleLayer: (Boolean) -> Unit,
    onToggleLiveGps: (Boolean) -> Unit,
    onSelectMacroZone: (HuntingZonePolygon?) -> Unit,
    onSelectOfficialMode: (OfficialOverlayMode) -> Unit,
    onChangeOfficialOpacity: (Float) -> Unit,
    onImportStatusClick: (ZoneLegalStatus) -> Unit,
    onDeleteZone: (String) -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = stringResource(R.string.zones_sheet_title),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
            )
            Switch(
                checked = showZonesLayer,
                onCheckedChange = onToggleLayer,
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = if (isEn) "Live GPS Border Guard (active walking)" else "Живой GPS-контроль границ в движении",
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.weight(1f),
            )
            Switch(
                checked = isLiveGpsTracking,
                onCheckedChange = onToggleLiveGps,
            )
        }

        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
            shape = RoundedCornerShape(14.dp),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(
                    text = if (isEn) {
                        "Official Map of Ministry of Natural Resources SK (mpr26.ru)"
                    } else {
                        "Официальная карта Минприроды СК (mpr26.ru)"
                    },
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary,
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    FilterChip(
                        selected = officialOverlayMode == OfficialOverlayMode.MPR26_ZOOR_OOPT,
                        onClick = { onSelectOfficialMode(OfficialOverlayMode.MPR26_ZOOR_OOPT) },
                        label = {
                            Text(
                                text = if (isEn) "ZOOR + OOPT + ODOU" else "ЗООР + ООПТ + ОДОУ",
                                style = MaterialTheme.typography.labelSmall,
                            )
                        },
                    )
                    FilterChip(
                        selected = officialOverlayMode == OfficialOverlayMode.MPR26_HUNTING_CODES,
                        onClick = { onSelectOfficialMode(OfficialOverlayMode.MPR26_HUNTING_CODES) },
                        label = {
                            Text(
                                text = if (isEn) "Ground Codes 26:XX" else "Коды угодий 26:XX",
                                style = MaterialTheme.typography.labelSmall,
                            )
                        },
                    )
                    FilterChip(
                        selected = officialOverlayMode == OfficialOverlayMode.NONE,
                        onClick = { onSelectOfficialMode(OfficialOverlayMode.NONE) },
                        label = {
                            Text(
                                text = if (isEn) "Off" else "Выкл",
                                style = MaterialTheme.typography.labelSmall,
                            )
                        },
                    )
                }

                if (officialOverlayMode != OfficialOverlayMode.NONE) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(
                            text = if (isEn) {
                                "Opacity ${(officialOverlayOpacity * 100).roundToInt()}%"
                            } else {
                                "Яркость схемы ${(officialOverlayOpacity * 100).roundToInt()}%"
                            },
                            style = MaterialTheme.typography.labelSmall,
                        )
                        Slider(
                            value = officialOverlayOpacity,
                            onValueChange = onChangeOfficialOpacity,
                            valueRange = 0.15f..0.90f,
                            modifier = Modifier
                                .weight(1f)
                                .height(28.dp),
                        )
                    }
                    Text(
                        text = if (isEn) {
                            "Legend: Pink = Public ODOU • Beige = Leased Ground • Solid Red = OOPT Sanctuary (No Hunting) • Blue Hatch = ZOOR Protection Zone (No Hunting) • Green Grid = Dog Training"
                        } else {
                            "Обозначения МПР СК: Розовый — ОДОУ • Бежевый — закреплённые хозяйства • Ярко-красный — ООПТ (запрет) • Синяя штриховка — ЗООР (запрет) • Зелёная сетка — натаска собак"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }

        Text(
            text = if (isEn) {
                "Auto-detected around ground (OSM): $osmRestrictedCount restricted polygons (OOPT, military, 200 m housing buffer). Probability inside prohibited zones is forced to 0%."
            } else {
                "Автопоиск вокруг угодья (OSM): $osmRestrictedCount запретных контуров (ООПТ, заказники, полигоны, жильё с буфером 200 м по п. 72.1). Вероятность внутри них обнуляется (0%)."
            },
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            FilledTonalButton(
                onClick = { onImportStatusClick(ZoneLegalStatus.PROHIBITED_OOPT_ZOOR) },
                modifier = Modifier.fillMaxWidth(),
            ) {
                Icon(Icons.Default.FileOpen, contentDescription = null, modifier = Modifier.size(18.dp), tint = Color(0xFFFF5252))
                Spacer(modifier = Modifier.width(8.dp))
                Text(stringResource(R.string.zones_import_prohibited))
            }
            FilledTonalButton(
                onClick = { onImportStatusClick(ZoneLegalStatus.LEASED_HUNTING_GROUND) },
                modifier = Modifier.fillMaxWidth(),
            ) {
                Icon(Icons.Default.FileOpen, contentDescription = null, modifier = Modifier.size(18.dp), tint = Color(0xFFFFD600))
                Spacer(modifier = Modifier.width(8.dp))
                Text(stringResource(R.string.zones_import_leased))
            }
            FilledTonalButton(
                onClick = { onImportStatusClick(ZoneLegalStatus.PERMITTED_ODOU) },
                modifier = Modifier.fillMaxWidth(),
            ) {
                Icon(Icons.Default.FileOpen, contentDescription = null, modifier = Modifier.size(18.dp), tint = Color(0xFF69F0AE))
                Spacer(modifier = Modifier.width(8.dp))
                Text(stringResource(R.string.zones_import_odou))
            }
        }

        LazyColumn(
            verticalArrangement = Arrangement.spacedBy(6.dp),
            contentPadding = PaddingValues(bottom = 24.dp),
        ) {
            items(regionalZones, key = { it.id }) { zone ->
                val dotColor = when (zone.status) {
                    ZoneLegalStatus.PROHIBITED_OOPT_ZOOR,
                    ZoneLegalStatus.RESIDENTIAL_BUFFER_200M,
                    -> Color(0xFFFF1744)
                    ZoneLegalStatus.LEASED_HUNTING_GROUND -> Color(0xFFFFD600)
                    ZoneLegalStatus.PERMITTED_ODOU -> Color(0xFF00E676)
                }
                val isUserZone = zone.id.startsWith("rz_")
                val isSelectableHuntZone = zone.status == ZoneLegalStatus.PERMITTED_ODOU ||
                    zone.status == ZoneLegalStatus.LEASED_HUNTING_GROUND
                val isSelectedMacro = zone.id == selectedMacroZoneId
                Card(
                    onClick = {
                        if (isSelectableHuntZone) {
                            onSelectMacroZone(if (isSelectedMacro) null else zone)
                        }
                    },
                    colors = CardDefaults.cardColors(
                        containerColor = if (isSelectedMacro) {
                            MaterialTheme.colorScheme.primaryContainer
                        } else {
                            MaterialTheme.colorScheme.surfaceVariant
                        },
                    ),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(12.dp)
                                .clip(CircleShape)
                                .background(dotColor),
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = zone.name,
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.Bold,
                            )
                            if (zone.operatorName.isNotBlank()) {
                                Text(
                                    text = "${zone.operatorName} • ${if (isEn) "Tap to select whole zone" else "Нажмите — выделить всё хозяйство"}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                        if (isUserZone) {
                            IconButton(
                                onClick = { onDeleteZone(zone.id) },
                                modifier = Modifier.size(28.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Default.DeleteOutline,
                                    contentDescription = stringResource(R.string.scenario_delete),
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MapCenterCrosshair(modifier: Modifier = Modifier) {
    Canvas(modifier = modifier.size(22.dp)) {
        val cx = size.width / 2f
        val cy = size.height / 2f
        val color = Color.White.copy(alpha = 0.72f)
        val shadow = Color.Black.copy(alpha = 0.45f)
        drawLine(shadow, Offset(0f, cy), Offset(size.width, cy), strokeWidth = 3.5f)
        drawLine(shadow, Offset(cx, 0f), Offset(cx, size.height), strokeWidth = 3.5f)
        drawLine(color, Offset(2f, cy), Offset(size.width - 2f, cy), strokeWidth = 1.6f)
        drawLine(color, Offset(cx, 2f), Offset(cx, size.height - 2f), strokeWidth = 1.6f)
    }
}

@Composable
private fun SolarLunarPill(
    info: ru.zaycelov.app.domain.logic.SolarLunarInfo,
    isEn: Boolean,
) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.88f),
        tonalElevation = 2.dp,
    ) {
        Text(
            text = if (isEn) {
                "☀ ${info.sunriseLabel}–${info.sunsetLabel} (dusk ${info.civilDuskLabel}) • ${info.moonEmoji} ${info.moonIlluminationPercent}%"
            } else {
                "☀ ${info.sunriseLabel}–${info.sunsetLabel} (сум. ${info.civilDuskLabel}) • ${info.moonEmoji} ${info.moonIlluminationPercent}%"
            },
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
        )
    }
}

@Composable
private fun MetricScaleBarBadge(
    latitude: Double,
    zoom: Double,
    isEn: Boolean,
) {
    val metersPerDp = (156_543.03392 * cos(Math.toRadians(latitude.coerceIn(-80.0, 80.0)))) /
        Math.pow(2.0, zoom.coerceIn(2.0, 20.0))
    val targetMeters = metersPerDp * 68.0
    val niceSteps = doubleArrayOf(20.0, 50.0, 100.0, 200.0, 500.0, 1000.0, 2000.0, 5000.0, 10_000.0, 20_000.0)
    val chosenMeters = niceSteps.minByOrNull { kotlin.math.abs(it - targetMeters) } ?: 200.0
    val barDp = (chosenMeters / metersPerDp).toFloat().coerceIn(32f, 110f)
    val label = if (chosenMeters >= 1000.0) {
        val km = (chosenMeters / 1000.0).roundToInt()
        if (isEn) "$km km" else "$km км"
    } else {
        val m = chosenMeters.roundToInt()
        if (isEn) "$m m" else "$m м"
    }

    Surface(
        shape = RoundedCornerShape(8.dp),
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.85f),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Box(
                modifier = Modifier
                    .width(barDp.dp)
                    .height(6.dp)
                    .border(1.5.dp, Color(0xFFFFD54F))
                    .background(Color(0x55FFD54F)),
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.SemiBold,
            )
        }
    }
}

@Composable
private fun ActiveMapStatusButton(
    baseMapStyle: BaseMapStyle,
    installedMaps: List<InstalledLocalMap>,
    officialOverlayMode: OfficialOverlayMode,
    layerDisplayMode: LayerDisplayMode,
    isEn: Boolean,
    onClick: () -> Unit,
) {
    val activeVector = installedMaps.firstOrNull {
        it.isActive && (it.format == LocalMapFormat.GARMIN_IMG || it.format == LocalMapFormat.OSM_XML)
    }
    val activeMbtiles = installedMaps.firstOrNull {
        it.isActive && (it.format == LocalMapFormat.MBTILES || it.format == LocalMapFormat.SQLITEDB)
    }
    val baseName = when (baseMapStyle) {
        BaseMapStyle.TOPO_HILLSHADE_RU -> if (isEn) "Hunter Topo HD" else "Топо HD"
        BaseMapStyle.SATELLITE -> if (isEn) "Sat Hybrid HD" else "Спутник HD"
        BaseMapStyle.OSM_STANDARD -> if (isEn) "Classic Topo" else "Топо РФ"
        BaseMapStyle.LOCAL_OFFLINE -> activeMbtiles?.title?.take(14)
            ?: if (isEn) "Offline HD" else "Офлайн HD"
    }
    val extraBadge = buildString {
        if (activeVector != null) {
            append(" + ")
            append(activeVector.format.badge)
        }
        if (officialOverlayMode != OfficialOverlayMode.NONE) {
            append(if (isEn) " + MNR" else " + МПР")
        }
        if (layerDisplayMode == LayerDisplayMode.NONE) {
            append(if (isEn) " (Clean)" else " (Чистая)")
        }
    }

    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.94f),
        tonalElevation = 4.dp,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Icon(
                imageVector = Icons.Default.Layers,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(16.dp),
            )
            Column(horizontalAlignment = Alignment.End) {
                Text(
                    text = "$baseName ▾",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                )
                if (extraBadge.isNotBlank()) {
                    Text(
                        text = extraBadge.removePrefix(" + "),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                        maxLines = 1,
                    )
                }
            }
        }
    }
}

@Composable
private fun SelectedWaypointPopupCard(
    wp: FieldWaypoint,
    userLocation: GeoPoint?,
    isEn: Boolean,
    onNavigate: () -> Unit,
    onDelete: () -> Unit,
    onDismiss: () -> Unit,
) {
    val lang = if (isEn) AppLanguage.EN else AppLanguage.RU
    Card(
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.97f),
        ),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "📌 ${wp.title}",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                )
                if (wp.notes.isNotBlank()) {
                    Text(
                        text = wp.notes,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                    )
                }
                val meta = buildString {
                    if (userLocation != null) {
                        append(LocationHelper.formatDistanceAndBearing(userLocation, wp.location, lang))
                    } else {
                        append("%.5f, %.5f".format(java.util.Locale.US, wp.location.lat, wp.location.lon))
                    }
                    if (wp.weatherNote.isNotBlank()) append(" • ${wp.weatherNote}")
                }
                Text(
                    text = meta,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f),
                )
            }
            IconButton(onClick = onNavigate, modifier = Modifier.size(32.dp)) {
                Icon(Icons.Default.Navigation, contentDescription = null, modifier = Modifier.size(18.dp))
            }
            IconButton(onClick = onDelete, modifier = Modifier.size(32.dp)) {
                Icon(Icons.Default.DeleteOutline, contentDescription = null, modifier = Modifier.size(18.dp))
            }
            IconButton(onClick = onDismiss, modifier = Modifier.size(28.dp)) {
                Icon(Icons.Default.Close, contentDescription = null, modifier = Modifier.size(16.dp))
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MapLayersAndMenuSheetContent(
    baseMapStyle: BaseMapStyle,
    layerDisplayMode: LayerDisplayMode,
    installedMaps: List<InstalledLocalMap>,
    isPrefetching: Boolean,
    isEn: Boolean,
    onSelectBaseStyle: (BaseMapStyle) -> Unit,
    onSelectLayerMode: (LayerDisplayMode) -> Unit,
    onFocusInstalledMap: (InstalledLocalMap) -> Unit,
    onOpenOfflineMapsManager: () -> Unit,
    onPrefetchSpotCache: () -> Unit,
    onRefreshWeather: () -> Unit,
    onOpenScenarios: () -> Unit,
    onOpenSettings: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text(
            text = if (isEn) "Active Map & Layers" else "Выбор карты и слоёв",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
        )

        val styles = listOf(
            Triple(
                BaseMapStyle.TOPO_HILLSHADE_RU,
                if (isEn) "🗺 Hunter Topo HD + 3D Relief" else "🗺 Топо Охотника HD + 3D Рельеф",
                if (isEn) "Every dirt track, tree row, canal & contour up to Z18" else "Все грунтовки, лесополосы, балки, каналы и высоты до Z18",
            ),
            Triple(
                BaseMapStyle.SATELLITE,
                if (isEn) "🛰 Satellite Hybrid HD" else "🛰 Спутник Гибрид HD (с дорогами и названиями)",
                if (isEn) "High-res imagery + roads, villages & transparent MNR borders" else "Спутник Z19 + дороги, названия и прозрачная схема МПР",
            ),
            Triple(
                BaseMapStyle.OSM_STANDARD,
                if (isEn) "🏔 Classic Topo RU" else "🏔 Топо РФ Классик (OpenTopoMap)",
                if (isEn) "Classic topographic heights & forest shading" else "Классическая топографическая карта с горизонталями",
            ),
            Triple(
                BaseMapStyle.LOCAL_OFFLINE,
                if (isEn) "📂 Local HD Archive (.mbtiles / SAS.Planet)" else "📂 Локальная HD-карта (.mbtiles / SAS.Планета)",
                if (isEn) "Downloaded Zoom 11–16 packs & Garmin .img" else "Скачанные в память HD-карты угодий (Zoom 11–16) и .img",
            ),
        )

        styles.forEach { (st, title, sub) ->
            val selected = baseMapStyle == st
            Card(
                onClick = { onSelectBaseStyle(st) },
                colors = CardDefaults.cardColors(
                    containerColor = if (selected) {
                        MaterialTheme.colorScheme.primaryContainer
                    } else {
                        MaterialTheme.colorScheme.surfaceVariant
                    },
                ),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                        Text(sub, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    if (selected) {
                        Icon(Icons.Default.Check, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    }
                }
            }
        }

        Text(
            text = if (isEn) "Probability Overlay on Map" else "Слой расчёта вероятности дичи",
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.Bold,
        )
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            FilterChip(
                selected = layerDisplayMode == LayerDisplayMode.HEATMAP_AND_ISOLINES,
                onClick = { onSelectLayerMode(LayerDisplayMode.HEATMAP_AND_ISOLINES) },
                label = { Text(if (isEn) "Heatmap + Lines" else "Тепловая + линии") },
            )
            FilterChip(
                selected = layerDisplayMode == LayerDisplayMode.ISOLINES_ONLY,
                onClick = { onSelectLayerMode(LayerDisplayMode.ISOLINES_ONLY) },
                label = { Text(if (isEn) "Contours Only" else "Только контуры") },
            )
            FilterChip(
                selected = layerDisplayMode == LayerDisplayMode.NONE,
                onClick = { onSelectLayerMode(LayerDisplayMode.NONE) },
                label = { Text(if (isEn) "Clean Map (Off)" else "Чистая карта (Выкл)") },
            )
        }

        if (installedMaps.isNotEmpty()) {
            Text(
                text = if (isEn) "Loaded Local Files (tap to jump)" else "Подключённые файлы карт (нажмите — перейти):",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.primary,
                fontWeight = FontWeight.Bold,
            )
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                installedMaps.filter { it.isActive }.forEach { m ->
                    AssistChip(
                        onClick = { onFocusInstalledMap(m) },
                        label = { Text("${m.format.badge}: ${m.title.take(18)}", style = MaterialTheme.typography.labelSmall) },
                    )
                }
            }
        }

        Button(
            onClick = onOpenOfflineMapsManager,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Icon(Icons.Default.CloudDownload, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(8.dp))
            Text(if (isEn) "Offline Maps RU (.img / .mbtiles / .osm)" else "Карты регионов РФ (.img / .mbtiles / .osm)")
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            FilledTonalButton(onClick = onPrefetchSpotCache, enabled = !isPrefetching, modifier = Modifier.weight(1f)) {
                Text(if (isEn) "Cache Spot" else "Кэш участка", style = MaterialTheme.typography.labelSmall)
            }
            FilledTonalButton(onClick = onRefreshWeather, modifier = Modifier.weight(1f)) {
                Text(if (isEn) "Refresh" else "Обновить", style = MaterialTheme.typography.labelSmall)
            }
            FilledTonalButton(onClick = onOpenScenarios, modifier = Modifier.weight(1f)) {
                Text(if (isEn) "Scenarios" else "Сценарии", style = MaterialTheme.typography.labelSmall)
            }
            FilledTonalButton(onClick = onOpenSettings, modifier = Modifier.weight(1f)) {
                Text(if (isEn) "Settings" else "Настройки", style = MaterialTheme.typography.labelSmall)
            }
        }
    }
}

@Composable
private fun WindCompassBadge(
    weather: WeatherSnapshot?,
    deviceHeadingDeg: Float,
    windUnit: ru.zaycelov.app.data.local.WindSpeedUnit,
    lang: AppLanguage,
    onClick: () -> Unit,
) {
    val isEn = lang == AppLanguage.EN
    val compassDirs = if (isEn) {
        arrayOf("N", "NE", "E", "SE", "S", "SW", "W", "NW")
    } else {
        arrayOf("С", "СВ", "В", "ЮВ", "Ю", "ЮЗ", "З", "СЗ")
    }
    val headingDir = compassDirs[((deviceHeadingDeg / 45.0).roundToInt()) % 8]
    val windZone = weather?.let { evaluateWindApproachZone(deviceHeadingDeg, it.windDirectionDeg) } ?: 1
    val ringColor = when (windZone) {
        0 -> Color(0xFF00E676)
        1 -> Color(0xFFFFD54F)
        else -> Color(0xFFFF5252)
    }
    val subText = if (weather != null) {
        val approachShort = when (windZone) {
            0 -> if (isEn) "Into wind ✓" else "На ветер ✓"
            1 -> if (isEn) "Crosswind" else "Вполветра"
            else -> if (isEn) "Wind at back!" else "Ветер в спину!"
        }
        val speedText = formatWindSpeed(weather.windSpeedMs, windUnit, lang)
        val wDir = if (isEn) weather.windCompassEn() else weather.windCompassRu()
        "$approachShort • $speedText $wDir"
    } else {
        if (isEn) "Tap for full compass" else "Нажмите — большой компас"
    }

    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.94f),
        tonalElevation = 4.dp,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Canvas(modifier = Modifier.size(38.dp)) {
                val cx = size.width / 2f
                val cy = size.height / 2f
                val r = size.minDimension * 0.46f
                drawCircle(Color(0xFF18241C), radius = r)
                drawCircle(
                    color = ringColor,
                    radius = r,
                    style = androidx.compose.ui.graphics.drawscope.Stroke(width = 2.6f),
                )
                // Classic red/white diamond compass needle rotating smoothly at 60 FPS
                rotate(degrees = -deviceHeadingDeg, pivot = Offset(cx, cy)) {
                    val needleLen = r * 0.78f
                    val halfW = r * 0.24f
                    val northNeedle = Path().apply {
                        moveTo(cx, cy - needleLen)
                        lineTo(cx - halfW, cy)
                        lineTo(cx + halfW, cy)
                        close()
                    }
                    val southNeedle = Path().apply {
                        moveTo(cx, cy + needleLen)
                        lineTo(cx - halfW, cy)
                        lineTo(cx + halfW, cy)
                        close()
                    }
                    drawPath(northNeedle, Color(0xFFFF3D00))
                    drawPath(southNeedle, Color(0xFFECEFF1))
                }
                drawCircle(Color(0xFFFFD54F), radius = 2.8f, center = Offset(cx, cy))
            }
            Column {
                Text(
                    text = "🧭 ${deviceHeadingDeg.roundToInt()}° $headingDir",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    text = subText,
                    style = MaterialTheme.typography.labelSmall,
                    color = ringColor,
                )
            }
        }
    }
}

@Composable
private fun InspectedCellCard(
    info: InspectedCellInfo,
    isEn: Boolean,
    onDismiss: () -> Unit,
) {
    val pct = (info.probability * 100).roundToInt()
    val aspectLabels = if (isEn) {
        arrayOf("N", "NE", "E", "SE", "S", "SW", "W", "NW")
    } else {
        arrayOf("С", "СВ", "В", "ЮВ", "Ю", "ЮЗ", "З", "СЗ")
    }
    val aspectDir = aspectLabels[((info.aspectDegrees / 45.0).roundToInt()) % 8]

    Card(
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.96f),
        ),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = if (isEn) {
                        "Point: $pct% • ${info.elevationM.roundToInt()} m • slope ${"%.1f".format(java.util.Locale.US, info.slopeDegrees)}° $aspectDir"
                    } else {
                        "Точка: $pct% • ${info.elevationM.roundToInt()} м • уклон ${"%.1f".format(java.util.Locale.US, info.slopeDegrees)}° $aspectDir"
                    },
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                )
                Text(
                    text = if (isEn) {
                        "Edge ${info.distanceToEdgeM.roundToInt()} m • ${info.dominantFactorEn}"
                    } else {
                        "До посадки/края ${info.distanceToEdgeM.roundToInt()} м • ${info.dominantFactorRu}"
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (info.officialCellStatus != Mpr26OfficialStatus.UNKNOWN) {
                    val statusTxt = if (isEn) info.officialCellStatus.labelEn else info.officialCellStatus.labelRu
                    val statusColor = if (info.officialCellStatus.isProhibited) {
                        Color(0xFFFF5252)
                    } else {
                        Color(0xFF69F0AE)
                    }
                    Text(
                        text = statusTxt,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = statusColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            IconButton(onClick = onDismiss, modifier = Modifier.size(28.dp)) {
                Icon(Icons.Default.Close, contentDescription = null, modifier = Modifier.size(16.dp))
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CollapsibleTacticalDeck(
    uiState: MapUiState,
    isEn: Boolean,
    isExpanded: Boolean,
    onToggleExpanded: () -> Unit,
    onHourChanged: (Int) -> Unit,
    onSelectHuntingMethod: (HuntingMethod) -> Unit,
    onToggleCompare: () -> Unit,
    onSaveScenario: () -> Unit,
    onOpenNavigation: (GeoPoint, String) -> Unit,
) {
    val probGrid = uiState.activeProbabilityGrid
    val activeHour = if (uiState.compareModeEnabled) {
        if (uiState.activeCompareSlot == CompareSlot.SLOT_A) uiState.compareHourA else uiState.compareHourB
    } else {
        uiState.selectedHourOffset
    }
    val weather = uiState.activeWeather
    val navTarget = probGrid?.hotspotCenter ?: uiState.selectedSpot.center
    val spotLabel = if (isEn) uiState.selectedSpot.nameEn else uiState.selectedSpot.name

    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.95f),
        ),
    ) {
        Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
            // Compact Header Row (always visible — takes minimal screen height on the move)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onToggleExpanded),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f),
                ) {
                    val badgeColor = when (probGrid?.confidence) {
                        ConfidenceLevel.HIGH -> Color(0xFFEF6C00)
                        ConfidenceLevel.MEDIUM -> Color(0xFFF9A825)
                        else -> Color(0xFF66BB6A)
                    }
                    Box(
                        modifier = Modifier
                            .size(10.dp)
                            .clip(CircleShape)
                            .background(badgeColor),
                    )
                    Column {
                        val peakTxt = probGrid?.let { "${(it.maxProbability * 100).roundToInt()}%" } ?: "—"
                        val timeTxt = weather?.shortTimeLabel() ?: "+${activeHour}ч"
                        Text(
                            text = "${if (isEn) "Peak" else "Пик"} $peakTxt • +${activeHour}${if (isEn) "h" else "ч"} ($timeTxt)",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                        )
                        val distLabel = if (uiState.userLocation != null) {
                            val lang = if (isEn) AppLanguage.EN else AppLanguage.RU
                            stringResource(
                                R.string.distance_to_hotspot,
                                LocationHelper.formatDistanceAndBearing(uiState.userLocation, navTarget, lang),
                            )
                        } else {
                            probGrid?.let { if (isEn) it.explanationEn else it.explanationRu } ?: ""
                        }
                        Text(
                            text = distLabel,
                            style = MaterialTheme.typography.labelSmall,
                            color = if (uiState.userLocation != null) Color(0xFF81D4FA) else MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = { onOpenNavigation(navTarget, spotLabel) },
                        modifier = Modifier.size(34.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Default.Navigation,
                            contentDescription = stringResource(R.string.route_to_hotspot),
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                    IconButton(
                        onClick = onSaveScenario,
                        enabled = probGrid != null,
                        modifier = Modifier.size(34.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Default.BookmarkAdd,
                            contentDescription = stringResource(R.string.save_scenario),
                            modifier = Modifier.size(20.dp),
                        )
                    }
                    Icon(
                        imageVector = if (isExpanded) Icons.Default.ExpandMore else Icons.Default.ExpandLess,
                        contentDescription = null,
                    )
                }
            }

            // Expanded Details: Full explanation, tactical advice, gradient legend, 48h sparkline, compare toggle
            AnimatedVisibility(visible = isExpanded) {
                Column(modifier = Modifier.padding(top = 6.dp)) {
                    probGrid?.let { grid ->
                        Text(
                            text = if (isEn) grid.explanationEn else grid.explanationRu,
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.Medium,
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        val methodAdvice = when (uiState.userSettings.huntingMethod) {
                            HuntingMethod.STALKING_SOLO -> ""
                            HuntingMethod.WITH_DOG -> if (isEn) {
                                " • Dog: quarter strictly into wind; morning dew boosts scent."
                            } else {
                                " • С собакой: пускайте челноком строго на ветер; утренняя роса и влажность усиливают чутьё."
                            }
                            HuntingMethod.BLIND_DECOY -> if (isEn) {
                                " • Blind/Decoy: set hide downwind of flight/feeding lane."
                            } else {
                                " • Засидка/скрадок: располагайтесь с подветренной стороны от пути перелёта или жировки."
                            }
                        }
                        Text(
                            text = "${stringResource(R.string.tactical_advice_prefix)} ${
                                if (isEn) grid.tacticalAdviceEn else grid.tacticalAdviceRu
                            }$methodAdvice",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.secondary,
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            FilterChip(
                                selected = uiState.userSettings.huntingMethod == HuntingMethod.STALKING_SOLO,
                                onClick = { onSelectHuntingMethod(HuntingMethod.STALKING_SOLO) },
                                label = { Text(if (isEn) "Solo Stalk" else "Самотоп", style = MaterialTheme.typography.labelSmall) },
                            )
                            FilterChip(
                                selected = uiState.userSettings.huntingMethod == HuntingMethod.WITH_DOG,
                                onClick = { onSelectHuntingMethod(HuntingMethod.WITH_DOG) },
                                label = { Text(if (isEn) "With Dog" else "С собакой", style = MaterialTheme.typography.labelSmall) },
                            )
                            FilterChip(
                                selected = uiState.userSettings.huntingMethod == HuntingMethod.BLIND_DECOY,
                                onClick = { onSelectHuntingMethod(HuntingMethod.BLIND_DECOY) },
                                label = { Text(if (isEn) "Blind / Decoy" else "Засидка", style = MaterialTheme.typography.labelSmall) },
                            )
                        }
                        if (grid.topHotspots.size > 1) {
                            Spacer(modifier = Modifier.height(4.dp))
                            val zonesText = grid.topHotspots.joinToString("  •  ") { z ->
                                "#${z.rank}: ${(z.probability * 100).roundToInt()}%"
                            }
                            Text(
                                text = "${if (isEn) "Top zones:" else "Топ зоны:"} $zonesText",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary,
                            )
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Text("0%", style = MaterialTheme.typography.labelSmall)
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(7.dp)
                                    .clip(RoundedCornerShape(4.dp))
                                    .background(
                                        Brush.horizontalGradient(
                                            colors = listOf(
                                                Color(0xFF2E7D32),
                                                Color(0xFF7CB342),
                                                Color(0xFFFDD835),
                                                Color(0xFFFB8C00),
                                                Color(0xFFD32F2F),
                                            ),
                                        ),
                                    ),
                            )
                            Text("100%", style = MaterialTheme.typography.labelSmall)
                        }
                    }

                    if (uiState.hourlyPeakProbabilities.isNotEmpty()) {
                        Spacer(modifier = Modifier.height(8.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = stringResource(R.string.best_hours_48h),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            FilterChip(
                                selected = uiState.compareModeEnabled,
                                onClick = onToggleCompare,
                                label = { Text(stringResource(R.string.compare_mode), style = MaterialTheme.typography.labelSmall) },
                            )
                        }
                        Spacer(modifier = Modifier.height(4.dp))
                        HourlySparklineBar(
                            peaks = uiState.hourlyPeakProbabilities,
                            selectedHour = activeHour,
                            onSelectHour = onHourChanged,
                        )
                    }
                }
            }

            // Always-accessible 0–48h time slider
            Slider(
                value = activeHour.toFloat(),
                onValueChange = { onHourChanged(it.roundToInt()) },
                valueRange = 0f..48f,
                steps = 47,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(34.dp),
            )
        }
    }
}

@Composable
private fun HourlySparklineBar(
    peaks: List<Double>,
    selectedHour: Int,
    onSelectHour: (Int) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(28.dp),
        horizontalArrangement = Arrangement.spacedBy(1.5.dp),
        verticalAlignment = Alignment.Bottom,
    ) {
        peaks.forEachIndexed { idx, p ->
            val fraction = p.coerceIn(0.12, 1.0).toFloat()
            val barColor = when {
                idx == selectedHour -> Color.White
                p >= 0.72 -> Color(0xFFEF6C00)
                p >= 0.55 -> Color(0xFFFDD835)
                else -> Color(0xFF4CAF50)
            }
            Box(
                modifier = Modifier
                    .weight(1f)
                    .height((26.dp * fraction))
                    .clip(RoundedCornerShape(topStart = 2.dp, topEnd = 2.dp))
                    .background(barColor)
                    .clickable { onSelectHour(idx) },
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun FieldWaypointsSheetContent(
    waypoints: List<FieldWaypoint>,
    activeSpeciesId: String,
    userLocation: GeoPoint?,
    isEn: Boolean,
    onAddWaypoint: (FieldWaypointType, String, String, LandCoverType?, Boolean) -> Unit,
    onFocusOnMap: (FieldWaypoint) -> Unit,
    onDeleteWaypoint: (String) -> Unit,
    onNavigateTo: (FieldWaypoint) -> Unit,
) {
    val lang = if (isEn) AppLanguage.EN else AppLanguage.RU
    var selectedType by rememberSaveable { mutableStateOf(FieldWaypointType.HARE_FLUSH) }
    var selectedSpeciesId by rememberSaveable(activeSpeciesId) { mutableStateOf(activeSpeciesId) }
    var noteText by rememberSaveable { mutableStateOf("") }
    var selectedCropOverride by remember { mutableStateOf<LandCoverType?>(null) }
    var placeAtGps by rememberSaveable { mutableStateOf(false) }

    val quickSpecies = remember {
        listOf("hare_european", "fox_red", "jackal", "pheasant", "partridge_grey", "quail", "mallard", "goose_whitefronted", "woodcock", "chukar")
            .map { GameSpeciesCatalog.byId(it) }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            text = stringResource(R.string.field_waypoints_title),
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
        )
        Text(
            text = if (isEn) {
                "Your sightings, harvests, predator dens, and field notes automatically refine the map probability!"
            } else {
                "Точки добычи, подъёмов, нор хищников и примечания по полям автоматически учитываются программой в расчёте!"
            },
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.primary,
        )

        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            FilterChip(selected = selectedType == FieldWaypointType.GAME_HARVESTED, onClick = { selectedType = FieldWaypointType.GAME_HARVESTED }, label = { Text("🏆 Добыл", style = MaterialTheme.typography.labelSmall) })
            FilterChip(selected = selectedType == FieldWaypointType.HARE_FLUSH, onClick = { selectedType = FieldWaypointType.HARE_FLUSH }, label = { Text("👀 Видел", style = MaterialTheme.typography.labelSmall) })
            FilterChip(selected = selectedType == FieldWaypointType.TRACKS_FEEDING, onClick = { selectedType = FieldWaypointType.TRACKS_FEEDING }, label = { Text("🐾 Следы", style = MaterialTheme.typography.labelSmall) })
            FilterChip(selected = selectedType == FieldWaypointType.CAR_PARKING, onClick = { selectedType = FieldWaypointType.CAR_PARKING }, label = { Text("🚗 Машина", style = MaterialTheme.typography.labelSmall) })
            FilterChip(selected = selectedType == FieldWaypointType.PREDATOR_DEN, onClick = { selectedType = FieldWaypointType.PREDATOR_DEN }, label = { Text("⚠ Нора/Хищник", style = MaterialTheme.typography.labelSmall) })
            FilterChip(selected = selectedType == FieldWaypointType.FIELD_NOTE, onClick = { selectedType = FieldWaypointType.FIELD_NOTE }, label = { Text("📝 Поле", style = MaterialTheme.typography.labelSmall) })
        }

        if (selectedType != FieldWaypointType.CAR_PARKING && selectedType != FieldWaypointType.FIELD_NOTE) {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                quickSpecies.forEach { sp ->
                    FilterChip(
                        selected = selectedSpeciesId == sp.id,
                        onClick = { selectedSpeciesId = sp.id },
                        label = { Text(sp.nameRu.substringBefore(" "), style = MaterialTheme.typography.labelSmall) },
                    )
                }
            }
        }

        if (selectedType == FieldWaypointType.FIELD_NOTE) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf(LandCoverType.OLD_PLOWED, LandCoverType.WINTER_CROPS, LandCoverType.TALL_WEEDS_VIRGIN, LandCoverType.STUBBLE).forEach { lc ->
                    FilterChip(
                        selected = selectedCropOverride == lc,
                        onClick = { selectedCropOverride = if (selectedCropOverride == lc) null else lc },
                        label = { Text(landCoverLabel(lc).substringBefore(" ("), style = MaterialTheme.typography.labelSmall) },
                    )
                }
            }
        }

        OutlinedTextField(
            value = noteText,
            onValueChange = { noteText = it },
            placeholder = { Text(if (isEn) "Optional field note…" else "Примечание (напр. 2 русака у посадки / размыта дорога)") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(
                selected = !placeAtGps,
                onClick = { placeAtGps = false },
                label = { Text(if (isEn) "⊕ At Map Crosshair" else "⊕ В перекрестие карты", style = MaterialTheme.typography.labelSmall) },
            )
            FilterChip(
                selected = placeAtGps,
                enabled = userLocation != null,
                onClick = { placeAtGps = true },
                label = { Text(if (isEn) "📍 At My GPS" else "📍 По моему GPS", style = MaterialTheme.typography.labelSmall) },
            )
        }

        Button(
            onClick = {
                onAddWaypoint(selectedType, selectedSpeciesId, noteText, selectedCropOverride, placeAtGps)
                noteText = ""
            },
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(if (isEn) "Place Pin on Map" else "Поставить значок на карту")
        }

        LazyColumn(
            verticalArrangement = Arrangement.spacedBy(8.dp),
            contentPadding = PaddingValues(bottom = 24.dp),
        ) {
            items(waypoints, key = { it.id }) { wp ->
                Card(
                    onClick = { onFocusOnMap(wp) },
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(wp.title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                            if (wp.notes.isNotBlank()) {
                                Text(wp.notes, style = MaterialTheme.typography.bodySmall)
                            }
                            val sub = buildString {
                                if (userLocation != null) {
                                    append(LocationHelper.formatDistanceAndBearing(userLocation, wp.location, lang))
                                    if (wp.weatherNote.isNotBlank()) append(" • ")
                                }
                                if (wp.weatherNote.isNotBlank()) append(wp.weatherNote)
                            }
                            if (sub.isNotBlank()) {
                                Text(sub, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
                            }
                        }
                        IconButton(onClick = { onNavigateTo(wp) }) {
                            Icon(Icons.Default.Navigation, contentDescription = stringResource(R.string.route_to_hotspot))
                        }
                        IconButton(onClick = { onDeleteWaypoint(wp.id) }) {
                            Icon(Icons.Default.DeleteOutline, contentDescription = stringResource(R.string.scenario_delete))
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun EditLandCoverDialog(
    initialType: LandCoverType,
    initialHasShelter: Boolean,
    onDismiss: () -> Unit,
    onConfirm: (LandCoverType, Boolean) -> Unit,
) {
    var selectedType by rememberSaveable { mutableStateOf(initialType) }
    var hasShelter by rememberSaveable { mutableStateOf(initialHasShelter) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.dominant_land_cover)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    LandCoverType.entries.forEach { lc ->
                        FilterChip(
                            selected = selectedType == lc,
                            onClick = { selectedType = lc },
                            label = { Text(landCoverLabel(lc), style = MaterialTheme.typography.labelSmall) },
                        )
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = stringResource(R.string.edge_shelter_present),
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.weight(1f),
                    )
                    Switch(checked = hasShelter, onCheckedChange = { hasShelter = it })
                }
            }
        },
        confirmButton = {
            Button(onClick = { onConfirm(selectedType, hasShelter) }) {
                Text(stringResource(R.string.save_and_calculate))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.cancel_drawing))
            }
        },
    )
}

@Composable
private fun PolygonDrawingBar(
    vertexCount: Int,
    isFourPointMode: Boolean,
    isEn: Boolean,
    onUndo: () -> Unit,
    onInstantBox: () -> Unit,
    onClosePolygon: () -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.96f),
        tonalElevation = 6.dp,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(10.dp)) {
            Text(
                text = if (isFourPointMode) {
                    if (isEn) {
                        "Tap 4 corners on the map ($vertexCount/4) or drop an instant 2×2 km sector at crosshair"
                    } else {
                        "Нажмите 4 угла участка на карте ($vertexCount/4) или создайте авто-квадрат 2×2 км по прицелу"
                    }
                } else {
                    stringResource(R.string.polygon_hint)
                },
                style = MaterialTheme.typography.bodySmall,
            )
            Spacer(modifier = Modifier.height(6.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                FilledTonalIconButton(
                    onClick = onUndo,
                    enabled = vertexCount > 0,
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.Undo,
                        contentDescription = stringResource(R.string.undo_vertex),
                    )
                }
                if (isFourPointMode) {
                    FilledTonalButton(
                        onClick = onInstantBox,
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                    ) {
                        Text(
                            text = if (isEn) "Instant 2×2 km" else "Авто-квадрат 2×2 км",
                            style = MaterialTheme.typography.labelSmall,
                        )
                    }
                }
                Button(
                    onClick = onClosePolygon,
                    enabled = vertexCount >= 3,
                ) {
                    Icon(imageVector = Icons.Default.Check, contentDescription = null)
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(stringResource(R.string.finish_polygon, vertexCount))
                }
            }
        }
    }
}

@Composable
private fun CompareSlicesPanel(
    slotAHour: Int,
    slotBHour: Int,
    activeSlot: CompareSlot,
    weatherA: WeatherSnapshot?,
    weatherB: WeatherSnapshot?,
    gridA: ProbabilityGrid?,
    gridB: ProbabilityGrid?,
    isEn: Boolean,
    windUnit: ru.zaycelov.app.data.local.WindSpeedUnit,
    onSelectSlot: (CompareSlot) -> Unit,
    onSwapTap: () -> Unit,
) {
    val lang = if (isEn) AppLanguage.EN else AppLanguage.RU
    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.95f),
        ),
    ) {
        Column(modifier = Modifier.padding(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = stringResource(R.string.compare_swap_tap),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary,
                )
                AssistChip(
                    onClick = onSwapTap,
                    label = { Text(if (activeSlot == CompareSlot.SLOT_A) "A ⇄ B" else "B ⇄ A") },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.CompareArrows,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                        )
                    },
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                CompareSliceCard(
                    title = stringResource(R.string.compare_slot_a, slotAHour),
                    weather = weatherA,
                    grid = gridA,
                    selected = activeSlot == CompareSlot.SLOT_A,
                    lang = lang,
                    windUnit = windUnit,
                    onClick = { onSelectSlot(CompareSlot.SLOT_A) },
                    modifier = Modifier.weight(1f),
                )
                CompareSliceCard(
                    title = stringResource(R.string.compare_slot_b, slotBHour),
                    weather = weatherB,
                    grid = gridB,
                    selected = activeSlot == CompareSlot.SLOT_B,
                    lang = lang,
                    windUnit = windUnit,
                    onClick = { onSelectSlot(CompareSlot.SLOT_B) },
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

@Composable
private fun CompareSliceCard(
    title: String,
    weather: WeatherSnapshot?,
    grid: ProbabilityGrid?,
    selected: Boolean,
    lang: AppLanguage,
    windUnit: ru.zaycelov.app.data.local.WindSpeedUnit,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val borderColor = if (selected) MaterialTheme.colorScheme.primary else Color.Transparent
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .border(2.dp, borderColor, RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(8.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
            )
            grid?.let {
                Text(
                    text = "${(it.maxProbability * 100).roundToInt()}%",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.Bold,
                )
            }
        }
        weather?.let { w ->
            val dir = if (lang == AppLanguage.EN) w.windCompassEn() else w.windCompassRu()
            Text(
                text = "${w.shortTimeLabel()} • ${w.temperatureC.roundToInt()}°C",
                style = MaterialTheme.typography.labelSmall,
            )
            Text(
                text = "${formatWindSpeed(w.windSpeedMs, windUnit, lang)} $dir • ${w.precipitationMm} mm",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

private enum class SpotRegionFilter {
    ALL,
    STAVROPOL,
    KRASNODAR,
    CUSTOM,
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SpotSelectorSheetContent(
    allSpots: List<HuntingSpot>,
    selectedSpotId: String,
    defaultSpotId: String,
    isEn: Boolean,
    onSelectSpot: (HuntingSpot) -> Unit,
    onSetDefaultSpot: (HuntingSpot) -> Unit,
    onDeleteCustomSpot: (String) -> Unit,
    onImportBoundaryClick: () -> Unit,
) {
    var searchQuery by rememberSaveable { mutableStateOf("") }
    var activeFilter by rememberSaveable { mutableStateOf(SpotRegionFilter.ALL) }

    val stavCount = remember(allSpots) { allSpots.count { it.region == RegionKrai.STAVROPOL } }
    val krdCount = remember(allSpots) { allSpots.count { it.region == RegionKrai.KRASNODAR } }
    val customCount = remember(allSpots) { allSpots.count { !it.isPresetOou } }

    val filteredSpots = remember(allSpots, searchQuery, activeFilter) {
        val q = searchQuery.trim().lowercase()
        allSpots.filter { spot ->
            val matchesRegion = when (activeFilter) {
                SpotRegionFilter.ALL -> true
                SpotRegionFilter.STAVROPOL -> spot.region == RegionKrai.STAVROPOL
                SpotRegionFilter.KRASNODAR -> spot.region == RegionKrai.KRASNODAR
                SpotRegionFilter.CUSTOM -> !spot.isPresetOou
            }
            val matchesQuery = q.isEmpty() ||
                spot.name.lowercase().contains(q) ||
                spot.nameEn.lowercase().contains(q) ||
                spot.descriptionRu.lowercase().contains(q)
            matchesRegion && matchesQuery
        }
    }

    val customSpots = filteredSpots.filter { !it.isPresetOou }
    val presetSpots = filteredSpots.filter { it.isPresetOou }

    Column(modifier = Modifier.fillMaxWidth()) {
        FilledTonalButton(
            onClick = onImportBoundaryClick,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 4.dp),
        ) {
            Icon(imageVector = Icons.Default.FileOpen, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(8.dp))
            Text(stringResource(R.string.import_boundary_file))
        }

        OutlinedTextField(
            value = searchQuery,
            onValueChange = { searchQuery = it },
            placeholder = { Text(stringResource(R.string.search_spots_hint)) },
            leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
            singleLine = true,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 4.dp),
        )

        FlowRow(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            FilterChip(
                selected = activeFilter == SpotRegionFilter.ALL,
                onClick = { activeFilter = SpotRegionFilter.ALL },
                label = { Text("${stringResource(R.string.filter_all)} (${allSpots.size})") },
            )
            FilterChip(
                selected = activeFilter == SpotRegionFilter.STAVROPOL,
                onClick = { activeFilter = SpotRegionFilter.STAVROPOL },
                label = { Text("${stringResource(R.string.filter_stavropol)} ($stavCount)") },
            )
            FilterChip(
                selected = activeFilter == SpotRegionFilter.KRASNODAR,
                onClick = { activeFilter = SpotRegionFilter.KRASNODAR },
                label = { Text("${stringResource(R.string.filter_krasnodar)} ($krdCount)") },
            )
            if (customCount > 0) {
                FilterChip(
                    selected = activeFilter == SpotRegionFilter.CUSTOM,
                    onClick = { activeFilter = SpotRegionFilter.CUSTOM },
                    label = { Text("${stringResource(R.string.filter_custom)} ($customCount)") },
                )
            }
        }

        LazyColumn(
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (customSpots.isNotEmpty()) {
                item {
                    Text(
                        text = stringResource(R.string.custom_spots_header),
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.Bold,
                    )
                }
                items(customSpots, key = { it.id }) { spot ->
                    SpotListRow(
                        spot = spot,
                        selected = spot.id == selectedSpotId,
                        isDefault = spot.id == defaultSpotId,
                        isEn = isEn,
                        onClick = { onSelectSpot(spot) },
                        onToggleDefault = { onSetDefaultSpot(spot) },
                        onDelete = { onDeleteCustomSpot(spot.id) },
                    )
                }
                item { Spacer(modifier = Modifier.height(8.dp)) }
            }

            if (presetSpots.isNotEmpty()) {
                item {
                    Text(
                        text = stringResource(R.string.preset_oou_header),
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.Bold,
                    )
                }
                items(presetSpots, key = { it.id }) { spot ->
                    SpotListRow(
                        spot = spot,
                        selected = spot.id == selectedSpotId,
                        isDefault = spot.id == defaultSpotId,
                        isEn = isEn,
                        onClick = { onSelectSpot(spot) },
                        onToggleDefault = { onSetDefaultSpot(spot) },
                        onDelete = null,
                    )
                }
            }
            item { Spacer(modifier = Modifier.height(24.dp)) }
        }
    }
}

@Composable
private fun SpotListRow(
    spot: HuntingSpot,
    selected: Boolean,
    isDefault: Boolean,
    isEn: Boolean,
    onClick: () -> Unit,
    onToggleDefault: () -> Unit,
    onDelete: (() -> Unit)?,
) {
    Card(
        onClick = onClick,
        colors = CardDefaults.cardColors(
            containerColor = if (selected) {
                MaterialTheme.colorScheme.primaryContainer
            } else {
                MaterialTheme.colorScheme.surfaceVariant
            },
        ),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = if (isEn) spot.nameEn else spot.name,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    text = if (isEn) spot.descriptionEn else spot.descriptionRu,
                    style = MaterialTheme.typography.bodySmall,
                )
                if (isDefault) {
                    Text(
                        text = if (isEn) "★ Default hunting ground" else "★ Угодье по умолчанию",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFFFFB300),
                    )
                }
            }
            IconButton(onClick = onToggleDefault) {
                Icon(
                    imageVector = if (isDefault) Icons.Default.Star else Icons.Default.StarBorder,
                    contentDescription = if (isEn) "Set as default" else "Сделать по умолчанию",
                    tint = if (isDefault) Color(0xFFFFB300) else MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (onDelete != null) {
                IconButton(onClick = onDelete) {
                    Icon(
                        imageVector = Icons.Default.DeleteOutline,
                        contentDescription = stringResource(R.string.scenario_delete),
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SaveCustomSpotDialog(
    defaultName: String,
    onDismiss: () -> Unit,
    onConfirm: (String, LandCoverType, Boolean) -> Unit,
) {
    var spotName by rememberSaveable { mutableStateOf(defaultName) }
    var selectedType by rememberSaveable { mutableStateOf(LandCoverType.OLD_PLOWED) }
    var hasEdgeShelter by rememberSaveable { mutableStateOf(true) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.save_my_spot_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = spotName,
                    onValueChange = { spotName = it },
                    label = { Text(stringResource(R.string.spot_name_label)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Text(
                    text = stringResource(R.string.dominant_land_cover),
                    style = MaterialTheme.typography.labelMedium,
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    LandCoverType.entries.forEach { lc ->
                        FilterChip(
                            selected = selectedType == lc,
                            onClick = { selectedType = lc },
                            label = { Text(landCoverLabel(lc), style = MaterialTheme.typography.labelSmall) },
                        )
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = stringResource(R.string.edge_shelter_present),
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.weight(1f),
                    )
                    Switch(
                        checked = hasEdgeShelter,
                        onCheckedChange = { hasEdgeShelter = it },
                    )
                }
            }
        },
        confirmButton = {
            Button(onClick = { onConfirm(spotName, selectedType, hasEdgeShelter) }) {
                Text(stringResource(R.string.save_and_calculate))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.cancel_drawing))
            }
        },
    )
}

@Composable
fun landCoverLabel(type: LandCoverType): String = when (type) {
    LandCoverType.OLD_PLOWED -> stringResource(R.string.land_old_plowed)
    LandCoverType.SHELTERBELT -> stringResource(R.string.land_shelterbelt)
    LandCoverType.TALL_WEEDS_VIRGIN -> stringResource(R.string.land_tall_weeds)
    LandCoverType.WINTER_CROPS -> stringResource(R.string.land_winter_crops)
    LandCoverType.STUBBLE -> stringResource(R.string.land_stubble)
    LandCoverType.ARTIFICIAL_RELIEF -> stringResource(R.string.land_artificial_relief)
    LandCoverType.MIXED_AGRO_STEPPE -> stringResource(R.string.land_mixed_steppe)
}

private fun formatArea(ha: Double, isEn: Boolean): String {
    return if (ha >= 100.0) {
        val km2 = "%.1f".format(java.util.Locale.US, ha / 100.0)
        if (isEn) "$km2 km²" else "$km2 км²"
    } else {
        val rounded = ha.roundToInt()
        if (isEn) "$rounded ha" else "$rounded га"
    }
}

private fun resolveDisplayName(context: Context, uri: Uri): String? {
    return runCatching {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
            ?.use { cursor ->
                if (cursor.moveToFirst()) cursor.getString(0) else null
            }
    }.getOrNull() ?: uri.lastPathSegment
}
