package ru.zaycelov.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import ru.zaycelov.app.domain.logic.NavigationRouteState
import ru.zaycelov.app.domain.logic.RouteNavigationEngine
import ru.zaycelov.app.domain.logic.RouteWaypoint
import ru.zaycelov.app.domain.model.GeoPoint

class Stage9RouteNavigationTest {

    @Test
    fun autoHuntingLoopOrdersNearestHotspotsAndReturnsToCar() {
        val start = GeoPoint(45.0500, 41.9500)
        val farSpot = "Точка дальняя" to GeoPoint(45.0700, 41.9700)
        val nearSpot = "Точка ближняя" to GeoPoint(45.0520, 41.9510)
        val car = GeoPoint(45.0490, 41.9490)

        val loop = RouteNavigationEngine.buildAutoHuntingLoop(
            startPoint = start,
            topHotspots = listOf(farSpot, nearSpot),
            carParking = car,
        )

        assertEquals(3, loop.size)
        assertEquals("Точка ближняя", loop[0].label)
        assertEquals("Точка дальняя", loop[1].label)
        assertEquals("Возврат к машине", loop[2].label)
    }

    @Test
    fun liveNavigationAdvancesWaypointsRecordsBreadcrumbsAndSpeaksAnnouncements() {
        val wp1 = RouteWaypoint("wp1", "Точка 1", GeoPoint(45.0510, 41.9500))
        val wp2 = RouteWaypoint("wp2", "Машина", GeoPoint(45.0550, 41.9500))

        var state = NavigationRouteState(
            isNavigating = true,
            waypoints = listOf(wp1, wp2),
            currentTargetIndex = 0,
        )

        // 1. Approach ~100m away from wp1 -> triggers 100m Russian voice prompt
        val at100m = GeoPoint(45.0501, 41.9500)
        state = RouteNavigationEngine.updateNavigationProgress(state, at100m, headingDeg = 0.0)
        assertTrue(state.isNavigating)
        assertEquals(0, state.currentTargetIndex)
        assertEquals("Прямо", state.relativeTurnRu)
        assertNotNull(state.lastAnnouncement)
        assertTrue(state.lastAnnouncement!!.contains("сто метров"))

        // 2. Arrive within 35m of wp1 -> advances to wp2 and speaks arrival!
        val atWp1 = GeoPoint(45.0510, 41.9501)
        state = RouteNavigationEngine.updateNavigationProgress(state, atWp1, headingDeg = 0.0)
        assertTrue(state.isNavigating)
        assertEquals(1, state.currentTargetIndex)
        assertTrue(state.waypoints[0].isReached)
        assertTrue(state.lastAnnouncement!!.contains("достигнута"))
        assertTrue(state.breadcrumbTrack.size >= 2)

        // 3. Arrive at final wp2 -> completes navigation!
        val atWp2 = GeoPoint(45.0550, 41.9500)
        state = RouteNavigationEngine.updateNavigationProgress(state, atWp2, headingDeg = 0.0)
        assertFalse(state.isNavigating)
        assertTrue(state.waypoints[1].isReached)
        assertTrue(state.lastAnnouncement!!.contains("Маршрут завершён"))

        // 4. GeoJSON serialization includes breadcrumb track and waypoint markers
        val geoJson = RouteNavigationEngine.buildRouteGeoJson(state, atWp2)
        assertTrue(geoJson.contains("route_breadcrumb"))
        assertTrue(geoJson.contains("route_wp"))
    }
}
