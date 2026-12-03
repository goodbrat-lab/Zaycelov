package ru.zaycelov.app.domain.model

import kotlinx.serialization.Serializable

/**
 * Legal hunting status of a territory boundary.
 */
@Serializable
enum class ZoneLegalStatus {
    /** 🟢 Общедоступные угодья (ОДОУ) или участок с действующей путёвкой — охота разрешена. */
    PERMITTED_ODOU,

    /** 🟡 Закреплённое / частное охотхозяйство (СКОООР, ККОООР и др.) — нужна отдельная путёвка. */
    LEASED_HUNTING_GROUND,

    /** 🔴 Строгий запрет охоты: ООПТ (заповедник, госзаказник, памятник природы), ЗООР, воспроизводственный участок, полигон. */
    PROHIBITED_OOPT_ZOOR,

    /** 🔴 Жилая застройка (п. 72.1 Правил охоты РФ — запрет стрельбы ближе 200 м от жилья). */
    RESIDENTIAL_BUFFER_200M,
}

/**
 * Polygon representing a regional hunting boundary, sanctuary, or residential safety buffer.
 */
@Serializable
data class HuntingZonePolygon(
    val id: String,
    val name: String,
    val status: ZoneLegalStatus,
    val polygon: List<GeoPoint>,
    val holes: List<List<GeoPoint>> = emptyList(),
    val isAutoOsm: Boolean = false,
    val zoneCode: String = "",
    val operatorName: String = "",
    val permitContact: String = "",
)

enum class GeofenceSafetyStatus {
    SAFE_INSIDE_SPOT,
    OUTSIDE_PERMITTED_SPOT,
    APPROACHING_PROHIBITED,
    INSIDE_PROHIBITED,
}

/**
 * Real-time geofence alert evaluated for the hunter's GPS position.
 */
data class GeofenceSafetyAlert(
    val status: GeofenceSafetyStatus,
    val zoneName: String? = null,
    val distanceMeters: Double = 0.0,
    val messageRu: String,
    val messageEn: String,
) {
    val isDanger: Boolean
        get() = status == GeofenceSafetyStatus.INSIDE_PROHIBITED ||
            status == GeofenceSafetyStatus.APPROACHING_PROHIBITED ||
            status == GeofenceSafetyStatus.OUTSIDE_PERMITTED_SPOT
}
