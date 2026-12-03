package ru.zaycelov.app.domain.logic

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import ru.zaycelov.app.data.terrain.TerrainAnalyzer
import ru.zaycelov.app.domain.model.GeoPoint
import ru.zaycelov.app.domain.model.HuntingSpot
import ru.zaycelov.app.domain.model.LandCoverHint
import ru.zaycelov.app.domain.model.LandCoverType
import ru.zaycelov.app.domain.model.RegionKrai
import java.time.ZoneId
import java.time.ZonedDateTime

class Stage1CoreFixesTest {

    @Test
    fun terrainAnalyzer_doesNotGiveFakeShelterbeltBonusOnEmptyPolygonBorder() {
        val bareSteppeSpot = HuntingSpot(
            id = "bare_steppe",
            name = "Чистое поле",
            region = RegionKrai.CUSTOM,
            descriptionRu = "Без посадок",
            isPresetOou = false,
            polygon = listOf(
                GeoPoint(45.10, 42.00),
                GeoPoint(45.10, 42.02),
                GeoPoint(45.08, 42.02),
                GeoPoint(45.08, 42.00),
            ),
            landCoverHint = LandCoverHint(
                dominantType = LandCoverType.OLD_PLOWED,
                hasEdgeShelterbelt = true,
                shelterLines = emptyList(),
            ),
        )

        val flatMatrix = Array(7) { DoubleArray(7) { 180.0 } }
        val grid = TerrainAnalyzer.buildTerrainGrid(
            spot = bareSteppeSpot,
            rawElevations = flatMatrix,
            minLat = 45.08,
            maxLat = 45.10,
            minLon = 42.00,
            maxLon = 42.02,
            sourceName = "Test",
            fetchedAtEpochMillis = 1_700_000_000_000L,
        )

        // All cells must receive neutral open-field distance (220 m), never fake 0..100 m from polygon frame
        grid.cells.forEach { cell ->
            assertEquals(TerrainAnalyzer.OPEN_FIELD_NEUTRAL_EDGE_DIST_M, cell.distanceToEdgeM, 1e-6)
        }
    }

    @Test
    fun solarLunarCalculator_computesValidStavropolSunriseSunsetTwilightAndMoon() {
        val winterDay = ZonedDateTime.of(2026, 12, 2, 10, 0, 0, 0, ZoneId.of("Europe/Moscow"))
            .toInstant().toEpochMilli()

        val info = SolarLunarCalculator.calculate(
            lat = 45.0445,
            lon = 41.9691,
            epochMillis = winterDay,
        )

        // In early December in Stavropol (UTC+3): sunrise ~07:45, sunset ~16:35, civil dusk ~17:08
        assertTrue("Unexpected sunrise: ${info.sunriseLabel}", info.sunriseLabel.startsWith("07:"))
        assertTrue("Unexpected sunset: ${info.sunsetLabel}", info.sunsetLabel.startsWith("16:"))
        assertTrue("Unexpected civil dusk: ${info.civilDuskLabel}", info.civilDuskLabel.startsWith("17:"))
        assertTrue("Moon illumination must be 0..100", info.moonIlluminationPercent in 0..100)
        assertTrue(info.minutesUntilCivilDusk != null && info.minutesUntilCivilDusk!! > 300)
    }
}
