package ru.zaycelov.app.data.weather

import ru.zaycelov.app.data.local.CachedWeatherRecord
import ru.zaycelov.app.data.local.LocalCacheDataSource
import ru.zaycelov.app.domain.model.HuntingSpot
import ru.zaycelov.app.domain.model.WeatherSnapshot

data class WeatherForecastResult(
    val spotId: String,
    val snapshots: List<WeatherSnapshot>,
    val fetchedAtEpochMillis: Long,
    val isFromOfflineCache: Boolean,
    val staleHours: Long,
)

/**
 * Offline-first repository for 48-hour weather forecasts.
 * When online, fetches fresh hourly conditions from Open-Meteo and updates local cache.
 * When offline, serves the last cached forecast tagged with staleness in hours.
 */
class WeatherRepository(
    private val api: OpenMeteoApi,
    private val localCache: LocalCacheDataSource,
    private val clockMillis: () -> Long = { System.currentTimeMillis() },
) {
    suspend fun getForecastForSpot(
        spot: HuntingSpot,
        forceRefresh: Boolean = false,
    ): Result<WeatherForecastResult> {
        val now = clockMillis()
        val cached = localCache.getWeatherCache(spot.id)

        if (!forceRefresh && cached != null && (now - cached.fetchedAtEpochMillis) < FRESH_TTL_MILLIS) {
            return Result.success(
                WeatherForecastResult(
                    spotId = spot.id,
                    snapshots = realignSnapshotsToNow(cached, now),
                    fetchedAtEpochMillis = cached.fetchedAtEpochMillis,
                    isFromOfflineCache = false,
                    staleHours = 0L,
                ),
            )
        }

        return runCatching {
            val center = spot.center
            val response = api.getHourlyForecast(
                latitude = center.lat,
                longitude = center.lon,
            )
            val snapshots = OpenMeteoMapper.mapToSnapshots(response, baseEpochMillis = now)
            check(snapshots.isNotEmpty()) { "Empty hourly forecast returned by Open-Meteo" }

            val record = CachedWeatherRecord(
                spotId = spot.id,
                fetchedAtEpochMillis = now,
                hourlySnapshots = snapshots,
            )
            localCache.saveWeatherCache(record)

            WeatherForecastResult(
                spotId = spot.id,
                snapshots = snapshots,
                fetchedAtEpochMillis = now,
                isFromOfflineCache = false,
                staleHours = 0L,
            )
        }.recoverCatching { networkError ->
            if (cached != null && cached.hourlySnapshots.isNotEmpty()) {
                val ageHours = ((now - cached.fetchedAtEpochMillis).coerceAtLeast(0L)) / MILLIS_PER_HOUR
                WeatherForecastResult(
                    spotId = spot.id,
                    snapshots = realignSnapshotsToNow(cached, now),
                    fetchedAtEpochMillis = cached.fetchedAtEpochMillis,
                    isFromOfflineCache = true,
                    staleHours = ageHours,
                )
            } else {
                throw networkError
            }
        }
    }

    /**
     * Shifts cached hourly forecast snapshots forward by the number of whole hours elapsed
     * since [CachedWeatherRecord.fetchedAtEpochMillis] so index 0 ("Now") always matches
     * the real current clock hour even when offline for 12+ hours.
     */
    private fun realignSnapshotsToNow(
        cached: CachedWeatherRecord,
        nowMillis: Long,
    ): List<WeatherSnapshot> {
        val list = cached.hourlySnapshots
        if (list.size <= 1) return list
        val elapsedHours = ((nowMillis - cached.fetchedAtEpochMillis).coerceAtLeast(0L) / MILLIS_PER_HOUR).toInt()
        if (elapsedHours <= 0) return list
        val shift = elapsedHours.coerceAtMost(list.lastIndex)
        return list.drop(shift).mapIndexed { newIdx, snap ->
            snap.copy(hourOffset = newIdx)
        }
    }

    companion object {
        const val FRESH_TTL_MILLIS = 30 * 60 * 1000L
        private const val MILLIS_PER_HOUR = 3_600_000L
    }
}
