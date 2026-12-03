package ru.zaycelov.app.data.spots

import ru.zaycelov.app.domain.model.HuntingZonePolygon

/**
 * Unified macro hunting zones backed directly by [OfficialHuntingGroundsRegistry]
 * so the hunting-ground selector and boundary guard ALWAYS share the exact same registry.
 */
object PrivateHuntingGroundsCatalog {
    val regionalLeasedGrounds: List<HuntingZonePolygon> = OfficialHuntingGroundsRegistry.allMacroZones
}
