package ru.zaycelov.app.domain.model

import kotlinx.serialization.Serializable

@Serializable
enum class GameCategory(val titleRu: String, val titleEn: String) {
    FUR_BEARING("Пушные звери", "Fur-Bearing Game"),
    GAME_BIRDS("Пернатая дичь", "Game Birds"),
}

@Serializable
enum class GameSubGroup(val titleRu: String, val titleEn: String) {
    HARES("Зайцеобразные", "Hares"),
    CANIDS("Псовые хищники", "Canids"),
    MUSTELIDS_PROCYONIDS("Куньи и енотовые", "Mustelids & Raccoons"),
    FUR_RODENTS("Пушные грызуны", "Fur Rodents"),
    STEPPE_FIELD("Степная и полевая дичь", "Steppe & Field Birds"),
    WATERFOWL("Водоплавающая дичь", "Waterfowl"),
    UPLAND_FOREST("Боровая дичь", "Upland / Forest Birds"),
    MARSH_MEADOW("Болотно-луговая дичь", "Marsh & Meadow Birds"),
    MOUNTAIN_CAUCASUS("Горная дичь Кавказа", "Caucasus Mountain Game"),
}

@Serializable
enum class ActivityCycle {
    /** Днёвка в укрытии 08:00–16:00 (заяц-русак, беляк). */
    DAYTIME_BEDDING,

    /** Утренняя и вечерняя зорька 05:00–09:00 и 16:00–19:00 (фазан, перепел, водоплавающая, куропатка). */
    DAWN_DUSK_FEEDING,

    /** Сумеречно-ночная активность и утренний переход 17:00–08:00 (лиса, шакал, волк, куница, барсук, вальдшнеп). */
    CREPUSCULAR_NOCTURNAL,

    /** Дневная солнечная активность (сурок-байбак, кеклик, кавказский улар). */
    DIURNAL_SUNNY,
}

@Serializable
enum class SilhouetteKind {
    HARE,
    CANID,
    MUSTELID,
    RODENT,
    PHEASANT_GALLIFORM,
    DUCK_GOOSE,
    WOODCOCK_WADER,
    DOVE_PIGEON,
}

/**
 * Comprehensive biological, ethological, legal, and hunting profile for a game species
 * of Southern Russia & the North Caucasus (ЮФО + СКФО).
 */
data class GameSpeciesProfile(
    val id: String,
    val nameRu: String,
    val nameEn: String,
    val latinName: String,
    val category: GameCategory,
    val subGroup: GameSubGroup,
    val silhouette: SilhouetteKind,
    val accentHex: Long,
    val secondaryHex: Long,
    val activityCycle: ActivityCycle,
    val elevationMinM: Double,
    val elevationMaxM: Double,
    val prefersWaterOrLowland: Boolean = false,
    val prefersHighSunnyRidges: Boolean = false,
    val prefersShelterEdge: Boolean = true,
    val shotSizeRu: String,
    val seasonSouthRu: String,
    val appearanceRu: String,
    val tracksAndSignRu: String,
    val habitatAndWeatherRu: String,
    val huntingTacticsRu: String,
    val redBookWarningRu: String? = null,
    val literatureRu: String,
)
