package ru.zaycelov.app.data.terrain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import ru.zaycelov.app.data.spots.PresetSpotsCatalog
import ru.zaycelov.app.domain.model.LandformType

class TerrainAnalyzerTest {

    @Test
    fun computeSlopeAndAspectHorn_identifiesEastAndSouthEastDownhillSlopes() {
        // 3x3 grid rising toward West (col 0 = 120m, col 1 = 110m, col 2 = 100m) -> downhill points East (90°)
        val eastFacing = arrayOf(
            doubleArrayOf(120.0, 110.0, 100.0),
            doubleArrayOf(120.0, 110.0, 100.0),
            doubleArrayOf(120.0, 110.0, 100.0),
        )
        val (slopeDeg, aspectDeg) = TerrainAnalyzer.computeSlopeAndAspectHorn(
            elev = eastFacing,
            row = 1,
            col = 1,
            dxM = 100.0,
            dyM = 100.0,
        )
        assertTrue("Expected noticeable slope (~5.7 deg), got $slopeDeg", slopeDeg in 5.0..6.5)
        assertEquals(90.0, aspectDeg, 1.0)

        // 3x3 grid rising toward North (row 0 = 130m, row 1 = 120m, row 2 = 110m) -> downhill points South (180°)
        val southFacing = arrayOf(
            doubleArrayOf(130.0, 130.0, 130.0),
            doubleArrayOf(120.0, 120.0, 120.0),
            doubleArrayOf(110.0, 110.0, 110.0),
        )
        val (_, southAspect) = TerrainAnalyzer.computeSlopeAndAspectHorn(
            elev = southFacing,
            row = 1,
            col = 1,
            dxM = 100.0,
            dyM = 100.0,
        )
        assertEquals(180.0, southAspect, 1.0)
    }

    @Test
    fun buildTerrainGrid_classifiesRavineAndRidgeViaTpi() {
        val spot = PresetSpotsCatalog.presets.first()
        val n = 9
        // Create valley along center col = 4 and ridge along col = 1
        val matrix = Array(n) { DoubleArray(n) { c ->
            when (c) {
                1 -> 168.0
                4 -> 132.0
                else -> 150.0
            }
        } }

        val grid = TerrainAnalyzer.buildTerrainGrid(
            spot = spot,
            rawElevations = matrix,
            minLat = 45.3180,
            maxLat = 45.3420,
            minLon = 41.7280,
            maxLon = 41.7620,
            sourceName = "SyntheticSRTM",
            fetchedAtEpochMillis = 1000L,
        )

        assertEquals(LandformType.RIDGE, grid.cellAt(4, 1)!!.landform)
        assertEquals(LandformType.RAVINE, grid.cellAt(4, 4)!!.landform)
    }
}
