package ru.zaycelov.app.data.spots

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.FormBody
import okhttp3.OkHttpClient
import okhttp3.Request
import ru.zaycelov.app.domain.model.GeoPoint
import ru.zaycelov.app.domain.model.HuntingZonePolygon
import ru.zaycelov.app.domain.model.ZoneLegalStatus
import java.util.Locale

/**
 * Fetches real windbreak shelterbelts, irrigation canals, AND restricted/no-hunting zones
 * (OOPT protected areas, nature reserves, military polygons, cemeteries, and residential housing
 * for 200 m statutory buffer enforcement) via the fast Russian Overpass mirror (`maps.mail.ru`)
 * with automatic fallback.
 */
interface OsmShelterbeltDataSource {
    suspend fun fetchShelterLines(
        minLat: Double,
        maxLat: Double,
        minLon: Double,
        maxLon: Double,
    ): List<List<GeoPoint>>

    suspend fun fetchRestrictedZones(
        minLat: Double,
        maxLat: Double,
        minLon: Double,
        maxLon: Double,
    ): List<HuntingZonePolygon> = emptyList()
}

class OsmOverpassClient(
    private val okHttpClient: OkHttpClient,
    private val json: Json = Json { ignoreUnknownKeys = true },
) : OsmShelterbeltDataSource {

    override suspend fun fetchShelterLines(
        minLat: Double,
        maxLat: Double,
        minLon: Double,
        maxLon: Double,
    ): List<List<GeoPoint>> = withContext(Dispatchers.IO) {
        if ((maxLat - minLat) > 0.25 || (maxLon - minLon) > 0.35) {
            return@withContext emptyList()
        }

        val bbox = String.format(Locale.US, "%.5f,%.5f,%.5f,%.5f", minLat, minLon, maxLat, maxLon)
        val query = """
            [out:json][timeout:10];
            (
              way["natural"="tree_row"]($bbox);
              way["barrier"="hedge"]($bbox);
              way["waterway"~"^(canal|ditch|drain)$"]($bbox);
            );
            out geom qt 60;
        """.trimIndent()

        val text = executeOverpassQuery(query) ?: return@withContext emptyList()
        runCatching { parseOverpassWays(text) }.getOrDefault(emptyList())
    }

    override suspend fun fetchRestrictedZones(
        minLat: Double,
        maxLat: Double,
        minLon: Double,
        maxLon: Double,
    ): List<HuntingZonePolygon> = withContext(Dispatchers.IO) {
        if ((maxLat - minLat) > 0.45 || (maxLon - minLon) > 0.55) {
            return@withContext emptyList()
        }

        // Expand bbox by ~2.5 km around the hunting ground to catch nearby sanctuaries & villages
        val pad = 0.025
        val bbox = String.format(
            Locale.US,
            "%.5f,%.5f,%.5f,%.5f",
            minLat - pad,
            minLon - pad,
            maxLat + pad,
            maxLon + pad,
        )
        val query = """
            [out:json][timeout:12];
            (
              way["boundary"="protected_area"]($bbox);
              relation["boundary"="protected_area"]($bbox);
              way["leisure"="nature_reserve"]($bbox);
              relation["leisure"="nature_reserve"]($bbox);
              way["landuse"="military"]($bbox);
              way["landuse"="cemetery"]($bbox);
              way["landuse"="residential"]($bbox);
            );
            out geom qt 80;
        """.trimIndent()

        val text = executeOverpassQuery(query) ?: return@withContext emptyList()
        runCatching { parseRestrictedZones(text) }.getOrDefault(emptyList())
    }

    private fun executeOverpassQuery(query: String): String? {
        val body = FormBody.Builder().add("data", query).build()
        for (endpoint in OVERPASS_ENDPOINTS) {
            val req = Request.Builder()
                .url(endpoint)
                .header("Accept", "application/json")
                .post(body)
                .build()
            val responseText = runCatching {
                okHttpClient.newCall(req).execute().use { resp ->
                    if (resp.isSuccessful) resp.body?.string() else null
                }
            }.getOrNull()
            if (!responseText.isNullOrBlank() && responseText.trimStart().startsWith("{")) {
                return responseText
            }
        }
        return null
    }

    internal fun parseOverpassWays(jsonText: String): List<List<GeoPoint>> {
        val root = json.parseToJsonElement(jsonText) as? JsonObject ?: return emptyList()
        val elements = root["elements"] as? JsonArray ?: return emptyList()
        val lines = mutableListOf<List<GeoPoint>>()

        for (elem in elements) {
            val obj = elem as? JsonObject ?: continue
            val pts = extractGeometryPoints(obj["geometry"] as? JsonArray)
            if (pts.size >= 2) {
                lines.add(pts)
            }
        }
        return lines
    }

    internal fun parseRestrictedZones(jsonText: String): List<HuntingZonePolygon> {
        val root = json.parseToJsonElement(jsonText) as? JsonObject ?: return emptyList()
        val elements = root["elements"] as? JsonArray ?: return emptyList()
        val zones = mutableListOf<HuntingZonePolygon>()

        for (elem in elements) {
            val obj = elem as? JsonObject ?: continue
            val id = obj["id"]?.jsonPrimitive?.contentOrNull ?: continue
            val tags = obj["tags"] as? JsonObject
            val landuse = tags?.get("landuse")?.jsonPrimitive?.contentOrNull ?: ""
            val boundary = tags?.get("boundary")?.jsonPrimitive?.contentOrNull ?: ""
            val leisure = tags?.get("leisure")?.jsonPrimitive?.contentOrNull ?: ""
            val rawName = tags?.get("name")?.jsonPrimitive?.contentOrNull?.trim()
            val protTitle = tags?.get("protection_title")?.jsonPrimitive?.contentOrNull?.trim()

            val (status, defaultLabel) = when {
                landuse == "residential" -> ZoneLegalStatus.RESIDENTIAL_BUFFER_200M to "Жилая зона (200 м буфер)"
                landuse == "military" -> ZoneLegalStatus.PROHIBITED_OOPT_ZOOR to "Военный объект (охота запрещена)"
                landuse == "cemetery" -> ZoneLegalStatus.PROHIBITED_OOPT_ZOOR to "Кладбище (стрельба запрещена)"
                boundary == "protected_area" || leisure == "nature_reserve" ->
                    ZoneLegalStatus.PROHIBITED_OOPT_ZOOR to (protTitle ?: "ООПТ / Заказник")
                else -> ZoneLegalStatus.PROHIBITED_OOPT_ZOOR to "Охраняемая территория"
            }

            val label = if (!rawName.isNullOrEmpty()) "$defaultLabel: $rawName" else defaultLabel

            // Direct way geometry
            val wayPts = extractGeometryPoints(obj["geometry"] as? JsonArray)
            if (wayPts.size >= 3) {
                zones.add(
                    HuntingZonePolygon(
                        id = "osm_way_$id",
                        name = label,
                        status = status,
                        polygon = decimateRing(wayPts),
                        isAutoOsm = true,
                    ),
                )
                continue
            }

            // Relation outer member geometries
            val members = obj["members"] as? JsonArray ?: continue
            members.forEachIndexed { mIdx, mElem ->
                val mObj = mElem as? JsonObject ?: return@forEachIndexed
                val role = mObj["role"]?.jsonPrimitive?.contentOrNull ?: ""
                if (role == "inner") return@forEachIndexed
                val mPts = extractGeometryPoints(mObj["geometry"] as? JsonArray)
                if (mPts.size >= 3) {
                    zones.add(
                        HuntingZonePolygon(
                            id = "osm_rel_${id}_$mIdx",
                            name = label,
                            status = status,
                            polygon = decimateRing(mPts),
                            isAutoOsm = true,
                        ),
                    )
                }
            }
        }
        return zones
    }

    private fun extractGeometryPoints(geom: JsonArray?): List<GeoPoint> {
        if (geom == null) return emptyList()
        val pts = ArrayList<GeoPoint>(geom.size)
        for (node in geom) {
            val n = node as? JsonObject ?: continue
            val lat = n["lat"]?.jsonPrimitive?.doubleOrNull ?: continue
            val lon = n["lon"]?.jsonPrimitive?.doubleOrNull ?: continue
            pts.add(GeoPoint(lat, lon))
        }
        return pts
    }

    private fun decimateRing(pts: List<GeoPoint>): List<GeoPoint> {
        val cleaned = if (pts.size > 1 && pts.first() == pts.last()) pts.dropLast(1) else pts
        if (cleaned.size <= 90) return cleaned
        val step = cleaned.size.toDouble() / 90.0
        return (0 until 90).map { i -> cleaned[(i * step).toInt().coerceIn(0, cleaned.lastIndex)] }
    }

    companion object {
        private val OVERPASS_ENDPOINTS = listOf(
            "https://maps.mail.ru/osm/tools/overpass/api/interpreter",
            "https://overpass-api.de/api/interpreter",
        )
    }
}
