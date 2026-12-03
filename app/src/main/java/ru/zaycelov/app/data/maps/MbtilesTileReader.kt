package ru.zaycelov.app.data.maps

import android.content.ContentValues
import android.database.sqlite.SQLiteDatabase
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import java.util.concurrent.atomic.AtomicInteger
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import java.io.File
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.ln
import kotlin.math.pow
import kotlin.math.tan

data class MbtilesMetadata(
    val title: String,
    val minLat: Double,
    val maxLat: Double,
    val minLon: Double,
    val maxLon: Double,
    val tileCount: Int,
    val format: LocalMapFormat,
)

/**
 * Native SQLite reader & builder for offline `.mbtiles` (MBTiles 1.3 TMS) and SAS.Planet `.sqlitedb`
 * tile archives, enabling 100% offline Topo/GGC/Satellite viewing in MapLibre without network calls.
 */
object MbtilesTileReader {

    fun inspectFile(file: File, fallbackTitle: String): MbtilesMetadata {
        val db = SQLiteDatabase.openDatabase(file.absolutePath, null, SQLiteDatabase.OPEN_READONLY)
        try {
            val isSqlitedb = hasTable(db, "tiles") && hasColumn(db, "tiles", "image")
            var title = fallbackTitle
            var minLat = 43.5
            var maxLat = 46.5
            var minLon = 38.0
            var maxLon = 46.0

            if (hasTable(db, "metadata")) {
                db.rawQuery("SELECT name, value FROM metadata", null).use { cur ->
                    while (cur.moveToNext()) {
                        val k = cur.getString(0)?.lowercase() ?: continue
                        val v = cur.getString(1)?.trim() ?: continue
                        when (k) {
                            "name" -> if (v.isNotBlank()) title = v
                            "bounds" -> {
                                val parts = v.split(",").mapNotNull { it.trim().toDoubleOrNull() }
                                if (parts.size == 4) {
                                    minLon = parts[0]
                                    minLat = parts[1]
                                    maxLon = parts[2]
                                    maxLat = parts[3]
                                }
                            }
                        }
                    }
                }
            }

            val tileCount = runCatching {
                db.rawQuery("SELECT COUNT(*) FROM tiles", null).use { cur ->
                    if (cur.moveToFirst()) cur.getInt(0) else 0
                }
            }.getOrDefault(0)

            return MbtilesMetadata(
                title = title,
                minLat = minLat,
                maxLat = maxLat,
                minLon = minLon,
                maxLon = maxLon,
                tileCount = tileCount,
                format = if (isSqlitedb) LocalMapFormat.SQLITEDB else LocalMapFormat.MBTILES,
            )
        } finally {
            db.close()
        }
    }

    fun readTile(file: File, z: Int, x: Int, yXyz: Int, format: LocalMapFormat): ByteArray? {
        if (!file.exists()) return null
        val db = runCatching {
            SQLiteDatabase.openDatabase(file.absolutePath, null, SQLiteDatabase.OPEN_READONLY)
        }.getOrNull() ?: return null
        return try {
            if (format == LocalMapFormat.SQLITEDB) {
                // SAS.Planet / OsmAnd SQLiteDB uses z_sas = 17 - z and XYZ y
                val zSas = 17 - z
                db.rawQuery(
                    "SELECT image FROM tiles WHERE x=? AND y=? AND z=? LIMIT 1",
                    arrayOf(x.toString(), yXyz.toString(), zSas.toString()),
                ).use { cur ->
                    if (cur.moveToFirst()) cur.getBlob(0) else null
                }
            } else {
                // Standard MBTiles 1.3 uses TMS Y-flip
                val yTms = ((1 shl z) - 1) - yXyz
                db.rawQuery(
                    "SELECT tile_data FROM tiles WHERE zoom_level=? AND tile_column=? AND tile_row=? LIMIT 1",
                    arrayOf(z.toString(), x.toString(), yTms.toString()),
                ).use { cur ->
                    if (cur.moveToFirst()) cur.getBlob(0) else null
                }
            }
        } catch (_: Throwable) {
            null
        } finally {
            db.close()
        }
    }

    /**
     * Computes exact XYZ tile coordinates for a bounding box across `[minZoom..maxZoom]`
     * capped cleanly at [maxTiles] so UI can estimate size and download HD offline hunting packs.
     */
    internal fun enumerateTilesForBounds(
        minLat: Double,
        maxLat: Double,
        minLon: Double,
        maxLon: Double,
        minZoom: Int,
        maxZoom: Int,
        maxTiles: Int,
    ): List<Triple<Int, Int, Int>> {
        val queue = ArrayList<Triple<Int, Int, Int>>(minOf(maxTiles, 1600))
        for (z in minZoom..maxZoom) {
            val (x0, y0) = latLonToTile(maxLat, minLon, z)
            val (x1, y1) = latLonToTile(minLat, maxLon, z)
            val xMin = minOf(x0, x1)
            val xMax = maxOf(x0, x1)
            val yMin = minOf(y0, y1)
            val yMax = maxOf(y0, y1)
            for (x in xMin..xMax) {
                for (y in yMin..yMax) {
                    if (queue.size < maxTiles) {
                        queue.add(Triple(z, x, y))
                    } else {
                        return queue
                    }
                }
            }
        }
        return queue
    }

    /**
     * Builds a high-detail offline `.mbtiles` pack (Zoom 11..16 — every dirt track, shelterbelt,
     * canal & ravine crystal clear!) for a selected hunting ground or district using 6 parallel workers.
     */
    suspend fun downloadHighDetailAreaMbtiles(
        id: String,
        title: String,
        minLat: Double,
        maxLat: Double,
        minLon: Double,
        maxLon: Double,
        isSatellite: Boolean,
        targetFile: File,
        okHttpClient: OkHttpClient,
        onProgress: (done: Int, total: Int) -> Unit,
    ): InstalledLocalMap = downloadTilesToMbtiles(
        id = id,
        title = title,
        minLat = minLat,
        maxLat = maxLat,
        minLon = minLon,
        maxLon = maxLon,
        minZoom = 11,
        maxZoom = 16,
        maxTiles = MAX_HD_AREA_TILES,
        isSatellite = isSatellite,
        targetFile = targetFile,
        okHttpClient = okHttpClient,
        onProgress = onProgress,
    )

    /**
     * Builds a self-contained offline `.mbtiles` Topo archive for a selected ЮФО/СКФО region
     * (zooms 7..13 using high-detail CyclOSM hunter topo tiles and 6 parallel download workers).
     */
    suspend fun downloadRegionTopoMbtiles(
        region: RegionMapPack,
        targetFile: File,
        okHttpClient: OkHttpClient,
        onProgress: (done: Int, total: Int) -> Unit,
    ): InstalledLocalMap = downloadTilesToMbtiles(
        id = "pack_${region.id}",
        title = "${region.nameRu} — Топо HD офлайн",
        minLat = region.minLat,
        maxLat = region.maxLat,
        minLon = region.minLon,
        maxLon = region.maxLon,
        minZoom = 7,
        maxZoom = 13,
        maxTiles = MAX_REGION_PACK_TILES,
        isSatellite = false,
        targetFile = targetFile,
        okHttpClient = okHttpClient,
        onProgress = onProgress,
    )

    private suspend fun downloadTilesToMbtiles(
        id: String,
        title: String,
        minLat: Double,
        maxLat: Double,
        minLon: Double,
        maxLon: Double,
        minZoom: Int,
        maxZoom: Int,
        maxTiles: Int,
        isSatellite: Boolean,
        targetFile: File,
        okHttpClient: OkHttpClient,
        onProgress: (done: Int, total: Int) -> Unit,
    ): InstalledLocalMap = withContext(Dispatchers.IO) {
        targetFile.parentFile?.mkdirs()
        if (targetFile.exists()) targetFile.delete()

        val db = SQLiteDatabase.openOrCreateDatabase(targetFile, null)
        try {
            db.execSQL("CREATE TABLE IF NOT EXISTS metadata (name TEXT, value TEXT)")
            db.execSQL(
                "CREATE TABLE IF NOT EXISTS tiles (" +
                    "zoom_level INTEGER, tile_column INTEGER, tile_row INTEGER, tile_data BLOB, " +
                    "PRIMARY KEY (zoom_level, tile_column, tile_row))",
            )

            fun putMeta(k: String, v: String) {
                db.insert("metadata", null, ContentValues().apply {
                    put("name", k)
                    put("value", v)
                })
            }
            putMeta("name", title)
            putMeta("format", if (isSatellite) "jpg" else "png")
            putMeta("bounds", "$minLon,$minLat,$maxLon,$maxLat")
            putMeta("minzoom", minZoom.toString())
            putMeta("maxzoom", maxZoom.toString())

            val queue = enumerateTilesForBounds(minLat, maxLat, minLon, maxLon, minZoom, maxZoom, maxTiles)
            val total = queue.size.coerceAtLeast(1)
            val doneCounter = AtomicInteger(0)
            val savedCounter = AtomicInteger(0)
            val semaphore = Semaphore(6)
            val dbLock = Any()

            coroutineScope {
                queue.map { (z, x, y) ->
                    async(Dispatchers.IO) {
                        semaphore.withPermit {
                            val url = if (isSatellite) {
                                "https://server.arcgisonline.com/ArcGIS/rest/services/World_Imagery/MapServer/tile/$z/$y/$x"
                            } else {
                                "https://a.tile-cyclosm.openstreetmap.fr/cyclosm/$z/$x/$y.png"
                            }
                            val bytes = runCatching {
                                val req = Request.Builder().url(url).get().build()
                                okHttpClient.newCall(req).execute().use { resp ->
                                    if (resp.isSuccessful) resp.body?.bytes() else null
                                }
                            }.getOrNull()
                            if (bytes != null && bytes.size > 100) {
                                val yTms = ((1 shl z) - 1) - y
                                synchronized(dbLock) {
                                    db.insertWithOnConflict(
                                        "tiles",
                                        null,
                                        ContentValues().apply {
                                            put("zoom_level", z)
                                            put("tile_column", x)
                                            put("tile_row", yTms)
                                            put("tile_data", bytes)
                                        },
                                        SQLiteDatabase.CONFLICT_REPLACE,
                                    )
                                }
                                savedCounter.incrementAndGet()
                            }
                            val doneNow = doneCounter.incrementAndGet()
                            if (doneNow % 8 == 0 || doneNow == total) {
                                onProgress(doneNow, total)
                            }
                        }
                    }
                }.awaitAll()
            }

            InstalledLocalMap(
                id = id,
                title = title,
                format = LocalMapFormat.MBTILES,
                filePath = targetFile.absolutePath,
                sizeBytes = targetFile.length(),
                minLat = minLat,
                maxLat = maxLat,
                minLon = minLon,
                maxLon = maxLon,
                isActive = true,
                featureCount = savedCounter.get(),
            )
        } finally {
            db.close()
        }
    }

    private fun hasTable(db: SQLiteDatabase, table: String): Boolean {
        return db.rawQuery(
            "SELECT name FROM sqlite_master WHERE type='table' AND name=?",
            arrayOf(table),
        ).use { it.moveToFirst() }
    }

    private fun hasColumn(db: SQLiteDatabase, table: String, column: String): Boolean {
        return db.rawQuery("PRAGMA table_info($table)", null).use { cur ->
            while (cur.moveToNext()) {
                if (cur.getString(1).equals(column, ignoreCase = true)) return true
            }
            false
        }
    }

    private fun latLonToTile(lat: Double, lon: Double, zoom: Int): Pair<Int, Int> {
        val n = 2.0.pow(zoom.toDouble())
        val x = floor((lon + 180.0) / 360.0 * n).toInt()
        val latRad = lat * PI / 180.0
        val y = floor((1.0 - ln(tan(latRad) + 1.0 / cos(latRad)) / PI) / 2.0 * n).toInt()
        return x to y
    }

    private const val MAX_REGION_PACK_TILES = 1200
    private const val MAX_HD_AREA_TILES = 1600
}

/**
 * OkHttp interceptor serving local `.mbtiles` / `.sqlitedb` tiles to MapLibre GL Native
 * via `https://local.zaycelov.map/mbtiles/{z}/{x}/{y}` with zero network latency.
 */
class LocalMbtilesInterceptor : Interceptor {

    private val activeArchives = ConcurrentHashMap<String, Pair<File, LocalMapFormat>>()
    private val pathRegex = Regex("""/mbtiles/(\d+)/(\d+)/(\d+)""")

    fun updateActiveArchives(maps: List<InstalledLocalMap>) {
        activeArchives.clear()
        maps.filter {
            it.isActive && (it.format == LocalMapFormat.MBTILES || it.format == LocalMapFormat.SQLITEDB)
        }.forEach { m ->
            activeArchives[m.id] = File(m.filePath) to m.format
        }
    }

    override fun intercept(chain: Interceptor.Chain): Response {
        val req = chain.request()
        if (req.url.host != LOCAL_HOST) return chain.proceed(req)

        val m = pathRegex.find(req.url.encodedPath) ?: return notFound(req)
        val z = m.groupValues[1].toIntOrNull() ?: return notFound(req)
        val x = m.groupValues[2].toIntOrNull() ?: return notFound(req)
        val y = m.groupValues[3].toIntOrNull() ?: return notFound(req)

        for ((file, format) in activeArchives.values) {
            val bytes = MbtilesTileReader.readTile(file, z, x, y, format)
            if (bytes != null && bytes.isNotEmpty()) {
                val mime = if (bytes.size >= 2 && bytes[0] == 0xFF.toByte() && bytes[1] == 0xD8.toByte()) {
                    "image/jpeg"
                } else {
                    "image/png"
                }
                return Response.Builder()
                    .request(req)
                    .protocol(Protocol.HTTP_1_1)
                    .code(200)
                    .message("OK")
                    .body(bytes.toResponseBody(mime.toMediaType()))
                    .build()
            }
        }
        return notFound(req)
    }

    private fun notFound(req: Request): Response = Response.Builder()
        .request(req)
        .protocol(Protocol.HTTP_1_1)
        .code(404)
        .message("Tile not in local MBTiles")
        .body(ByteArray(0).toResponseBody("image/png".toMediaType()))
        .build()

    companion object {
        const val LOCAL_HOST = "local.zaycelov.map"
        const val LOCAL_MBTILES_TEMPLATE = "https://$LOCAL_HOST/mbtiles/{z}/{x}/{y}"
    }
}
