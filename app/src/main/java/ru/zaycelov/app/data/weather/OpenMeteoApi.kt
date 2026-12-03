package ru.zaycelov.app.data.weather

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import retrofit2.http.GET
import retrofit2.http.Query
import ru.zaycelov.app.domain.model.PrecipitationType
import ru.zaycelov.app.domain.model.WeatherSnapshot
import java.time.LocalDateTime
import java.time.ZoneId

/**
 * Retrofit service for the free, keyless Open-Meteo Forecast API.
 * Requests 12 past hours (for antecedent wet-soil inertia) + 48 hours ahead (49 forecast points: 0..48h).
 */
interface OpenMeteoApi {

    @GET("v1/forecast")
    suspend fun getHourlyForecast(
        @Query("latitude") latitude: Double,
        @Query("longitude") longitude: Double,
        @Query("hourly") hourly: String = DEFAULT_HOURLY_FIELDS,
        @Query("wind_speed_unit") windSpeedUnit: String = "ms",
        @Query("past_hours") pastHours: Int = PAST_HOURS_HISTORY,
        @Query("forecast_hours") forecastHours: Int = 49,
        @Query("timezone") timezone: String = "Europe/Moscow",
    ): OpenMeteoForecastResponseDto

    companion object {
        const val BASE_URL = "https://api.open-meteo.com/"
        const val PAST_HOURS_HISTORY = 12
        const val DEFAULT_HOURLY_FIELDS =
            "temperature_2m,relative_humidity_2m,precipitation,rain,showers,snowfall,snow_depth,weather_code,wind_speed_10m,wind_gusts_10m,wind_direction_10m,soil_moisture_0_to_7cm"
    }
}

@Serializable
data class OpenMeteoForecastResponseDto(
    val latitude: Double = 0.0,
    val longitude: Double = 0.0,
    val hourly: OpenMeteoHourlyDto? = null,
)

@Serializable
data class OpenMeteoHourlyDto(
    val time: List<String> = emptyList(),
    @SerialName("temperature_2m")
    val temperature2m: List<Double?> = emptyList(),
    @SerialName("relative_humidity_2m")
    val relativeHumidity2m: List<Int?> = emptyList(),
    val precipitation: List<Double?> = emptyList(),
    val rain: List<Double?> = emptyList(),
    val showers: List<Double?> = emptyList(),
    val snowfall: List<Double?> = emptyList(),
    @SerialName("snow_depth")
    val snowDepth: List<Double?> = emptyList(),
    @SerialName("weather_code")
    val weatherCode: List<Int?> = emptyList(),
    @SerialName("wind_speed_10m")
    val windSpeed10m: List<Double?> = emptyList(),
    @SerialName("wind_gusts_10m")
    val windGusts10m: List<Double?> = emptyList(),
    @SerialName("wind_direction_10m")
    val windDirection10m: List<Double?> = emptyList(),
    @SerialName("soil_moisture_0_to_7cm")
    val soilMoistureTop: List<Double?> = emptyList(),
)

object OpenMeteoMapper {

    fun mapToSnapshots(
        dto: OpenMeteoForecastResponseDto,
        baseEpochMillis: Long,
    ): List<WeatherSnapshot> {
        val hourly = dto.hourly ?: return emptyList()
        val total = hourly.time.size
        if (total == 0) return emptyList()

        // If response includes 12 past hours (total > 49), slice forecast starting at offset
        val startOffset = if (total > 49) (total - 49).coerceAtMost(OpenMeteoApi.PAST_HOURS_HISTORY) else 0
        val forecastCount = (total - startOffset).coerceAtMost(49)

        return (0 until forecastCount).map { forecastIdx ->
            val rawIdx = startOffset + forecastIdx
            val temp = hourly.temperature2m.getOrNull(rawIdx) ?: 8.0
            val humidity = (hourly.relativeHumidity2m.getOrNull(rawIdx) ?: 65).coerceIn(0, 100)
            val precip = (hourly.precipitation.getOrNull(rawIdx) ?: 0.0).coerceAtLeast(0.0)
            val rainMm = (hourly.rain.getOrNull(rawIdx) ?: 0.0) + (hourly.showers.getOrNull(rawIdx) ?: 0.0)
            val snowCm = (hourly.snowfall.getOrNull(rawIdx) ?: 0.0).coerceAtLeast(0.0)
            val snowDepth = (hourly.snowDepth.getOrNull(rawIdx) ?: 0.0).coerceAtLeast(0.0)
            val wmo = hourly.weatherCode.getOrNull(rawIdx) ?: 0
            val windMs = (hourly.windSpeed10m.getOrNull(rawIdx) ?: 2.5).coerceAtLeast(0.0)
            val gustsMs = (hourly.windGusts10m.getOrNull(rawIdx) ?: windMs).coerceAtLeast(windMs)
            val windDir = ((hourly.windDirection10m.getOrNull(rawIdx) ?: 0.0) % 360.0 + 360.0) % 360.0
            val soilMoisture = (hourly.soilMoistureTop.getOrNull(rawIdx) ?: 0.22).coerceIn(0.0, 0.7)

            // Sum precipitation over preceding 12 hours to detect sticky wet chernozem after rain
            var recent12h = 0.0
            val windowStart = (rawIdx - 12).coerceAtLeast(0)
            for (k in windowStart until rawIdx) {
                recent12h += (hourly.precipitation.getOrNull(k) ?: 0.0).coerceAtLeast(0.0)
            }

            val iso = hourly.time[rawIdx]
            val parsedEpoch = runCatching {
                LocalDateTime.parse(iso).atZone(ZoneId.of("Europe/Moscow")).toInstant().toEpochMilli()
            }.getOrElse { baseEpochMillis + forecastIdx * 3_600_000L }

            WeatherSnapshot(
                hourOffset = forecastIdx,
                isoTime = iso,
                epochMillis = parsedEpoch,
                temperatureC = temp,
                humidityPercent = humidity,
                precipitationMm = precip,
                snowfallCm = snowCm,
                snowDepthM = snowDepth,
                windSpeedMs = windMs,
                windDirectionDeg = windDir,
                weatherCode = wmo,
                precipitationType = classifyPrecipitation(
                    wmoCode = wmo,
                    tempC = temp,
                    precipMm = precip,
                    rainMm = rainMm,
                    snowCm = snowCm,
                ),
                windGustsMs = gustsMs,
                soilMoistureTop = soilMoisture,
                recentPrecip12hMm = recent12h,
            )
        }
    }

    fun classifyPrecipitation(
        wmoCode: Int,
        tempC: Double,
        precipMm: Double,
        rainMm: Double,
        snowCm: Double,
    ): PrecipitationType {
        if (snowCm >= 0.08 || wmoCode in 71..77 || wmoCode in 85..86) {
            return if (rainMm >= 0.2 || tempC > 1.2) PrecipitationType.SLEET else PrecipitationType.SNOW
        }
        if (wmoCode in 66..67) return PrecipitationType.SLEET
        if (precipMm >= 3.5 || wmoCode in listOf(65, 82, 95, 96, 99)) {
            return PrecipitationType.HEAVY_RAIN
        }
        if (precipMm >= 0.3 || rainMm >= 0.25 || wmoCode in listOf(61, 63, 80, 81)) {
            return if (tempC <= 0.0) PrecipitationType.SLEET else PrecipitationType.RAIN
        }
        if (precipMm >= 0.08 || wmoCode in 51..57) {
            return PrecipitationType.DRIZZLE
        }
        return PrecipitationType.NONE
    }
}
