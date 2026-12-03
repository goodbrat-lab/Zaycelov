package ru.zaycelov.app.domain.logic

import java.time.Instant
import java.time.ZoneId
import java.time.ZonedDateTime
import kotlin.math.PI
import kotlin.math.acos
import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.tan

data class SolarLunarInfo(
    val civilDawnLabel: String,
    val sunriseLabel: String,
    val sunsetLabel: String,
    val civilDuskLabel: String,
    val minutesUntilCivilDusk: Int?,
    val moonIlluminationPercent: Int,
    val moonEmoji: String,
    val moonPhaseRu: String,
    val moonPhaseEn: String,
)

/**
 * Pure-Kotlin offline NOAA astronomical calculator for sunrise, sunset, legal civil twilight
 * (-6° solar depression — critical for hunting light rules), and lunar illumination/phase
 * (influences nocturnal hare feeding intensity).
 */
object SolarLunarCalculator {

    private const val SUNRISE_ZENITH_DEG = 90.833
    private const val CIVIL_TWILIGHT_ZENITH_DEG = 96.0
    private const val SYNODIC_MONTH_DAYS = 29.53058867
    // Known New Moon reference: 2000-01-06 18:14 UTC (Epoch millis)
    private const val REF_NEW_MOON_MILLIS = 947_182_440_000L

    fun calculate(
        lat: Double,
        lon: Double,
        epochMillis: Long = System.currentTimeMillis(),
        zoneId: ZoneId = ZoneId.of("Europe/Moscow"),
    ): SolarLunarInfo {
        val zdt = ZonedDateTime.ofInstant(Instant.ofEpochMilli(epochMillis), zoneId)
        val dayOfYear = zdt.dayOfYear
        val tzOffsetHours = zdt.offset.totalSeconds / 3600.0

        val dawnMin = computeSolarEventLocalMinutes(lat, lon, dayOfYear, tzOffsetHours, CIVIL_TWILIGHT_ZENITH_DEG, isRising = true)
        val sunriseMin = computeSolarEventLocalMinutes(lat, lon, dayOfYear, tzOffsetHours, SUNRISE_ZENITH_DEG, isRising = true)
        val sunsetMin = computeSolarEventLocalMinutes(lat, lon, dayOfYear, tzOffsetHours, SUNRISE_ZENITH_DEG, isRising = false)
        val duskMin = computeSolarEventLocalMinutes(lat, lon, dayOfYear, tzOffsetHours, CIVIL_TWILIGHT_ZENITH_DEG, isRising = false)

        val currentMin = zdt.hour * 60 + zdt.minute
        val minsUntilDusk = if (duskMin != null && currentMin <= duskMin) {
            duskMin - currentMin
        } else {
            null
        }

        val (illumPct, emoji, phaseRu, phaseEn) = computeMoonPhase(epochMillis)

        return SolarLunarInfo(
            civilDawnLabel = formatMinutes(dawnMin),
            sunriseLabel = formatMinutes(sunriseMin),
            sunsetLabel = formatMinutes(sunsetMin),
            civilDuskLabel = formatMinutes(duskMin),
            minutesUntilCivilDusk = minsUntilDusk,
            moonIlluminationPercent = illumPct,
            moonEmoji = emoji,
            moonPhaseRu = phaseRu,
            moonPhaseEn = phaseEn,
        )
    }

    private fun computeSolarEventLocalMinutes(
        lat: Double,
        lon: Double,
        dayOfYear: Int,
        tzOffsetHours: Double,
        zenithDeg: Double,
        isRising: Boolean,
    ): Int? {
        val lngHour = lon / 15.0
        val t = dayOfYear + ((if (isRising) 6.0 else 18.0) - lngHour) / 24.0

        val meanAnomaly = (0.9856 * t) - 3.289
        var trueLon = meanAnomaly +
            1.916 * sin(Math.toRadians(meanAnomaly)) +
            0.020 * sin(Math.toRadians(2.0 * meanAnomaly)) + 282.634
        trueLon = normalize360(trueLon)

        var ra = Math.toDegrees(kotlin.math.atan(0.91764 * tan(Math.toRadians(trueLon))))
        ra = normalize360(ra)
        val lQuadrant = floor(trueLon / 90.0) * 90.0
        val raQuadrant = floor(ra / 90.0) * 90.0
        ra = (ra + (lQuadrant - raQuadrant)) / 15.0

        val sinDec = 0.39782 * sin(Math.toRadians(trueLon))
        val cosDec = cos(asin(sinDec))

        val cosH = (cos(Math.toRadians(zenithDeg)) - sinDec * sin(Math.toRadians(lat))) /
            (cosDec * cos(Math.toRadians(lat)))
        if (cosH > 1.0 || cosH < -1.0) return null

        val hDeg = if (isRising) {
            360.0 - Math.toDegrees(acos(cosH))
        } else {
            Math.toDegrees(acos(cosH))
        }
        val hHours = hDeg / 15.0
        val localMeanTime = hHours + ra - (0.06571 * t) - 6.622
        var utcHours = localMeanTime - lngHour
        while (utcHours < 0.0) utcHours += 24.0
        while (utcHours >= 24.0) utcHours -= 24.0

        var localHours = utcHours + tzOffsetHours
        while (localHours < 0.0) localHours += 24.0
        while (localHours >= 24.0) localHours -= 24.0
        return (localHours * 60.0).roundToInt() % 1440
    }

    private fun computeMoonPhase(epochMillis: Long): Quad<Int, String, String, String> {
        val daysSinceRef = (epochMillis - REF_NEW_MOON_MILLIS) / 86_400_000.0
        val cycles = daysSinceRef / SYNODIC_MONTH_DAYS
        val phaseFrac = (cycles - floor(cycles)).let { if (it < 0.0) it + 1.0 else it }
        val illum = ((1.0 - cos(2.0 * PI * phaseFrac)) * 50.0).roundToInt().coerceIn(0, 100)

        return when {
            phaseFrac < 0.0625 || phaseFrac >= 0.9375 -> Quad(illum, "🌑", "Новолуние", "New Moon")
            phaseFrac < 0.1875 -> Quad(illum, "🌒", "Растущий серп", "Waxing Crescent")
            phaseFrac < 0.3125 -> Quad(illum, "🌓", "Первая четверть", "First Quarter")
            phaseFrac < 0.4375 -> Quad(illum, "🌔", "Растущая луна", "Waxing Gibbous")
            phaseFrac < 0.5625 -> Quad(illum, "🌕", "Полнолуние", "Full Moon")
            phaseFrac < 0.6875 -> Quad(illum, "🌖", "Убывающая луна", "Waning Gibbous")
            phaseFrac < 0.8125 -> Quad(illum, "🌗", "Последняя четверть", "Last Quarter")
            else -> Quad(illum, "🌘", "Убывающий серп", "Waning Crescent")
        }
    }

    private fun normalize360(deg: Double): Double = ((deg % 360.0) + 360.0) % 360.0

    private fun formatMinutes(totalMin: Int?): String {
        if (totalMin == null) return "--:--"
        val h = (totalMin / 60).coerceIn(0, 23)
        val m = (totalMin % 60).coerceIn(0, 59)
        return "%02d:%02d".format(h, m)
    }

    private data class Quad<A, B, C, D>(val first: A, val second: B, val third: C, val fourth: D)
}
