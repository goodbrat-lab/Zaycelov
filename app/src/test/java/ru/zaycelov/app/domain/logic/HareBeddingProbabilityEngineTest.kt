package ru.zaycelov.app.domain.logic

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import ru.zaycelov.app.domain.model.GeoPoint
import ru.zaycelov.app.domain.model.HeuristicWeights
import ru.zaycelov.app.domain.model.LandCoverHint
import ru.zaycelov.app.domain.model.LandCoverType
import ru.zaycelov.app.domain.model.LandformType
import ru.zaycelov.app.domain.model.PrecipitationType
import ru.zaycelov.app.domain.model.TerrainCell
import ru.zaycelov.app.domain.model.TerrainGrid
import ru.zaycelov.app.domain.model.WeatherRegime
import ru.zaycelov.app.domain.model.WeatherSnapshot

class HareBeddingProbabilityEngineTest {

    private val engine = HareBeddingProbabilityEngine()

    /**
     * Synthetic 2x2 terrain grid with four distinct geomorphological cells inside a hunting ground:
     * - (0,0) Shaded ravine / lowland (балка, TPI = -4.0 m, NNE aspect 25°)
     * - (0,1) Dry hilltop / knoll (бугор, TPI = +3.5 m, gentle slope)
     * - (1,0) Leeward SE slope (aspect 135° SE, slope 7° — sheltered from NW 315° wind)
     * - (1,1) Windward NW slope / open ridge (aspect 315° NW, slope 7° — exposed to NW 315° wind)
     */
    private fun createSyntheticTerrain(distanceToEdgeM: Double = 115.0): TerrainGrid {
        val cells = listOf(
            TerrainCell(
                row = 0,
                col = 0,
                center = GeoPoint(45.30, 41.20),
                elevationM = 135.0,
                relativeElevationM = -12.0,
                normalizedRelief = 0.10,
                slopeDegrees = 4.5,
                aspectDegrees = 25.0,
                tpiM = -4.0,
                landform = LandformType.RAVINE,
                distanceToEdgeM = distanceToEdgeM,
                insidePolygon = true,
            ),
            TerrainCell(
                row = 0,
                col = 1,
                center = GeoPoint(45.30, 41.21),
                elevationM = 168.0,
                relativeElevationM = 21.0,
                normalizedRelief = 0.92,
                slopeDegrees = 3.5,
                aspectDegrees = 180.0,
                tpiM = 3.5,
                landform = LandformType.HILLTOP,
                distanceToEdgeM = distanceToEdgeM,
                insidePolygon = true,
            ),
            TerrainCell(
                row = 1,
                col = 0,
                center = GeoPoint(45.29, 41.20),
                elevationM = 150.0,
                relativeElevationM = 3.0,
                normalizedRelief = 0.50,
                slopeDegrees = 7.0,
                aspectDegrees = 135.0, // Faces SE -> leeward when wind blows FROM NW (315°)
                tpiM = -0.3,
                landform = LandformType.SLOPE,
                distanceToEdgeM = distanceToEdgeM,
                insidePolygon = true,
            ),
            TerrainCell(
                row = 1,
                col = 1,
                center = GeoPoint(45.29, 41.21),
                elevationM = 152.0,
                relativeElevationM = 5.0,
                normalizedRelief = 0.55,
                slopeDegrees = 7.0,
                aspectDegrees = 315.0, // Faces NW -> windward when wind blows FROM NW (315°)
                tpiM = 0.4,
                landform = LandformType.SLOPE,
                distanceToEdgeM = 220.0,
                insidePolygon = true,
            ),
        )

        return TerrainGrid(
            spotId = "test_spot",
            rows = 2,
            cols = 2,
            minLat = 45.29,
            maxLat = 45.30,
            minLon = 41.20,
            maxLon = 41.21,
            cellWidthM = 100.0,
            cellHeightM = 100.0,
            minElevationM = 135.0,
            maxElevationM = 168.0,
            meanElevationM = 151.25,
            sourceName = "TestDEM",
            fetchedAtEpochMillis = 1_700_000_000_000L,
            cells = cells,
        )
    }

    @Test
    fun scenario1_dryAndWarm_prefersLowlandRavinesOverHilltops() {
        val terrain = createSyntheticTerrain()
        val dryWarmWeather = WeatherSnapshot(
            hourOffset = 2,
            isoTime = "2026-10-18T12:00",
            epochMillis = 1_700_000_000_000L,
            temperatureC = 17.5,
            humidityPercent = 45,
            precipitationMm = 0.0,
            snowfallCm = 0.0,
            snowDepthM = 0.0,
            windSpeedMs = 2.2,
            windDirectionDeg = 90.0,
            weatherCode = 0,
            precipitationType = PrecipitationType.NONE,
        )

        val result = engine.evaluate(
            weather = dryWarmWeather,
            terrain = terrain,
            landCoverHint = LandCoverHint(dominantType = LandCoverType.OLD_PLOWED, hasEdgeShelterbelt = true),
        )

        assertEquals(WeatherRegime.DRY_WARM, result.regime)
        val ravineProb = result.cellAt(0, 0)!!.probability
        val hilltopProb = result.cellAt(0, 1)!!.probability
        assertTrue(
            "In dry & warm weather, ravine/lowland ($ravineProb) must exceed dry hilltop ($hilltopProb)",
            ravineProb > hilltopProb + 0.12,
        )
    }

    @Test
    fun scenario2_rainAndDamp_lowersLowlandProbabilityAndRaisesHighGroundAndCover() {
        val terrain = createSyntheticTerrain()
        val dryWeather = WeatherSnapshot(
            hourOffset = 0,
            isoTime = "2026-11-10T11:00",
            epochMillis = 1_700_000_000_000L,
            temperatureC = 14.0,
            humidityPercent = 50,
            precipitationMm = 0.0,
            snowfallCm = 0.0,
            snowDepthM = 0.0,
            windSpeedMs = 2.5,
            windDirectionDeg = 180.0,
            weatherCode = 1,
            precipitationType = PrecipitationType.NONE,
        )
        val rainWeather = dryWeather.copy(
            temperatureC = 7.0,
            humidityPercent = 94,
            precipitationMm = 2.4,
            weatherCode = 63,
            precipitationType = PrecipitationType.RAIN,
        )

        val dryGrid = engine.evaluate(
            weather = dryWeather,
            terrain = terrain,
            landCoverHint = LandCoverHint(dominantType = LandCoverType.MIXED_AGRO_STEPPE),
        )
        val rainGrid = engine.evaluate(
            weather = rainWeather,
            terrain = terrain,
            landCoverHint = LandCoverHint(dominantType = LandCoverType.SHELTERBELT),
        )

        assertEquals(WeatherRegime.RAIN_DAMP, rainGrid.regime)

        val dryRavine = dryGrid.cellAt(0, 0)!!.probability
        val rainRavine = rainGrid.cellAt(0, 0)!!.probability
        val dryHilltop = dryGrid.cellAt(0, 1)!!.probability
        val rainHilltop = rainGrid.cellAt(0, 1)!!.probability

        assertTrue(
            "In rain, ravine probability must drop ($rainRavine < $dryRavine)",
            rainRavine < dryRavine,
        )
        assertTrue(
            "In rain, hilltop/high-ground probability must rise ($rainHilltop > $dryHilltop)",
            rainHilltop > dryHilltop,
        )
        assertTrue(
            "In rain, dry hilltop ($rainHilltop) must exceed wet ravine ($rainRavine)",
            rainHilltop > rainRavine + 0.15,
        )
    }

    @Test
    fun scenario3_strongWind_stronglyPrefersLeewardSlopeOverWindwardSlope() {
        val terrain = createSyntheticTerrain()
        val strongNwWind = WeatherSnapshot(
            hourOffset = 5,
            isoTime = "2026-11-28T13:00",
            epochMillis = 1_700_000_000_000L,
            temperatureC = 4.0,
            humidityPercent = 68,
            precipitationMm = 0.0,
            snowfallCm = 0.0,
            snowDepthM = 0.0,
            windSpeedMs = 9.5,
            windDirectionDeg = 315.0, // North-West wind -> leeward is South-East (135°)
            weatherCode = 3,
            precipitationType = PrecipitationType.NONE,
        )

        val grid = engine.evaluate(
            weather = strongNwWind,
            terrain = terrain,
            landCoverHint = LandCoverHint(dominantType = LandCoverType.OLD_PLOWED, hasEdgeShelterbelt = true),
        )

        assertEquals(WeatherRegime.STRONG_WIND, grid.regime)
        val leewardSeProb = grid.cellAt(1, 0)!!.probability
        val windwardNwProb = grid.cellAt(1, 1)!!.probability

        assertTrue(
            "Leeward SE slope ($leewardSeProb) must be much higher than windward NW slope ($windwardNwProb)",
            leewardSeProb > windwardNwProb + 0.25,
        )
        assertTrue(
            "Explanation should mention NW wind",
            grid.explanationRu.contains("СЗ"),
        )
    }

    @Test
    fun scenario4_frostAndSnow_prefersRavineAndTallWeedsShelterOverOpenPlain() {
        val plainAndDitchTerrain = TerrainGrid(
            spotId = "frost_spot",
            rows = 1,
            cols = 2,
            minLat = 45.20,
            maxLat = 45.21,
            minLon = 41.10,
            maxLon = 41.12,
            cellWidthM = 120.0,
            cellHeightM = 120.0,
            minElevationM = 110.0,
            maxElevationM = 125.0,
            meanElevationM = 117.5,
            sourceName = "TestDEM",
            fetchedAtEpochMillis = 1_700_000_000_000L,
            cells = listOf(
                TerrainCell(
                    row = 0,
                    col = 0,
                    center = GeoPoint(45.205, 41.105),
                    elevationM = 110.0,
                    relativeElevationM = -7.5,
                    normalizedRelief = 0.1,
                    slopeDegrees = 5.0,
                    aspectDegrees = 225.0,
                    tpiM = -3.2,
                    landform = LandformType.RAVINE,
                    distanceToEdgeM = 60.0,
                    insidePolygon = true,
                ),
                TerrainCell(
                    row = 0,
                    col = 1,
                    center = GeoPoint(45.205, 41.115),
                    elevationM = 125.0,
                    relativeElevationM = 7.5,
                    normalizedRelief = 0.9,
                    slopeDegrees = 0.5,
                    aspectDegrees = 45.0,
                    tpiM = 0.0,
                    landform = LandformType.PLAIN,
                    distanceToEdgeM = 280.0,
                    insidePolygon = true,
                ),
            ),
        )

        val deepFrostWeather = WeatherSnapshot(
            hourOffset = 14,
            isoTime = "2026-12-20T11:00",
            epochMillis = 1_700_000_000_000L,
            temperatureC = -11.0,
            humidityPercent = 78,
            precipitationMm = 0.4,
            snowfallCm = 0.6,
            snowDepthM = 0.14,
            windSpeedMs = 6.5,
            windDirectionDeg = 45.0, // NE cold wind -> SW (225°) ravine wall is sheltered
            weatherCode = 73,
            precipitationType = PrecipitationType.SNOW,
        )

        val shelteredResult = engine.evaluate(
            weather = deepFrostWeather,
            terrain = plainAndDitchTerrain,
            landCoverHint = LandCoverHint(dominantType = LandCoverType.TALL_WEEDS_VIRGIN, hasEdgeShelterbelt = true),
        )
        val openFeedingResult = engine.evaluate(
            weather = deepFrostWeather,
            terrain = plainAndDitchTerrain,
            landCoverHint = LandCoverHint(dominantType = LandCoverType.WINTER_CROPS, hasEdgeShelterbelt = false),
        )

        assertEquals(WeatherRegime.FROST_SNOW, shelteredResult.regime)
        val ditchWeedsProb = shelteredResult.cellAt(0, 0)!!.probability
        val exposedPlainProb = openFeedingResult.cellAt(0, 1)!!.probability

        assertTrue(
            "In frost & snow, sheltered ravine with tall weeds ($ditchWeedsProb) must far exceed open winter crops ($exposedPlainProb)",
            ditchWeedsProb > exposedPlainProb + 0.35,
        )
    }

    @Test
    fun tacticalLandCoverAndEditableWeights_oldPlowedBeatsFeedingFieldAndRespectsWeights() {
        val terrain = createSyntheticTerrain(distanceToEdgeM = 120.0)
        val mildChernotrop = WeatherSnapshot(
            hourOffset = 1,
            isoTime = "2026-11-15T10:00",
            epochMillis = 1_700_000_000_000L,
            temperatureC = 5.0,
            humidityPercent = 66,
            precipitationMm = 0.0,
            snowfallCm = 0.0,
            snowDepthM = 0.0,
            windSpeedMs = 3.0,
            windDirectionDeg = 270.0,
            weatherCode = 2,
            precipitationType = PrecipitationType.NONE,
        )

        val plowedGrid = engine.evaluate(
            weather = mildChernotrop,
            terrain = terrain,
            landCoverHint = LandCoverHint(dominantType = LandCoverType.OLD_PLOWED, hasEdgeShelterbelt = true),
        )
        val winterCropsGrid = engine.evaluate(
            weather = mildChernotrop,
            terrain = terrain,
            landCoverHint = LandCoverHint(dominantType = LandCoverType.WINTER_CROPS, hasEdgeShelterbelt = true),
        )

        assertTrue(
            "Old plowed soil 120 m from shelterbelt (${plowedGrid.meanProbability}) must beat winter crops feeding field (${winterCropsGrid.meanProbability})",
            plowedGrid.meanProbability > winterCropsGrid.meanProbability + 0.15,
        )

        val boostedPlowedGrid = engine.evaluate(
            weather = mildChernotrop,
            terrain = terrain,
            landCoverHint = LandCoverHint(dominantType = LandCoverType.OLD_PLOWED, hasEdgeShelterbelt = true),
            weights = HeuristicWeights(oldPlowedOptimalBandWeight = 2.0),
        )
        assertTrue(
            "Increasing oldPlowedOptimalBandWeight must raise cell probability",
            boostedPlowedGrid.meanProbability > plowedGrid.meanProbability,
        )
    }

    @Test
    fun wetSoilInertiaAfterNightRain_penalizesStickyPlowedAndExtractsTopHotspots() {
        val terrain = createSyntheticTerrain(distanceToEdgeM = 115.0)
        val dryMorning = WeatherSnapshot(
            hourOffset = 0,
            isoTime = "2026-11-28T10:00",
            epochMillis = 1_700_000_000_000L,
            temperatureC = 9.0,
            humidityPercent = 65,
            precipitationMm = 0.0,
            snowfallCm = 0.0,
            snowDepthM = 0.0,
            windSpeedMs = 3.0,
            windDirectionDeg = 270.0,
            weatherCode = 1,
            precipitationType = PrecipitationType.NONE,
            soilMoistureTop = 0.20,
            recentPrecip12hMm = 0.0,
        )
        val clearAfterNightDownpour = dryMorning.copy(
            soilMoistureTop = 0.44,
            recentPrecip12hMm = 9.5,
        )

        val dryPlowed = engine.evaluate(
            weather = dryMorning,
            terrain = terrain,
            landCoverHint = LandCoverHint(dominantType = LandCoverType.OLD_PLOWED, hasEdgeShelterbelt = true),
        )
        val stickyPlowed = engine.evaluate(
            weather = clearAfterNightDownpour,
            terrain = terrain,
            landCoverHint = LandCoverHint(dominantType = LandCoverType.OLD_PLOWED, hasEdgeShelterbelt = true),
        )

        assertTrue(
            "Sticky wet chernozem after 9.5 mm night rain (${stickyPlowed.meanProbability}) must score lower than dry plowed (${dryPlowed.meanProbability})",
            stickyPlowed.meanProbability < dryPlowed.meanProbability - 0.08,
        )
        assertTrue("Top hotspots list should be populated", dryPlowed.topHotspots.isNotEmpty())
        assertEquals(1, dryPlowed.topHotspots.first().rank)
    }
}
