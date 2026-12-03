package ru.zaycelov.app.domain.logic

import ru.zaycelov.app.domain.model.GeofenceSafetyAlert
import ru.zaycelov.app.domain.model.GeofenceSafetyStatus
import ru.zaycelov.app.domain.model.GeoPoint
import ru.zaycelov.app.domain.model.HuntingSpot
import ru.zaycelov.app.domain.model.HuntingZonePolygon
import ru.zaycelov.app.domain.model.ZoneLegalStatus
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Evaluates legal hunting boundary rules and prohibited-zone geofence alerts:
 * - Zeroes out probability inside OOPT / sanctuaries / military zones and within 200 m of residential buildings
 *   (Clause 72.1 of Russian Hunting Rules, Ministry of Natural Resources Order No. 477).
 * - Alerts the hunter when entering or approaching a prohibited zone or stepping outside their selected ground.
 */
object GeofenceSafetyChecker {

    /** Statutory minimum shooting distance from residential buildings in Russia (meters). */
    const val RESIDENTIAL_SAFETY_BUFFER_M = 200.0

    /** Early-warning buffer before crossing into a sanctuary/OOPT or residential safety zone (meters). */
    const val WARNING_APPROACH_BUFFER_M = 280.0

    /** Maximum distance from selected spot boundary within which "stepped outside spot" warning triggers. */
    private const val ACTIVE_FIELD_PROXIMITY_M = 5_000.0

    /**
     * Returns the prohibiting [HuntingZonePolygon] if [point] is legally off-limits for hunting/shooting,
     * or `null` if hunting is allowed at [point].
     */
    fun findProhibitingZone(
        point: GeoPoint,
        zones: List<HuntingZonePolygon>,
    ): HuntingZonePolygon? {
        for (zone in zones) {
            if (zone.polygon.size < 3) continue
            when (zone.status) {
                ZoneLegalStatus.PROHIBITED_OOPT_ZOOR -> {
                    if (GeoPoint.isPointInPolygonWithHoles(point, zone.polygon, zone.holes)) {
                        return zone
                    }
                }
                ZoneLegalStatus.RESIDENTIAL_BUFFER_200M -> {
                    if (GeoPoint.isPointInPolygonWithHoles(point, zone.polygon, zone.holes)) {
                        return zone
                    }
                    val edgeDist = GeoPoint.distanceToPolylineMeters(point, zone.polygon, closed = true)
                    if (edgeDist < RESIDENTIAL_SAFETY_BUFFER_M) {
                        return zone
                    }
                }
                else -> Unit
            }
        }
        return null
    }

    /**
     * Evaluates the hunter's live GPS coordinate against all prohibited zones, leased grounds,
     * and the currently selected permitted hunting ground.
     */
    fun evaluateHunterPosition(
        userLocation: GeoPoint,
        activeSpot: HuntingSpot,
        zones: List<HuntingZonePolygon>,
        activeMacroZone: HuntingZonePolygon? = null,
    ): GeofenceSafetyAlert {
        // 1. Check strict prohibited zones (OOPT, ZOOR, military, 200m residential buffer)
        var closestWarningZone: HuntingZonePolygon? = null
        var closestWarningDist = Double.MAX_VALUE

        for (zone in zones) {
            if (zone.polygon.size < 3) continue
            when (zone.status) {
                ZoneLegalStatus.PROHIBITED_OOPT_ZOOR -> {
                    if (GeoPoint.isPointInPolygonWithHoles(userLocation, zone.polygon, zone.holes)) {
                        return GeofenceSafetyAlert(
                            status = GeofenceSafetyStatus.INSIDE_PROHIBITED,
                            zoneName = zone.name,
                            distanceMeters = 0.0,
                            messageRu = "СТОП! ОХОТА ЗАПРЕЩЕНА: вы находитесь внутри «${zone.name}»!",
                            messageEn = "STOP! HUNTING PROHIBITED: inside “${zone.name}”!",
                        )
                    }
                    val dist = GeoPoint.distanceToPolylineMeters(userLocation, zone.polygon, closed = true)
                    if (dist < WARNING_APPROACH_BUFFER_M && dist < closestWarningDist) {
                        closestWarningDist = dist
                        closestWarningZone = zone
                    }
                }

                ZoneLegalStatus.RESIDENTIAL_BUFFER_200M -> {
                    val inside = GeoPoint.isPointInPolygon(userLocation, zone.polygon)
                    val distToHousing = if (inside) {
                        0.0
                    } else {
                        GeoPoint.distanceToPolylineMeters(userLocation, zone.polygon, closed = true)
                    }
                    if (distToHousing < RESIDENTIAL_SAFETY_BUFFER_M) {
                        val d = distToHousing.roundToInt()
                        return GeofenceSafetyAlert(
                            status = GeofenceSafetyStatus.INSIDE_PROHIBITED,
                            zoneName = zone.name,
                            distanceMeters = distToHousing,
                            messageRu = "СТОП! СТРЕЛЬБА ЗАПРЕЩЕНА (п. 72.1): $d м до жилья (${zone.name}, минимум 200 м)!",
                            messageEn = "STOP! NO SHOOTING: $d m from housing (${zone.name}, min 200 m)!",
                        )
                    }
                    val bufferMargin = distToHousing - RESIDENTIAL_SAFETY_BUFFER_M
                    if (bufferMargin < 150.0 && bufferMargin < closestWarningDist) {
                        closestWarningDist = distToHousing
                        closestWarningZone = zone
                    }
                }

                else -> Unit
            }
        }

        if (closestWarningZone != null) {
            val d = closestWarningDist.roundToInt()
            return GeofenceSafetyAlert(
                status = GeofenceSafetyStatus.APPROACHING_PROHIBITED,
                zoneName = closestWarningZone.name,
                distanceMeters = closestWarningDist,
                messageRu = "ВНИМАНИЕ: до запретной зоны «${closestWarningZone.name}» осталось $d м!",
                messageEn = "WARNING: $d m to prohibited zone “${closestWarningZone.name}”!",
            )
        }

        // 1.5 If hunter explicitly selected a full Macro Hunting Zone (public ODOU or private ground),
        // enforce its outer boundary & holes first!
        if (activeMacroZone != null && activeMacroZone.polygon.size >= 3) {
            val insideMacro = GeoPoint.isPointInPolygonWithHoles(
                userLocation,
                activeMacroZone.polygon,
                activeMacroZone.holes,
            )
            if (insideMacro) {
                val distToBorder = min(
                    GeoPoint.distanceToPolylineMeters(userLocation, activeMacroZone.polygon, closed = true),
                    99_999.0,
                ).roundToInt()
                return GeofenceSafetyAlert(
                    status = GeofenceSafetyStatus.SAFE_INSIDE_SPOT,
                    zoneName = activeMacroZone.name,
                    distanceMeters = distToBorder.toDouble(),
                    messageRu = "В границах выбранной зоны «${activeMacroZone.name}» (до границы $distToBorder м)",
                    messageEn = "Inside selected hunting zone “${activeMacroZone.name}” ($distToBorder m to border)",
                )
            } else {
                val distOut = GeoPoint.distanceToPolylineMeters(userLocation, activeMacroZone.polygon, closed = true)
                if (distOut <= ACTIVE_FIELD_PROXIMITY_M) {
                    val d = distOut.roundToInt()
                    return GeofenceSafetyAlert(
                        status = GeofenceSafetyStatus.OUTSIDE_PERMITTED_SPOT,
                        zoneName = activeMacroZone.name,
                        distanceMeters = distOut,
                        messageRu = "ВНИМАНИЕ: вы вышли за границу выбранного хозяйства «${activeMacroZone.name}» ($d м)!",
                        messageEn = "WARNING: $d m outside selected hunting zone “${activeMacroZone.name}”!",
                    )
                }
            }
        }

        // 2. Check if hunter is inside a leased/private hunting ground without matching active macro zone
        for (zone in zones) {
            if (zone.status == ZoneLegalStatus.LEASED_HUNTING_GROUND &&
                zone.id != activeMacroZone?.id &&
                zone.polygon.size >= 3 &&
                GeoPoint.isPointInPolygonWithHoles(userLocation, zone.polygon, zone.holes) &&
                !GeoPoint.isPointInPolygon(userLocation, activeSpot.polygon)
            ) {
                return GeofenceSafetyAlert(
                    status = GeofenceSafetyStatus.OUTSIDE_PERMITTED_SPOT,
                    zoneName = zone.name,
                    distanceMeters = 0.0,
                    messageRu = "ВНИМАНИЕ: вы в границах закреплённого хозяйства «${zone.name}» (проверьте путёвку)!",
                    messageEn = "WARNING: inside leased hunting ground “${zone.name}” (verify permit)!",
                )
            }
        }

        // 3. Check if hunter is inside or near the selected permitted hunting ground
        if (activeSpot.polygon.size >= 3) {
            val insideActive = GeoPoint.isPointInPolygon(userLocation, activeSpot.polygon)
            if (insideActive) {
                val distToBorder = min(
                    GeoPoint.distanceToPolylineMeters(userLocation, activeSpot.polygon, closed = true),
                    99_999.0,
                ).roundToInt()
                return GeofenceSafetyAlert(
                    status = GeofenceSafetyStatus.SAFE_INSIDE_SPOT,
                    zoneName = activeSpot.name,
                    distanceMeters = distToBorder.toDouble(),
                    messageRu = "Вы в границах участка «${activeSpot.name}» (до края $distToBorder м)",
                    messageEn = "Inside permitted ground “${activeSpot.nameEn}” ($distToBorder m to border)",
                )
            } else {
                val outsideDist = GeoPoint.distanceToPolylineMeters(userLocation, activeSpot.polygon, closed = true)
                if (outsideDist <= ACTIVE_FIELD_PROXIMITY_M) {
                    val d = outsideDist.roundToInt()
                    return GeofenceSafetyAlert(
                        status = GeofenceSafetyStatus.OUTSIDE_PERMITTED_SPOT,
                        zoneName = activeSpot.name,
                        distanceMeters = outsideDist,
                        messageRu = "ВНИМАНИЕ: вы за пределами выбранного участка «${activeSpot.name}» ($d м от границы)!",
                        messageEn = "WARNING: $d m outside selected ground “${activeSpot.nameEn}”!",
                    )
                }
            }
        }

        return GeofenceSafetyAlert(
            status = GeofenceSafetyStatus.SAFE_INSIDE_SPOT,
            messageRu = "Геопозиция определена • запретных зон рядом не обнаружено",
            messageEn = "Location acquired • no prohibited zones nearby",
        )
    }
}
