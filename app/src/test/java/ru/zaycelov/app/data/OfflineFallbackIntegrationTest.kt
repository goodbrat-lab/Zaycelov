package ru.zaycelov.app.data

import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import ru.zaycelov.app.data.local.DataStoreLocalCacheDataSource
import ru.zaycelov.app.data.spots.PresetSpotsCatalog
import ru.zaycelov.app.data.terrain.DemDataSource
import ru.zaycelov.app.data.terrain.TerrainRepository
import ru.zaycelov.app.data.weather.OpenMeteoApi
import ru.zaycelov.app.data.weather.OpenMeteoForecastResponseDto
import ru.zaycelov.app.data.weather.OpenMeteoHourlyDto
import ru.zaycelov.app.data.weather.WeatherRepository
import ru.zaycelov.app.domain.logic.HareBeddingProbabilityEngine
import ru.zaycelov.app.domain.model.HuntingSpot
import java.io.IOException

/**
 * Integration test verifying:
 * 1. Online weather + DEM fetch & persistence into Jetpack DataStore cache.
 * 2. Switching forecast hour (0..48h) recalculates probability WITHOUT re-fetching DEM.
 * 3. Offline fallback: when network fails hours later, cached weather & DEM are served
 *    with `isFromOfflineCache = true` and exact `staleHours` count («Данные устарели (N ч назад)»).
 */
class OfflineFallbackIntegrationTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun offlineModeAndTimeSlider_servesCachedLayerWithStaleHoursAndCachesDem() = runTest {
        var nowMillis = 1_764_280_000_000L
        var isNetworkOnline = true
        var demNetworkCalls = 0
        var weatherNetworkCalls = 0

        val fakeWeatherApi = object : OpenMeteoApi {
            override suspend fun getHourlyForecast(
                latitude: Double,
                longitude: Double,
                hourly: String,
                windSpeedUnit: String,
                pastHours: Int,
                forecastHours: Int,
                timezone: String,
            ): OpenMeteoForecastResponseDto {
                if (!isNetworkOnline) throw IOException("Simulated offline mode")
                weatherNetworkCalls++
                val hours = (0 until 49).map { h ->
                    val day = 28 + (h / 24)
                    val hr = h % 24
                    "2026-11-%02dT%02d:00".format(day, hr)
                }
                return OpenMeteoForecastResponseDto(
                    latitude = latitude,
                    longitude = longitude,
                    hourly = OpenMeteoHourlyDto(
                        time = hours,
                        temperature2m = List(49) { h -> 12.0 - (h % 8) },
                        relativeHumidity2m = List(49) { h -> if (h == 18) 92 else 55 },
                        precipitation = List(49) { h -> if (h == 18) 2.5 else 0.0 },
                        rain = List(49) { h -> if (h == 18) 2.5 else 0.0 },
                        showers = List(49) { 0.0 },
                        snowfall = List(49) { 0.0 },
                        snowDepth = List(49) { 0.0 },
                        weatherCode = List(49) { h -> if (h == 18) 63 else 1 },
                        windSpeed10m = List(49) { h -> if (h == 18) 8.5 else 3.0 },
                        windDirection10m = List(49) { 315.0 },
                    ),
                )
            }
        }

        val fakeDemSource = object : DemDataSource {
            override suspend fun fetchElevationMatrix(
                spot: HuntingSpot,
                rows: Int,
                cols: Int,
                minLat: Double,
                maxLat: Double,
                minLon: Double,
                maxLon: Double,
            ): Pair<Array<DoubleArray>, String> {
                if (!isNetworkOnline) throw IOException("Simulated offline DEM failure")
                demNetworkCalls++
                val matrix = Array(rows) { r ->
                    DoubleArray(cols) { c -> 140.0 + (r - rows / 2) * 2.5 - (c % 5) * 3.0 }
                }
                return matrix to "MockSRTM30m"
            }
        }

        val cacheFile = tempFolder.newFile("offline_test_store.json")
        val localCache = DataStoreLocalCacheDataSource(
            storageFile = cacheFile,
            scope = backgroundScope,
        )

        val weatherRepo = WeatherRepository(
            api = fakeWeatherApi,
            localCache = localCache,
            clockMillis = { nowMillis },
        )
        val terrainRepo = TerrainRepository(
            demDataSource = fakeDemSource,
            localCache = localCache,
            clockMillis = { nowMillis },
        )
        val engine = HareBeddingProbabilityEngine()
        val spot = PresetSpotsCatalog.presets.first()

        // 1. Initial online fetch
        val onlineWeather = weatherRepo.getForecastForSpot(spot).getOrThrow()
        val onlineTerrain = terrainRepo.getTerrainForSpot(spot, gridResolution = 10).getOrThrow()

        assertFalse(onlineWeather.isFromOfflineCache)
        assertEquals(0L, onlineWeather.staleHours)
        assertEquals(49, onlineWeather.snapshots.size)
        assertEquals(1, weatherNetworkCalls)
        assertEquals(1, demNetworkCalls)

        val gridHour0 = engine.evaluate(
            weather = onlineWeather.snapshots[0],
            terrain = onlineTerrain.grid,
            landCoverHint = spot.landCoverHint,
        )

        // 2. Switch forecast slider to +18h -> DEM must come from cache without network call
        val cachedTerrainForSlider = terrainRepo.getTerrainForSpot(spot, gridResolution = 10).getOrThrow()
        assertTrue(cachedTerrainForSlider.isFromCache)
        assertEquals("DEM must not be re-fetched on hour slider change", 1, demNetworkCalls)

        val gridHour18 = engine.evaluate(
            weather = onlineWeather.snapshots[18],
            terrain = cachedTerrainForSlider.grid,
            landCoverHint = spot.landCoverHint,
        )
        assertTrue(gridHour18.cells.isNotEmpty())
        assertTrue(gridHour0.explanationRu != gridHour18.explanationRu)

        // 3. Go offline 5 hours later -> repository serves cached forecast marked 5 hours stale
        isNetworkOnline = false
        nowMillis += 5 * 3_600_000L + 60_000L

        val offlineWeather = weatherRepo.getForecastForSpot(spot, forceRefresh = true).getOrThrow()
        val offlineTerrain = terrainRepo.getTerrainForSpot(spot, gridResolution = 10).getOrThrow()

        assertTrue("Expected offline cache flag to be true", offlineWeather.isFromOfflineCache)
        assertEquals(5L, offlineWeather.staleHours)
        assertTrue(offlineTerrain.isFromCache)

        val offlineProbabilityGrid = engine.evaluate(
            weather = offlineWeather.snapshots[12],
            terrain = offlineTerrain.grid,
            landCoverHint = spot.landCoverHint,
        )
        assertTrue(offlineProbabilityGrid.maxProbability in 0.04..0.97)
    }
}
