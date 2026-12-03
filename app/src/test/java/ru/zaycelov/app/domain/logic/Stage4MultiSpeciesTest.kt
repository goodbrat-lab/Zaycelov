package ru.zaycelov.app.domain.logic

import org.junit.Assert.assertTrue
import org.junit.Test
import ru.zaycelov.app.data.knowledge.GameSpeciesCatalog
import ru.zaycelov.app.data.knowledge.OkhotminimumLibrary
import ru.zaycelov.app.domain.model.GameCategory
import ru.zaycelov.app.domain.model.GeoPoint
import ru.zaycelov.app.domain.model.LandCoverHint
import ru.zaycelov.app.domain.model.LandformType
import ru.zaycelov.app.domain.model.PrecipitationType
import ru.zaycelov.app.domain.model.TerrainCell
import ru.zaycelov.app.domain.model.TerrainGrid
import ru.zaycelov.app.domain.model.WeatherSnapshot

class Stage4MultiSpeciesTest {

    private val engine = HareBeddingProbabilityEngine()

    @Test
    fun catalog_coversBothFurBearingAndAllBirdGroupsPlusOkhotminimumLibrary() {
        val all = GameSpeciesCatalog.allSpecies
        assertTrue(all.size >= 20)
        assertTrue(all.count { it.category == GameCategory.FUR_BEARING } >= 10)
        assertTrue(all.count { it.category == GameCategory.GAME_BIRDS } >= 10)
        assertTrue(OkhotminimumLibrary.articles.size >= 7)
    }

    @Test
    fun multiSpeciesEngine_differentiatesMountainSnowcockAndLowlandWaterfowl() {
        val cells = listOf(
            // Cell 0: low damp ravine (120 m)
            TerrainCell(
                row = 0, col = 0, center = GeoPoint(43.50, 42.00),
                elevationM = 120.0, relativeElevationM = -100.0, normalizedRelief = 0.08,
                slopeDegrees = 3.0, aspectDegrees = 20.0, tpiM = -4.0,
                landform = LandformType.RAVINE, distanceToEdgeM = 40.0, insidePolygon = true,
            ),
            // Cell 1: sunny high mountain ridge (2400 m, south aspect 180°)
            TerrainCell(
                row = 0, col = 1, center = GeoPoint(43.50, 42.01),
                elevationM = 2400.0, relativeElevationM = 500.0, normalizedRelief = 0.95,
                slopeDegrees = 18.0, aspectDegrees = 180.0, tpiM = 5.0,
                landform = LandformType.RIDGE, distanceToEdgeM = 180.0, insidePolygon = true,
            ),
            TerrainCell(
                row = 1, col = 0, center = GeoPoint(43.49, 42.00),
                elevationM = 140.0, relativeElevationM = -80.0, normalizedRelief = 0.15,
                slopeDegrees = 2.0, aspectDegrees = 90.0, tpiM = -1.5,
                landform = LandformType.LOWLAND, distanceToEdgeM = 50.0, insidePolygon = true,
            ),
            TerrainCell(
                row = 1, col = 1, center = GeoPoint(43.49, 42.01),
                elevationM = 2350.0, relativeElevationM = 450.0, normalizedRelief = 0.90,
                slopeDegrees = 16.0, aspectDegrees = 175.0, tpiM = 4.0,
                landform = LandformType.RIDGE, distanceToEdgeM = 180.0, insidePolygon = true,
            ),
        )
        val grid = TerrainGrid(
            spotId = "caucasus_test", rows = 2, cols = 2,
            minLat = 43.49, maxLat = 43.50, minLon = 42.00, maxLon = 42.01,
            cellWidthM = 200.0, cellHeightM = 200.0,
            minElevationM = 120.0, maxElevationM = 2400.0, meanElevationM = 1250.0,
            sourceName = "Test", fetchedAtEpochMillis = 1_700_000_000_000L, cells = cells,
        )
        val morningWeather = WeatherSnapshot(
            hourOffset = 0, isoTime = "2026-10-20T08:00", epochMillis = 1_700_000_000_000L,
            temperatureC = 9.0, humidityPercent = 70, precipitationMm = 0.0,
            snowfallCm = 0.0, snowDepthM = 0.0, windSpeedMs = 3.5, windDirectionDeg = 0.0,
            weatherCode = 1, precipitationType = PrecipitationType.NONE,
        )

        val mallardGrid = engine.evaluate(morningWeather, grid, LandCoverHint(), targetSpeciesId = "mallard")
        val snowcockGrid = engine.evaluate(morningWeather, grid, LandCoverHint(), targetSpeciesId = "caucasian_snowcock")

        assertTrue(
            "Mallard must prefer lowland ravine over 2400m mountain ridge",
            mallardGrid.cells[0].probability > mallardGrid.cells[1].probability + 0.15,
        )
        assertTrue(
            "Caucasian snowcock must prefer sunny 2400m ridge over 120m lowland",
            snowcockGrid.cells[1].probability > snowcockGrid.cells[0].probability + 0.15,
        )
    }
}
