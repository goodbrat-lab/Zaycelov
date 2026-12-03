package ru.zaycelov.app.data.spots

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import ru.zaycelov.app.domain.model.GeoPoint
import java.io.ByteArrayOutputStream
import kotlin.math.PI
import kotlin.math.atan
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.ln
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.tan

/**
 * Overlay modes for regional hunting boundary maps, featuring direct built-in support
 * for the official Ministry of Natural Resources of Stavropol Krai map (https://mpr26.ru/okhota/maps/).
 */
enum class OfficialOverlayMode {
    /** Disabled — vector zones only. */
    NONE,

    /**
     * Official MPR26 Layer 3: «Схема зон охраны охотничьих ресурсов (ЗООР), ООПТ, ОДОУ и натаски собак»
     * (`Shema_ohot_ugodi_3`, native Web Mercator EPSG:3857, zoom 8..12).
     */
    MPR26_ZOOR_OOPT,

    /**
     * Official MPR26 Layer 1: «Схема территориального охотустройства с кодами 26:01..26:26»
     * (`Shema_ohot_ugodi_1`, reprojected on the fly from Yandex Elliptical Mercator EPSG:3395 to EPSG:3857).
     */
    MPR26_HUNTING_CODES,

    /** User-supplied regional WMS / XYZ URL from Settings. */
    CUSTOM_WMS,
}

enum class Mpr26OfficialStatus(
    val labelRu: String,
    val labelEn: String,
    val isProhibited: Boolean,
) {
    PROHIBITED_OOPT(
        labelRu = "ООПТ (госзаказник / заповедник МПР СК — охота ЗАПРЕЩЕНА)",
        labelEn = "Sanctuary / OOPT (Official MPR SK — hunting PROHIBITED)",
        isProhibited = true,
    ),
    PROHIBITED_ZOOR(
        labelRu = "ЗООР — Зона охраны охотресурсов (МПР СК — охота ЗАПРЕЩЕНА)",
        labelEn = "ZOOR Wildlife Protection Zone (MPR SK — hunting PROHIBITED)",
        isProhibited = true,
    ),
    DOG_TRAINING_ZONE(
        labelRu = "Зона нагонки и натаски охотничьих собак (МПР СК — особый режим)",
        labelEn = "Hunting Dog Training Zone (MPR SK — special permit required)",
        isProhibited = true,
    ),
    PERMITTED_ODOU(
        labelRu = "ОДОУ — Общедоступные охотугодья (по схеме МПР СК)",
        labelEn = "Public Hunting Ground ODOU (Official MPR SK)",
        isProhibited = false,
    ),
    LEASED_GROUND(
        labelRu = "Закреплённое охотхозяйство (по схеме МПР СК — нужна путёвка)",
        labelEn = "Leased Hunting Ground (MPR SK — separate permit required)",
        isProhibited = false,
    ),
    UNKNOWN(
        labelRu = "",
        labelEn = "",
        isProhibited = false,
    ),
}

object Mpr26OfficialMapHelper {

    /** WGS84 first eccentricity for Yandex Elliptical Mercator (EPSG:3395). */
    private const val WGS84_ECCENTRICITY = 0.08181919084262149

    const val MIN_ZOOM = 8
    const val MAX_ZOOM = 12

    const val URL_LAYER3_ZOOR_3857 =
        "https://mpr26.ru/okhota/maps/transparent3857/Shema_ohot_ugodi_3/{z}/{x}/{y}.png"

    const val URL_LAYER1_REPROJECTED_3857 =
        "https://mpr26.ru/okhota/maps/reproject3857/Shema_ohot_ugodi_1/{z}/{x}/{y}.png"

    fun resolveActiveTileUrl(mode: OfficialOverlayMode, customWmsUrl: String): Pair<String, Boolean> {
        return when (mode) {
            OfficialOverlayMode.NONE -> "" to false
            OfficialOverlayMode.MPR26_ZOOR_OOPT -> URL_LAYER3_ZOOR_3857 to true
            OfficialOverlayMode.MPR26_HUNTING_CODES -> URL_LAYER1_REPROJECTED_3857 to true
            OfficialOverlayMode.CUSTOM_WMS -> customWmsUrl.trim() to false
        }
    }

    /**
     * Converts normalized Web Mercator Y (`0.0` at +85.0511°, `1.0` at -85.0511°) to WGS84 latitude (radians).
     */
    fun webMercatorNormYToLatRad(yNorm: Double): Double {
        val n = PI - 2.0 * PI * yNorm
        return 2.0 * atan(exp(n)) - PI / 2.0
    }

    /**
     * Converts WGS84 latitude (radians) to continuous Yandex Elliptical Mercator (`EPSG:3395`) tile Y at [zoom].
     */
    fun latRadToYandexEllipticalTileY(latRad: Double, zoom: Int): Double {
        val eSin = WGS84_ECCENTRICITY * sin(latRad)
        val eccFactor = ((1.0 - eSin) / (1.0 + eSin)).pow(WGS84_ECCENTRICITY / 2.0)
        val psi = ln(tan(PI / 4.0 + latRad / 2.0) * eccFactor)
        val yNorm = (1.0 - psi / PI) / 2.0
        return yNorm * (1 shl zoom).toDouble()
    }

    /**
     * Converts WGS84 `(lat, lon)` to Web Mercator (`EPSG:3857`) tile `(tileX, tileY)` and pixel `(px, py)` in `0..255`.
     */
    fun latLonToWebMercatorTileAndPixel(
        lat: Double,
        lon: Double,
        zoom: Int,
    ): Triple<Int, Int, Pair<Int, Int>> {
        val scale = (1 shl zoom).toDouble()
        val xContinuous = ((lon + 180.0) / 360.0 * scale).coerceIn(0.0, scale - 1e-9)
        val latRad = lat.coerceIn(-85.05, 85.05) * PI / 180.0
        val yContinuous = ((1.0 - ln(tan(latRad) + 1.0 / cos(latRad)) / PI) / 2.0 * scale)
            .coerceIn(0.0, scale - 1e-9)

        val tileX = floor(xContinuous).toInt()
        val tileY = floor(yContinuous).toInt()
        val px = ((xContinuous - tileX) * 256.0).toInt().coerceIn(0, 255)
        val py = ((yContinuous - tileY) * 256.0).toInt().coerceIn(0, 255)
        return Triple(tileX, tileY, px to py)
    }

    fun isInStavropolBounds(point: GeoPoint): Boolean =
        point.lat in 43.75..46.35 && point.lon in 40.75..45.85
}

/**
 * OkHttp interceptor that:
 * 1. Transparently reprojects legacy Yandex `EPSG:3395` tiles (`Shema_ohot_ugodi_1`) into Web Mercator `EPSG:3857`.
 * 2. Strips opaque white/gray paper background from `mpr26.ru` JPEG tiles into crisp transparent PNG overlays
 *    so official hunting boundaries and `26:XX:YY` codes project cleanly onto ANY basemap (Satellite, Topo HD, OSM, Garmin .img).
 */
class Mpr26TileInterceptor : Interceptor {

    private val reprojectRegex = Regex("""/okhota/maps/reproject3857/([A-Za-z0-9_]+)/(\d+)/(\d+)/(\d+)\.(?:jpg|png)""")
    private val transparentRegex = Regex("""/okhota/maps/transparent3857/([A-Za-z0-9_]+)/(\d+)/(\d+)/(\d+)\.(?:jpg|png)""")
    private val paint = Paint(Paint.FILTER_BITMAP_FLAG)

    override fun intercept(chain: Interceptor.Chain): Response {
        val request = chain.request()
        val url = request.url
        if (url.host != "mpr26.ru") return chain.proceed(request)

        val transMatch = transparentRegex.find(url.encodedPath)
        if (transMatch != null) {
            val layerDir = transMatch.groupValues[1]
            val z = transMatch.groupValues[2].toIntOrNull() ?: return chain.proceed(request)
            val x = transMatch.groupValues[3].toIntOrNull() ?: return chain.proceed(request)
            val y = transMatch.groupValues[4].toIntOrNull() ?: return chain.proceed(request)
            return serveTransparent3857Tile(chain, request, layerDir, z, x, y)
        }

        val match = reprojectRegex.find(url.encodedPath) ?: return chain.proceed(request)
        val layerDir = match.groupValues[1]
        val z = match.groupValues[2].toIntOrNull() ?: return chain.proceed(request)
        val x = match.groupValues[3].toIntOrNull() ?: return chain.proceed(request)
        val y3857 = match.groupValues[4].toIntOrNull() ?: return chain.proceed(request)

        val scale = (1 shl z).toDouble()
        val latTop = Mpr26OfficialMapHelper.webMercatorNormYToLatRad(y3857 / scale)
        val latBot = Mpr26OfficialMapHelper.webMercatorNormYToLatRad((y3857 + 1) / scale)

        val yEllipTop = Mpr26OfficialMapHelper.latRadToYandexEllipticalTileY(latTop, z)
        val yEllipBot = Mpr26OfficialMapHelper.latRadToYandexEllipticalTileY(latBot, z)

        val minTileY = floor(yEllipTop).toInt()
        val maxTileY = floor(yEllipBot - 1e-6).toInt()
        val spanEllip = (yEllipBot - yEllipTop).coerceAtLeast(1e-6)

        val outBitmap = Bitmap.createBitmap(256, 256, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(outBitmap)
        var anyLoaded = false

        try {
            for (ty in minTileY..maxTileY) {
                val srcUrl = "https://mpr26.ru/okhota/maps/$layerDir/$z/tile-$x-$ty.jpg"
                val srcReq = request.newBuilder().url(srcUrl).build()
                val bytes = runCatching {
                    chain.proceed(srcReq).use { resp ->
                        if (resp.isSuccessful) resp.body?.bytes() else null
                    }
                }.getOrNull() ?: continue

                val srcBmp = BitmapFactory.decodeByteArray(bytes, 0, bytes.size) ?: continue
                anyLoaded = true
                try {
                    val clipStart = maxOf(yEllipTop, ty.toDouble())
                    val clipEnd = minOf(yEllipBot, (ty + 1).toDouble())
                    if (clipEnd > clipStart) {
                        val srcTopPx = ((clipStart - ty) * srcBmp.height).toInt().coerceIn(0, srcBmp.height)
                        val srcBotPx = ((clipEnd - ty) * srcBmp.height).toInt().coerceIn(srcTopPx, srcBmp.height)
                        val dstTopPx = (((clipStart - yEllipTop) / spanEllip) * 256.0).toFloat()
                        val dstBotPx = (((clipEnd - yEllipTop) / spanEllip) * 256.0).toFloat()
                        canvas.drawBitmap(
                            srcBmp,
                            Rect(0, srcTopPx, srcBmp.width, srcBotPx),
                            RectF(0f, dstTopPx, 256f, dstBotPx),
                            paint,
                        )
                    }
                } finally {
                    srcBmp.recycle()
                }
            }

            if (!anyLoaded) {
                return notFoundPng(request)
            }

            applyCartographicTransparency(outBitmap)
            return encodePngResponse(request, outBitmap)
        } finally {
            outBitmap.recycle()
        }
    }

    private fun serveTransparent3857Tile(
        chain: Interceptor.Chain,
        request: Request,
        layerDir: String,
        z: Int,
        x: Int,
        y: Int,
    ): Response {
        val srcUrl = "https://mpr26.ru/okhota/maps/$layerDir/$z/tile-$x-$y.jpg"
        val srcReq = request.newBuilder().url(srcUrl).build()
        val bytes = runCatching {
            chain.proceed(srcReq).use { resp ->
                if (resp.isSuccessful) resp.body?.bytes() else null
            }
        }.getOrNull() ?: return notFoundPng(request)

        val decoded = BitmapFactory.decodeByteArray(bytes, 0, bytes.size) ?: return notFoundPng(request)
        val mutable = decoded.copy(Bitmap.Config.ARGB_8888, true)
        decoded.recycle()
        return try {
            applyCartographicTransparency(mutable)
            encodePngResponse(request, mutable)
        } finally {
            mutable.recycle()
        }
    }

    private fun encodePngResponse(request: Request, bitmap: Bitmap): Response {
        val bos = ByteArrayOutputStream(28_672)
        bitmap.compress(Bitmap.CompressFormat.PNG, 100, bos)
        return Response.Builder()
            .request(request)
            .protocol(okhttp3.Protocol.HTTP_1_1)
            .code(200)
            .message("OK")
            .header("Cache-Control", "public, max-age=604800")
            .body(bos.toByteArray().toResponseBody("image/png".toMediaType()))
            .build()
    }

    private fun notFoundPng(request: Request): Response = Response.Builder()
        .request(request)
        .protocol(okhttp3.Protocol.HTTP_1_1)
        .code(404)
        .message("Tile outside coverage")
        .body(ByteArray(0).toResponseBody("image/png".toMediaType()))
        .build()

    companion object {
        /**
         * Pure pixel-level chroma-key filter turning neutral white/gray paper background of `mpr26.ru`
         * JPEG tiles into transparent pixels while preserving colored hunting zones, borders & code labels.
         */
        internal fun computeOverlayAlphaForRgb(r: Int, g: Int, b: Int): Int {
            val maxC = maxOf(r, g, b)
            val minC = minOf(r, g, b)
            val chroma = maxC - minC
            val luma = (r * 299 + g * 587 + b * 114) / 1000

            return when {
                // Pure white / neutral light-gray paper outside zones -> 100% transparent!
                luma >= 224 && chroma <= 18 -> 0
                // Soft neutral paper transition -> faint transparent
                luma >= 205 && chroma <= 14 -> 28
                // Crisp dark borders & `26:XX:YY` text labels -> high visibility
                luma <= 115 -> 242
                // Vivid saturated borders & OOPT/ZOOR hatch marks
                chroma >= 55 -> 215
                // Pastel zone fills (pink ODOU, beige leased) -> clean translucent wash preserving roads/satellite!
                else -> 148
            }
        }

        private fun applyCartographicTransparency(bitmap: Bitmap) {
            val w = bitmap.width
            val h = bitmap.height
            val pixels = IntArray(w * h)
            bitmap.getPixels(pixels, 0, w, 0, 0, w, h)
            for (i in pixels.indices) {
                val c = pixels[i]
                val aOrig = Color.alpha(c)
                if (aOrig == 0) continue
                val r = Color.red(c)
                val g = Color.green(c)
                val b = Color.blue(c)
                val newAlpha = computeOverlayAlphaForRgb(r, g, b)
                pixels[i] = Color.argb(newAlpha, r, g, b)
            }
            bitmap.setPixels(pixels, 0, w, 0, 0, w, h)
        }
    }
}

/**
 * Samples the official Stavropol Krai Ministry of Natural Resources zoom-12 scheme (`Shema_ohot_ugodi_3`)
 * at a hunter's GPS coordinate or tapped map point to identify OOPT, ZOOR (wildlife protection zones),
 * dog-training zones, ODOU, and leased hunting grounds.
 */
class Mpr26RasterZoneSampler(
    private val okHttpClient: OkHttpClient,
) {
    suspend fun samplePoint(point: GeoPoint): Mpr26OfficialStatus = withContext(Dispatchers.IO) {
        if (!Mpr26OfficialMapHelper.isInStavropolBounds(point)) {
            return@withContext Mpr26OfficialStatus.UNKNOWN
        }
        val (tx, ty, pxPy) = Mpr26OfficialMapHelper.latLonToWebMercatorTileAndPixel(
            lat = point.lat,
            lon = point.lon,
            zoom = Mpr26OfficialMapHelper.MAX_ZOOM,
        )
        val url = "https://mpr26.ru/okhota/maps/Shema_ohot_ugodi_3/${Mpr26OfficialMapHelper.MAX_ZOOM}/tile-$tx-$ty.jpg"
        val bytes = runCatching {
            val req = Request.Builder().url(url).get().build()
            okHttpClient.newCall(req).execute().use { resp ->
                if (resp.isSuccessful) resp.body?.bytes() else null
            }
        }.getOrNull() ?: return@withContext Mpr26OfficialStatus.UNKNOWN

        val bmp = BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
            ?: return@withContext Mpr26OfficialStatus.UNKNOWN

        try {
            classifyPixelNeighborhood(bmp, pxPy.first, pxPy.second)
        } finally {
            bmp.recycle()
        }
    }

    private fun classifyPixelNeighborhood(bmp: Bitmap, cx: Int, cy: Int): Mpr26OfficialStatus {
        val x0 = (cx - 4).coerceAtLeast(0)
        val x1 = (cx + 4).coerceAtMost(bmp.width - 1)
        val y0 = (cy - 4).coerceAtLeast(0)
        val y1 = (cy + 4).coerceAtMost(bmp.height - 1)

        var ooptRedCount = 0
        var zoorHatchCount = 0
        var dogGridGreenCount = 0
        var odouPinkCount = 0
        var leasedBeigeCount = 0

        for (y in y0..y1) {
            for (x in x0..x1) {
                val c = bmp.getPixel(x, y)
                val r = Color.red(c)
                val g = Color.green(c)
                val b = Color.blue(c)

                when {
                    // Pure crimson red of OOPT sanctuaries (measured R=242, G=0, B=0)
                    r >= 200 && g <= 45 && b <= 45 -> ooptRedCount++
                    // Dark navy/indigo diagonal hatch of ZOOR (measured R=66..71, G=0, B=85..99 or violet R=160..175, G=70..85, B=155..185)
                    (g <= 38 && b >= 75 && r <= 115 && b > r) ||
                        (r in 140..195 && g in 55..95 && b >= 145 && b > g + 55) -> zoorHatchCount++
                    // Green grid lines of Dog Training Zones (measured R=87, G=141, B=29)
                    g >= 115 && r <= 110 && b <= 60 && g > r + 20 -> dogGridGreenCount++
                    // Coral pink of ODOU public hunting grounds (measured R=254, G=108, B=121)
                    r >= 225 && g in 88..145 && b in 100..158 -> odouPinkCount++
                    // Light beige/cream of Leased Hunting Grounds
                    r >= 220 && g >= 205 && b in 170..248 && (r - b <= 65) -> leasedBeigeCount++
                }
            }
        }

        return when {
            ooptRedCount >= 12 -> Mpr26OfficialStatus.PROHIBITED_OOPT
            zoorHatchCount >= 3 && (odouPinkCount + leasedBeigeCount >= 8) -> Mpr26OfficialStatus.PROHIBITED_ZOOR
            dogGridGreenCount >= 5 && (odouPinkCount + leasedBeigeCount >= 8) -> Mpr26OfficialStatus.DOG_TRAINING_ZONE
            odouPinkCount >= 24 -> Mpr26OfficialStatus.PERMITTED_ODOU
            leasedBeigeCount >= 28 -> Mpr26OfficialStatus.LEASED_GROUND
            else -> Mpr26OfficialStatus.UNKNOWN
        }
    }
}
