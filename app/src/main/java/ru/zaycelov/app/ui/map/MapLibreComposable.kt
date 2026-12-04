package ru.zaycelov.app.ui.map

import android.graphics.Color
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import org.maplibre.android.camera.CameraPosition
import org.maplibre.android.camera.CameraUpdateFactory
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.maps.MapLibreMap
import org.maplibre.android.maps.MapLibreMapOptions
import org.maplibre.android.maps.MapView
import org.maplibre.android.maps.Style
import org.maplibre.android.style.expressions.Expression
import org.maplibre.android.style.layers.CircleLayer
import org.maplibre.android.style.layers.FillLayer
import org.maplibre.android.style.layers.LineLayer
import org.maplibre.android.style.layers.Property
import org.maplibre.android.style.layers.PropertyFactory.circleColor
import org.maplibre.android.style.layers.PropertyFactory.circleRadius
import org.maplibre.android.style.layers.PropertyFactory.circleStrokeColor
import org.maplibre.android.style.layers.PropertyFactory.circleStrokeWidth
import org.maplibre.android.style.layers.PropertyFactory.fillColor
import org.maplibre.android.style.layers.PropertyFactory.fillOpacity
import org.maplibre.android.style.layers.PropertyFactory.iconAllowOverlap
import org.maplibre.android.style.layers.PropertyFactory.iconAnchor
import org.maplibre.android.style.layers.PropertyFactory.iconIgnorePlacement
import org.maplibre.android.style.layers.PropertyFactory.iconImage
import org.maplibre.android.style.layers.PropertyFactory.iconSize
import org.maplibre.android.style.layers.PropertyFactory.lineCap
import org.maplibre.android.style.layers.PropertyFactory.lineColor
import org.maplibre.android.style.layers.PropertyFactory.lineDasharray
import org.maplibre.android.style.layers.PropertyFactory.lineJoin
import org.maplibre.android.style.layers.PropertyFactory.lineWidth
import org.maplibre.android.style.layers.PropertyFactory.rasterOpacity
import org.maplibre.android.style.layers.PropertyFactory.visibility
import org.maplibre.android.style.layers.SymbolLayer
import org.maplibre.android.style.sources.GeoJsonSource
import ru.zaycelov.app.data.maps.LocalMbtilesInterceptor
import ru.zaycelov.app.data.spots.Mpr26OfficialMapHelper
import ru.zaycelov.app.data.spots.OfficialOverlayMode
import ru.zaycelov.app.domain.model.GeoPoint

private const val SOURCE_LOCAL_TOPO = "zaycelov-local-topo-source"
private const val SOURCE_HEATMAP = "zaycelov-heatmap-source"
private const val SOURCE_ISOLINES = "zaycelov-isolines-source"
private const val SOURCE_BOUNDARY = "zaycelov-boundary-source"
private const val SOURCE_ZONES = "zaycelov-zones-source"
private const val SOURCE_ROUTE = "zaycelov-route-source"

private const val LAYER_ROUTE_PLANNED = "zaycelov-route-planned"
private const val LAYER_ROUTE_BREADCRUMB = "zaycelov-route-breadcrumb"
private const val LAYER_ROUTE_WP_PENDING = "zaycelov-route-wp-pending"
private const val LAYER_ROUTE_WP_ACTIVE = "zaycelov-route-wp-active"
private const val LAYER_ROUTE_WP_DONE = "zaycelov-route-wp-done"

private const val LAYER_GARMIN_FOREST = "zaycelov-garmin-forest"
private const val LAYER_GARMIN_WATER_POLY = "zaycelov-garmin-water-poly"
private const val LAYER_GARMIN_TOWN = "zaycelov-garmin-town"
private const val LAYER_GARMIN_CONTOUR = "zaycelov-garmin-contour"
private const val LAYER_GARMIN_ROAD_CASING = "zaycelov-garmin-road-casing"
private const val LAYER_GARMIN_ROAD_MAJOR = "zaycelov-garmin-road-major"
private const val LAYER_GARMIN_TILE_FRAME = "zaycelov-garmin-tile-frame"
private const val LAYER_GARMIN_POI = "zaycelov-garmin-poi"
private const val LAYER_LOCAL_TRACKS = "zaycelov-local-tracks"
private const val LAYER_LOCAL_SHELTERS = "zaycelov-local-shelters"
private const val LAYER_LOCAL_WATER = "zaycelov-local-water"
private const val LAYER_LOCAL_POWER = "zaycelov-local-power"

private const val LAYER_ZONES_FILL = "zaycelov-zones-fill"
private const val LAYER_ZONES_OUTLINE = "zaycelov-zones-outline"
private const val LAYER_HEATMAP_FILL = "zaycelov-heatmap-fill"
private const val LAYER_ISOLINES_LINE = "zaycelov-isolines-line"
private const val LAYER_SPOT_BORDER = "zaycelov-spot-border"
private const val LAYER_SHELTERBELTS = "zaycelov-shelterbelts"
private const val LAYER_DRAFT_LINE = "zaycelov-draft-line"
private const val LAYER_HOTSPOT_CIRCLE = "zaycelov-hotspot-circle"
private const val LAYER_HOTSPOT_SECONDARY = "zaycelov-hotspot-secondary"
private const val LAYER_VERTEX_CIRCLE = "zaycelov-vertex-circle"
private const val LAYER_BEARING_LINE = "zaycelov-bearing-line"
private const val LAYER_USER_HALO = "zaycelov-user-halo"
private const val LAYER_USER_DOT = "zaycelov-user-dot"
private const val LAYER_INSPECTED_CELL = "zaycelov-inspected-cell"
private const val LAYER_WAYPOINT_HALO = "zaycelov-waypoint-halo"
private const val LAYER_WAYPOINT_PINS = "zaycelov-waypoint-pins"

/**
 * Interactive MapLibre GL Native map rendering:
 * 1. Base raster + local `.mbtiles` overlay + GPU SRTM 3D hillshade
 * 2. Local Garmin `.img` & `.osm` vector layers (woods, lakes, contours, roads, tracks, shelterbelts)
 * 3. Regional hunting grounds (ODOU / Private / OOPT) & probability heatmap/isolines
 * 4. High-contrast custom POI teardrop pins (`SymbolLayer`) with built-in Russian badges.
 */
@Composable
fun MapLibreView(
    baseMapStyle: BaseMapStyle,
    officialOverlayMode: OfficialOverlayMode,
    officialOverlayOpacity: Float,
    wmsOverlayUrl: String,
    showZonesLayer: Boolean,
    layerDisplayMode: LayerDisplayMode,
    localTopoGeoJson: String,
    zonesGeoJson: String,
    heatmapGeoJson: String,
    isolinesGeoJson: String,
    boundaryGeoJson: String,
    routeGeoJson: String = """{"type":"FeatureCollection","features":[]}""",
    cameraTarget: GeoPoint,
    cameraZoom: Double,
    cameraMoveVersion: Int,
    onMapClick: (GeoPoint) -> Unit,
    onMapLongPress: (GeoPoint) -> Unit,
    onCameraChanged: (GeoPoint, Double, Double) -> Unit = { _, _, _ -> },
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val currentClickHandler = rememberUpdatedState(onMapClick)
    val currentLongPressHandler = rememberUpdatedState(onMapLongPress)
    val currentCameraHandler = rememberUpdatedState(onCameraChanged)

    val pinBitmaps = remember { MapPinBitmapFactory.buildAllPinBitmaps() }

    val mapView = remember {
        val options = MapLibreMapOptions.createFromAttributes(context)
            .textureMode(true)
            .compassEnabled(false) // We render our own clear hunter compass
            .attributionEnabled(false)
            .logoEnabled(false)
            .camera(
                CameraPosition.Builder()
                    .target(LatLng(cameraTarget.lat, cameraTarget.lon))
                    .zoom(cameraZoom)
                    .build(),
            )
        MapView(context, options).apply {
            onCreate(null)
        }
    }

    val mapInstanceState = remember { mutableStateOf<MapLibreMap?>(null) }
    val appliedStyleKey = remember { mutableStateOf<String?>(null) }
    val styleReadyVersion = remember { mutableStateOf(0) }

    DisposableEffect(lifecycleOwner, mapView) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_START -> mapView.onStart()
                Lifecycle.Event.ON_RESUME -> mapView.onResume()
                Lifecycle.Event.ON_PAUSE -> mapView.onPause()
                Lifecycle.Event.ON_STOP -> mapView.onStop()
                Lifecycle.Event.ON_DESTROY -> mapView.onDestroy()
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            mapView.onDestroy()
        }
    }

    val (resolvedOverlayUrl, isMpr26Overlay) = Mpr26OfficialMapHelper.resolveActiveTileUrl(
        mode = officialOverlayMode,
        customWmsUrl = wmsOverlayUrl,
    )
    val desiredStyleKey = "${baseMapStyle.name}|$resolvedOverlayUrl|$isMpr26Overlay"
    LaunchedEffect(desiredStyleKey, mapInstanceState.value) {
        val map = mapInstanceState.value ?: return@LaunchedEffect
        if (appliedStyleKey.value == desiredStyleKey) return@LaunchedEffect

        val styleJson = buildRasterStyleJson(
            style = baseMapStyle,
            overlayUrl = resolvedOverlayUrl,
            isMpr26Overlay = isMpr26Overlay,
            overlayOpacity = officialOverlayOpacity,
        )
        map.setStyle(Style.Builder().fromJson(styleJson)) { style ->
            pinBitmaps.forEach { (id, bmp) ->
                style.addImage(id, bmp)
            }
            setupOverlaySourcesAndLayers(
                style = style,
                localTopoGeoJson = localTopoGeoJson,
                zonesGeoJson = zonesGeoJson,
                showZonesLayer = showZonesLayer,
                heatmapGeoJson = heatmapGeoJson,
                isolinesGeoJson = isolinesGeoJson,
                boundaryGeoJson = boundaryGeoJson,
                routeGeoJson = routeGeoJson,
                layerDisplayMode = layerDisplayMode,
            )
            appliedStyleKey.value = desiredStyleKey
            styleReadyVersion.value += 1
        }
    }

    LaunchedEffect(
        localTopoGeoJson,
        zonesGeoJson,
        showZonesLayer,
        officialOverlayOpacity,
        heatmapGeoJson,
        isolinesGeoJson,
        boundaryGeoJson,
        routeGeoJson,
        layerDisplayMode,
        styleReadyVersion.value,
    ) {
        val style = mapInstanceState.value?.style ?: return@LaunchedEffect
        if (!style.isFullyLoaded) return@LaunchedEffect

        style.getLayer("regional-wms-layer")?.setProperties(rasterOpacity(officialOverlayOpacity))
        (style.getSourceAs<GeoJsonSource>(SOURCE_LOCAL_TOPO))?.setGeoJson(localTopoGeoJson)
        (style.getSourceAs<GeoJsonSource>(SOURCE_ZONES))?.setGeoJson(zonesGeoJson)
        (style.getSourceAs<GeoJsonSource>(SOURCE_HEATMAP))?.setGeoJson(heatmapGeoJson)
        (style.getSourceAs<GeoJsonSource>(SOURCE_ISOLINES))?.setGeoJson(isolinesGeoJson)
        (style.getSourceAs<GeoJsonSource>(SOURCE_BOUNDARY))?.setGeoJson(boundaryGeoJson)
        (style.getSourceAs<GeoJsonSource>(SOURCE_ROUTE))?.setGeoJson(routeGeoJson)

        val showHeatmap = layerDisplayMode == LayerDisplayMode.HEATMAP_AND_ISOLINES ||
            layerDisplayMode == LayerDisplayMode.HEATMAP_ONLY
        val showIsolines = layerDisplayMode == LayerDisplayMode.HEATMAP_AND_ISOLINES ||
            layerDisplayMode == LayerDisplayMode.ISOLINES_ONLY

        val zoneVis = if (showZonesLayer) Property.VISIBLE else Property.NONE
        style.getLayer(LAYER_ZONES_FILL)?.setProperties(visibility(zoneVis))
        style.getLayer(LAYER_ZONES_OUTLINE)?.setProperties(visibility(zoneVis))
        style.getLayer(LAYER_HEATMAP_FILL)?.setProperties(
            visibility(if (showHeatmap) Property.VISIBLE else Property.NONE),
        )
        style.getLayer(LAYER_ISOLINES_LINE)?.setProperties(
            visibility(if (showIsolines) Property.VISIBLE else Property.NONE),
        )
    }

    LaunchedEffect(cameraMoveVersion) {
        val map = mapInstanceState.value ?: return@LaunchedEffect
        map.animateCamera(
            CameraUpdateFactory.newCameraPosition(
                CameraPosition.Builder()
                    .target(LatLng(cameraTarget.lat, cameraTarget.lon))
                    .zoom(cameraZoom)
                    .build(),
            ),
            700,
        )
    }

    AndroidView(
        modifier = modifier,
        factory = {
            mapView.getMapAsync { map ->
                map.addOnMapClickListener { latLng ->
                    currentClickHandler.value(GeoPoint(latLng.latitude, latLng.longitude))
                    false
                }
                map.addOnMapLongClickListener { latLng ->
                    currentLongPressHandler.value(GeoPoint(latLng.latitude, latLng.longitude))
                    true
                }
                map.addOnCameraIdleListener {
                    val pos = map.cameraPosition
                    val t = pos.target
                    if (t != null) {
                        currentCameraHandler.value(
                            GeoPoint(t.latitude, t.longitude),
                            pos.zoom,
                            pos.bearing,
                        )
                    }
                }
                mapInstanceState.value = map
            }
            mapView
        },
    )
}

private fun setupOverlaySourcesAndLayers(
    style: Style,
    localTopoGeoJson: String,
    zonesGeoJson: String,
    showZonesLayer: Boolean,
    heatmapGeoJson: String,
    isolinesGeoJson: String,
    boundaryGeoJson: String,
    routeGeoJson: String,
    layerDisplayMode: LayerDisplayMode,
) {
    style.addSource(GeoJsonSource(SOURCE_LOCAL_TOPO, localTopoGeoJson))
    style.addSource(GeoJsonSource(SOURCE_ZONES, zonesGeoJson))
    style.addSource(GeoJsonSource(SOURCE_HEATMAP, heatmapGeoJson))
    style.addSource(GeoJsonSource(SOURCE_ISOLINES, isolinesGeoJson))
    style.addSource(GeoJsonSource(SOURCE_BOUNDARY, boundaryGeoJson))
    style.addSource(GeoJsonSource(SOURCE_ROUTE, routeGeoJson))

    // --- Garmin .img & Local .osm Vector Cartography Layers ---
    style.addLayer(
        FillLayer(LAYER_GARMIN_FOREST, SOURCE_LOCAL_TOPO)
            .withFilter(Expression.eq(Expression.get("kind"), Expression.literal("garmin_forest")))
            .withProperties(
                fillColor(Color.parseColor("#66BB6A")),
                fillOpacity(0.36f),
            ),
    )
    style.addLayer(
        FillLayer(LAYER_GARMIN_WATER_POLY, SOURCE_LOCAL_TOPO)
            .withFilter(Expression.eq(Expression.get("kind"), Expression.literal("garmin_water_poly")))
            .withProperties(
                fillColor(Color.parseColor("#29B6F6")),
                fillOpacity(0.55f),
            ),
    )
    style.addLayer(
        FillLayer(LAYER_GARMIN_TOWN, SOURCE_LOCAL_TOPO)
            .withFilter(Expression.eq(Expression.get("kind"), Expression.literal("garmin_town")))
            .withProperties(
                fillColor(Color.parseColor("#BCAAA4")),
                fillOpacity(0.40f),
            ),
    )
    style.addLayer(
        LineLayer(LAYER_GARMIN_CONTOUR, SOURCE_LOCAL_TOPO)
            .withFilter(Expression.eq(Expression.get("kind"), Expression.literal("garmin_contour")))
            .withProperties(
                lineColor(Color.parseColor("#A1887F")),
                lineWidth(1.3f),
            ),
    )
    style.addLayer(
        LineLayer(LAYER_LOCAL_WATER, SOURCE_LOCAL_TOPO)
            .withFilter(Expression.eq(Expression.get("kind"), Expression.literal("topo_water")))
            .withProperties(
                lineColor(Color.parseColor("#039BE5")),
                lineWidth(2.6f),
            ),
    )
    style.addLayer(
        LineLayer(LAYER_LOCAL_SHELTERS, SOURCE_LOCAL_TOPO)
            .withFilter(Expression.eq(Expression.get("kind"), Expression.literal("topo_shelter")))
            .withProperties(
                lineColor(Color.parseColor("#2E7D32")),
                lineWidth(3.4f),
            ),
    )
    style.addLayer(
        LineLayer(LAYER_LOCAL_TRACKS, SOURCE_LOCAL_TOPO)
            .withFilter(Expression.eq(Expression.get("kind"), Expression.literal("topo_track")))
            .withProperties(
                lineColor(Color.parseColor("#6D4C41")),
                lineWidth(2.2f),
                lineDasharray(arrayOf(2.5f, 1.5f)),
            ),
    )
    style.addLayer(
        LineLayer(LAYER_GARMIN_ROAD_CASING, SOURCE_LOCAL_TOPO)
            .withFilter(Expression.eq(Expression.get("kind"), Expression.literal("garmin_road_major")))
            .withProperties(
                lineColor(Color.parseColor("#3E2723")),
                lineWidth(4.8f),
            ),
    )
    style.addLayer(
        LineLayer(LAYER_GARMIN_ROAD_MAJOR, SOURCE_LOCAL_TOPO)
            .withFilter(Expression.eq(Expression.get("kind"), Expression.literal("garmin_road_major")))
            .withProperties(
                lineColor(Color.parseColor("#FFB300")),
                lineWidth(3.0f),
            ),
    )
    style.addLayer(
        LineLayer(LAYER_LOCAL_POWER, SOURCE_LOCAL_TOPO)
            .withFilter(Expression.eq(Expression.get("kind"), Expression.literal("topo_power")))
            .withProperties(
                lineColor(Color.parseColor("#AB47BC")),
                lineWidth(1.8f),
                lineDasharray(arrayOf(4.0f, 2.0f)),
            ),
    )
    style.addLayer(
        LineLayer(LAYER_GARMIN_TILE_FRAME, SOURCE_LOCAL_TOPO)
            .withFilter(Expression.eq(Expression.get("kind"), Expression.literal("garmin_tile_frame")))
            .withProperties(
                lineColor(Color.parseColor("#00E5FF")),
                lineWidth(2.4f),
                lineDasharray(arrayOf(4.0f, 2.0f)),
            ),
    )
    style.addLayer(
        CircleLayer(LAYER_GARMIN_POI, SOURCE_LOCAL_TOPO)
            .withFilter(Expression.eq(Expression.get("kind"), Expression.literal("garmin_poi")))
            .withProperties(
                circleRadius(4.5f),
                circleColor(Color.parseColor("#FFF8E1")),
                circleStrokeColor(Color.parseColor("#3E2723")),
                circleStrokeWidth(1.8f),
            ),
    )

    val showHeatmap = layerDisplayMode == LayerDisplayMode.HEATMAP_AND_ISOLINES ||
        layerDisplayMode == LayerDisplayMode.HEATMAP_ONLY
    val showIsolines = layerDisplayMode == LayerDisplayMode.HEATMAP_AND_ISOLINES ||
        layerDisplayMode == LayerDisplayMode.ISOLINES_ONLY
    val zoneVis = if (showZonesLayer) Property.VISIBLE else Property.NONE

    style.addLayer(
        FillLayer(LAYER_ZONES_FILL, SOURCE_ZONES).withProperties(
            fillColor(Expression.toColor(Expression.get("fillColor"))),
            fillOpacity(Expression.toNumber(Expression.get("fillOpacity"))),
            visibility(zoneVis),
        ),
    )

    style.addLayer(
        LineLayer(LAYER_ZONES_OUTLINE, SOURCE_ZONES).withProperties(
            lineColor(Expression.toColor(Expression.get("strokeColor"))),
            lineWidth(2.4f),
            lineDasharray(arrayOf(3.0f, 1.5f)),
            visibility(zoneVis),
        ),
    )

    style.addLayer(
        FillLayer(LAYER_HEATMAP_FILL, SOURCE_HEATMAP).withProperties(
            fillColor(Expression.toColor(Expression.get("fillColor"))),
            fillOpacity(Expression.toNumber(Expression.get("fillOpacity"))),
            visibility(if (showHeatmap) Property.VISIBLE else Property.NONE),
        ),
    )

    style.addLayer(
        LineLayer(LAYER_ISOLINES_LINE, SOURCE_ISOLINES).withProperties(
            lineColor(Expression.toColor(Expression.get("strokeColor"))),
            lineWidth(Expression.toNumber(Expression.get("strokeWidth"))),
            lineCap(Property.LINE_CAP_ROUND),
            lineJoin(Property.LINE_JOIN_ROUND),
            visibility(if (showIsolines) Property.VISIBLE else Property.NONE),
        ),
    )

    style.addLayer(
        LineLayer(LAYER_SHELTERBELTS, SOURCE_BOUNDARY)
            .withFilter(Expression.eq(Expression.get("kind"), Expression.literal("shelterbelt")))
            .withProperties(
                lineColor(Color.parseColor("#1B5E20")),
                lineWidth(3.0f),
                lineDasharray(arrayOf(2.0f, 1.5f)),
            ),
    )

    style.addLayer(
        LineLayer(LAYER_SPOT_BORDER, SOURCE_BOUNDARY)
            .withFilter(Expression.eq(Expression.get("kind"), Expression.literal("spot_border")))
            .withProperties(
                lineColor(Color.parseColor("#FFB300")),
                lineWidth(3.0f),
            ),
    )

    style.addLayer(
        LineLayer(LAYER_DRAFT_LINE, SOURCE_BOUNDARY)
            .withFilter(Expression.eq(Expression.get("kind"), Expression.literal("draft_line")))
            .withProperties(
                lineColor(Color.parseColor("#00E5FF")),
                lineWidth(3.0f),
                lineDasharray(arrayOf(2.0f, 2.0f)),
            ),
    )

    style.addLayer(
        CircleLayer(LAYER_HOTSPOT_SECONDARY, SOURCE_BOUNDARY)
            .withFilter(Expression.eq(Expression.get("kind"), Expression.literal("hotspot_secondary")))
            .withProperties(
                circleRadius(6.5f),
                circleColor(Color.parseColor("#FF9100")),
                circleStrokeColor(Color.WHITE),
                circleStrokeWidth(2.2f),
            ),
    )

    style.addLayer(
        CircleLayer(LAYER_HOTSPOT_CIRCLE, SOURCE_BOUNDARY)
            .withFilter(Expression.eq(Expression.get("kind"), Expression.literal("hotspot")))
            .withProperties(
                circleRadius(8.0f),
                circleColor(Color.parseColor("#FF1744")),
                circleStrokeColor(Color.WHITE),
                circleStrokeWidth(2.6f),
            ),
    )

    style.addLayer(
        CircleLayer(LAYER_INSPECTED_CELL, SOURCE_BOUNDARY)
            .withFilter(Expression.eq(Expression.get("kind"), Expression.literal("inspected_cell")))
            .withProperties(
                circleRadius(8.5f),
                circleColor(Color.TRANSPARENT),
                circleStrokeColor(Color.WHITE),
                circleStrokeWidth(2.5f),
            ),
    )

    style.addLayer(
        CircleLayer(LAYER_VERTEX_CIRCLE, SOURCE_BOUNDARY)
            .withFilter(Expression.eq(Expression.get("kind"), Expression.literal("vertex")))
            .withProperties(
                circleRadius(6.5f),
                circleColor(Color.parseColor("#00E5FF")),
                circleStrokeColor(Color.parseColor("#131D16")),
                circleStrokeWidth(2.0f),
            ),
    )

    style.addLayer(
        LineLayer(LAYER_BEARING_LINE, SOURCE_BOUNDARY)
            .withFilter(Expression.eq(Expression.get("kind"), Expression.literal("bearing_line")))
            .withProperties(
                lineColor(Color.parseColor("#29B6F6")),
                lineWidth(2.5f),
                lineDasharray(arrayOf(3.0f, 2.0f)),
            ),
    )

    style.addLayer(
        CircleLayer(LAYER_USER_HALO, SOURCE_BOUNDARY)
            .withFilter(Expression.eq(Expression.get("kind"), Expression.literal("user_location")))
            .withProperties(
                circleRadius(16.0f),
                circleColor(Color.parseColor("#4429B6F6")),
            ),
    )

    style.addLayer(
        CircleLayer(LAYER_USER_DOT, SOURCE_BOUNDARY)
            .withFilter(Expression.eq(Expression.get("kind"), Expression.literal("user_location")))
            .withProperties(
                circleRadius(7.5f),
                circleColor(Color.parseColor("#0288D1")),
                circleStrokeColor(Color.WHITE),
                circleStrokeWidth(2.8f),
            ),
    )

    // Subtle ground ring + Top-most High-Contrast Labeled Teardrop Pins for Hunter POIs!
    style.addLayer(
        CircleLayer(LAYER_WAYPOINT_HALO, SOURCE_BOUNDARY)
            .withFilter(Expression.eq(Expression.get("kind"), Expression.literal("waypoint_pin")))
            .withProperties(
                circleRadius(5.0f),
                circleColor(Color.WHITE),
                circleStrokeColor(Color.parseColor("#1B1B1B")),
                circleStrokeWidth(1.8f),
            ),
    )
    style.addLayer(
        SymbolLayer(LAYER_WAYPOINT_PINS, SOURCE_BOUNDARY)
            .withFilter(Expression.eq(Expression.get("kind"), Expression.literal("waypoint_pin")))
            .withProperties(
                iconImage(Expression.get("iconId")),
                iconSize(0.72f),
                iconAnchor(Property.ICON_ANCHOR_BOTTOM),
                iconAllowOverlap(true),
                iconIgnorePlacement(true),
            ),
    )

    // --- Classic Hunting Route Navigation Layers (Planned Route + Walked Track + Waypoints) ---
    style.addLayer(
        LineLayer(LAYER_ROUTE_BREADCRUMB, SOURCE_ROUTE)
            .withFilter(Expression.eq(Expression.get("kind"), Expression.literal("route_breadcrumb")))
            .withProperties(
                lineColor(Color.parseColor("#69F0AE")),
                lineWidth(3.6f),
                lineCap(Property.LINE_CAP_ROUND),
                lineJoin(Property.LINE_JOIN_ROUND),
            ),
    )
    style.addLayer(
        LineLayer(LAYER_ROUTE_PLANNED, SOURCE_ROUTE)
            .withFilter(Expression.eq(Expression.get("kind"), Expression.literal("route_planned")))
            .withProperties(
                lineColor(Color.parseColor("#00E5FF")),
                lineWidth(4.6f),
                lineCap(Property.LINE_CAP_ROUND),
                lineJoin(Property.LINE_JOIN_ROUND),
            ),
    )
    style.addLayer(
        CircleLayer(LAYER_ROUTE_WP_DONE, SOURCE_ROUTE)
            .withFilter(
                Expression.all(
                    Expression.eq(Expression.get("kind"), Expression.literal("route_wp")),
                    Expression.eq(Expression.get("status"), Expression.literal("done")),
                ),
            )
            .withProperties(
                circleRadius(6.5f),
                circleColor(Color.parseColor("#4CAF50")),
                circleStrokeColor(Color.WHITE),
                circleStrokeWidth(2.0f),
            ),
    )
    style.addLayer(
        CircleLayer(LAYER_ROUTE_WP_PENDING, SOURCE_ROUTE)
            .withFilter(
                Expression.all(
                    Expression.eq(Expression.get("kind"), Expression.literal("route_wp")),
                    Expression.eq(Expression.get("status"), Expression.literal("pending")),
                ),
            )
            .withProperties(
                circleRadius(7.5f),
                circleColor(Color.parseColor("#FFD54F")),
                circleStrokeColor(Color.parseColor("#1B2E20")),
                circleStrokeWidth(2.2f),
            ),
    )
    style.addLayer(
        CircleLayer(LAYER_ROUTE_WP_ACTIVE, SOURCE_ROUTE)
            .withFilter(
                Expression.all(
                    Expression.eq(Expression.get("kind"), Expression.literal("route_wp")),
                    Expression.eq(Expression.get("status"), Expression.literal("active")),
                ),
            )
            .withProperties(
                circleRadius(9.5f),
                circleColor(Color.parseColor("#FF6D00")),
                circleStrokeColor(Color.WHITE),
                circleStrokeWidth(2.8f),
            ),
    )
}

private fun buildRasterStyleJson(
    style: BaseMapStyle,
    overlayUrl: String,
    isMpr26Overlay: Boolean,
    overlayOpacity: Float,
): String {
    // High-detail hunter cartography:
    // - TOPO_HILLSHADE_RU: CyclOSM outdoor topo (every dirt track, footpath, shelterbelt, canal, contour up to Z18!) + 3D SRTM hillshade
    // - SATELLITE: Esri World Imagery HD (Z19) + transparent Hybrid Roads & Places labels overlay!
    // - OSM_STANDARD: Classic OpenTopoMap RU (Z17)
    // - LOCAL_OFFLINE: Local .mbtiles / .sqlitedb (up to Z19) over crisp CyclOSM fallback
    val baseTileUrl = when (style) {
        BaseMapStyle.TOPO_HILLSHADE_RU -> "https://a.tile-cyclosm.openstreetmap.fr/cyclosm/{z}/{x}/{y}.png"
        BaseMapStyle.OSM_STANDARD -> "https://a.tile.opentopomap.org/{z}/{x}/{y}.png"
        BaseMapStyle.SATELLITE -> "https://server.arcgisonline.com/ArcGIS/rest/services/World_Imagery/MapServer/tile/{z}/{y}/{x}"
        BaseMapStyle.LOCAL_OFFLINE -> "https://a.tile-cyclosm.openstreetmap.fr/cyclosm/{z}/{x}/{y}.png"
    }
    val baseMaxZoom = when (style) {
        BaseMapStyle.SATELLITE -> 19
        BaseMapStyle.OSM_STANDARD -> 17
        else -> 18
    }

    val satHybridSources = if (style == BaseMapStyle.SATELLITE) {
        """,
            "sat-hybrid-roads": {
              "type": "raster",
              "tiles": ["https://server.arcgisonline.com/ArcGIS/rest/services/Reference/World_Transportation/MapServer/tile/{z}/{y}/{x}"],
              "tileSize": 256,
              "maxzoom": 18
            },
            "sat-hybrid-labels": {
              "type": "raster",
              "tiles": ["https://server.arcgisonline.com/ArcGIS/rest/services/Reference/World_Boundaries_and_Places/MapServer/tile/{z}/{y}/{x}"],
              "tileSize": 256,
              "maxzoom": 18
            }"""
    } else {
        ""
    }
    val satHybridLayers = if (style == BaseMapStyle.SATELLITE) {
        """,
            {
              "id": "sat-hybrid-roads-layer",
              "type": "raster",
              "source": "sat-hybrid-roads",
              "minzoom": 0,
              "maxzoom": 20,
              "paint": { "raster-opacity": 0.78 }
            },
            {
              "id": "sat-hybrid-labels-layer",
              "type": "raster",
              "source": "sat-hybrid-labels",
              "minzoom": 0,
              "maxzoom": 20,
              "paint": { "raster-opacity": 0.92 }
            }"""
    } else {
        ""
    }

    val localMbtilesSource = """,
            "local-mbtiles-source": {
              "type": "raster",
              "tiles": ["${LocalMbtilesInterceptor.LOCAL_MBTILES_TEMPLATE}"],
              "tileSize": 256,
              "maxzoom": 19
            }"""
    val localMbtilesLayer = if (style == BaseMapStyle.LOCAL_OFFLINE) {
        """,
            {
              "id": "local-mbtiles-layer",
              "type": "raster",
              "source": "local-mbtiles-source",
              "minzoom": 0,
              "maxzoom": 20
            }"""
    } else {
        ""
    }

    val hillshadeSource = if (style == BaseMapStyle.TOPO_HILLSHADE_RU) {
        """,
            "srtm-hillshade-dem": {
              "type": "raster-dem",
              "tiles": ["https://s3.amazonaws.com/elevation-tiles-prod/terrarium/{z}/{x}/{y}.png"],
              "encoding": "terrarium",
              "tileSize": 256,
              "maxzoom": 13
            }"""
    } else {
        ""
    }
    val hillshadeLayer = if (style == BaseMapStyle.TOPO_HILLSHADE_RU) {
        """,
            {
              "id": "srtm-hillshade-layer",
              "type": "hillshade",
              "source": "srtm-hillshade-dem",
              "paint": {
                "hillshade-exaggeration": 0.48,
                "hillshade-shadow-color": "#1A2218",
                "hillshade-highlight-color": "#FFFDE7"
              }
            }"""
    } else {
        ""
    }
    val hasOverlay = overlayUrl.startsWith("http://") || overlayUrl.startsWith("https://")
    val safeOverlay = overlayUrl.replace("\"", "")
    val srcMinZoom = if (isMpr26Overlay) Mpr26OfficialMapHelper.MIN_ZOOM else 0
    val srcMaxZoom = if (isMpr26Overlay) Mpr26OfficialMapHelper.MAX_ZOOM else 18
    val opacityStr = "%.2f".format(java.util.Locale.US, overlayOpacity.coerceIn(0.20f, 0.98f))
    val extraSource = if (hasOverlay) {
        """,
            "regional-wms-overlay": {
              "type": "raster",
              "tiles": ["$safeOverlay"],
              "tileSize": 256,
              "minzoom": $srcMinZoom,
              "maxzoom": $srcMaxZoom
            }"""
    } else {
        ""
    }
    val extraLayer = if (hasOverlay) {
        """,
            {
              "id": "regional-wms-layer",
              "type": "raster",
              "source": "regional-wms-overlay",
              "minzoom": 0,
              "maxzoom": 20,
              "paint": { "raster-opacity": $opacityStr }
            }"""
    } else {
        ""
    }
    return """
        {
          "version": 8,
          "name": "ZaycelovHunterHD",
          "sources": {
            "base-raster": {
              "type": "raster",
              "tiles": ["$baseTileUrl"],
              "tileSize": 256,
              "maxzoom": $baseMaxZoom
            }$satHybridSources$localMbtilesSource$hillshadeSource$extraSource
          },
          "layers": [
            {
              "id": "background-fill",
              "type": "background",
              "paint": { "background-color": "#E8E4D8" }
            },
            {
              "id": "base-raster-layer",
              "type": "raster",
              "source": "base-raster",
              "minzoom": 0,
              "maxzoom": 20
            }$satHybridLayers$localMbtilesLayer$hillshadeLayer$extraLayer
          ]
        }
    """.trimIndent()
}
