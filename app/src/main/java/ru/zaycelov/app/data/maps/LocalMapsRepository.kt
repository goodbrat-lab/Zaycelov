package ru.zaycelov.app.data.maps

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import org.json.JSONArray
import org.json.JSONObject
import ru.zaycelov.app.domain.model.GeoPoint
import ru.zaycelov.app.domain.model.HuntingZonePolygon
import java.io.File
import java.io.InputStream
import java.util.UUID

/**
 * Manages persistent offline regional maps (`.mbtiles`, `.sqlitedb`, `.osm`, Garmin `.img`)
 * stored in app-persistent `hunting_maps/` storage so downloaded maps survive APK upgrades.
 * Automatically persists decoded `.osm` and Garmin `.img` vector layers as cached GeoJSON
 * so active vector maps render immediately on every launch and toggle cleanly.
 */
class LocalMapsRepository(
    context: Context,
    private val okHttpClient: OkHttpClient,
    val mbtilesInterceptor: LocalMbtilesInterceptor,
    private val json: Json = Json { ignoreUnknownKeys = true; encodeDefaults = true },
) {
    val mapsDir: File = (context.getExternalFilesDir("hunting_maps") ?: File(context.filesDir, "hunting_maps")).apply {
        mkdirs()
    }

    private val indexFile = File(mapsDir, "installed_maps_index.json")

    private val _installedMaps = MutableStateFlow<List<InstalledLocalMap>>(emptyList())
    val installedMapsFlow: StateFlow<List<InstalledLocalMap>> = _installedMaps.asStateFlow()

    private val _localVectorGeoJson = MutableStateFlow(EMPTY_FEATURE_COLLECTION)
    val localVectorGeoJsonFlow: StateFlow<String> = _localVectorGeoJson.asStateFlow()

    private val _localOsmShelters = MutableStateFlow<List<List<GeoPoint>>>(emptyList())
    val localOsmSheltersFlow: StateFlow<List<List<GeoPoint>>> = _localOsmShelters.asStateFlow()

    private val _localOsmZones = MutableStateFlow<List<HuntingZonePolygon>>(emptyList())
    val localOsmZonesFlow: StateFlow<List<HuntingZonePolygon>> = _localOsmZones.asStateFlow()

    init {
        loadIndexFromDisk()
    }

    private fun vectorCacheFile(mapId: String): File = File(mapsDir, "${mapId}_vector_cache.geojson")

    private fun loadIndexFromDisk() {
        val loaded = runCatching {
            if (!indexFile.exists()) emptyList()
            else json.decodeFromString(ListSerializer(InstalledLocalMap.serializer()), indexFile.readText())
                .filter { File(it.filePath).exists() }
        }.getOrDefault(emptyList())
        _installedMaps.value = loaded
        mbtilesInterceptor.updateActiveArchives(loaded)
        rebuildActiveVectorGeoJson(loaded)
    }

    private fun persistIndex(list: List<InstalledLocalMap>) {
        _installedMaps.value = list
        mbtilesInterceptor.updateActiveArchives(list)
        runCatching {
            indexFile.writeText(json.encodeToString(ListSerializer(InstalledLocalMap.serializer()), list))
        }
        rebuildActiveVectorGeoJson(list)
    }

    /**
     * Merges cached vector GeoJSON features from all active `.osm` and Garmin `.img` maps.
     * If a pre-existing `.img` or `.osm` lacks a cache file (from an earlier version), re-parses it automatically!
     */
    private fun rebuildActiveVectorGeoJson(list: List<InstalledLocalMap>) {
        val mergedFeatures = JSONArray()
        for (item in list) {
            if (!item.isActive) continue
            if (item.format != LocalMapFormat.GARMIN_IMG && item.format != LocalMapFormat.OSM_XML) continue

            val cache = vectorCacheFile(item.id)
            if (!cache.exists() && File(item.filePath).exists()) {
                runCatching {
                    val regenerated = when (item.format) {
                        LocalMapFormat.GARMIN_IMG -> {
                            val bundle = GarminImgParser.parseVectorBundle(item.filePath, item.title, decodeGeometry = true)
                            buildGarminGeoJson(bundle)
                        }
                        LocalMapFormat.OSM_XML -> {
                            val srcFile = File(item.filePath)
                            val bundle = srcFile.inputStream().use {
                                OsmLocalMapParser.parseStream(it, isGzip = srcFile.name.lowercase().endsWith(".gz"))
                            }
                            buildLocalTopoGeoJson(bundle)
                        }
                        else -> EMPTY_FEATURE_COLLECTION
                    }
                    cache.writeText(regenerated)
                }
            }
            if (cache.exists()) {
                runCatching {
                    val obj = JSONObject(cache.readText())
                    val arr = obj.optJSONArray("features")
                    if (arr != null) {
                        for (i in 0 until arr.length()) {
                            mergedFeatures.put(arr.getJSONObject(i))
                        }
                    }
                }
            }
        }
        _localVectorGeoJson.value = JSONObject().apply {
            put("type", "FeatureCollection")
            put("features", mergedFeatures)
        }.toString()
    }

    suspend fun downloadRegionPack(
        region: RegionMapPack,
        onProgress: (done: Int, total: Int) -> Unit,
    ): InstalledLocalMap {
        val outFile = File(mapsDir, "${region.id}_topo.mbtiles")
        val installed = MbtilesTileReader.downloadRegionTopoMbtiles(
            region = region,
            targetFile = outFile,
            okHttpClient = okHttpClient,
            onProgress = onProgress,
        )
        val updated = _installedMaps.value.filterNot { it.id == installed.id } + installed
        persistIndex(updated)
        return installed
    }

    suspend fun downloadHighDetailSpotPack(
        spotId: String,
        spotTitle: String,
        center: GeoPoint,
        isSatellite: Boolean,
        onProgress: (done: Int, total: Int) -> Unit,
    ): InstalledLocalMap {
        val suffix = if (isSatellite) "sat_hd" else "topo_hd"
        val cleanId = "hd_${spotId.replace(Regex("[^a-zA-Z0-9_]"), "_")}_$suffix"
        val outFile = File(mapsDir, "${cleanId}.mbtiles")
        // ~7 km x 7 km high-detail box (Zoom 11..16: every dirt road, shelterbelt & canal sharp offline!)
        val padLat = 0.032
        val padLon = 0.044
        val installed = MbtilesTileReader.downloadHighDetailAreaMbtiles(
            id = cleanId,
            title = "$spotTitle (${if (isSatellite) "Спутник HD Z16" else "Топо HD Z16"})",
            minLat = center.lat - padLat,
            maxLat = center.lat + padLat,
            minLon = center.lon - padLon,
            maxLon = center.lon + padLon,
            isSatellite = isSatellite,
            targetFile = outFile,
            okHttpClient = okHttpClient,
            onProgress = onProgress,
        )
        val updated = _installedMaps.value.filterNot { it.id == installed.id } + installed
        persistIndex(updated)
        return installed
    }

    suspend fun importLocalMapFile(
        fileName: String,
        inputStream: InputStream,
    ): InstalledLocalMap = withContext(Dispatchers.IO) {
        val cleanName = fileName.replace(Regex("[^a-zA-Z0-9._а-яА-ЯёЁ-]"), "_")
        val lower = cleanName.lowercase()
        val id = "local_${UUID.randomUUID().toString().take(8)}"
        val targetFile = File(mapsDir, "${id}_$cleanName")

        targetFile.outputStream().use { out -> inputStream.copyTo(out) }

        val installed = when {
            lower.endsWith(".mbtiles") || lower.endsWith(".sqlitedb") -> {
                val meta = MbtilesTileReader.inspectFile(targetFile, cleanName.substringBeforeLast('.'))
                InstalledLocalMap(
                    id = id,
                    title = meta.title,
                    format = meta.format,
                    filePath = targetFile.absolutePath,
                    sizeBytes = targetFile.length(),
                    minLat = meta.minLat,
                    maxLat = meta.maxLat,
                    minLon = meta.minLon,
                    maxLon = meta.maxLon,
                    isActive = true,
                    featureCount = meta.tileCount,
                )
            }

            lower.endsWith(".osm") || lower.endsWith(".osm.gz") -> {
                val bundle = targetFile.inputStream().use {
                    OsmLocalMapParser.parseStream(it, isGzip = lower.endsWith(".gz"))
                }
                _localOsmShelters.value = (_localOsmShelters.value + bundle.shelterLines).takeLast(3_000)
                _localOsmZones.value = (_localOsmZones.value + bundle.restrictedZones).takeLast(500)
                val geoJsonStr = buildLocalTopoGeoJson(bundle)
                vectorCacheFile(id).writeText(geoJsonStr)
                InstalledLocalMap(
                    id = id,
                    title = cleanName.substringBeforeLast('.'),
                    format = LocalMapFormat.OSM_XML,
                    filePath = targetFile.absolutePath,
                    sizeBytes = targetFile.length(),
                    minLat = bundle.minLat,
                    maxLat = bundle.maxLat,
                    minLon = bundle.minLon,
                    maxLon = bundle.maxLon,
                    isActive = true,
                    featureCount = bundle.totalFeatures,
                )
            }

            lower.endsWith(".img") -> {
                val bundle = GarminImgParser.parseVectorBundle(
                    filePath = targetFile.absolutePath,
                    fallbackTitle = cleanName.substringBeforeLast('.'),
                    decodeGeometry = true,
                )
                val info = bundle.inspection
                if (bundle.shelterLines.isNotEmpty()) {
                    _localOsmShelters.value = (_localOsmShelters.value + bundle.shelterLines).takeLast(3_000)
                }
                val geoJsonStr = buildGarminGeoJson(bundle)
                vectorCacheFile(id).writeText(geoJsonStr)
                InstalledLocalMap(
                    id = id,
                    title = info.title,
                    format = LocalMapFormat.GARMIN_IMG,
                    filePath = targetFile.absolutePath,
                    sizeBytes = targetFile.length(),
                    minLat = info.minLat,
                    maxLat = info.maxLat,
                    minLon = info.minLon,
                    maxLon = info.maxLon,
                    // Always activate so even NT containers render their indexed tile grid on map!
                    isActive = true,
                    featureCount = info.subfileCount,
                    warningNote = if (info.isDrmEncryptedNt) info.statusMessageRu else null,
                )
            }

            else -> {
                targetFile.delete()
                throw IllegalArgumentException("Поддерживаются форматы .mbtiles, .sqlitedb, .osm, .osm.gz и Garmin .img")
            }
        }

        val updated = _installedMaps.value + installed
        persistIndex(updated)
        installed
    }

    fun toggleMapActive(mapId: String, active: Boolean) {
        val updated = _installedMaps.value.map { if (it.id == mapId) it.copy(isActive = active) else it }
        persistIndex(updated)
    }

    fun deleteMap(mapId: String) {
        val target = _installedMaps.value.firstOrNull { it.id == mapId }
        if (target != null) {
            runCatching { File(target.filePath).delete() }
            runCatching { vectorCacheFile(mapId).delete() }
        }
        persistIndex(_installedMaps.value.filterNot { it.id == mapId })
    }

    private fun buildLocalTopoGeoJson(bundle: ParsedOsmHunterBundle): String {
        val features = JSONArray()
        addLines(features, bundle.tracks, "topo_track")
        addLines(features, bundle.shelterLines, "topo_shelter")
        addLines(features, bundle.waterways, "topo_water")
        addLines(features, bundle.powerLines, "topo_power")
        return JSONObject().apply {
            put("type", "FeatureCollection")
            put("features", features)
        }.toString()
    }

    private fun buildGarminGeoJson(bundle: GarminVectorBundle): String {
        val features = JSONArray()
        addPolygons(features, bundle.forestPolygons, "garmin_forest")
        addPolygons(features, bundle.waterPolygons, "garmin_water_poly")
        addPolygons(features, bundle.townPolygons, "garmin_town")
        addLines(features, bundle.contours, "garmin_contour")
        addLines(features, bundle.waterways, "topo_water")
        addLines(features, bundle.shelterLines, "topo_shelter")
        addLines(features, bundle.tracksAndTrails, "topo_track")
        addLines(features, bundle.roadsMajor, "garmin_road_major")
        addLines(features, bundle.powerLines, "topo_power")
        addLines(features, bundle.subfileFrames, "garmin_tile_frame")

        for ((pt, label) in bundle.poiPoints) {
            features.put(
                JSONObject().apply {
                    put("type", "Feature")
                    put(
                        "geometry",
                        JSONObject().apply {
                            put("type", "Point")
                            put("coordinates", JSONArray().apply { put(pt.lon); put(pt.lat) })
                        },
                    )
                    put(
                        "properties",
                        JSONObject().apply {
                            put("kind", "garmin_poi")
                            put("label", label)
                        },
                    )
                },
            )
        }

        return JSONObject().apply {
            put("type", "FeatureCollection")
            put("features", features)
        }.toString()
    }

    private fun addLines(features: JSONArray, lines: List<List<GeoPoint>>, kind: String) {
        for (line in lines) {
            if (line.size < 2) continue
            val coords = JSONArray()
            line.forEach { pt ->
                coords.put(JSONArray().apply { put(pt.lon); put(pt.lat) })
            }
            features.put(
                JSONObject().apply {
                    put("type", "Feature")
                    put("geometry", JSONObject().apply { put("type", "LineString"); put("coordinates", coords) })
                    put("properties", JSONObject().apply { put("kind", kind) })
                },
            )
        }
    }

    private fun addPolygons(features: JSONArray, rings: List<List<GeoPoint>>, kind: String) {
        for (ring in rings) {
            if (ring.size < 4) continue
            val outer = JSONArray()
            ring.forEach { pt ->
                outer.put(JSONArray().apply { put(pt.lon); put(pt.lat) })
            }
            features.put(
                JSONObject().apply {
                    put("type", "Feature")
                    put(
                        "geometry",
                        JSONObject().apply {
                            put("type", "Polygon")
                            put("coordinates", JSONArray().apply { put(outer) })
                        },
                    )
                    put("properties", JSONObject().apply { put("kind", kind) })
                },
            )
        }
    }

    companion object {
        const val EMPTY_FEATURE_COLLECTION = """{"type":"FeatureCollection","features":[]}"""
    }
}
