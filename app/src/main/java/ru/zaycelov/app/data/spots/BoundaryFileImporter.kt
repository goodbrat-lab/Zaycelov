package ru.zaycelov.app.data.spots

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import ru.zaycelov.app.domain.model.GeoPoint
import java.io.ByteArrayInputStream
import java.util.zip.ZipInputStream

data class ImportedPolygon(
    val name: String,
    val vertices: List<GeoPoint>,
    val holes: List<List<GeoPoint>> = emptyList(),
)

/**
 * Pure-Kotlin parser for geographic boundary files exported from Huntmap, QGIS, Google Earth,
 * SAS.Planet, and OsmAnd:
 * - `.geojson` / `.json` (FeatureCollection, Feature, Polygon with inner holes, MultiPolygon, LineString)
 * - `.kml` (Placemark / Polygon / outerBoundaryIs + innerBoundaryIs / LineString)
 * - `.kmz` (ZIP archive containing `.kml`)
 * - `.gpx` (Tracks `<trk>` and Routes `<rte>`)
 */
object BoundaryFileImporter {

    private const val MAX_VERTICES_PER_POLYGON = 450
    private const val DOUGLAS_PEUCKER_TOLERANCE_M = 12.0

    fun parseBytes(
        fileName: String,
        bytes: ByteArray,
    ): List<ImportedPolygon> {
        val lower = fileName.lowercase()
        val baseName = fileName.substringBeforeLast('.').ifBlank { "Импортированное угодье" }

        // Detect KMZ (ZIP magic header PK\x03\x04 or .kmz extension)
        if (lower.endsWith(".kmz") || (bytes.size >= 4 && bytes[0] == 0x50.toByte() && bytes[1] == 0x4B.toByte())) {
            val kmlText = extractFirstKmlFromKmz(bytes)
                ?: throw IllegalArgumentException("KMZ archive does not contain a .kml file")
            return parseKml(kmlText, baseName)
        }

        val text = bytes.decodeToString().trimStart('\uFEFF').trim()
        if (text.isEmpty()) return emptyList()

        return when {
            lower.endsWith(".geojson") || lower.endsWith(".json") || text.startsWith("{") ->
                parseGeoJson(text, baseName)
            lower.endsWith(".gpx") || text.contains("<gpx", ignoreCase = true) ->
                parseGpx(text, baseName)
            else ->
                parseKml(text, baseName)
        }
    }

    private fun extractFirstKmlFromKmz(bytes: ByteArray): String? {
        ZipInputStream(ByteArrayInputStream(bytes)).use { zis ->
            var entry = zis.nextEntry
            while (entry != null) {
                if (!entry.isDirectory && entry.name.lowercase().endsWith(".kml")) {
                    return zis.readBytes().decodeToString().trimStart('\uFEFF').trim()
                }
                entry = zis.nextEntry
            }
        }
        return null
    }

    fun parseGeoJson(jsonText: String, fallbackName: String): List<ImportedPolygon> {
        val root = Json.parseToJsonElement(jsonText).jsonObject
        val result = mutableListOf<ImportedPolygon>()

        when (root["type"]?.jsonPrimitive?.contentOrNull) {
            "FeatureCollection" -> {
                val features = root["features"]?.jsonArray ?: JsonArray(emptyList())
                features.forEachIndexed { i, elem ->
                    val f = elem as? JsonObject ?: return@forEachIndexed
                    val props = f["properties"] as? JsonObject
                    val name = extractFeatureName(props) ?: "$fallbackName #${i + 1}"
                    val geom = f["geometry"] as? JsonObject ?: return@forEachIndexed
                    extractGeoJsonGeometry(geom, name, result)
                }
            }
            "Feature" -> {
                val name = extractFeatureName(root["properties"] as? JsonObject) ?: fallbackName
                val geom = root["geometry"] as? JsonObject
                if (geom != null) {
                    extractGeoJsonGeometry(geom, name, result)
                }
            }
            else -> extractGeoJsonGeometry(root, fallbackName, result)
        }
        return result
    }

    private fun extractFeatureName(props: JsonObject?): String? {
        if (props == null) return null
        val keys = listOf("name", "NAME", "Name", "title", "Title", "label", "district", "oou_name")
        for (k in keys) {
            val v = props[k]?.jsonPrimitive?.contentOrNull?.trim()
            if (!v.isNullOrEmpty() && v != "null") return v
        }
        return null
    }

    private fun extractGeoJsonGeometry(
        geom: JsonObject,
        name: String,
        out: MutableList<ImportedPolygon>,
    ) {
        val coords = geom["coordinates"] as? JsonArray ?: return
        when (geom["type"]?.jsonPrimitive?.contentOrNull) {
            "Polygon" -> {
                val outerRing = coords.firstOrNull() as? JsonArray ?: return
                val pts = parseLonLatArray(outerRing)
                val holes = coords.drop(1).mapNotNull { ringElem ->
                    val hPts = (ringElem as? JsonArray)?.let { parseLonLatArray(it) }.orEmpty()
                    if (hPts.size >= 3) normalizeVertices(hPts) else null
                }
                if (pts.size >= 3) {
                    out.add(ImportedPolygon(name, normalizeVertices(pts), holes))
                }
            }
            "MultiPolygon" -> {
                coords.forEachIndexed { pIdx, polyElem ->
                    val poly = polyElem as? JsonArray ?: return@forEachIndexed
                    val outerRing = poly.firstOrNull() as? JsonArray ?: return@forEachIndexed
                    val pts = parseLonLatArray(outerRing)
                    val holes = poly.drop(1).mapNotNull { ringElem ->
                        val hPts = (ringElem as? JsonArray)?.let { parseLonLatArray(it) }.orEmpty()
                        if (hPts.size >= 3) normalizeVertices(hPts) else null
                    }
                    if (pts.size >= 3) {
                        val suffix = if (coords.size > 1) " (${pIdx + 1})" else ""
                        out.add(ImportedPolygon("$name$suffix", normalizeVertices(pts), holes))
                    }
                }
            }
            "LineString" -> {
                val pts = parseLonLatArray(coords)
                if (pts.size >= 3) {
                    out.add(ImportedPolygon(name, normalizeVertices(pts)))
                }
            }
        }
    }

    private fun parseLonLatArray(ring: JsonArray): List<GeoPoint> {
        val pts = ArrayList<GeoPoint>(ring.size)
        for (elem in ring) {
            val pair = elem as? JsonArray ?: continue
            if (pair.size < 2) continue
            val lon = pair[0].jsonPrimitive.doubleOrNull ?: continue
            val lat = pair[1].jsonPrimitive.doubleOrNull ?: continue
            if (lat in -90.0..90.0 && lon in -180.0..180.0) {
                pts.add(GeoPoint(lat = lat, lon = lon))
            }
        }
        return pts
    }

    fun parseKml(kmlText: String, fallbackName: String): List<ImportedPolygon> {
        val result = mutableListOf<ImportedPolygon>()
        val placemarkRegex = Regex("<Placemark\\b[^>]*>(.*?)</Placemark>", setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE))
        val nameRegex = Regex("<name\\b[^>]*>(.*?)</name>", setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE))
        val coordsRegex = Regex("<coordinates\\b[^>]*>(.*?)</coordinates>", setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE))

        val placemarks = placemarkRegex.findAll(kmlText).toList()
        if (placemarks.isNotEmpty()) {
            placemarks.forEachIndexed { idx, match ->
                val block = match.groupValues[1]
                val rawName = nameRegex.find(block)?.groupValues?.get(1)
                    ?.replace(Regex("<!\\[CDATA\\[(.*?)]]>", RegexOption.DOT_MATCHES_ALL), "$1")
                    ?.replace(Regex("<[^>]+>"), "")
                    ?.trim()
                val title = rawName?.takeIf { it.isNotEmpty() } ?: "$fallbackName #${idx + 1}"

                val coordMatches = coordsRegex.findAll(block).toList()
                coordMatches.forEachIndexed { cIdx, cMatch ->
                    val pts = parseKmlCoordinateTuples(cMatch.groupValues[1])
                    if (pts.size >= 3) {
                        val suffix = if (coordMatches.size > 1) " (${cIdx + 1})" else ""
                        result.add(ImportedPolygon("$title$suffix", normalizeVertices(pts)))
                    }
                }
            }
        } else {
            coordsRegex.findAll(kmlText).forEachIndexed { idx, cMatch ->
                val pts = parseKmlCoordinateTuples(cMatch.groupValues[1])
                if (pts.size >= 3) {
                    val suffix = if (idx > 0) " #${idx + 1}" else ""
                    result.add(ImportedPolygon("$fallbackName$suffix", normalizeVertices(pts)))
                }
            }
        }
        return result
    }

    private fun parseKmlCoordinateTuples(raw: String): List<GeoPoint> {
        val pts = mutableListOf<GeoPoint>()
        raw.trim().split(Regex("\\s+")).forEach { token ->
            val parts = token.split(',')
            if (parts.size >= 2) {
                val lon = parts[0].toDoubleOrNull()
                val lat = parts[1].toDoubleOrNull()
                if (lat != null && lon != null && lat in -90.0..90.0 && lon in -180.0..180.0) {
                    pts.add(GeoPoint(lat = lat, lon = lon))
                }
            }
        }
        return pts
    }

    fun parseGpx(gpxText: String, fallbackName: String): List<ImportedPolygon> {
        val result = mutableListOf<ImportedPolygon>()
        val containerRegex = Regex("<(trk|rte)\\b[^>]*>(.*?)</\\1>", setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE))
        val nameRegex = Regex("<name\\b[^>]*>(.*?)</name>", setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE))
        val ptRegex = Regex("<(?:trkpt|rtept)\\b([^>]*)>", RegexOption.IGNORE_CASE)
        val latRegex = Regex("lat\\s*=\\s*[\"']([^\"']+)[\"']", RegexOption.IGNORE_CASE)
        val lonRegex = Regex("lon\\s*=\\s*[\"']([^\"']+)[\"']", RegexOption.IGNORE_CASE)

        val blocks = containerRegex.findAll(gpxText).toList()
        val targets = if (blocks.isNotEmpty()) blocks.map { it.groupValues[2] } else listOf(gpxText)

        targets.forEachIndexed { idx, block ->
            val rawName = nameRegex.find(block)?.groupValues?.get(1)
                ?.replace(Regex("<!\\[CDATA\\[(.*?)]]>", RegexOption.DOT_MATCHES_ALL), "$1")
                ?.trim()
            val title = rawName?.takeIf { it.isNotEmpty() } ?: "$fallbackName${if (idx > 0) " #${idx + 1}" else ""}"

            val pts = mutableListOf<GeoPoint>()
            ptRegex.findAll(block).forEach { m ->
                val attrs = m.groupValues[1]
                val lat = latRegex.find(attrs)?.groupValues?.get(1)?.toDoubleOrNull()
                val lon = lonRegex.find(attrs)?.groupValues?.get(1)?.toDoubleOrNull()
                if (lat != null && lon != null && lat in -90.0..90.0 && lon in -180.0..180.0) {
                    pts.add(GeoPoint(lat = lat, lon = lon))
                }
            }
            if (pts.size >= 3) {
                result.add(ImportedPolygon(title, normalizeVertices(pts)))
            }
        }
        return result
    }

    private fun normalizeVertices(raw: List<GeoPoint>): List<GeoPoint> {
        val cleaned = if (raw.size > 1 && raw.first() == raw.last()) raw.dropLast(1) else raw
        if (cleaned.size <= MAX_VERTICES_PER_POLYGON) return cleaned
        return GeoPoint.simplifyDouglasPeucker(
            points = cleaned,
            toleranceMeters = DOUGLAS_PEUCKER_TOLERANCE_M,
            maxPoints = MAX_VERTICES_PER_POLYGON,
        )
    }
}
