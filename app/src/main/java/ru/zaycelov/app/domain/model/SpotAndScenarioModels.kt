package ru.zaycelov.app.domain.model

import kotlinx.serialization.Serializable

/**
 * Agricultural and natural habitat types typical of Kuban and Stavropol Krai.
 */
@Serializable
enum class LandCoverType {
    /** Старая, протряхшая пахота — топ-стация лёжки по чернотропу в 80–150 м от посадки. */
    OLD_PLOWED,

    /** Лесополоса — универсальное укрытие (особенно край посадки в дождь и сильный ветер). */
    SHELTERBELT,

    /** Целина, густой бурьян, камыш — надёжное укрытие в сырость, ветер и мороз. */
    TALL_WEEDS_VIRGIN,

    /** Озимь — основное кормовое поле (жировка ночью, на днёвку русак уходит в соседние стации). */
    WINTER_CROPS,

    /** Стерня — место жировки и разведки следов, редко используется как дневная лёжка в центре поля. */
    STUBBLE,

    /** Дамбы, оросительные каналы, рвы, карьеры — сложный микрорельеф с отличным укрытием. */
    ARTIFICIAL_RELIEF,

    /** Смешанная лесостепь / агроландшафт (автоматическая оценка по рельефу и кромкам). */
    MIXED_AGRO_STEPPE,
}

/**
 * Sub-polygon land cover annotation inside a hunting ground.
 */
@Serializable
data class LandCoverZone(
    val polygon: List<GeoPoint>,
    val type: LandCoverType,
)

/**
 * Land cover hints associated with a hunting ground (manual markup or preset OOU habitat metadata).
 */
@Serializable
data class LandCoverHint(
    val dominantType: LandCoverType = LandCoverType.OLD_PLOWED,
    val hasEdgeShelterbelt: Boolean = true,
    val shelterLines: List<List<GeoPoint>> = emptyList(),
    val subZones: List<LandCoverZone> = emptyList(),
) {
    fun resolveTypeForPoint(point: GeoPoint): LandCoverType {
        for (zone in subZones) {
            if (zone.polygon.size >= 3 && GeoPoint.isPointInPolygon(point, zone.polygon)) {
                return zone.type
            }
        }
        return dominantType
    }
}

@Serializable
enum class RegionKrai {
    KRASNODAR,
    STAVROPOL,
    CUSTOM,
}

/**
 * Represents either a preset public hunting ground (ООУ) or a user-created polygon («Моё угодье»).
 */
@Serializable
data class HuntingSpot(
    val id: String,
    val name: String,
    val nameEn: String = name,
    val region: RegionKrai,
    val descriptionRu: String,
    val descriptionEn: String = descriptionRu,
    val isPresetOou: Boolean,
    val polygon: List<GeoPoint>,
    val landCoverHint: LandCoverHint,
    val createdAtEpochMillis: Long = 0L,
) {
    val center: GeoPoint
        get() = GeoPoint.centroid(polygon)
}

@Serializable
enum class FieldWaypointType {
    /** Место парковки автомобиля (возврат по азимуту в сумерках). */
    CAR_PARKING,

    /** Фактический подъём / визуальная встреча дичи в поле. */
    HARE_FLUSH,

    /** Добытый трофей (подтверждённая точка стации). */
    GAME_HARVESTED,

    /** Свежие следы / жировка / малик / выводок. */
    TRACKS_FEEDING,

    /** Нора хищника / шакал / волк / фактор беспокойства (пастухи, собаки). */
    PREDATOR_DEN,

    /** Полевая заметка о фактическом состоянии поля (пашня, озимь, бурьян, проезд). */
    FIELD_NOTE,
}

/**
 * Hunter's saved offline Point of Interest (POI) with species, weather, and optional field-crop override.
 * Automatically feeds into [ru.zaycelov.app.domain.logic.FieldFeedbackEngine] to refine local probability.
 */
@Serializable
data class FieldWaypoint(
    val id: String,
    val type: FieldWaypointType,
    val title: String,
    val location: GeoPoint,
    val weatherNote: String = "",
    val speciesId: String = "",
    val notes: String = "",
    val fieldCropOverride: LandCoverType? = null,
    val createdAtEpochMillis: Long = 0L,
)

/**
 * Saved user scenario combining hunting ground, selected forecast hour, weather snapshot, and summary.
 */
@Serializable
data class HuntScenario(
    val id: String,
    val title: String,
    val spot: HuntingSpot,
    val hourOffset: Int,
    val weather: WeatherSnapshot,
    val maxProbability: Double,
    val meanProbability: Double,
    val confidenceLevel: ConfidenceLevel,
    val explanationRu: String,
    val explanationEn: String,
    val savedAtEpochMillis: Long,
)
