package ru.zaycelov.app.data.terrain

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import ru.zaycelov.app.data.spots.Mpr26OfficialMapHelper
import ru.zaycelov.app.domain.model.HuntingSpot
import ru.zaycelov.app.ui.map.BaseMapStyle
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.ln
import kotlin.math.pow
import kotlin.math.tan

data class OfflinePrefetchResult(
    val downloadedTiles: Int,
    val totalTiles: Int,
)

/**
 * Prefetches raster map tiles (zooms 12–15) covering a hunting ground into the shared
 * 150 MB OkHttp disk cache used by MapLibre, enabling offline field viewing without signal.
 */
class OfflineTilePrefetcher(
    private val okHttpClient: OkHttpClient,
) {
    suspend fun prefetchSpotTiles(
        spot: HuntingSpot,
        style: BaseMapStyle,
        onProgress: (done: Int, total: Int) -> Unit = { _, _ -> },
    ): OfflinePrefetchResult = withContext(Dispatchers.IO) {
        val lats = spot.polygon.map { it.lat }
        val lons = spot.polygon.map { it.lon }
        val padLat = 0.008
        val padLon = 0.010
        val minLat = lats.min() - padLat
        val maxLat = lats.max() + padLat
        val minLon = lons.min() - padLon
        val maxLon = lons.max() + padLon

        val urls = mutableListOf<String>()
        if (Mpr26OfficialMapHelper.isInStavropolBounds(spot.center)) {
            for (z in 10..12) {
                val (x0, y0) = latLonToTile(maxLat, minLon, z)
                val (x1, y1) = latLonToTile(minLat, maxLon, z)
                for (x in x0..x1) {
                    for (y in y0..y1) {
                        urls.add("https://mpr26.ru/okhota/maps/transparent3857/Shema_ohot_ugodi_3/$z/$x/$y.png")
                        urls.add("https://mpr26.ru/okhota/maps/reproject3857/Shema_ohot_ugodi_1/$z/$x/$y.png")
                    }
                }
            }
        }
        for (z in 12..16) {
            val (x0, y0) = latLonToTile(maxLat, minLon, z)
            val (x1, y1) = latLonToTile(minLat, maxLon, z)
            val count = (x1 - x0 + 1) * (y1 - y0 + 1)
            if (urls.size + count > MAX_TILES_PER_PREFETCH) break
            for (x in x0..x1) {
                for (y in y0..y1) {
                    urls.add(buildTileUrl(style, z, x, y))
                }
            }
        }

        var done = 0
        var ok = 0
        for (url in urls) {
            runCatching {
                val req = Request.Builder().url(url).get().build()
                okHttpClient.newCall(req).execute().use { resp ->
                    if (resp.isSuccessful) {
                        resp.body?.bytes()
                        ok++
                    }
                }
            }
            done++
            onProgress(done, urls.size)
        }
        OfflinePrefetchResult(downloadedTiles = ok, totalTiles = urls.size)
    }

    private fun buildTileUrl(style: BaseMapStyle, z: Int, x: Int, y: Int): String = when (style) {
        BaseMapStyle.TOPO_HILLSHADE_RU -> "https://a.tile-cyclosm.openstreetmap.fr/cyclosm/$z/$x/$y.png"
        BaseMapStyle.OSM_STANDARD -> "https://a.tile.opentopomap.org/$z/$x/$y.png"
        BaseMapStyle.SATELLITE -> "https://server.arcgisonline.com/ArcGIS/rest/services/World_Imagery/MapServer/tile/$z/$y/$x"
        BaseMapStyle.LOCAL_OFFLINE -> "https://a.tile-cyclosm.openstreetmap.fr/cyclosm/$z/$x/$y.png"
    }

    private fun latLonToTile(lat: Double, lon: Double, zoom: Int): Pair<Int, Int> {
        val n = 2.0.pow(zoom.toDouble())
        val x = floor((lon + 180.0) / 360.0 * n).toInt()
        val latRad = lat * PI / 180.0
        val y = floor((1.0 - ln(tan(latRad) + 1.0 / cos(latRad)) / PI) / 2.0 * n).toInt()
        return x to y
    }

    companion object {
        private const val MAX_TILES_PER_PREFETCH = 320
    }
}
