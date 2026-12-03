package ru.zaycelov.app.ui.map

import org.json.JSONArray
import org.json.JSONObject
import ru.zaycelov.app.domain.model.FieldWaypoint
import ru.zaycelov.app.domain.model.FieldWaypointType
import ru.zaycelov.app.domain.model.GeoPoint
import ru.zaycelov.app.domain.model.HotspotZone
import ru.zaycelov.app.domain.model.HuntingSpot
import ru.zaycelov.app.domain.model.HuntingZonePolygon
import ru.zaycelov.app.domain.model.ProbabilityGrid
import ru.zaycelov.app.domain.model.ZoneLegalStatus

/**
 * Generates RFC 7946 GeoJSON FeatureCollections for MapLibre layers:
 * 1. Probability heatmap grid cells (clipped to the hunting ground polygon)
 * 2. Marching-squares probability contour isolines (0.50, 0.65, 0.80)
 * 3. Hunting ground boundary, shelterbelts, Top-3 hotspots, GPS dot, bearing line,
 *    field waypoints (car, flush, tracks), and inspected cell highlight.
 */
object ProbabilityGeoJsonBuilder {

    private val ISOLINE_LEVELS = doubleArrayOf(0.50, 0.65, 0.80)

    fun buildHeatmapGeoJson(grid: ProbabilityGrid?): String {
        val features = JSONArray()
        if (grid != null && grid.rows >= 2 && grid.cols >= 2) {
            val halfLatStep = ((grid.maxLat - grid.minLat) / (grid.rows - 1)) * 0.52
            val halfLonStep = ((grid.maxLon - grid.minLon) / (grid.cols - 1)) * 0.52

            for (cell in grid.cells) {
                if (!cell.insidePolygon) continue
                val p = cell.probability
                val south = cell.center.lat - halfLatStep
                val north = cell.center.lat + halfLatStep
                val west = cell.center.lon - halfLonStep
                val east = cell.center.lon + halfLonStep

                val ring = JSONArray().apply {
                    put(lonLat(west, north))
                    put(lonLat(east, north))
                    put(lonLat(east, south))
                    put(lonLat(west, south))
                    put(lonLat(west, north))
                }
                val coords = JSONArray().apply { put(ring) }
                val props = JSONObject().apply {
                    put("prob", p)
                    put("fillColor", probabilityToHexColor(p))
                    put("fillOpacity", probabilityToOpacity(p))
                }
                features.put(feature("Polygon", coords, props))
            }
        }
        return featureCollection(features)
    }

    /**
     * Builds GeoJSON polygons for restricted sanctuaries (OOPT/ZOOR), residential 200m zones,
     * leased hunting grounds, and permitted ODOU boundaries.
     */
    fun buildHuntingZonesGeoJson(
        zones: List<HuntingZonePolygon>,
        selectedMacroZoneId: String? = null,
    ): String {
        val features = JSONArray()
        for (zone in zones) {
            if (zone.polygon.size < 3) continue
            val ring = JSONArray()
            zone.polygon.forEach { pt -> ring.put(lonLat(pt.lon, pt.lat)) }
            val first = zone.polygon.first()
            ring.put(lonLat(first.lon, first.lat))
            val coords = JSONArray().apply { put(ring) }
            // RFC 7946 inner cutout rings (holes for sanctuaries/villages inside hunting grounds)
            for (hole in zone.holes) {
                if (hole.size < 3) continue
                val hRing = JSONArray()
                hole.forEach { pt -> hRing.put(lonLat(pt.lon, pt.lat)) }
                hRing.put(lonLat(hole.first().lon, hole.first().lat))
                coords.put(hRing)
            }

            val isSelectedMacro = zone.id == selectedMacroZoneId
            val (fillColor, fillOpacity, strokeColor) = when {
                isSelectedMacro -> Triple("#00E5FF", 0.20, "#00E5FF")
                zone.status == ZoneLegalStatus.PROHIBITED_OOPT_ZOOR -> Triple("#FF1744", 0.30, "#FF1744")
                zone.status == ZoneLegalStatus.RESIDENTIAL_BUFFER_200M -> Triple("#FF5252", 0.24, "#FF5252")
                zone.status == ZoneLegalStatus.LEASED_HUNTING_GROUND -> Triple("#FFD600", 0.16, "#FFD600")
                else -> Triple("#00E676", 0.14, "#00E676")
            }

            val props = JSONObject().apply {
                put("name", zone.name)
                put("fillColor", fillColor)
                put("fillOpacity", fillOpacity)
                put("strokeColor", strokeColor)
            }
            features.put(feature("Polygon", coords, props))
        }
        return featureCollection(features)
    }

    fun buildIsolinesGeoJson(grid: ProbabilityGrid?): String {
        val features = JSONArray()
        if (grid == null || grid.rows < 2 || grid.cols < 2) {
            return featureCollection(features)
        }

        for (threshold in ISOLINE_LEVELS) {
            val strokeColor = when {
                threshold >= 0.78 -> "#FF3D00"
                threshold >= 0.62 -> "#FFB300"
                else -> "#FFF176"
            }
            val strokeWidth = if (threshold >= 0.78) 2.8 else 1.9

            for (r in 0 until grid.rows - 1) {
                for (c in 0 until grid.cols - 1) {
                    val c00 = grid.cellAt(r, c) ?: continue
                    val c10 = grid.cellAt(r, c + 1) ?: continue
                    val c11 = grid.cellAt(r + 1, c + 1) ?: continue
                    val c01 = grid.cellAt(r + 1, c) ?: continue

                    if (!c00.insidePolygon && !c10.insidePolygon && !c11.insidePolygon && !c01.insidePolygon) {
                        continue
                    }

                    var mask = 0
                    if (c01.probability >= threshold) mask = mask or 1
                    if (c11.probability >= threshold) mask = mask or 2
                    if (c10.probability >= threshold) mask = mask or 4
                    if (c00.probability >= threshold) mask = mask or 8
                    if (mask == 0 || mask == 15) continue

                    val top = interpolateEdge(c00.center, c10.center, c00.probability, c10.probability, threshold)
                    val right = interpolateEdge(c10.center, c11.center, c10.probability, c11.probability, threshold)
                    val bottom = interpolateEdge(c01.center, c11.center, c01.probability, c11.probability, threshold)
                    val left = interpolateEdge(c00.center, c01.center, c00.probability, c01.probability, threshold)

                    val segments: List<Pair<GeoPoint, GeoPoint>> = when (mask) {
                        1, 14 -> listOf(left to bottom)
                        2, 13 -> listOf(bottom to right)
                        3, 12 -> listOf(left to right)
                        4, 11 -> listOf(top to right)
                        5 -> listOf(left to top, bottom to right)
                        6, 9 -> listOf(top to bottom)
                        7, 8 -> listOf(left to top)
                        10 -> listOf(top to right, left to bottom)
                        else -> emptyList()
                    }

                    for ((a, b) in segments) {
                        val lineCoords = JSONArray().apply {
                            put(lonLat(a.lon, a.lat))
                            put(lonLat(b.lon, b.lat))
                        }
                        val props = JSONObject().apply {
                            put("level", threshold)
                            put("strokeColor", strokeColor)
                            put("strokeWidth", strokeWidth)
                        }
                        features.put(feature("LineString", lineCoords, props))
                    }
                }
            }
        }
        return featureCollection(features)
    }

    fun buildSpotBoundaryGeoJson(
        spot: HuntingSpot?,
        draftVertices: List<GeoPoint>,
        hotspot: GeoPoint?,
        topHotspots: List<HotspotZone> = emptyList(),
        userLocation: GeoPoint? = null,
        waypoints: List<FieldWaypoint> = emptyList(),
        inspectedPoint: GeoPoint? = null,
    ): String {
        val features = JSONArray()

        if (draftVertices.isNotEmpty()) {
            if (draftVertices.size >= 2) {
                val lineCoords = JSONArray()
                draftVertices.forEach { pt -> lineCoords.put(lonLat(pt.lon, pt.lat)) }
                if (draftVertices.size >= 3) {
                    val first = draftVertices.first()
                    lineCoords.put(lonLat(first.lon, first.lat))
                }
                features.put(feature("LineString", lineCoords, JSONObject().apply { put("kind", "draft_line") }))
            }
            draftVertices.forEachIndexed { idx, pt ->
                features.put(
                    feature(
                        "Point",
                        lonLat(pt.lon, pt.lat),
                        JSONObject().apply {
                            put("kind", "vertex")
                            put("index", idx + 1)
                        },
                    ),
                )
            }
        } else if (spot != null && spot.polygon.size >= 3) {
            val ring = JSONArray()
            spot.polygon.forEach { pt -> ring.put(lonLat(pt.lon, pt.lat)) }
            val first = spot.polygon.first()
            ring.put(lonLat(first.lon, first.lat))

            features.put(feature("LineString", ring, JSONObject().apply { put("kind", "spot_border") }))

            spot.landCoverHint.shelterLines.forEach { shelter ->
                if (shelter.size >= 2) {
                    val sCoords = JSONArray()
                    shelter.forEach { pt -> sCoords.put(lonLat(pt.lon, pt.lat)) }
                    features.put(feature("LineString", sCoords, JSONObject().apply { put("kind", "shelterbelt") }))
                }
            }

            if (topHotspots.isNotEmpty()) {
                topHotspots.forEach { zone ->
                    val kind = if (zone.rank == 1) "hotspot" else "hotspot_secondary"
                    features.put(
                        feature(
                            "Point",
                            lonLat(zone.center.lon, zone.center.lat),
                            JSONObject().apply {
                                put("kind", kind)
                                put("rank", zone.rank)
                            },
                        ),
                    )
                }
            } else if (hotspot != null) {
                features.put(
                    feature(
                        "Point",
                        lonLat(hotspot.lon, hotspot.lat),
                        JSONObject().apply { put("kind", "hotspot") },
                    ),
                )
            }
        }

        // Field hunter waypoints (car parking, sightings, harvested game, tracks, predators, notes)
        waypoints.forEach { wp ->
            val iconId = when (wp.type) {
                FieldWaypointType.CAR_PARKING -> MapPinBitmapFactory.ICON_CAR
                FieldWaypointType.GAME_HARVESTED -> MapPinBitmapFactory.ICON_HARVESTED
                FieldWaypointType.HARE_FLUSH -> MapPinBitmapFactory.ICON_SIGHTED
                FieldWaypointType.TRACKS_FEEDING -> MapPinBitmapFactory.ICON_TRACKS
                FieldWaypointType.PREDATOR_DEN -> MapPinBitmapFactory.ICON_PREDATOR
                FieldWaypointType.FIELD_NOTE -> MapPinBitmapFactory.ICON_NOTE
            }
            features.put(
                feature(
                    "Point",
                    lonLat(wp.location.lon, wp.location.lat),
                    JSONObject().apply {
                        put("kind", "waypoint_pin")
                        put("iconId", iconId)
                        put("wpId", wp.id)
                        put("title", wp.title)
                    },
                ),
            )
        }

        if (inspectedPoint != null) {
            features.put(
                feature(
                    "Point",
                    lonLat(inspectedPoint.lon, inspectedPoint.lat),
                    JSONObject().apply { put("kind", "inspected_cell") },
                ),
            )
        }

        if (userLocation != null) {
            features.put(
                feature(
                    "Point",
                    lonLat(userLocation.lon, userLocation.lat),
                    JSONObject().apply { put("kind", "user_location") },
                ),
            )
            val navTarget = hotspot ?: spot?.center
            if (navTarget != null && userLocation.distanceMetersTo(navTarget) <= 35_000.0) {
                val bearingCoords = JSONArray().apply {
                    put(lonLat(userLocation.lon, userLocation.lat))
                    put(lonLat(navTarget.lon, navTarget.lat))
                }
                features.put(
                    feature(
                        "LineString",
                        bearingCoords,
                        JSONObject().apply { put("kind", "bearing_line") },
                    ),
                )
            }
        }

        return featureCollection(features)
    }

    private fun interpolateEdge(
        p1: GeoPoint,
        p2: GeoPoint,
        v1: Double,
        v2: Double,
        threshold: Double,
    ): GeoPoint {
        val denom = v2 - v1
        val t = if (kotlin.math.abs(denom) < 1e-6) 0.5 else ((threshold - v1) / denom).coerceIn(0.0, 1.0)
        return GeoPoint(
            lat = p1.lat + t * (p2.lat - p1.lat),
            lon = p1.lon + t * (p2.lon - p1.lon),
        )
    }

    fun probabilityToHexColor(p: Double): String = when {
        p >= 0.80 -> "#D32F2F"
        p >= 0.68 -> "#F4511E"
        p >= 0.56 -> "#FB8C00"
        p >= 0.44 -> "#FDD835"
        p >= 0.30 -> "#7CB342"
        else -> "#2E7D32"
    }

    private fun probabilityToOpacity(p: Double): Double =
        (0.18 + p * 0.46).coerceIn(0.16, 0.64)

    private fun lonLat(lon: Double, lat: Double): JSONArray =
        JSONArray().apply {
            put(lon)
            put(lat)
        }

    private fun feature(type: String, coordinates: JSONArray, properties: JSONObject): JSONObject =
        JSONObject().apply {
            put("type", "Feature")
            put(
                "geometry",
                JSONObject().apply {
                    put("type", type)
                    put("coordinates", coordinates)
                },
            )
            put("properties", properties)
        }

    private fun featureCollection(features: JSONArray): String =
        JSONObject().apply {
            put("type", "FeatureCollection")
            put("features", features)
        }.toString()
}
