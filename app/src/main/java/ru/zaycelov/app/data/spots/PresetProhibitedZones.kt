package ru.zaycelov.app.data.spots

import ru.zaycelov.app.domain.model.GeoPoint
import ru.zaycelov.app.domain.model.HuntingZonePolygon
import ru.zaycelov.app.domain.model.ZoneLegalStatus

/**
 * Built-in offline baseline of major state nature reserves (государственные природные заказники,
 * заповедники, курортно-охранные зоны) in Stavropol Krai and Krasnodar Krai where hunting is strictly prohibited.
 * Supplemented dynamically by detailed OSM Overpass polygons and user-imported KML/GeoJSON files.
 */
object PresetProhibitedZones {

    private fun rectZone(
        id: String,
        name: String,
        south: Double,
        west: Double,
        north: Double,
        east: Double,
    ) = HuntingZonePolygon(
        id = id,
        name = name,
        status = ZoneLegalStatus.PROHIBITED_OOPT_ZOOR,
        polygon = listOf(
            GeoPoint(north, west),
            GeoPoint(north, east),
            GeoPoint(south, east),
            GeoPoint(south, west),
        ),
        isAutoOsm = false,
    )

    val baselineProhibitedZones: List<HuntingZonePolygon> = listOf(
        // Stavropol Krai key state sanctuaries (госзаказники краевого значения)
        rectZone("oopt_strizhament", "Госзаказник «Стрижамент» (ООПТ — охота запрещена)", 44.760, 41.950, 44.835, 42.080),
        rectZone("oopt_russky_les", "Госзаказник «Русский лес» (ООПТ — охота запрещена)", 45.055, 41.805, 45.165, 41.930),
        rectZone("oopt_priozerny", "Госзаказник «Приозёрный» Сенгилеевское оз. (ООПТ)", 44.970, 41.680, 45.060, 41.800),
        rectZone("oopt_chograysky", "Госзаказник «Чограйский» (ООПТ — охота запрещена)", 45.440, 44.380, 45.540, 44.720),
        rectZone("oopt_manych_gudilo", "Заповедник / ВБУ «Маныч-Гудило» (ООПТ — охота запрещена)", 45.950, 42.750, 46.220, 43.350),
        rectZone("oopt_irgaklinskie", "Госзаказник «Иргаклинский» (ООПТ — охота запрещена)", 44.320, 44.620, 44.410, 44.780),
        rectZone("oopt_kmv_beshtau", "Госзаказник «Бештаугорский» КМВ (ООПТ — охота запрещена)", 44.060, 42.950, 44.155, 43.090),
        // Krasnodar Krai key federal/regional sanctuaries
        rectZone("oopt_priazovsky", "Федеральный заказник «Приазовский» (ООПТ — охота запрещена)", 45.520, 37.750, 45.820, 38.220),
        rectZone("oopt_krasny_les", "Госзаказник «Красный лес» (ООПТ — охота запрещена)", 45.095, 38.310, 45.165, 38.430),
    )
}
