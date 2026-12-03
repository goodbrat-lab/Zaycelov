package ru.zaycelov.app.data.spots

import ru.zaycelov.app.domain.model.HuntingSpot

/**
 * Unified preset catalog backed directly by [OfficialHuntingGroundsRegistry]
 * (all 26 districts of Stavropol Krai 26:01–26:26: ODOU :10 + SКОООР/Экоинвест/ВОО leased grounds
 * plus key ЮФО/СКФО hunting grounds), ensuring 100% consistency with regional boundary overlays.
 */
object PresetSpotsCatalog {
    val presets: List<HuntingSpot> = OfficialHuntingGroundsRegistry.allHuntingSpots
}
