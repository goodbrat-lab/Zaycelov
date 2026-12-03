package ru.zaycelov.app.data.ai

import ru.zaycelov.app.data.knowledge.GameSpeciesCatalog
import ru.zaycelov.app.data.local.AppLanguage
import ru.zaycelov.app.data.local.HuntingMethod
import ru.zaycelov.app.domain.model.FieldWaypointType
import ru.zaycelov.app.domain.model.ZoneLegalStatus
import ru.zaycelov.app.ui.map.MapUiState
import java.util.Locale
import kotlin.math.roundToInt

/**
 * Serializes the live map state (hunting ground, 4-point tactical sector, target species,
 * hunting method, weather, NOAA twilight, probability hotspots, and hunter POIs) into
 * compact prompts for LLMs, Web Session Bridge, or 100%-offline tactical briefings.
 */
object AiHuntContextBuilder {

    fun buildSystemPrompt(state: MapUiState, language: AppLanguage): String {
        val isEn = language == AppLanguage.EN
        val species = GameSpeciesCatalog.byId(state.userSettings.targetSpeciesId)
        val methodLabel = when (state.userSettings.huntingMethod) {
            HuntingMethod.STALKING_SOLO -> if (isEn) "Walk-up (solo/group)" else "Самотоп"
            HuntingMethod.WITH_DOG -> if (isEn) "With hunting dog" else "С собакой"
            HuntingMethod.BLIND_DECOY -> if (isEn) "Ambush / Blind" else "Засидка / Скрадок"
        }

        val sb = StringBuilder()
        if (isEn) {
            sb.appendLine("You are an experienced Senior Gamekeeper & Tactical Hunting Guide for Southern Russia & the North Caucasus (YUFO/SKFO).")
            sb.appendLine("Give concise, practical, legally compliant advice based strictly on the real field data below.")
            sb.appendLine("Always respect RF Hunting Rules (Order #477), safety distances, wind approach (into the wind), and Red Book restrictions.")
        } else {
            sb.appendLine("Ты — опытный старший егерь и тактик охоты по Югу России и Северному Кавказу (ЮФО и СКФО).")
            sb.appendLine("Давай чёткие, прикладные и законные рекомендации строго по фактическим данным участка ниже.")
            sb.appendLine("Обязательно учитывай Правила охоты РФ (Приказ №477), технику безопасности, заход против ветра и охрану краснокнижных видов.")
        }

        sb.appendLine()
        sb.appendLine("--- ФАКТИЧЕСКИЕ ДАННЫЕ УЧАСТКА ---")
        sb.appendLine("Участок / Сектор: ${state.selectedSpot.name} (${formatCoord(state.selectedSpot.center.lat)}, ${formatCoord(state.selectedSpot.center.lon)}), вершин контура: ${state.selectedSpot.polygon.size}")

        state.selectedMacroZone?.let { zone ->
            val statusStr = when (zone.status) {
                ZoneLegalStatus.PERMITTED_ODOU -> "ОДОУ (общедоступные угодья)"
                ZoneLegalStatus.LEASED_HUNTING_GROUND -> "Закреплённое / частное хозяйство"
                ZoneLegalStatus.PROHIBITED_OOPT_ZOOR -> "ЗАПРЕТ (ООПТ / Заказник / ЗООР)"
                ZoneLegalStatus.RESIDENTIAL_BUFFER_200M -> "Буфер населённого пункта (стрельба < 200 м запрещена)"
            }
            sb.appendLine("Выбранное охотхозяйство (макро-контур): ${zone.name} — $statusStr")
        }

        sb.appendLine("Целевой вид дичи: ${species.nameRu} (${species.latinName}, группа: ${species.subGroup.titleRu})")
        sb.appendLine("Способ охоты: $methodLabel")
        sb.appendLine("Основные биотопы и погода вида: ${species.habitatAndWeatherRu}")

        state.activeWeather?.let { w ->
            val windDir = cardinalRu(w.windDirectionDeg)
            val approachDir = cardinalRu((w.windDirectionDeg + 180.0) % 360.0)
            val snowCm = w.snowDepthM * 100.0
            sb.appendLine(
                String.format(
                    Locale.US,
                    "Погода (+%dч): %.1f°C, ветер %.1f м/с (%s, %.0f°; порывы %.1f м/с), осадки %.1f мм, снег %.0f см, влажность %d%%. Оптимальный заход на дичь: со стороны %s (против ветра).",
                    state.selectedHourOffset,
                    w.temperatureC,
                    w.windSpeedMs,
                    windDir,
                    w.windDirectionDeg,
                    w.windGustsMs,
                    w.precipitationMm,
                    snowCm,
                    w.humidityPercent,
                    approachDir,
                ),
            )
        } ?: sb.appendLine("Погода: данные ещё не загружены (офлайн).")

        val solar = state.solarLunarInfo
        sb.appendLine("Световой день (NOAA): рассвет ${solar.sunriseLabel}, закат ${solar.sunsetLabel}, сумерки ${solar.civilDawnLabel}–${solar.civilDuskLabel}, луна ${solar.moonIlluminationPercent}% (${solar.moonPhaseRu}).")

        state.activeProbabilityGrid?.let { grid ->
            val topHotspots = grid.topHotspots.take(3)
            sb.appendLine(
                String.format(
                    Locale.US,
                    "Расчётная модель поля: пиковая вероятность %.0f%%, средняя %.0f%%.",
                    grid.maxProbability * 100.0,
                    grid.meanProbability * 100.0,
                ),
            )
            if (topHotspots.isNotEmpty()) {
                sb.appendLine("Топ-3 точки концентрации:")
                topHotspots.forEachIndexed { idx, spot ->
                    sb.appendLine(
                        String.format(
                            Locale.US,
                            "  #%d: %.0f%% (%.5f, %.5f) — фактор: %s",
                            idx + 1,
                            spot.probability * 100.0,
                            spot.center.lat,
                            spot.center.lon,
                            spot.dominantFactorRu,
                        ),
                    )
                }
            }
        }

        if (state.waypoints.isNotEmpty()) {
            sb.appendLine("Метки охотника на участке (${state.waypoints.size}):")
            state.waypoints.take(10).forEach { wp ->
                val typeStr = when (wp.type) {
                    FieldWaypointType.GAME_HARVESTED -> "Добыл"
                    FieldWaypointType.HARE_FLUSH -> "Подъём/Видел"
                    FieldWaypointType.TRACKS_FEEDING -> "Следы/Жировка"
                    FieldWaypointType.CAR_PARKING -> "Стоянка авто"
                    FieldWaypointType.PREDATOR_DEN -> "Нора хищника"
                    FieldWaypointType.FIELD_NOTE -> "Заметка поля"
                }
                val notePart = wp.notes.takeIf { it.isNotBlank() }?.let { " [$it]" }.orEmpty()
                sb.appendLine("  - $typeStr: ${wp.title}$notePart (${formatCoord(wp.location.lat)}, ${formatCoord(wp.location.lon)})")
            }
        }

        return sb.toString().trim()
    }

    /**
     * Full combined prompt ready to copy & paste into any authorized Web Chat (Gemini, ChatGPT, Claude, DeepSeek, GigaChat).
     */
    fun buildWebBridgePrompt(state: MapUiState, userQuestion: String, language: AppLanguage): String {
        val context = buildSystemPrompt(state, language)
        val question = userQuestion.trim().ifBlank {
            if (language == AppLanguage.EN) {
                "Build a step-by-step tactical hunting route for this sector considering wind direction, top hotspots, and safety boundaries."
            } else {
                "Составь пошаговый тактический план обхода этого участка с учётом направления ветра, топ-точек, стоянки авто и техники безопасности."
            }
        }
        return "$context\n\n--- ЗАПРОС ОХОТНИКА ---\n$question"
    }

    /**
     * Deterministic 100%-offline tactical briefing when the hunter has zero cellular signal in the steppe.
     */
    fun buildOfflineTacticalBriefing(state: MapUiState, language: AppLanguage): String {
        val isEn = language == AppLanguage.EN
        val species = GameSpeciesCatalog.byId(state.userSettings.targetSpeciesId)
        val weather = state.activeWeather
        val grid = state.activeProbabilityGrid
        val top = grid?.topHotspots?.firstOrNull()
        val car = state.carParkingWaypoint

        val sb = StringBuilder()
        if (isEn) {
            sb.appendLine("OFFLINE TACTICAL BRIEFING (${species.nameEn})")
            sb.appendLine("Sector: ${state.selectedSpot.name}")
            if (weather != null) {
                val approachDeg = ((weather.windDirectionDeg + 180.0) % 360.0).roundToInt()
                sb.appendLine(
                    String.format(
                        Locale.US,
                        "• Wind: %.1f m/s from %.0f°. Start your walk from the leeward side (heading into %d°) so scent blows behind you.",
                        weather.windSpeedMs,
                        weather.windDirectionDeg,
                        approachDeg,
                    ),
                )
            }
            if (top != null) {
                sb.appendLine(
                    String.format(
                        Locale.US,
                        "• Primary Hotspot #1: %.0f%% at %.5f, %.5f (%s).",
                        top.probability * 100.0,
                        top.center.lat,
                        top.center.lon,
                        top.dominantFactorEn,
                    ),
                )
            }
            sb.appendLine("• Light window: ${state.solarLunarInfo.civilDawnLabel} – ${state.solarLunarInfo.civilDuskLabel} (sunrise ${state.solarLunarInfo.sunriseLabel}, sunset ${state.solarLunarInfo.sunsetLabel}).")
            if (car != null) {
                sb.appendLine("• Return anchor: Car Parking at ${formatCoord(car.location.lat)}, ${formatCoord(car.location.lon)} (lock target in Compass tab).")
            }
            return sb.toString().trim()
        }

        sb.appendLine("ОФЛАЙН-БРИФИНГ ЕГЕРЯ: ${species.nameRu}")
        sb.appendLine("Участок: ${state.selectedSpot.name}")
        state.selectedMacroZone?.let {
            sb.appendLine("• Угодья: ${it.name} (${if (it.status == ZoneLegalStatus.PROHIBITED_OOPT_ZOOR) "ВНИМАНИЕ: ЗАПРЕТНАЯ ЗОНА!" else "разрешённый контур"})")
        }
        if (weather != null) {
            val windCard = cardinalRu(weather.windDirectionDeg)
            val approachCard = cardinalRu((weather.windDirectionDeg + 180.0) % 360.0)
            val snowCm = weather.snowDepthM * 100.0
            sb.appendLine(
                String.format(
                    Locale.US,
                    "• Ветер: %.1f м/с (%s). Заходите со стороны %s (строго против ветра или в полветра), чтобы запах уходил за спину.",
                    weather.windSpeedMs,
                    windCard,
                    approachCard,
                ),
            )
            if (weather.windSpeedMs >= 8.0) {
                sb.appendLine("• Сильный ветер: проверяйте подветренные кромки лесополос, глубокие балки и складки рельефа — дичь лежит плотно.")
            } else if (snowCm >= 5.0) {
                sb.appendLine("• По снегу (%.0f см): идите по малику и жировочным переходам, делайте паузы 10–15 сек у краёв пашни и бурьяна.".format(Locale.US, snowCm))
            }
        }
        if (top != null) {
            sb.appendLine(
                String.format(
                    Locale.US,
                    "• Точка #1 (%.0f%%): %.5f, %.5f — %s.",
                    top.probability * 100.0,
                    top.center.lat,
                    top.center.lon,
                    top.dominantFactorRu,
                ),
            )
        }
        sb.appendLine("• Светлое время: ${state.solarLunarInfo.civilDawnLabel}–${state.solarLunarInfo.civilDuskLabel} (рассвет ${state.solarLunarInfo.sunriseLabel}, закат ${state.solarLunarInfo.sunsetLabel}).")
        if (car != null) {
            sb.appendLine("• Возврат: метка авто «${car.title}» сохранена — захватите её на вкладке «Компас».")
        } else {
            sb.appendLine("• Совет: поставьте метку «Стоянка авто» перед выходом в поле для безопасного возврата в сумерках.")
        }
        return sb.toString().trim()
    }

    private fun formatCoord(value: Double): String = String.format(Locale.US, "%.5f", value)

    private fun cardinalRu(degrees: Double): String {
        val dirs = listOf("С", "СВ", "В", "ЮВ", "Ю", "ЮЗ", "З", "СЗ")
        val normalized = ((degrees % 360.0) + 360.0) % 360.0
        val idx = ((normalized + 22.5) / 45.0).toInt() % 8
        return dirs[idx]
    }
}
