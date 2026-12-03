package ru.zaycelov.app.data.maps

import kotlinx.serialization.Serializable
import ru.zaycelov.app.domain.model.GeoPoint

@Serializable
enum class FederalDistrict(val titleRu: String, val titleEn: String) {
    UFO("ЮФО", "Southern FD"),
    SKFO("СКФО", "North Caucasian FD"),
}

@Serializable
enum class LocalMapFormat(val badge: String) {
    MBTILES("MBTILES"),
    SQLITEDB("SQLITEDB"),
    OSM_XML("OSM"),
    GARMIN_IMG("GARMIN IMG"),
}

@Serializable
data class RegionMapPack(
    val id: String,
    val nameRu: String,
    val nameEn: String,
    val district: FederalDistrict,
    val minLat: Double,
    val maxLat: Double,
    val minLon: Double,
    val maxLon: Double,
    val estimatedSizeMb: Int,
    val huntingNotesRu: String,
    val huntingNotesEn: String,
) {
    val center: GeoPoint
        get() = GeoPoint((minLat + maxLat) * 0.5, (minLon + maxLon) * 0.5)
}

@Serializable
data class InstalledLocalMap(
    val id: String,
    val title: String,
    val format: LocalMapFormat,
    val filePath: String,
    val sizeBytes: Long,
    val minLat: Double,
    val maxLat: Double,
    val minLon: Double,
    val maxLon: Double,
    val isActive: Boolean = true,
    val featureCount: Int = 0,
    val warningNote: String? = null,
    val installedAtEpochMillis: Long = System.currentTimeMillis(),
) {
    val center: GeoPoint
        get() = GeoPoint((minLat + maxLat) * 0.5, (minLon + maxLon) * 0.5)
}

/**
 * Complete catalog of all 15 Federal Subjects of Southern Russia & the North Caucasus (ЮФО + СКФО)
 * for selective regional offline Topo map downloading without bloating device storage.
 */
object SouthCaucasusRegionsCatalog {

    val allRegions: List<RegionMapPack> = listOf(
        // === СКФО (7 субъектов) ===
        RegionMapPack(
            id = "skfo_stavropol",
            nameRu = "Ставропольский край",
            nameEn = "Stavropol Krai",
            district = FederalDistrict.SKFO,
            minLat = 43.75, maxLat = 46.30, minLon = 40.80, maxLon = 45.75,
            estimatedSizeMb = 95,
            huntingNotesRu = "Русак, фазан, перепел, куропатка, гусь (Маныч), лиса, шакал • + официальная схема mpr26.ru",
            huntingNotesEn = "Hare, pheasant, quail, partridge, geese (Manych), fox, jackal • + official mpr26.ru",
        ),
        RegionMapPack(
            id = "skfo_kchr",
            nameRu = "Карачаево-Черкесская Республика",
            nameEn = "Karachay-Cherkessia",
            district = FederalDistrict.SKFO,
            minLat = 43.15, maxLat = 44.45, minLon = 40.65, maxLon = 42.65,
            estimatedSizeMb = 65,
            huntingNotesRu = "Вальдшнеп, кеклик, кавказский улар, русак, куница, шакал, волк",
            huntingNotesEn = "Woodcock, chukar, Caucasian snowcock, hare, marten, jackal, wolf",
        ),
        RegionMapPack(
            id = "skfo_kbr",
            nameRu = "Кабардино-Балкарская Республика",
            nameEn = "Kabardino-Balkaria",
            district = FederalDistrict.SKFO,
            minLat = 42.85, maxLat = 44.05, minLon = 42.35, maxLon = 44.45,
            estimatedSizeMb = 60,
            huntingNotesRu = "Фазан (равнина), кеклик, улар (высокогорье), вальдшнеп, русак, шакал",
            huntingNotesEn = "Pheasant, chukar, snowcock, woodcock, hare, jackal",
        ),
        RegionMapPack(
            id = "skfo_alania",
            nameRu = "Республика Северная Осетия — Алания",
            nameEn = "North Ossetia–Alania",
            district = FederalDistrict.SKFO,
            minLat = 42.55, maxLat = 43.85, minLon = 43.35, maxLon = 45.00,
            estimatedSizeMb = 55,
            huntingNotesRu = "Фазан, перепел, вальдшнеп, кеклик, улар, русак, барсук, куница",
            huntingNotesEn = "Pheasant, quail, woodcock, chukar, snowcock, hare, badger, marten",
        ),
        RegionMapPack(
            id = "skfo_ingushetia",
            nameRu = "Республика Ингушетия",
            nameEn = "Republic of Ingushetia",
            district = FederalDistrict.SKFO,
            minLat = 42.60, maxLat = 43.65, minLon = 44.45, maxLon = 45.35,
            estimatedSizeMb = 40,
            huntingNotesRu = "Фазан, вальдшнеп, кеклик, русак, шакал, лисица",
            huntingNotesEn = "Pheasant, woodcock, chukar, hare, jackal, fox",
        ),
        RegionMapPack(
            id = "skfo_chechnya",
            nameRu = "Чеченская Республика",
            nameEn = "Chechen Republic",
            district = FederalDistrict.SKFO,
            minLat = 42.45, maxLat = 44.05, minLon = 44.85, maxLon = 46.70,
            estimatedSizeMb = 70,
            huntingNotesRu = "Фазан (Терек), водоплавающая, перепел, кеклик, русак, шакал, волк",
            huntingNotesEn = "Pheasant (Terek), waterfowl, quail, chukar, hare, jackal, wolf",
        ),
        RegionMapPack(
            id = "skfo_dagestan",
            nameRu = "Республика Дагестан",
            nameEn = "Republic of Dagestan",
            district = FederalDistrict.SKFO,
            minLat = 41.15, maxLat = 45.05, minLon = 45.10, maxLon = 48.65,
            estimatedSizeMb = 125,
            huntingNotesRu = "Каспийские плавни (утка, гусь, лысуха, фазан), кеклик, улар, енот-полоскун, шакал",
            huntingNotesEn = "Caspian wetlands (duck, goose, coot, pheasant), chukar, snowcock, raccoon, jackal",
        ),

        // === ЮФО (8 субъектов) ===
        RegionMapPack(
            id = "ufo_krasnodar",
            nameRu = "Краснодарский край",
            nameEn = "Krasnodar Krai",
            district = FederalDistrict.UFO,
            minLat = 43.40, maxLat = 46.90, minLon = 36.60, maxLon = 41.75,
            estimatedSizeMb = 135,
            huntingNotesRu = "Русак, фазан, перепел, вальдшнеп, лиманы Приазовья (утка/гусь), енот, шакал",
            huntingNotesEn = "Hare, pheasant, quail, woodcock, Azov estuaries (waterfowl), raccoon, jackal",
        ),
        RegionMapPack(
            id = "ufo_adygea",
            nameRu = "Республика Адыгея",
            nameEn = "Republic of Adygea",
            district = FederalDistrict.UFO,
            minLat = 43.75, maxLat = 45.25, minLon = 38.70, maxLon = 40.80,
            estimatedSizeMb = 55,
            huntingNotesRu = "Вальдшнеп, фазан, перепел, русак, шакал, енот-полоскун, куница",
            huntingNotesEn = "Woodcock, pheasant, quail, hare, jackal, raccoon, marten",
        ),
        RegionMapPack(
            id = "ufo_rostov",
            nameRu = "Ростовская область",
            nameEn = "Rostov Oblast",
            district = FederalDistrict.UFO,
            minLat = 45.95, maxLat = 50.25, minLon = 38.20, maxLon = 44.35,
            estimatedSizeMb = 140,
            huntingNotesRu = "Русак, сурок-байбак, фазан, серая куропатка, утка/гусь (Дон, Маныч), лиса",
            huntingNotesEn = "Hare, bobak marmot, pheasant, partridge, waterfowl (Don/Manych), fox",
        ),
        RegionMapPack(
            id = "ufo_volgograd",
            nameRu = "Волгоградская область",
            nameEn = "Volgograd Oblast",
            district = FederalDistrict.UFO,
            minLat = 47.45, maxLat = 51.25, minLon = 41.15, maxLon = 47.45,
            estimatedSizeMb = 145,
            huntingNotesRu = "Русак, беляк (север), сурок-байбак, куропатка, Волго-Ахтубинская пойма (утка/гусь), бобр",
            huntingNotesEn = "Hare, mountain hare, marmot, partridge, Volga-Akhtuba waterfowl, beaver",
        ),
        RegionMapPack(
            id = "ufo_astrakhan",
            nameRu = "Астраханская область",
            nameEn = "Astrakhan Oblast",
            district = FederalDistrict.UFO,
            minLat = 45.55, maxLat = 48.85, minLon = 44.95, maxLon = 49.30,
            estimatedSizeMb = 110,
            huntingNotesRu = "Дельта Волги: утка, гусь, лысуха, фазан, ондатра, енотовидная собака, лиса, корсак",
            huntingNotesEn = "Volga Delta: duck, goose, coot, pheasant, muskrat, raccoon dog, fox, corsac",
        ),
        RegionMapPack(
            id = "ufo_kalmykia",
            nameRu = "Республика Калмыкия",
            nameEn = "Republic of Kalmykia",
            district = FederalDistrict.UFO,
            minLat = 44.75, maxLat = 48.25, minLon = 41.65, maxLon = 47.60,
            estimatedSizeMb = 105,
            huntingNotesRu = "Степной русак, гусь/утка на пролёте, лисица, корсак, волк",
            huntingNotesEn = "Steppe hare, migratory geese/ducks, fox, corsac, wolf",
        ),
        RegionMapPack(
            id = "ufo_crimea",
            nameRu = "Республика Крым",
            nameEn = "Republic of Crimea",
            district = FederalDistrict.UFO,
            minLat = 44.38, maxLat = 46.23, minLon = 32.45, maxLon = 36.65,
            estimatedSizeMb = 95,
            huntingNotesRu = "Вальдшнеп, перепел, фазан, куропатка, русак, водоплавающая (Сиваш), лиса",
            huntingNotesEn = "Woodcock, quail, pheasant, partridge, hare, Sivash waterfowl, fox",
        ),
        RegionMapPack(
            id = "ufo_sevastopol",
            nameRu = "г. Севастополь",
            nameEn = "Sevastopol",
            district = FederalDistrict.UFO,
            minLat = 44.38, maxLat = 44.85, minLon = 33.35, maxLon = 33.90,
            estimatedSizeMb = 25,
            huntingNotesRu = "Вальдшнеп, перепел, вяхирь, русак (строгий учёт зелёной зоны и ООПТ)",
            huntingNotesEn = "Woodcock, quail, wood pigeon, hare (strict green-zone & OOPT compliance)",
        ),
    )
}
