package ru.zaycelov.app.domain.model

import kotlinx.serialization.Serializable
import kotlin.math.roundToInt

/**
 * Precipitation type classified from WMO weather code, rain/snowfall rate, and temperature.
 */
@Serializable
enum class PrecipitationType {
    NONE,
    DRIZZLE,
    RAIN,
    HEAVY_RAIN,
    SLEET,
    SNOW,
}

/**
 * Single hourly weather forecast snapshot for the hunting ground center (0..48 hours ahead).
 */
@Serializable
data class WeatherSnapshot(
    val hourOffset: Int,
    val isoTime: String,
    val epochMillis: Long,
    val temperatureC: Double,
    val humidityPercent: Int,
    /** Total liquid-equivalent precipitation in mm/h. */
    val precipitationMm: Double,
    /** Snowfall rate in cm/h. */
    val snowfallCm: Double,
    /** Snow depth on ground in meters. */
    val snowDepthM: Double,
    /** Wind speed at 10 m height in m/s. */
    val windSpeedMs: Double,
    /** Meteorological wind direction at 10 m in degrees [0..360): direction FROM which wind blows. */
    val windDirectionDeg: Double,
    val weatherCode: Int,
    val precipitationType: PrecipitationType,
    /** Wind gusts at 10 m in m/s (defaults to steady wind speed for backwards compatibility). */
    val windGustsMs: Double = windSpeedMs,
    /** Top-layer (0–7 cm) volumetric soil moisture in m³/m³ (typical chernozem wet threshold >= 0.34). */
    val soilMoistureTop: Double = 0.22,
    /** Accumulated precipitation over the preceding 12 hours (mm) — detects sticky wet chernozem after rain. */
    val recentPrecip12hMm: Double = 0.0,
) {
    /**
     * Local clock hour (0..23) parsed from Open-Meteo ISO string ("YYYY-MM-DDTHH:mm").
     */
    val localHourOfDay: Int
        get() = isoTime.substringAfter('T', "12:00")
            .substringBefore(':')
            .toIntOrNull()
            ?.coerceIn(0, 23) ?: 12

    /**
     * European hare rests tightly in its daytime form (лёжка/днёвка) mainly between 07:00 and 16:59.
     * During twilight and night hours (17:00–06:59) hares leave forms to feed on winter crops/stubble.
     */
    val isDaytimeBeddingHours: Boolean
        get() = localHourOfDay in 7..16

    fun shortTimeLabel(): String {
        val datePart = isoTime.substringBefore('T', "")
        val timePart = isoTime.substringAfter('T', "00:00")
        return if (datePart.length >= 10) {
            "${datePart.substring(8, 10)}.${datePart.substring(5, 7)} $timePart"
        } else {
            timePart
        }
    }

    fun windCompassRu(): String = compassFromDegrees(
        deg = windDirectionDeg,
        labels = arrayOf("С", "СВ", "В", "ЮВ", "Ю", "ЮЗ", "З", "СЗ"),
    )

    fun windCompassEn(): String = compassFromDegrees(
        deg = windDirectionDeg,
        labels = arrayOf("N", "NE", "E", "SE", "S", "SW", "W", "NW"),
    )

    fun leewardCompassRu(): String = compassFromDegrees(
        deg = (windDirectionDeg + 180.0) % 360.0,
        labels = arrayOf("С", "СВ", "В", "ЮВ", "Ю", "ЮЗ", "З", "СЗ"),
    )

    fun leewardCompassEn(): String = compassFromDegrees(
        deg = (windDirectionDeg + 180.0) % 360.0,
        labels = arrayOf("N", "NE", "E", "SE", "S", "SW", "W", "NW"),
    )

    private fun compassFromDegrees(deg: Double, labels: Array<String>): String {
        val normalized = ((deg % 360.0) + 360.0) % 360.0
        val idx = ((normalized / 45.0).roundToInt()) % 8
        return labels[idx]
    }
}
