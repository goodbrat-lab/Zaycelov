package ru.zaycelov.app.data.maps

import ru.zaycelov.app.domain.model.GeoPoint
import ru.zaycelov.app.domain.model.HuntingZonePolygon
import ru.zaycelov.app.domain.model.ZoneLegalStatus
import java.io.InputStream
import java.util.zip.GZIPInputStream

data class ParsedOsmHunterBundle(
    val tracks: List<List<GeoPoint>>,
    val shelterLines: List<List<GeoPoint>>,
    val waterways: List<List<GeoPoint>>,
    val powerLines: List<List<GeoPoint>>,
    val restrictedZones: List<HuntingZonePolygon>,
    val minLat: Double,
    val maxLat: Double,
    val minLon: Double,
    val maxLon: Double,
) {
    val totalFeatures: Int
        get() = tracks.size + shelterLines.size + waterways.size + powerLines.size + restrictedZones.size
}

/**
 * Pure-Kotlin streaming parser for local OpenStreetMap `.osm` / `.osm.gz` XML map files.
 * Extracts hunter-critical topographic features offline:
 * - Field dirt tracks (`highway=track|unclassified|path`)
 * - Shelterbelts, tree rows, hedges (`natural=tree_row`, `barrier=hedge`, `landuse=forest`)
 * - Canals, ditches, rivers (`waterway=*`) & powerlines (`power=line`)
 * - Prohibited OOPT / military / 200m residential polygons (`boundary=protected_area`, `landuse=residential`).
 */
object OsmLocalMapParser {

    private val nodeRegex = Regex("""<node\b[^>]*\bid="(\d+)"[^>]*\blat="([-0-9.]+)"[^>]*\blon="([-0-9.]+)"""")
    private val wayOpenRegex = Regex("""<way\b[^>]*\bid="(\d+)"""")
    private val ndRefRegex = Regex("""<nd\b[^>]*\bref="(\d+)"""")
    private val tagRegex = Regex("""<tag\b[^>]*\bk="([^"]+)"[^>]*\bv="([^"]*)"""")

    fun parseStream(input: InputStream, isGzip: Boolean = false): ParsedOsmHunterBundle {
        val stream = if (isGzip) GZIPInputStream(input) else input
        val nodes = HashMap<Long, GeoPoint>(4096)

        val tracks = mutableListOf<List<GeoPoint>>()
        val shelters = mutableListOf<List<GeoPoint>>()
        val waterways = mutableListOf<List<GeoPoint>>()
        val powerLines = mutableListOf<List<GeoPoint>>()
        val restricted = mutableListOf<HuntingZonePolygon>()

        var minLat = Double.POSITIVE_INFINITY
        var maxLat = Double.NEGATIVE_INFINITY
        var minLon = Double.POSITIVE_INFINITY
        var maxLon = Double.NEGATIVE_INFINITY

        var inWay = false
        var currentWayId = 0L
        val currentRefs = mutableListOf<Long>()
        val currentTags = HashMap<String, String>()

        stream.bufferedReader(Charsets.UTF_8).useLines { lines ->
            for (rawLine in lines) {
                val line = rawLine.trim()
                if (line.isEmpty()) continue

                if (!inWay && line.startsWith("<node")) {
                    val m = nodeRegex.find(line)
                    if (m != null) {
                        val id = m.groupValues[1].toLongOrNull() ?: continue
                        val lat = m.groupValues[2].toDoubleOrNull() ?: continue
                        val lon = m.groupValues[3].toDoubleOrNull() ?: continue
                        nodes[id] = GeoPoint(lat, lon)
                        if (lat < minLat) minLat = lat
                        if (lat > maxLat) maxLat = lat
                        if (lon < minLon) minLon = lon
                        if (lon > maxLon) maxLon = lon
                    }
                    continue
                }

                if (line.startsWith("<way")) {
                    inWay = true
                    currentWayId = wayOpenRegex.find(line)?.groupValues?.get(1)?.toLongOrNull() ?: 0L
                    currentRefs.clear()
                    currentTags.clear()
                    continue
                }

                if (inWay) {
                    if (line.contains("<nd")) {
                        ndRefRegex.findAll(line).forEach { m ->
                            m.groupValues[1].toLongOrNull()?.let { currentRefs.add(it) }
                        }
                    }
                    if (line.contains("<tag")) {
                        tagRegex.findAll(line).forEach { tm ->
                            currentTags[tm.groupValues[1]] = tm.groupValues[2]
                        }
                    }
                    if (line.contains("</way>")) {
                        inWay = false
                        val pts = currentRefs.mapNotNull { nodes[it] }
                        if (pts.size >= 2) {
                            classifyWay(
                                wayId = currentWayId,
                                pts = pts,
                                tags = currentTags,
                                tracks = tracks,
                                shelters = shelters,
                                waterways = waterways,
                                powerLines = powerLines,
                                restricted = restricted,
                            )
                        }
                    }
                }
            }
        }

        if (minLat.isInfinite()) {
            minLat = 44.5; maxLat = 45.5; minLon = 41.0; maxLon = 43.0
        }

        return ParsedOsmHunterBundle(
            tracks = tracks,
            shelterLines = shelters,
            waterways = waterways,
            powerLines = powerLines,
            restrictedZones = restricted,
            minLat = minLat,
            maxLat = maxLat,
            minLon = minLon,
            maxLon = maxLon,
        )
    }

    private fun classifyWay(
        wayId: Long,
        pts: List<GeoPoint>,
        tags: Map<String, String>,
        tracks: MutableList<List<GeoPoint>>,
        shelters: MutableList<List<GeoPoint>>,
        waterways: MutableList<List<GeoPoint>>,
        powerLines: MutableList<List<GeoPoint>>,
        restricted: MutableList<HuntingZonePolygon>,
    ) {
        val highway = tags["highway"]
        val natural = tags["natural"]
        val barrier = tags["barrier"]
        val waterway = tags["waterway"]
        val landuse = tags["landuse"]
        val boundary = tags["boundary"]
        val leisure = tags["leisure"]
        val power = tags["power"]
        val name = tags["name"]?.trim().orEmpty()

        when {
            highway in setOf("track", "unclassified", "path", "service", "tertiary") && tracks.size < MAX_LINES -> {
                tracks.add(pts)
            }
            (natural == "tree_row" || barrier == "hedge" || natural == "wood" || landuse == "forest") && shelters.size < MAX_LINES -> {
                shelters.add(pts)
            }
            waterway in setOf("canal", "ditch", "drain", "stream", "river") && waterways.size < MAX_LINES -> {
                waterways.add(pts)
                if (waterway in setOf("canal", "ditch", "drain") && shelters.size < MAX_LINES) {
                    shelters.add(pts)
                }
            }
            power in setOf("line", "minor_line") && powerLines.size < MAX_LINES -> {
                powerLines.add(pts)
            }
        }

        if (pts.size >= 3 && restricted.size < MAX_ZONES) {
            val status = when {
                landuse == "residential" -> ZoneLegalStatus.RESIDENTIAL_BUFFER_200M
                landuse == "military" || landuse == "cemetery" ||
                    boundary == "protected_area" || leisure == "nature_reserve" -> ZoneLegalStatus.PROHIBITED_OOPT_ZOOR
                else -> null
            }
            if (status != null) {
                val label = name.ifEmpty {
                    if (status == ZoneLegalStatus.RESIDENTIAL_BUFFER_200M) "Жилая зона OSM (200 м)" else "Запретная зона OSM"
                }
                restricted.add(
                    HuntingZonePolygon(
                        id = "local_osm_$wayId",
                        name = label,
                        status = status,
                        polygon = pts,
                        isAutoOsm = false,
                    ),
                )
            }
        }
    }

    private const val MAX_LINES = 2_500
    private const val MAX_ZONES = 400
}
