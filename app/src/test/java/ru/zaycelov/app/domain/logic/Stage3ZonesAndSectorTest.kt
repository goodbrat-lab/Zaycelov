package ru.zaycelov.app.domain.logic

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import ru.zaycelov.app.data.spots.BoundaryFileImporter
import ru.zaycelov.app.data.spots.PrivateHuntingGroundsCatalog
import ru.zaycelov.app.domain.model.GeofenceSafetyStatus
import ru.zaycelov.app.domain.model.GeoPoint
import ru.zaycelov.app.domain.model.HuntingSpot
import ru.zaycelov.app.domain.model.HuntingZonePolygon
import ru.zaycelov.app.domain.model.LandCoverHint
import ru.zaycelov.app.domain.model.RegionKrai
import ru.zaycelov.app.domain.model.ZoneLegalStatus

class Stage3ZonesAndSectorTest {

    @Test
    fun polygonWithHoles_excludesInnerSanctuaryCutout() {
        val outer = listOf(
            GeoPoint(45.20, 41.80),
            GeoPoint(45.20, 42.10),
            GeoPoint(45.00, 42.10),
            GeoPoint(45.00, 41.80),
        )
        val innerHole = listOf(
            GeoPoint(45.12, 41.90),
            GeoPoint(45.12, 42.00),
            GeoPoint(45.08, 42.00),
            GeoPoint(45.08, 41.90),
        )
        // Inside outer, outside hole -> true
        assertTrue(GeoPoint.isPointInPolygonWithHoles(GeoPoint(45.16, 41.85), outer, listOf(innerHole)))
        // Inside inner hole -> false
        assertFalse(GeoPoint.isPointInPolygonWithHoles(GeoPoint(45.10, 41.95), outer, listOf(innerHole)))
    }

    @Test
    fun boundaryImporter_extractsGeoJsonHolesAndSimplifiesWithDouglasPeucker() {
        val geoJson = """
            {
              "type": "Feature",
              "properties": { "name": "ОДОУ с вырезом ООПТ" },
              "geometry": {
                "type": "Polygon",
                "coordinates": [
                  [[41.80, 45.00], [42.10, 45.00], [42.10, 45.20], [41.80, 45.20], [41.80, 45.00]],
                  [[41.90, 45.08], [42.00, 45.08], [42.00, 45.12], [41.90, 45.12], [41.90, 45.08]]
                ]
              }
            }
        """.trimIndent()

        val imported = BoundaryFileImporter.parseGeoJson(geoJson, "fallback")
        assertEquals(1, imported.size)
        assertEquals(1, imported.first().holes.size)
        assertEquals(4, imported.first().holes.first().size)

        // Douglas-Peucker keeps sharp L-corner while removing collinear intermediate points
        val line = listOf(
            GeoPoint(45.00, 42.00),
            GeoPoint(45.00, 42.05),
            GeoPoint(45.00, 42.10),
            GeoPoint(45.10, 42.10),
        )
        val simplified = GeoPoint.simplifyDouglasPeucker(line, toleranceMeters = 10.0)
        assertEquals(3, simplified.size)
        assertEquals(GeoPoint(45.00, 42.10), simplified[1])
    }

    @Test
    fun geofence_honorsSelectedPrivateMacroZoneWithoutFalseWarning() {
        val leased = PrivateHuntingGroundsCatalog.regionalLeasedGrounds.first() // 26:26:01
        val dummySpot = HuntingSpot(
            id = "s",
            name = "s",
            region = RegionKrai.STAVROPOL,
            descriptionRu = "",
            isPresetOou = true,
            polygon = listOf(GeoPoint(45.10, 42.00), GeoPoint(45.10, 42.02), GeoPoint(45.08, 42.02), GeoPoint(45.08, 42.00)),
            landCoverHint = LandCoverHint(),
        )
        val insideLeased = GeoPoint(45.14, 42.10)
        val alertInside = GeofenceSafetyChecker.evaluateHunterPosition(
            userLocation = insideLeased,
            activeSpot = dummySpot,
            zones = listOf(leased),
            activeMacroZone = leased,
        )
        assertEquals(GeofenceSafetyStatus.SAFE_INSIDE_SPOT, alertInside.status)
        assertFalse(alertInside.isDanger)
    }
}
