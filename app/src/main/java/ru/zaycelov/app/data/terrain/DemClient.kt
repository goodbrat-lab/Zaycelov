package ru.zaycelov.app.data.terrain

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import ru.zaycelov.app.domain.model.HuntingSpot
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.tan

@Serializable
internal data class OpenMeteoElevationDto(
    val elevation: List<Double?> = emptyList(),
)

/**
 * Fetches Digital Elevation Model (DEM) grids at ~30 m SRTM resolution.
 *
 * Resolution chain (no hardcoded API keys):
 * 1. OpenTopography SRTMGL1 (30 m AAIGrid) if user supplied `OPENTOPOGRAPHY_API_KEY` in `local.properties`.
 * 2. SRTM/Terrarium 30 m Terrain-RGB raster tiles (`elevation-tiles-prod/terrarium/{z}/{x}/{y}.png` at zoom 13).
 * 3. Open-Meteo Elevation API (`v1/elevation`, Copernicus/SRTM DEM) batch fallback.
 */
interface DemDataSource {
    suspend fun fetchElevationMatrix(
        spot: HuntingSpot,
        rows: Int,
        cols: Int,
        minLat: Double,
        maxLat: Double,
        minLon: Double,
        maxLon: Double,
    ): Pair<Array<DoubleArray>, String>
}

class NetworkDemClient(
    private val okHttpClient: OkHttpClient,
    private val openTopographyApiKey: String = "",
    private val json: Json = Json { ignoreUnknownKeys = true },
) : DemDataSource {

    override suspend fun fetchElevationMatrix(
        spot: HuntingSpot,
        rows: Int,
        cols: Int,
        minLat: Double,
        maxLat: Double,
        minLon: Double,
        maxLon: Double,
    ): Pair<Array<DoubleArray>, String> = withContext(Dispatchers.IO) {
        if (openTopographyApiKey.isNotBlank()) {
            runCatching {
                fetchOpenTopographySrtm30m(rows, cols, minLat, maxLat, minLon, maxLon)
            }.onSuccess { return@withContext it to "OpenTopography SRTM 30m" }
        }

        runCatching {
            fetchTerrariumSrtmTiles(rows, cols, minLat, maxLat, minLon, maxLon)
        }.onSuccess { return@withContext it to "SRTM 30m Terrain-RGB" }

        val matrix = fetchOpenMeteoElevationGrid(rows, cols, minLat, maxLat, minLon, maxLon)
        matrix to "Open-Meteo SRTM/Copernicus DEM"
    }

    private fun fetchOpenTopographySrtm30m(
        rows: Int,
        cols: Int,
        minLat: Double,
        maxLat: Double,
        minLon: Double,
        maxLon: Double,
    ): Array<DoubleArray> {
        val pad = 0.004
        val url = "https://portal.opentopography.org/API/globaldem".toHttpUrl().newBuilder()
            .addQueryParameter("demtype", "SRTMGL1")
            .addQueryParameter("south", (minLat - pad).toString())
            .addQueryParameter("north", (maxLat + pad).toString())
            .addQueryParameter("west", (minLon - pad).toString())
            .addQueryParameter("east", (maxLon + pad).toString())
            .addQueryParameter("outputFormat", "AAIGrid")
            .addQueryParameter("API_Key", openTopographyApiKey)
            .build()

        val request = Request.Builder().url(url).get().build()
        val bodyText = okHttpClient.newCall(request).execute().use { resp ->
            check(resp.isSuccessful) { "OpenTopography HTTP ${resp.code}" }
            resp.body?.string() ?: error("Empty AAIGrid body")
        }
        return AaiGridParser.sampleOntoGrid(bodyText, rows, cols, minLat, maxLat, minLon, maxLon)
    }

    private fun fetchTerrariumSrtmTiles(
        rows: Int,
        cols: Int,
        minLat: Double,
        maxLat: Double,
        minLon: Double,
        maxLon: Double,
    ): Array<DoubleArray> {
        var zoom = TERRARIUM_ZOOM
        var minTileX = 0
        var minTileY = 0
        var maxTileX = 0
        var maxTileY = 0
        while (zoom >= MIN_TERRARIUM_ZOOM) {
            val topLeft = latLonToTileXY(maxLat, minLon, zoom)
            val bottomRight = latLonToTileXY(minLat, maxLon, zoom)
            minTileX = topLeft.first
            minTileY = topLeft.second
            maxTileX = bottomRight.first
            maxTileY = bottomRight.second
            val count = (maxTileX - minTileX + 1) * (maxTileY - minTileY + 1)
            if (count in 1..16) break
            zoom--
        }

        val tileCount = (maxTileX - minTileX + 1) * (maxTileY - minTileY + 1)
        check(tileCount in 1..16) { "Polygon spans too many DEM tiles ($tileCount)" }

        val bitmaps = HashMap<Pair<Int, Int>, Bitmap>()
        try {
            for (tx in minTileX..maxTileX) {
                for (ty in minTileY..maxTileY) {
                    val url = "https://s3.amazonaws.com/elevation-tiles-prod/terrarium/$zoom/$tx/$ty.png"
                    val req = Request.Builder().url(url).get().build()
                    okHttpClient.newCall(req).execute().use { resp ->
                        check(resp.isSuccessful) { "Terrarium tile HTTP ${resp.code}" }
                        val bytes = resp.body?.bytes() ?: error("Empty tile")
                        val bmp = BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
                            ?: error("Failed to decode Terrarium PNG")
                        bitmaps[tx to ty] = bmp
                    }
                }
            }

            val result = Array(rows) { DoubleArray(cols) }
            for (r in 0 until rows) {
                val lat = maxLat - (r.toDouble() / (rows - 1)) * (maxLat - minLat)
                for (c in 0 until cols) {
                    val lon = minLon + (c.toDouble() / (cols - 1)) * (maxLon - minLon)
                    result[r][c] = sampleTerrariumElevation(lat, lon, zoom, bitmaps)
                }
            }
            return result
        } finally {
            bitmaps.values.forEach { it.recycle() }
        }
    }

    private fun sampleTerrariumElevation(
        lat: Double,
        lon: Double,
        zoom: Int,
        bitmaps: Map<Pair<Int, Int>, Bitmap>,
    ): Double {
        val n = 2.0.pow(zoom.toDouble())
        val exactX = (lon + 180.0) / 360.0 * n
        val latRad = lat * PI / 180.0
        val exactY = (1.0 - ln(tan(latRad) + 1.0 / cos(latRad)) / PI) / 2.0 * n

        val tileX = floor(exactX).toInt()
        val tileY = floor(exactY).toInt()
        val bmp = bitmaps[tileX to tileY] ?: error("Missing tile $tileX,$tileY")

        val px = ((exactX - tileX) * bmp.width).coerceIn(0.0, (bmp.width - 1).toDouble())
        val py = ((exactY - tileY) * bmp.height).coerceIn(0.0, (bmp.height - 1).toDouble())

        val x0 = floor(px).toInt()
        val y0 = floor(py).toInt()
        val x1 = min(x0 + 1, bmp.width - 1)
        val y1 = min(y0 + 1, bmp.height - 1)
        val fx = px - x0
        val fy = py - y0

        val z00 = decodeTerrariumPixel(bmp.getPixel(x0, y0))
        val z10 = decodeTerrariumPixel(bmp.getPixel(x1, y0))
        val z01 = decodeTerrariumPixel(bmp.getPixel(x0, y1))
        val z11 = decodeTerrariumPixel(bmp.getPixel(x1, y1))

        val top = z00 * (1.0 - fx) + z10 * fx
        val bottom = z01 * (1.0 - fx) + z11 * fx
        return top * (1.0 - fy) + bottom * fy
    }

    private fun decodeTerrariumPixel(argb: Int): Double {
        val r = (argb shr 16) and 0xFF
        val g = (argb shr 8) and 0xFF
        val b = argb and 0xFF
        return (r * 256.0 + g + b / 256.0) - 32768.0
    }

    private fun latLonToTileXY(lat: Double, lon: Double, zoom: Int): Pair<Int, Int> {
        val n = 2.0.pow(zoom.toDouble())
        val x = floor((lon + 180.0) / 360.0 * n).toInt()
        val latRad = lat * PI / 180.0
        val y = floor((1.0 - ln(tan(latRad) + 1.0 / cos(latRad)) / PI) / 2.0 * n).toInt()
        return x to y
    }

    private fun fetchOpenMeteoElevationGrid(
        rows: Int,
        cols: Int,
        minLat: Double,
        maxLat: Double,
        minLon: Double,
        maxLon: Double,
    ): Array<DoubleArray> {
        val coords = ArrayList<Pair<Double, Double>>(rows * cols)
        for (r in 0 until rows) {
            val lat = maxLat - (r.toDouble() / (rows - 1)) * (maxLat - minLat)
            for (c in 0 until cols) {
                val lon = minLon + (c.toDouble() / (cols - 1)) * (maxLon - minLon)
                coords.add(lat to lon)
            }
        }

        val elevations = DoubleArray(coords.size)
        val batchSize = 90
        var offset = 0
        while (offset < coords.size) {
            val chunk = coords.subList(offset, min(offset + batchSize, coords.size))
            val latParam = chunk.joinToString(",") { "%.5f".format(java.util.Locale.US, it.first) }
            val lonParam = chunk.joinToString(",") { "%.5f".format(java.util.Locale.US, it.second) }
            val url = "https://api.open-meteo.com/v1/elevation".toHttpUrl().newBuilder()
                .addQueryParameter("latitude", latParam)
                .addQueryParameter("longitude", lonParam)
                .build()
            val req = Request.Builder().url(url).get().build()
            val dto = okHttpClient.newCall(req).execute().use { resp ->
                check(resp.isSuccessful) { "Open-Meteo Elevation HTTP ${resp.code}" }
                val body = resp.body?.string() ?: error("Empty elevation response")
                json.decodeFromString<OpenMeteoElevationDto>(body)
            }
            for (i in chunk.indices) {
                elevations[offset + i] = dto.elevation.getOrNull(i) ?: 100.0
            }
            offset += chunk.size
        }

        return Array(rows) { r ->
            DoubleArray(cols) { c -> elevations[r * cols + c] }
        }
    }

    companion object {
        private const val TERRARIUM_ZOOM = 13
        private const val MIN_TERRARIUM_ZOOM = 10
    }
}

/**
 * Parser for Esri ASCII Raster (`AAIGrid`) returned by OpenTopography SRTMGL1 30m API.
 */
object AaiGridParser {
    fun sampleOntoGrid(
        ascii: String,
        targetRows: Int,
        targetCols: Int,
        minLat: Double,
        maxLat: Double,
        minLon: Double,
        maxLon: Double,
    ): Array<DoubleArray> {
        val tokens = ascii.trim().split(Regex("\\s+"))
        var idx = 0
        val headers = HashMap<String, Double>()
        while (idx + 1 < tokens.size && tokens[idx].first().isLetter()) {
            val key = tokens[idx].lowercase()
            val value = tokens[idx + 1].toDoubleOrNull() ?: break
            headers[key] = value
            idx += 2
        }

        val nCols = headers["ncols"]?.toInt() ?: error("Missing ncols in AAIGrid")
        val nRows = headers["nrows"]?.toInt() ?: error("Missing nrows in AAIGrid")
        val xll = headers["xllcorner"] ?: headers["xllcenter"] ?: minLon
        val yll = headers["yllcorner"] ?: headers["yllcenter"] ?: minLat
        val cellSize = headers["cellsize"] ?: 0.00027777778
        val noData = headers["nodata_value"] ?: -9999.0

        val src = Array(nRows) { DoubleArray(nCols) }
        var fallbackElev = 120.0
        for (r in 0 until nRows) {
            for (c in 0 until nCols) {
                val raw = tokens.getOrNull(idx++)?.toDoubleOrNull() ?: noData
                if (raw != noData && raw > -500.0) {
                    src[r][c] = raw
                    fallbackElev = raw
                } else {
                    src[r][c] = fallbackElev
                }
            }
        }

        val topLat = yll + nRows * cellSize
        val out = Array(targetRows) { DoubleArray(targetCols) }
        for (r in 0 until targetRows) {
            val lat = maxLat - (r.toDouble() / max(1, targetRows - 1)) * (maxLat - minLat)
            val srcRow = ((topLat - lat) / cellSize).toInt().coerceIn(0, nRows - 1)
            for (c in 0 until targetCols) {
                val lon = minLon + (c.toDouble() / max(1, targetCols - 1)) * (maxLon - minLon)
                val srcCol = ((lon - xll) / cellSize).toInt().coerceIn(0, nCols - 1)
                out[r][c] = src[srcRow][srcCol]
            }
        }
        return out
    }
}
