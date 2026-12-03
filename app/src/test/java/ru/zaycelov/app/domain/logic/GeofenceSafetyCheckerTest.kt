package ru.zaycelov.app.domain.logic

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import ru.zaycelov.app.data.spots.Mpr26OfficialMapHelper
import ru.zaycelov.app.domain.model.GeofenceSafetyStatus
import ru.zaycelov.app.domain.model.GeoPoint
import ru.zaycelov.app.domain.model.HuntingSpot
import ru.zaycelov.app.domain.model.HuntingZonePolygon
import ru.zaycelov.app.domain.model.LandCoverHint
import ru.zaycelov.app.domain.model.LandCoverType
import ru.zaycelov.app.domain.model.LandformType
import ru.zaycelov.app.domain.model.PrecipitationType
import ru.zaycelov.app.domain.model.RegionKrai
import ru.zaycelov.app.domain.model.TerrainCell
import ru.zaycelov.app.domain.model.TerrainGrid
import ru.zaycelov.app.domain.model.WeatherSnapshot
import ru.zaycelov.app.domain.model.ZoneLegalStatus

class GeofenceSafetyCheckerTest {

    private val engine = HareBeddingProbabilityEngine()

    private val testSpot = HuntingSpot(
        id = "spot_test",
        name = "Тестовый ОДОУ",
        nameEn = "Test ODOU",
        region = RegionKrai.STAVROPOL,
        descriptionRu = "Тест",
        descriptionEn = "Test",
        isPresetOou = true,
        polygon = listOf(
            GeoPoint(45.10, 42.00),
            GeoPoint(45.10, 42.10),
            GeoPoint(45.00, 42.10),
            GeoPoint(45.00, 42.00),
        ),
        landCoverHint = LandCoverHint(
            dominantType = LandCoverType.OLD_PLOWED,
            hasEdgeShelterbelt = true,
        ),
    )

    private val sanctuaryZone = HuntingZonePolygon(
        id = "oopt_1",
        name = "Госзаказник Тестовый",
        status = ZoneLegalStatus.PROHIBITED_OOPT_ZOOR,
        polygon = listOf(
            GeoPoint(45.060, 42.040),
            GeoPoint(45.060, 42.060),
            GeoPoint(45.040, 42.060),
            GeoPoint(45.040, 42.040),
        ),
    )

    private val villageZone = HuntingZonePolygon(
        id = "res_1",
        name = "Хутор Степной",
        status = ZoneLegalStatus.RESIDENTIAL_BUFFER_200M,
        polygon = listOf(
            GeoPoint(45.020, 42.010),
            GeoPoint(45.020, 42.015),
            GeoPoint(45.015, 42.015),
            GeoPoint(45.015, 42.010),
        ),
    )

    @Test
    fun probabilityEngine_zeroesOutCellsInsideOoptAndWithin200mOfHousing() {
        val cells = listOf(
            // Cell 0: inside OOPT sanctuary -> must be 0.0
            TerrainCell(
                row = 0,
                col = 0,
                center = GeoPoint(45.050, 42.050),
                elevationM = 220.0,
                relativeElevationM = 0.0,
                normalizedRelief = 0.50,
                slopeDegrees = 3.0,
                aspectDegrees = 180.0,
                tpiM = 0.0,
                landform = LandformType.SLOPE,
                distanceToEdgeM = 110.0,
                insidePolygon = true,
            ),
            // Cell 1: ~90 m north of residential border (<200m statutory limit) -> must be 0.0
            TerrainCell(
                row = 0,
                col = 1,
                center = GeoPoint(45.0208, 42.012),
                elevationM = 220.0,
                relativeElevationM = 0.0,
                normalizedRelief = 0.50,
                slopeDegrees = 3.0,
                aspectDegrees = 180.0,
                tpiM = 0.0,
                landform = LandformType.SLOPE,
                distanceToEdgeM = 110.0,
                insidePolygon = true,
            ),
            // Cell 2: safe field far from OOPT and >1 km from housing -> positive probability
            TerrainCell(
                row = 1,
                col = 0,
                center = GeoPoint(45.085, 42.080),
                elevationM = 225.0,
                relativeElevationM = 5.0,
                normalizedRelief = 0.60,
                slopeDegrees = 5.0,
                aspectDegrees = 180.0,
                tpiM = 0.2,
                landform = LandformType.SLOPE,
                distanceToEdgeM = 110.0,
                insidePolygon = true,
            ),
            TerrainCell(
                row = 1,
                col = 1,
                center = GeoPoint(45.086, 42.082),
                elevationM = 226.0,
                relativeElevationM = 6.0,
                normalizedRelief = 0.62,
                slopeDegrees = 5.0,
                aspectDegrees = 180.0,
                tpiM = 0.2,
                landform = LandformType.SLOPE,
                distanceToEdgeM = 115.0,
                insidePolygon = true,
            ),
        )
        val grid = TerrainGrid(
            spotId = testSpot.id,
            rows = 2,
            cols = 2,
            minLat = 45.00,
            maxLat = 45.10,
            minLon = 42.00,
            maxLon = 42.10,
            cellWidthM = 250.0,
            cellHeightM = 250.0,
            minElevationM = 220.0,
            maxElevationM = 226.0,
            meanElevationM = 222.75,
            sourceName = "TestDEM",
            fetchedAtEpochMillis = 1_700_000_000_000L,
            cells = cells,
        )
        val weather = WeatherSnapshot(
            hourOffset = 2,
            isoTime = "2026-11-28T11:00",
            epochMillis = 1_700_000_000_000L,
            temperatureC = 6.0,
            humidityPercent = 65,
            precipitationMm = 0.0,
            snowfallCm = 0.0,
            snowDepthM = 0.0,
            windSpeedMs = 5.0,
            windDirectionDeg = 0.0,
            weatherCode = 1,
            precipitationType = PrecipitationType.NONE,
        )

        val evaluated = engine.evaluate(
            weather = weather,
            terrain = grid,
            landCoverHint = testSpot.landCoverHint,
            restrictedZones = listOf(sanctuaryZone, villageZone),
        )

        assertEquals(0.0, evaluated.cells[0].probability, 1e-6)
        assertTrue(evaluated.cells[0].dominantFactorRu.contains("ЗАПРЕЩЕНА"))
        assertEquals(0.0, evaluated.cells[1].probability, 1e-6)
        assertTrue(evaluated.cells[2].probability > 0.40)
    }

    @Test
    fun geofenceAlerts_insideProhibited_approachingProhibited_outsideSpot_andSafeInside() {
        val zones = listOf(sanctuaryZone, villageZone)

        // 1. Inside sanctuary
        val insideOopt = GeofenceSafetyChecker.evaluateHunterPosition(
            userLocation = GeoPoint(45.050, 42.050),
            activeSpot = testSpot,
            zones = zones,
        )
        assertEquals(GeofenceSafetyStatus.INSIDE_PROHIBITED, insideOopt.status)
        assertTrue(insideOopt.isDanger)

        // 2. ~100 m from residential zone (<200m shooting prohibition)
        val nearHousing = GeofenceSafetyChecker.evaluateHunterPosition(
            userLocation = GeoPoint(45.0209, 42.012),
            activeSpot = testSpot,
            zones = zones,
        )
        assertEquals(GeofenceSafetyStatus.INSIDE_PROHIBITED, nearHousing.status)

        // 3. ~180 m north of sanctuary border -> APPROACHING_PROHIBITED
        val approachingOopt = GeofenceSafetyChecker.evaluateHunterPosition(
            userLocation = GeoPoint(45.0616, 42.050),
            activeSpot = testSpot,
            zones = zones,
        )
        assertEquals(GeofenceSafetyStatus.APPROACHING_PROHIBITED, approachingOopt.status)
        assertTrue(approachingOopt.isDanger)

        // 4. Stepped ~450 m outside north border of selected ODOU
        val outsideSpot = GeofenceSafetyChecker.evaluateHunterPosition(
            userLocation = GeoPoint(45.104, 42.050),
            activeSpot = testSpot,
            zones = zones,
        )
        assertEquals(GeofenceSafetyStatus.OUTSIDE_PERMITTED_SPOT, outsideSpot.status)

        // 5. Safe inside permitted ODOU far from restricted zones
        val safeInside = GeofenceSafetyChecker.evaluateHunterPosition(
            userLocation = GeoPoint(45.085, 42.080),
            activeSpot = testSpot,
            zones = zones,
        )
        assertEquals(GeofenceSafetyStatus.SAFE_INSIDE_SPOT, safeInside.status)
        assertTrue(!safeInside.isDanger)
    }

    @Test
    fun mpr26Helper_reprojectsWebMercatorToYandexEllipticalAccurately() {
        // Stavropol city (45.0445 N, 41.9691 E) at zoom 12:
        // Web Mercator tile Y = 1472, pixel py ~ 184 (1472.72)
        // Yandex Elliptical Mercator tile Y ~ 1475.80 (+3.08 tiles south shift due to WGS84 eccentricity)
        val (tx, ty, pxPy) = Mpr26OfficialMapHelper.latLonToWebMercatorTileAndPixel(45.0445, 41.9691, 12)
        assertEquals(2525, tx)
        assertEquals(1472, ty)
        assertTrue(pxPy.second in 175..195)

        val latRad = 45.0445 * Math.PI / 180.0
        val yEllip = Mpr26OfficialMapHelper.latRadToYandexEllipticalTileY(latRad, 12)
        assertEquals(1475.80, yEllip, 0.12)
    }
}
