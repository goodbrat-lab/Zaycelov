package ru.zaycelov.app.data.spots

import ru.zaycelov.app.domain.model.GeoPoint
import ru.zaycelov.app.domain.model.HuntingSpot
import ru.zaycelov.app.domain.model.HuntingZonePolygon
import ru.zaycelov.app.domain.model.LandCoverHint
import ru.zaycelov.app.domain.model.LandCoverType
import ru.zaycelov.app.domain.model.RegionKrai
import ru.zaycelov.app.domain.model.ZoneLegalStatus

/**
 * Single Source of Truth for ALL official hunting grounds (ОДОУ + Закреплённые СКОООР / ООО «Экоинвест» /
 * ВОО / ККОООР / РОООиР) aligned with the official Stavropol Krai Hunting Scheme
 * (Постановление Губернатора СК № 298 / № 513 & https://mpr26.ru/okhota/maps/, districts 26:01..26:26)
 * plus major ЮФО & СКФО hunting grounds.
 *
 * Eliminates the legacy discrepancy between `PresetSpotsCatalog` and `PrivateHuntingGroundsCatalog`.
 */
object OfficialHuntingGroundsRegistry {

    data class OfficialGroundRecord(
        val id: String,
        val code: String,
        val districtNameRu: String,
        val nameRu: String,
        val nameEn: String,
        val region: RegionKrai,
        val status: ZoneLegalStatus,
        val operatorName: String,
        val permitContact: String,
        val centerLat: Double,
        val centerLon: Double,
        val halfLat: Double,
        val halfLon: Double,
        val dominantType: LandCoverType,
        val landscapeNoteRu: String,
    ) {
        val isPublicOdou: Boolean get() = status == ZoneLegalStatus.PERMITTED_ODOU
        val isLeasedPrivate: Boolean get() = status == ZoneLegalStatus.LEASED_HUNTING_GROUND

        fun toHuntingSpot(): HuntingSpot {
            val north = centerLat + halfLat
            val south = centerLat - halfLat
            val west = centerLon - halfLon
            val east = centerLon + halfLon
            val statusBadge = if (isPublicOdou) "ОДОУ" else "Закреплённое"
            return HuntingSpot(
                id = id,
                name = "$code $nameRu",
                nameEn = "$code $nameEn",
                region = region,
                descriptionRu = "$statusBadge • $operatorName • $landscapeNoteRu",
                descriptionEn = "$statusBadge • $operatorName",
                isPresetOou = true,
                polygon = listOf(
                    GeoPoint(north, west),
                    GeoPoint(north, east),
                    GeoPoint(south, east),
                    GeoPoint(south, west),
                ),
                landCoverHint = LandCoverHint(
                    dominantType = dominantType,
                    hasEdgeShelterbelt = true,
                    shelterLines = emptyList(),
                ),
            )
        }

        fun toMacroZonePolygon(): HuntingZonePolygon {
            val north = centerLat + halfLat * 2.2
            val south = centerLat - halfLat * 2.2
            val west = centerLon - halfLon * 2.2
            val east = centerLon + halfLon * 2.2
            return HuntingZonePolygon(
                id = "macro_$id",
                name = "$code $nameRu",
                status = status,
                polygon = listOf(
                    GeoPoint(north, west),
                    GeoPoint(north, east),
                    GeoPoint(south, east),
                    GeoPoint(south, west),
                ),
                isAutoOsm = false,
                zoneCode = code,
                operatorName = operatorName,
                permitContact = permitContact,
            )
        }
    }

    private fun stavOdou(
        distNum: String,
        district: String,
        areaHint: String,
        lat: Double,
        lon: Double,
        lc: LandCoverType = LandCoverType.OLD_PLOWED,
        suffix: String = "10",
    ) = OfficialGroundRecord(
        id = "sk_${distNum}_$suffix",
        code = "26:$distNum:$suffix",
        districtNameRu = district,
        nameRu = "ОДОУ $district ($areaHint)",
        nameEn = "ODOU $district",
        region = RegionKrai.STAVROPOL,
        status = ZoneLegalStatus.PERMITTED_ODOU,
        operatorName = "Минприроды СК (Госуслуги / mpr26.ru)",
        permitContact = "Госпошлина 650 ₽ • Госуслуги / МФЦ / mpr26.ru",
        centerLat = lat,
        centerLon = lon,
        halfLat = 0.014,
        halfLon = 0.020,
        dominantType = lc,
        landscapeNoteRu = areaHint,
    )

    private fun stavLeased(
        distNum: String,
        subNum: String,
        district: String,
        title: String,
        operator: String,
        contact: String,
        lat: Double,
        lon: Double,
        lc: LandCoverType = LandCoverType.OLD_PLOWED,
    ) = OfficialGroundRecord(
        id = "sk_${distNum}_$subNum",
        code = "26:$distNum:$subNum",
        districtNameRu = district,
        nameRu = "$title ($district)",
        nameEn = "$title ($district)",
        region = RegionKrai.STAVROPOL,
        status = ZoneLegalStatus.LEASED_HUNTING_GROUND,
        operatorName = operator,
        permitContact = contact,
        centerLat = lat,
        centerLon = lon,
        halfLat = 0.016,
        halfLon = 0.022,
        dominantType = lc,
        landscapeNoteRu = operator,
    )

    /**
     * Complete Stavropol Krai (all 26 districts 26:01..26:26: ODOU :10 + major SКОООР / Экоинвест / ВОО leased grounds)
     * plus key Krasnodar, Rostov, Astrakhan, Kalmykia & Caucasus hunting grounds.
     */
    val allRecords: List<OfficialGroundRecord> = listOf(
        // ==================== СТАВРОПОЛЬСКИЙ КРАЙ: 26:01 — 26:26 ====================
        // 26:01 Александровский округ
        stavOdou("01", "Александровский", "Балка Томузловка и степные склоны", 44.735, 43.025, LandCoverType.TALL_WEEDS_VIRGIN),
        stavLeased("01", "01", "Александровский", "Первый Александровский", "СКОООР — Александровское отделение", "с. Александровское, ул. К. Маркса", 44.790, 42.960),
        stavLeased("01", "02", "Александровский", "Второй Александровский", "ООО «Экоинвест»", "Путёвки: Ставрополь / Александровское", 44.660, 43.110),

        // 26:02 Андроповский округ
        stavOdou("02", "Андроповский", "Курсавка — Янкульская котловина", 44.525, 42.515, LandCoverType.MIXED_AGRO_STEPPE),
        stavLeased("02", "01", "Андроповский", "Первый Андроповский", "СКОООР — Андроповское отделение", "с. Курсавка, ул. Стратийчука", 44.460, 42.450),
        stavLeased("02", "02", "Андроповский", "Второй Андроповский", "ООО «Андроповский АГРОпроект»", "с. Курсавка / с. Водораздел", 44.590, 42.620),

        // 26:03 Апанасенковский округ
        stavOdou("03", "Апанасенковский", "Дивное — Приманычье", 45.925, 43.365, LandCoverType.TALL_WEEDS_VIRGIN),
        stavLeased("03", "01", "Апанасенковский", "Первый Апанасенковский", "СКОООР — Апанасенковское отделение", "с. Дивное, ул. Советская", 45.820, 43.520),
        stavLeased("03", "02", "Апанасенковский", "Рагулинский участок", "ООО «Экоинвест»", "с. Рагули / с. Дивное", 45.775, 43.600),

        // 26:04 Арзгирский округ
        stavOdou("04", "Арзгирский", "Чограйская степь и каналы", 45.415, 44.245, LandCoverType.ARTIFICIAL_RELIEF),
        stavLeased("04", "01", "Арзгирский", "Первый Арзгирский", "СКОООР — Арзгирское отделение", "с. Арзгир, ул. П. Базалеева", 45.350, 44.180),
        stavLeased("04", "02", "Арзгирский", "Новоромановский участок", "ООО «Экоинвест»", "с. Новоромановское", 45.285, 44.365),

        // 26:05 Благодарненский округ
        stavOdou("05", "Благодарненский", "Долина Мокрой Буйволы", 45.125, 43.475, LandCoverType.OLD_PLOWED),
        stavLeased("05", "01", "Благодарненский", "Первый Благодарненский", "СКОООР — Благодарненское отделение", "г. Благодарный, ул. Свободы", 45.080, 43.380),
        stavLeased("05", "02", "Благодарненский", "Второй Благодарненский", "ООО «Экоинвест»", "г. Благодарный / с. Елизаветинское", 45.190, 43.590),

        // 26:06 Будённовский округ
        stavOdou("06", "Будённовский", "Прикумье — Прасковея и каналы", 44.765, 44.215, LandCoverType.ARTIFICIAL_RELIEF),
        stavLeased("06", "01", "Будённовский", "Первый Будённовский", "СКОООР — Будённовское отделение", "г. Будённовск, ул. Пушкинская", 44.820, 44.110),
        stavLeased("06", "02", "Будённовский", "Второй Будённовский (Архангельское)", "ООО «Экоинвест»", "с. Архангельское / г. Будённовск", 44.625, 44.045),

        // 26:07 Георгиевский округ
        stavOdou("07", "Георгиевский", "Подкумские клетки и посадки", 44.195, 43.515, LandCoverType.OLD_PLOWED),
        stavLeased("07", "01", "Георгиевский", "Первый Георгиевский", "СКОООР — Георгиевское отделение", "г. Георгиевск, ул. Калинина", 44.150, 43.420),
        stavLeased("07", "02", "Георгиевский", "Второй Георгиевский", "ВОО СКВО / местное ООиР", "ст. Незлобная / г. Георгиевск", 44.240, 43.620),

        // 26:08 Грачёвский округ
        stavOdou("08", "Грачёвский", "Спицевские балки и пахота", 45.185, 42.445, LandCoverType.OLD_PLOWED),
        stavLeased("08", "01", "Грачёвский", "Первый Грачёвский", "СКОООР — Грачёвское отделение", "с. Грачёвка, ул. Шоссейная", 45.220, 42.360),
        stavLeased("08", "02", "Грачёвский", "Второй Грачёвский (Бешпагир)", "ООО «Экоинвест»", "с. Бешпагир / с. Грачёвка", 45.110, 42.540),

        // 26:09 Изобильненский округ
        stavOdou("09", "Изобильненский", "Балка Сухая и Егорлыкский канал", 45.330, 41.745, LandCoverType.OLD_PLOWED),
        stavLeased("09", "01", "Изобильненский", "Первый Изобильненский", "СКОООР — Изобильненское отделение", "г. Изобильный, пер. Ленина 14", 45.385, 41.680),
        stavLeased("09", "02", "Изобильненский", "Второй Изобильненский (Птичье)", "ООО «Экоинвест»", "с. Птичье / г. Изобильный", 45.495, 41.815, LandCoverType.ARTIFICIAL_RELIEF),

        // 26:10 Ипатовский округ
        stavOdou("10", "Ипатовский", "Долина Калауса и лесополосы", 45.735, 42.925, LandCoverType.OLD_PLOWED),
        stavLeased("10", "01", "Ипатовский", "Первый Ипатовский", "СКОООР — Ипатовское отделение", "г. Ипатово, ул. Ленинградская", 45.695, 42.840),
        stavLeased("10", "02", "Ипатовский", "Кевсалинский участок", "ООО «Экоинвест»", "с. Кевсала / г. Ипатово", 45.655, 42.585, LandCoverType.SHELTERBELT),

        // 26:11 Кировский округ
        stavOdou("11", "Кировский", "Новопавловск — р. Кура", 43.955, 43.685, LandCoverType.MIXED_AGRO_STEPPE),
        stavLeased("11", "01", "Кировский", "Первый Кировский", "СКОООР — Кировское отделение", "г. Новопавловск, ул. Красная", 43.990, 43.580),

        // 26:12 Кочубеевский округ
        stavOdou("12", "Кочубеевский", "Невинномысский канал — Кубань", 44.685, 41.785, LandCoverType.OLD_PLOWED),
        stavLeased("12", "01", "Кочубеевский", "Первый Кочубеевский", "СКОООР — Кочубеевское отделение", "с. Кочубеевское, ул. Окт. Революции", 44.650, 41.880),
        stavLeased("12", "02", "Кочубеевский", "Второй Кочубеевский (Барсуковская)", "ООО «Экоинвест»", "ст. Барсуковская", 44.760, 41.720),

        // 26:13 Красногвардейский округ
        stavOdou("13", "Красногвардейский", "Егорлыкские чернозёмные клетки", 45.855, 41.525, LandCoverType.OLD_PLOWED),
        stavLeased("13", "01", "Красногвардейский", "Первый Красногвардейский", "СКОООР — Красногвардейское отделение", "с. Красногвардейское, ул. Ленина", 45.810, 41.450),

        // 26:14 Курский округ
        stavOdou("14", "Курский", "Терско-Кумский канал и степь", 44.045, 44.465, LandCoverType.ARTIFICIAL_RELIEF),
        stavLeased("14", "01", "Курский", "Первый Курский (Ростовановское)", "СКОООР — Курское отделение", "ст. Курская, пер. Школьный", 44.115, 44.195, LandCoverType.TALL_WEEDS_VIRGIN),

        // 26:15 Левокумский округ
        stavOdou("15", "Левокумский", "Кумские плавни и степные балки", 44.835, 44.675, LandCoverType.TALL_WEEDS_VIRGIN),
        stavLeased("15", "01", "Левокумский", "Первый Левокумский (Величаевское)", "СКОООР — Левокумское отделение", "с. Левокумское, ул. Карла Маркса", 44.965, 44.945, LandCoverType.ARTIFICIAL_RELIEF),

        // 26:16 Минераловодский округ
        stavOdou("16", "Минераловодский", "Суркуль — Нагутские увалы", 44.365, 42.965, LandCoverType.MIXED_AGRO_STEPPE),
        stavLeased("16", "01", "Минераловодский", "Первый Минераловодский", "СКОООР — Минераловодское отделение", "г. Минеральные Воды, ул. Советская", 44.290, 43.090),

        // 26:17 Нефтекумский округ
        stavOdou("17", "Нефтекумский", "Ачикулакская и Ногайская степь", 44.565, 44.845, LandCoverType.TALL_WEEDS_VIRGIN),
        stavLeased("17", "01", "Нефтекумский", "Первый Нефтекумский", "СКОООР — Нефтекумское отделение", "г. Нефтекумск", 44.680, 45.020),

        // 26:18 Новоалександровский округ
        stavOdou("18", "Новоалександровский", "Расшеватская степь и посадки", 45.453, 41.203, LandCoverType.OLD_PLOWED),
        stavLeased("18", "01", "Новоалександровский", "Первый Новоалександровский", "СКОООР — Новоалександровское отделение", "г. Новоалександровск, ул. Ленина", 45.510, 41.150),
        stavLeased("18", "02", "Новоалександровский", "Второй Новоалександровский", "ООО «Экоинвест»", "ст. Григорополисская", 45.340, 41.110),

        // 26:19 Новоселицкий округ
        stavOdou("19", "Новоселицкий", "Долина Томузловки и бурьян", 44.765, 43.465, LandCoverType.OLD_PLOWED),
        stavLeased("19", "01", "Новоселицкий", "Первый Новоселицкий", "СКОООР — Новоселицкое отделение", "с. Новоселицкое", 44.720, 43.390),

        // 26:20 Петровский округ
        stavOdou("20", "Петровский", "Увалы Калауса — Светлоград", 45.279, 42.880, LandCoverType.TALL_WEEDS_VIRGIN),
        stavLeased("20", "01", "Петровский", "Первый Петровский", "СКОООР — Петровское отделение", "г. Светлоград, ул. Николаенко", 45.380, 42.960),
        stavLeased("20", "02", "Петровский", "Второй Петровский", "ООО «Экоинвест»", "с. Константиновское", 45.220, 42.790),

        // 26:21 Предгорный округ
        stavOdou("21", "Предгорный", "Суворовская — Боргустанские луга", 44.165, 42.655, LandCoverType.MIXED_AGRO_STEPPE),
        stavLeased("21", "01", "Предгорный", "Первый Предгорный", "СКОООР — Предгорное отделение", "ст. Ессентукская, ул. Гагарина", 44.080, 42.780),

        // 26:22 Советский округ
        stavOdou("22", "Советский", "Зеленокумск — Горькая Балка", 44.415, 43.915, LandCoverType.OLD_PLOWED),
        stavLeased("22", "01", "Советский", "Первый Советский", "СКОООР — Советское отделение", "г. Зеленокумск, ул. Мира", 44.470, 43.820),

        // 26:23 Степновский округ
        stavOdou("23", "Степновский", "Степное — Иргаклы и каналы", 44.285, 44.565, LandCoverType.SHELTERBELT),
        stavLeased("23", "01", "Степновский", "Первый Степновский", "СКОООР — Степновское отделение", "с. Степное", 44.240, 44.480),

        // 26:24 Труновский округ
        stavOdou("24", "Труновский", "Донское — Безопасное", 45.455, 42.025, LandCoverType.OLD_PLOWED),
        stavLeased("24", "01", "Труновский", "Первый Труновский", "СКОООР — Труновское отделение", "с. Донское, ул. Кооперативная", 45.490, 41.940),

        // 26:25 Туркменский округ
        stavOdou("25", "Туркменский", "Летняя Ставка — Казгулак", 45.425, 43.465, LandCoverType.TALL_WEEDS_VIRGIN),
        stavLeased("25", "01", "Туркменский", "Первый Туркменский", "СКОООР — Туркменское отделение", "с. Летняя Ставка", 45.480, 43.540),

        // 26:26 Шпаковский округ (Ставрополь / Михайловск)
        stavOdou("26", "Шпаковский", "Сенгилеевские склоны и Ставропольская возв.", 45.065, 41.785, LandCoverType.OLD_PLOWED),
        stavLeased("26", "01", "Шпаковский", "Первый Шпаковский", "СКОООР — Шпаковское отделение", "г. Ставрополь, ул. Мира 241 / Михайловск", 45.155, 42.080),
        stavLeased("26", "02", "Шпаковский", "Второй Шпаковский (Надежда — Старомарьевка)", "СКОООР / ООО «Экоинвест»", "с. Надежда / с. Старомарьевка", 45.095, 42.190),
        stavLeased("26", "03", "Шпаковский", "Третий Шпаковский (Верхнерусское — Пелагиада)", "СКОООР — Шпаковское отделение", "с. Пелагиада / Михайловск", 45.215, 41.970),

        // ==================== КРАСНОДАРСКИЙ КРАЙ (23) ====================
        OfficialGroundRecord(
            id = "krd_23_ustlabinsk", code = "23:35:10", districtNameRu = "Усть-Лабинский",
            nameRu = "ОДОУ Усть-Лабинский (Кубанская терраса)", nameEn = "Ust-Labinsky ODOU",
            region = RegionKrai.KRASNODAR, status = ZoneLegalStatus.PERMITTED_ODOU,
            operatorName = "Минприроды Краснодарского края", permitContact = "Госуслуги / mprkk.ru",
            centerLat = 45.2355, centerLon = 39.7610, halfLat = 0.014, halfLon = 0.020,
            dominantType = LandCoverType.OLD_PLOWED, landscapeNoteRu = "Бровка террасы, зябь, посадки",
        ),
        OfficialGroundRecord(
            id = "krd_23_dinskoe", code = "23:07:01", districtNameRu = "Динской",
            nameRu = "Динское охотхозяйство (ККОООР)", nameEn = "Dinskoye Hunting Ground",
            region = RegionKrai.KRASNODAR, status = ZoneLegalStatus.LEASED_HUNTING_GROUND,
            operatorName = "ККОООР — Динская районная организация", permitContact = "ст. Динская, ул. Красная 48",
            centerLat = 45.240, centerLon = 39.220, halfLat = 0.016, halfLon = 0.022,
            dominantType = LandCoverType.OLD_PLOWED, landscapeNoteRu = "Кубанские поля, лесополосы",
        ),
        OfficialGroundRecord(
            id = "krd_23_slavyanskoe", code = "23:27:01", districtNameRu = "Славянский",
            nameRu = "Славянское плавневое охотхозяйство (ККОООР)", nameEn = "Slavyanskoye Marsh Ground",
            region = RegionKrai.KRASNODAR, status = ZoneLegalStatus.LEASED_HUNTING_GROUND,
            operatorName = "ККОООР — Славянское отделение", permitContact = "г. Славянск-на-Кубани, ул. Отдельская 246",
            centerLat = 45.360, centerLon = 38.000, halfLat = 0.016, halfLon = 0.022,
            dominantType = LandCoverType.TALL_WEEDS_VIRGIN, landscapeNoteRu = "Приазовские плавни, фазан, утка",
        ),
        OfficialGroundRecord(
            id = "krd_23_tikhoretsk", code = "23:32:10", districtNameRu = "Тихорецкий",
            nameRu = "ОДОУ Тихорецкий (Челбасские дамбы)", nameEn = "Tikhoretsky ODOU",
            region = RegionKrai.KRASNODAR, status = ZoneLegalStatus.PERMITTED_ODOU,
            operatorName = "Минприроды Краснодарского края", permitContact = "Госуслуги / mprkk.ru",
            centerLat = 45.8715, centerLon = 40.0640, halfLat = 0.014, halfLon = 0.020,
            dominantType = LandCoverType.ARTIFICIAL_RELIEF, landscapeNoteRu = "Степные балки, дамбы, камыш",
        ),
        OfficialGroundRecord(
            id = "krd_23_kushchevskaya", code = "23:17:10", districtNameRu = "Кущёвский",
            nameRu = "ОДОУ Кущёвский (Ейские лесополосы)", nameEn = "Kushchevsky ODOU",
            region = RegionKrai.KRASNODAR, status = ZoneLegalStatus.PERMITTED_ODOU,
            operatorName = "Минприроды Краснодарского края", permitContact = "Госуслуги / mprkk.ru",
            centerLat = 46.5700, centerLon = 39.6790, halfLat = 0.014, halfLon = 0.020,
            dominantType = LandCoverType.SHELTERBELT, landscapeNoteRu = "Акациевые лесополосы и зябь",
        ),
        OfficialGroundRecord(
            id = "krd_23_novokubansky", code = "23:21:10", districtNameRu = "Новокубанский",
            nameRu = "ОДОУ Новокубанский (Урупские террасы)", nameEn = "Novokubansky ODOU",
            region = RegionKrai.KRASNODAR, status = ZoneLegalStatus.PERMITTED_ODOU,
            operatorName = "Минприроды Краснодарского края", permitContact = "Госуслуги / mprkk.ru",
            centerLat = 45.0850, centerLon = 41.0550, halfLat = 0.014, halfLon = 0.020,
            dominantType = LandCoverType.OLD_PLOWED, landscapeNoteRu = "Граница со Ставропольем, террасы Урупа",
        ),

        // ==================== РОСТОВСКАЯ, АСТРАХАНСКАЯ ОБЛ. И КАВКАЗ ====================
        OfficialGroundRecord(
            id = "ros_61_salsk", code = "61:34:01", districtNameRu = "Сальский",
            nameRu = "Сальское степное охотхозяйство (РОООиР)", nameEn = "Salsk Steppe Ground",
            region = RegionKrai.CUSTOM, status = ZoneLegalStatus.LEASED_HUNTING_GROUND,
            operatorName = "РОООиР — Сальское общество охотников", permitContact = "г. Сальск, ул. Ленина 42",
            centerLat = 46.470, centerLon = 41.550, halfLat = 0.018, halfLon = 0.024,
            dominantType = LandCoverType.OLD_PLOWED, landscapeNoteRu = "Сальские степи, русак, куропатка",
        ),
        OfficialGroundRecord(
            id = "ast_30_kamyzyak", code = "30:05:01", districtNameRu = "Камызякский",
            nameRu = "Камызякское охотхозяйство (Дельта Волги)", nameEn = "Volga Delta Ground",
            region = RegionKrai.CUSTOM, status = ZoneLegalStatus.LEASED_HUNTING_GROUND,
            operatorName = "Астраханское ООиР", permitContact = "г. Камызяк, ул. М. Горького",
            centerLat = 45.990, centerLon = 48.180, halfLat = 0.018, halfLon = 0.024,
            dominantType = LandCoverType.TALL_WEEDS_VIRGIN, landscapeNoteRu = "Раскаты Дельты Волги, гусь, утка, фазан",
        ),
        OfficialGroundRecord(
            id = "kchr_09_prikubansky", code = "09:07:10", districtNameRu = "Прикубанский (КЧР)",
            nameRu = "ОДОУ Прикубанский (предгорья КЧР)", nameEn = "KChR Prikubansky ODOU",
            region = RegionKrai.CUSTOM, status = ZoneLegalStatus.PERMITTED_ODOU,
            operatorName = "Управление охоты КЧР", permitContact = "г. Черкесск / Госуслуги",
            centerLat = 44.240, centerLon = 42.180, halfLat = 0.016, halfLon = 0.022,
            dominantType = LandCoverType.MIXED_AGRO_STEPPE, landscapeNoteRu = "Предгорья Кавказа, перепел, кеклик, заяц",
        ),
    )

    val allHuntingSpots: List<HuntingSpot> = allRecords.map { it.toHuntingSpot() }

    val allMacroZones: List<HuntingZonePolygon> = allRecords.map { it.toMacroZonePolygon() }

    fun findSpotById(id: String): HuntingSpot? = allHuntingSpots.firstOrNull { it.id == id }
}
