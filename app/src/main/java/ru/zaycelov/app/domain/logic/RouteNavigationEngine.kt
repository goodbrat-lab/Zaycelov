package ru.zaycelov.app.domain.logic

import ru.zaycelov.app.domain.model.GeoPoint
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

data class RouteWaypoint(
    val id: String,
    val label: String,
    val location: GeoPoint,
    val isReached: Boolean = false,
)

data class NavigationRouteState(
    val isBuildingRoute: Boolean = false,
    val isNavigating: Boolean = false,
    val voiceEnabled: Boolean = true,
    val waypoints: List<RouteWaypoint> = emptyList(),
    val currentTargetIndex: Int = 0,
    val breadcrumbTrack: List<GeoPoint> = emptyList(),
    val distanceToNextM: Double = 0.0,
    val totalRemainingM: Double = 0.0,
    val bearingToNextDeg: Double = 0.0,
    val relativeTurnRu: String = "Прямо",
    val etaMinutes: Int = 0,
    val lastAnnouncement: String? = null,
    val announcementSeq: Int = 0,
    val spokenMilestones: Set<String> = emptySet(),
) {
    val activeWaypoint: RouteWaypoint?
        get() = waypoints.getOrNull(currentTargetIndex)

    val hasRoute: Boolean
        get() = waypoints.isNotEmpty()
}

/**
 * Pure deterministic offline hunting route planner & turn-by-turn waypoint guidance engine.
 * Works 100% offline with Haversine math, greedy nearest-neighbor hotspot loop builder,
 * breadcrumb GPS trail recording, and concise Russian voice navigation cues.
 */
object RouteNavigationEngine {

    const val ARRIVAL_RADIUS_M = 35.0
    const val BREADCRUMB_MIN_STEP_M = 12.0
    private const val HUNTING_WALK_SPEED_MPS = 0.97 // ~3.5 km/h careful hunting pace
    private const val EARTH_RADIUS_M = 6_371_000.0

    fun distanceMeters(a: GeoPoint, b: GeoPoint): Double {
        val dLat = Math.toRadians(b.lat - a.lat)
        val dLon = Math.toRadians(b.lon - a.lon)
        val lat1 = Math.toRadians(a.lat)
        val lat2 = Math.toRadians(b.lat)
        val h = sin(dLat / 2) * sin(dLat / 2) +
            cos(lat1) * cos(lat2) * sin(dLon / 2) * sin(dLon / 2)
        return 2.0 * EARTH_RADIUS_M * atan2(sqrt(h), sqrt((1.0 - h).coerceAtLeast(0.0)))
    }

    fun bearingDegrees(from: GeoPoint, to: GeoPoint): Double {
        val lat1 = Math.toRadians(from.lat)
        val lat2 = Math.toRadians(to.lat)
        val dLon = Math.toRadians(to.lon - from.lon)
        val y = sin(dLon) * cos(lat2)
        val x = cos(lat1) * sin(lat2) - sin(lat1) * cos(lat2) * cos(dLon)
        val deg = Math.toDegrees(atan2(y, x))
        return (deg + 360.0) % 360.0
    }

    fun cardinalDirectionRu(bearingDeg: Double): String {
        val norm = ((bearingDeg % 360.0) + 360.0) % 360.0
        return when {
            norm < 22.5 || norm >= 337.5 -> "на север"
            norm < 67.5 -> "на северо-восток"
            norm < 112.5 -> "на восток"
            norm < 157.5 -> "на юго-восток"
            norm < 202.5 -> "на юг"
            norm < 247.5 -> "на юго-запад"
            norm < 292.5 -> "на запад"
            else -> "на северо-запад"
        }
    }

    fun relativeTurnRu(bearingDeg: Double, headingDeg: Double?): String {
        if (headingDeg == null) return cardinalDirectionRu(bearingDeg).replaceFirstChar { it.uppercase() }
        var diff = (bearingDeg - headingDeg + 540.0) % 360.0 - 180.0
        if (diff < -180.0) diff += 360.0
        val absDiff = abs(diff)
        return when {
            absDiff <= 22.0 -> "Прямо"
            absDiff <= 65.0 -> if (diff > 0) "Правее" else "Левее"
            absDiff <= 130.0 -> if (diff > 0) "Направо" else "Налево"
            else -> "Разворот назад"
        }
    }

    fun formatDistanceRu(meters: Double): String {
        return if (meters >= 1000.0) {
            String.format("%.1f км", meters / 1000.0)
        } else {
            "${meters.roundToInt()} м"
        }
    }

    fun formatDistanceSpokenRu(meters: Double): String {
        return if (meters >= 1000.0) {
            val km = (meters / 100.0).roundToInt() / 10.0
            "$km километра"
        } else {
            val rounded = ((meters / 10.0).roundToInt() * 10).coerceAtLeast(10)
            "$rounded метров"
        }
    }

    /**
     * Builds an automatic hunting loop starting from [startPoint] through [topHotspots]
     * ordered by nearest-neighbor distance, and optionally returning to [carParking].
     */
    fun buildAutoHuntingLoop(
        startPoint: GeoPoint,
        topHotspots: List<Pair<String, GeoPoint>>,
        carParking: GeoPoint? = null,
    ): List<RouteWaypoint> {
        val remaining = topHotspots.toMutableList()
        val ordered = mutableListOf<RouteWaypoint>()
        var cursor = startPoint
        var idx = 1
        while (remaining.isNotEmpty()) {
            val nearest = remaining.minByOrNull { distanceMeters(cursor, it.second) } ?: break
            remaining.remove(nearest)
            ordered.add(
                RouteWaypoint(
                    id = "auto_wp_$idx",
                    label = nearest.first,
                    location = nearest.second,
                ),
            )
            cursor = nearest.second
            idx++
        }
        if (carParking != null) {
            ordered.add(
                RouteWaypoint(
                    id = "auto_wp_car",
                    label = "Возврат к машине",
                    location = carParking,
                ),
            )
        }
        return ordered
    }

    fun totalRouteDistanceM(waypoints: List<RouteWaypoint>, startPoint: GeoPoint? = null): Double {
        if (waypoints.isEmpty()) return 0.0
        var total = 0.0
        var prev = startPoint ?: waypoints.first().location
        for (wp in waypoints) {
            total += distanceMeters(prev, wp.location)
            prev = wp.location
        }
        return total
    }

    /**
     * Updates live navigation progress from a foreground GPS fix and optional compass heading,
     * advancing reached waypoints and emitting non-spammy Russian voice announcements.
     */
    fun updateNavigationProgress(
        state: NavigationRouteState,
        currentLocation: GeoPoint,
        headingDeg: Double?,
    ): NavigationRouteState {
        if (!state.isNavigating || state.waypoints.isEmpty()) return state

        // Append GPS breadcrumb when hunter moves >= BREADCRUMB_MIN_STEP_M
        val updatedBreadcrumbs = if (
            state.breadcrumbTrack.isEmpty() ||
            distanceMeters(state.breadcrumbTrack.last(), currentLocation) >= BREADCRUMB_MIN_STEP_M
        ) {
            (state.breadcrumbTrack + currentLocation).takeLast(1200)
        } else {
            state.breadcrumbTrack
        }

        var idx = state.currentTargetIndex.coerceIn(0, state.waypoints.lastIndex)
        var wps = state.waypoints
        val milestones = state.spokenMilestones.toMutableSet()
        var announcement: String? = null

        var target = wps[idx]
        var distToTarget = distanceMeters(currentLocation, target.location)

        // Check arrival at current waypoint
        if (distToTarget <= ARRIVAL_RADIUS_M) {
            wps = wps.mapIndexed { i, wp -> if (i == idx) wp.copy(isReached = true) else wp }
            if (idx < wps.lastIndex) {
                val reachedLabel = target.label
                idx++
                target = wps[idx]
                distToTarget = distanceMeters(currentLocation, target.location)
                val nextBearing = bearingDegrees(currentLocation, target.location)
                announcement = "Точка $reachedLabel достигнута! Следующая — ${target.label}, ${cardinalDirectionRu(nextBearing)}, ${formatDistanceSpokenRu(distToTarget)}."
            } else {
                // Final destination reached!
                announcement = "Маршрут завершён! Вы прибыли в конечную точку: ${target.label}."
                return state.copy(
                    isNavigating = false,
                    waypoints = wps,
                    currentTargetIndex = idx,
                    breadcrumbTrack = updatedBreadcrumbs,
                    distanceToNextM = 0.0,
                    totalRemainingM = 0.0,
                    etaMinutes = 0,
                    relativeTurnRu = "На месте",
                    lastAnnouncement = announcement,
                    announcementSeq = state.announcementSeq + 1,
                    spokenMilestones = milestones,
                )
            }
        } else {
            // Distance milestone voice prompts (300m and 100m)
            val key300 = "wp_${idx}_300"
            val key100 = "wp_${idx}_100"
            val turn = relativeTurnRu(bearingDegrees(currentLocation, target.location), headingDeg)
            if (distToTarget in 85.0..120.0 && milestones.add(key100)) {
                announcement = "До точки ${target.label} осталось сто метров, держитесь: $turn."
            } else if (distToTarget in 270.0..330.0 && milestones.add(key300)) {
                announcement = "До точки ${target.label} триста метров, направление: $turn."
            }
        }

        // Compute remaining total distance across remaining waypoints
        var totalRemaining = distToTarget
        for (i in idx until wps.lastIndex) {
            totalRemaining += distanceMeters(wps[i].location, wps[i + 1].location)
        }

        val bearing = bearingDegrees(currentLocation, target.location)
        val turnInstruction = relativeTurnRu(bearing, headingDeg)
        val etaMin = (totalRemaining / HUNTING_WALK_SPEED_MPS / 60.0).roundToInt().coerceAtLeast(1)

        return state.copy(
            waypoints = wps,
            currentTargetIndex = idx,
            breadcrumbTrack = updatedBreadcrumbs,
            distanceToNextM = distToTarget,
            totalRemainingM = totalRemaining,
            bearingToNextDeg = bearing,
            relativeTurnRu = turnInstruction,
            etaMinutes = etaMin,
            lastAnnouncement = announcement ?: state.lastAnnouncement,
            announcementSeq = if (announcement != null) state.announcementSeq + 1 else state.announcementSeq,
            spokenMilestones = milestones,
        )
    }

    /**
     * Serializes the planned route line, walked breadcrumb GPS trail, and numbered waypoint pins
     * into a single lightweight GeoJSON FeatureCollection for MapLibre rendering.
     */
    fun buildRouteGeoJson(state: NavigationRouteState, currentLocation: GeoPoint? = null): String {
        val features = mutableListOf<String>()

        // 1. Planned route line (starting from currentLocation when navigating)
        val linePoints = buildList {
            if (state.isNavigating && currentLocation != null && state.waypoints.isNotEmpty()) {
                add(currentLocation)
                addAll(state.waypoints.drop(state.currentTargetIndex).map { it.location })
            } else {
                addAll(state.waypoints.map { it.location })
            }
        }
        if (linePoints.size >= 2) {
            val coords = linePoints.joinToString(",") { "[${it.lon},${it.lat}]" }
            features.add(
                """{"type":"Feature","properties":{"kind":"route_planned"},"geometry":{"type":"LineString","coordinates":[$coords]}}""",
            )
        }

        // 2. Walked GPS breadcrumb track
        if (state.breadcrumbTrack.size >= 2) {
            val coords = state.breadcrumbTrack.joinToString(",") { "[${it.lon},${it.lat}]" }
            features.add(
                """{"type":"Feature","properties":{"kind":"route_breadcrumb"},"geometry":{"type":"LineString","coordinates":[$coords]}}""",
            )
        }

        // 3. Route waypoint circles
        state.waypoints.forEachIndexed { idx, wp ->
            val status = when {
                wp.isReached -> "done"
                state.isNavigating && idx == state.currentTargetIndex -> "active"
                else -> "pending"
            }
            features.add(
                """{"type":"Feature","properties":{"kind":"route_wp","status":"$status","index":${idx + 1}},"geometry":{"type":"Point","coordinates":[${wp.location.lon},${wp.location.lat}]}}""",
            )
        }

        return """{"type":"FeatureCollection","features":[${features.joinToString(",")}]}"""
    }
}
