package ru.zaycelov.app.domain.logic

import ru.zaycelov.app.data.knowledge.GameSpeciesCatalog
import ru.zaycelov.app.domain.model.ActivityCycle
import ru.zaycelov.app.domain.model.ConfidenceLevel
import ru.zaycelov.app.domain.model.FieldWaypoint
import ru.zaycelov.app.domain.model.GameSpeciesProfile
import ru.zaycelov.app.domain.model.HeuristicWeights
import ru.zaycelov.app.domain.model.HotspotZone
import ru.zaycelov.app.domain.model.HuntingZonePolygon
import ru.zaycelov.app.domain.model.LandCoverHint
import ru.zaycelov.app.domain.model.LandCoverType
import ru.zaycelov.app.domain.model.LandformType
import ru.zaycelov.app.domain.model.PrecipitationType
import ru.zaycelov.app.domain.model.ProbabilityCell
import ru.zaycelov.app.domain.model.ProbabilityGrid
import ru.zaycelov.app.domain.model.TerrainCell
import ru.zaycelov.app.domain.model.TerrainGrid
import ru.zaycelov.app.domain.model.WeatherRegime
import ru.zaycelov.app.domain.model.WeatherSnapshot
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * Core deterministic probability engine predicting daytime bedding sites (лёжки) of the European hare
 * (*Lepus europaeus*) across Stavropol Krai and Krasnodar Krai.
 *
 * Encodes field-validated ethological rules (Formozov, Tomilova, Kuban & Stavropol hunting practice):
 * 1. Dry & warm weather -> cool, shaded lowlands, gullies (балки), northern aspects.
 * 2. Rain & dampness -> hares abandon soggy lowlands for dry knolls, slopes, shelterbelt edges, and tall weeds.
 * 3. Strong wind -> leeward slopes (подветренные склоны), ditches, shelterbelt wind-shadows; hares face into the wind.
 * 4. Frost & snow -> thermal micro-shelters: ravines, canals, overgrown ditches, leeward shelterbelts.
 * 5. Habitat tactics -> weathered old plowed soil peaking at 80–150 m from shelterbelt/edge; feeding fields
 *    (winter crops, stubble) avoided for daytime rest except right along cover transitions.
 */
class HareBeddingProbabilityEngine {

    fun evaluate(
        weather: WeatherSnapshot,
        terrain: TerrainGrid,
        landCoverHint: LandCoverHint,
        weights: HeuristicWeights = HeuristicWeights(),
        restrictedZones: List<HuntingZonePolygon> = emptyList(),
        targetSpeciesId: String = GameSpeciesCatalog.DEFAULT_SPECIES_ID,
        waypoints: List<FieldWaypoint> = emptyList(),
    ): ProbabilityGrid {
        val species = GameSpeciesCatalog.byId(targetSpeciesId)
        val isCustomSpecies = species.id != GameSpeciesCatalog.DEFAULT_SPECIES_ID
        val regime = classifyWeatherRegime(weather)
        val leewardAzimuthDeg = (weather.windDirectionDeg + 180.0) % 360.0
        val effectiveWindMs = max(weather.windSpeedMs, weather.windGustsMs * 0.78)
        val windStrengthFactor = computeWindStrengthFactor(effectiveWindMs)
        val dampnessFactor = computeDampnessFactor(weather)
        val wetSoilFactor = computeWetSoilFactor(weather)
        val frostFactor = computeFrostAndSnowFactor(weather)
        val dryWarmFactor = computeDryWarmFactor(weather, max(dampnessFactor, wetSoilFactor * 0.7), frostFactor)

        var maxProb = 0.0
        var sumProb = 0.0
        var insideCount = 0
        var bestCell: ProbabilityCell? = null

        val evaluatedCells = terrain.cells.map { cell ->
            val prohibitingZone = GeofenceSafetyChecker.findProhibitingZone(cell.center, restrictedZones)
            if (prohibitingZone != null) {
                ProbabilityCell(
                    row = cell.row,
                    col = cell.col,
                    center = cell.center,
                    probability = 0.0,
                    insidePolygon = cell.insidePolygon,
                    dominantFactorRu = "ОХОТА ЗАПРЕЩЕНА (${prohibitingZone.name})",
                    dominantFactorEn = "HUNTING PROHIBITED (${prohibitingZone.name})",
                )
            } else {
                val landType = FieldFeedbackEngine.resolveCropOverride(cell.center, waypoints)
                    ?: landCoverHint.resolveTypeForPoint(cell.center)
                val baseScored = scoreSingleCell(
                    cell = cell,
                    landType = landType,
                    hasEdgeShelterbelt = landCoverHint.hasEdgeShelterbelt,
                    weather = weather,
                    weights = weights,
                    leewardAzimuthDeg = leewardAzimuthDeg,
                    windStrengthFactor = windStrengthFactor,
                    dampnessFactor = dampnessFactor,
                    wetSoilFactor = wetSoilFactor,
                    frostFactor = frostFactor,
                    dryWarmFactor = dryWarmFactor,
                )
                val speciesScored = if (isCustomSpecies) {
                    adaptCellForSpecies(baseScored, cell, weather, species)
                } else {
                    baseScored
                }
                val (poiDelta, poiNote) = FieldFeedbackEngine.computeProbabilityDelta(
                    point = cell.center,
                    targetSpeciesId = species.id,
                    waypoints = waypoints,
                )
                val scored = if (poiDelta != 0.0) {
                    speciesScored.copy(
                        probability = (speciesScored.probability + poiDelta).coerceIn(MIN_PROBABILITY, MAX_PROBABILITY),
                        dominantFactorRu = poiNote ?: speciesScored.dominantFactorRu,
                    )
                } else {
                    speciesScored
                }

                if (cell.insidePolygon) {
                    sumProb += scored.probability
                    insideCount++
                    if (scored.probability > maxProb) {
                        maxProb = scored.probability
                        bestCell = scored
                    }
                }
                scored
            }
        }

        val meanProb = if (insideCount > 0) sumProb / insideCount else 0.0
        val confidence = determineConfidence(maxProb, weather.isDaytimeBeddingHours)
        val bestTerrainCell = bestCell?.let { terrain.cellAt(it.row, it.col) }
        val bestLandType = bestCell?.let { landCoverHint.resolveTypeForPoint(it.center) }
            ?: landCoverHint.dominantType

        val (rawExplRu, rawExplEn) = buildExplanation(
            confidence = confidence,
            regime = regime,
            weather = weather,
            bestTerrainCell = bestTerrainCell,
            bestLandType = bestLandType,
            hasEdgeShelter = landCoverHint.hasEdgeShelterbelt,
        )

        val (rawTacticRu, rawTacticEn) = buildTacticalAdvice(
            weather = weather,
            regime = regime,
            bestLandType = bestLandType,
        )

        val explanationRu = if (isCustomSpecies) "${species.nameRu} (${species.shotSizeRu}): $rawExplRu" else rawExplRu
        val explanationEn = if (isCustomSpecies) "${species.nameEn}: $rawExplEn" else rawExplEn
        val tacticRu = if (isCustomSpecies) "${species.huntingTacticsRu.substringBefore('.')}. $rawTacticRu" else rawTacticRu
        val tacticEn = if (isCustomSpecies) "${species.nameEn}: $rawTacticEn" else rawTacticEn

        val topHotspots = extractTopHotspots(evaluatedCells)

        return ProbabilityGrid(
            spotId = terrain.spotId,
            hourOffset = weather.hourOffset,
            rows = terrain.rows,
            cols = terrain.cols,
            minLat = terrain.minLat,
            maxLat = terrain.maxLat,
            minLon = terrain.minLon,
            maxLon = terrain.maxLon,
            cells = evaluatedCells,
            maxProbability = maxProb,
            meanProbability = meanProb,
            hotspotCenter = bestCell?.center,
            topHotspots = topHotspots,
            regime = regime,
            confidence = confidence,
            explanationRu = explanationRu,
            explanationEn = explanationEn,
            tacticalAdviceRu = tacticRu,
            tacticalAdviceEn = tacticEn,
        )
    }

    private fun extractTopHotspots(cells: List<ProbabilityCell>): List<HotspotZone> {
        val candidates = cells
            .filter { it.insidePolygon && it.probability > 0.05 }
            .sortedByDescending { it.probability }
        val selected = mutableListOf<HotspotZone>()
        for (cell in candidates) {
            if (selected.size >= 3) break
            val farEnough = selected.all { existing ->
                existing.center.distanceMetersTo(cell.center) >= HOTSPOT_MIN_SEPARATION_M
            }
            if (farEnough) {
                selected.add(
                    HotspotZone(
                        rank = selected.size + 1,
                        center = cell.center,
                        probability = cell.probability,
                        dominantFactorRu = cell.dominantFactorRu,
                        dominantFactorEn = cell.dominantFactorEn,
                    ),
                )
            }
        }
        return selected
    }

    private fun scoreSingleCell(
        cell: TerrainCell,
        landType: LandCoverType,
        hasEdgeShelterbelt: Boolean,
        weather: WeatherSnapshot,
        weights: HeuristicWeights,
        leewardAzimuthDeg: Double,
        windStrengthFactor: Double,
        dampnessFactor: Double,
        wetSoilFactor: Double,
        frostFactor: Double,
        dryWarmFactor: Double,
    ): ProbabilityCell {
        var score = BASE_NEUTRAL_SCORE
        var topFactorAbs = 0.0
        var topFactorRu = "базовый рельеф"
        var topFactorEn = "baseline relief"

        fun addContribution(delta: Double, labelRu: String, labelEn: String) {
            score += delta
            if (delta > topFactorAbs) {
                topFactorAbs = delta
                topFactorRu = labelRu
                topFactorEn = labelEn
            }
        }

        // 1. Dry & warm heuristic: lowlands, gullies (балки), shaded northern slopes
        if (dryWarmFactor > 0.05) {
            val lowlandAffinity = when (cell.landform) {
                LandformType.RAVINE -> DRY_RAVINE_BONUS
                LandformType.LOWLAND -> DRY_LOWLAND_BONUS
                LandformType.SLOPE -> if (cell.tpiM < 0.0) 0.08 else -0.04
                LandformType.PLAIN -> -0.02
                LandformType.HILLTOP -> DRY_HILLTOP_PENALTY
                LandformType.RIDGE -> DRY_RIDGE_PENALTY
            }
            // Northern/NE shade bonus (aspect near 25° = NNE)
            val shadeAlignment = cos(Math.toRadians(cell.aspectDegrees - SHADE_OPTIMAL_ASPECT_DEG))
            val slopePresence = (cell.slopeDegrees / 5.0).coerceIn(0.0, 1.0)
            val shadeBonus = shadeAlignment * slopePresence * DRY_SHADE_BONUS_MAX

            val dryDelta = dryWarmFactor * weights.dryWarmLowlandWeight * (lowlandAffinity + shadeBonus)
            addContribution(dryDelta, "тень и влага балки/низины", "shaded lowland/gully")
        }

        // 2. Rain, dampness & sticky wet soil inertia (past 12h rain / high soil moisture)
        val combinedWetness = max(dampnessFactor, wetSoilFactor * 0.85)
        if (combinedWetness > 0.05) {
            val reliefRainShift = when (cell.landform) {
                LandformType.RAVINE -> RAIN_WET_RAVINE_PENALTY
                LandformType.LOWLAND -> RAIN_WET_LOWLAND_PENALTY
                LandformType.PLAIN -> 0.02
                LandformType.SLOPE -> RAIN_SLOPE_DRAINAGE_BONUS
                LandformType.HILLTOP -> RAIN_HILLTOP_BONUS
                LandformType.RIDGE -> RAIN_RIDGE_BONUS
            }
            val wetCoverBonus = when (landType) {
                LandCoverType.SHELTERBELT -> RAIN_SHELTERBELT_BONUS
                LandCoverType.TALL_WEEDS_VIRGIN -> RAIN_TALL_WEEDS_BONUS
                LandCoverType.ARTIFICIAL_RELIEF -> 0.10
                LandCoverType.OLD_PLOWED -> RAIN_STICKY_PLOWED_PENALTY * max(1.0, wetSoilFactor * 1.35) // Wet chernozem sticks to paws
                else -> 0.0
            }
            val rainDelta = combinedWetness * weights.rainHighGroundWeight * (reliefRainShift + wetCoverBonus)
            addContribution(rainDelta, "сухой бугор/склон и укрытие от сырости", "dry high ground & rain cover")
        }

        // 3. Wind heuristic: leeward slopes (подветренная сторона), gullies, shelterbelt edges
        if (windStrengthFactor > 0.05) {
            val slopeEffectiveness = (cell.slopeDegrees / SLOPE_FOR_FULL_WIND_SHADOW_DEG).coerceIn(0.0, 1.0)
            val leeCos = cos(Math.toRadians(cell.aspectDegrees - leewardAzimuthDeg))
            // Leeward slopes (leeCos > 0) gain wind shadow; windward slopes (leeCos < 0) are blasted
            val slopeWindEffect = leeCos * slopeEffectiveness * WIND_SLOPE_LEEWARD_MAX

            val microShelterWind = when {
                cell.landform == LandformType.RAVINE -> 0.14
                cell.landform == LandformType.RIDGE && leeCos < 0.1 -> -0.18
                cell.landform == LandformType.PLAIN && cell.distanceToEdgeM > 160.0 -> -0.12
                else -> 0.0
            }
            val edgeWindBreak = if (hasEdgeShelterbelt && cell.distanceToEdgeM <= 110.0) {
                (1.0 - cell.distanceToEdgeM / 110.0) * WIND_EDGE_SHELTER_MAX
            } else {
                0.0
            }
            val windDelta = windStrengthFactor * weights.strongWindLeewardWeight *
                (slopeWindEffect + microShelterWind + edgeWindBreak)
            addContribution(windDelta, "подветренный склон / затишье", "leeward wind-shadow")
        }

        // 4. Frost & snow heuristic: deep ditches, ravines, canals, dense weeds, leeward cover
        if (frostFactor > 0.05) {
            val thermalRelief = when (cell.landform) {
                LandformType.RAVINE -> FROST_RAVINE_DITCH_BONUS
                LandformType.LOWLAND -> 0.10
                LandformType.SLOPE -> if (cos(Math.toRadians(cell.aspectDegrees - leewardAzimuthDeg)) > 0.0) 0.09 else -0.08
                LandformType.PLAIN -> FROST_OPEN_PLAIN_PENALTY
                LandformType.HILLTOP -> -0.12
                LandformType.RIDGE -> -0.18
            }
            val thermalCover = when (landType) {
                LandCoverType.TALL_WEEDS_VIRGIN -> FROST_WEEDS_BONUS
                LandCoverType.ARTIFICIAL_RELIEF -> FROST_CANAL_DAM_BONUS
                LandCoverType.SHELTERBELT -> 0.14
                else -> 0.0
            }
            val frostDelta = frostFactor * weights.frostShelterWeight * (thermalRelief + thermalCover)
            addContribution(frostDelta, "укрытие от мороза (канава/бурьян)", "frost shelter (ditch/weeds)")
        }

        // 5. Habitat & tactical distance heuristics (Section 3.3)
        when (landType) {
            LandCoverType.OLD_PLOWED -> {
                // Kuban/Stavropol classic: weathered plowed field 80–150 m from shelterbelt/edge in chernotrop
                val chernotropMultiplier = (1.0 - max(dampnessFactor, wetSoilFactor) * 0.78 - frostFactor * 0.35)
                    .coerceAtLeast(0.12)
                val bandBonus = if (hasEdgeShelterbelt) {
                    val distDiff = cell.distanceToEdgeM - PLOWED_OPTIMAL_EDGE_DIST_M
                    val bell = exp(-(distDiff * distDiff) / (2.0 * PLOWED_BAND_SIGMA_M * PLOWED_BAND_SIGMA_M))
                    PLOWED_PEAK_BAND_BONUS * bell
                } else {
                    0.10
                }
                val openCenterPenalty = if (cell.distanceToEdgeM > OPEN_FIELD_EXPOSURE_DIST_M) {
                    -((cell.distanceToEdgeM - OPEN_FIELD_EXPOSURE_DIST_M) / 250.0).coerceAtMost(0.22)
                } else {
                    0.0
                }
                val plowedDelta = weights.oldPlowedOptimalBandWeight *
                    (bandBonus * chernotropMultiplier + openCenterPenalty)
                addContribution(plowedDelta, "старая пахота (80–150 м от посадки)", "old plowed soil (80–150 m from edge)")
            }

            LandCoverType.SHELTERBELT -> {
                // Hare lies near the edge of the shelterbelt (instant escape into field in 1–2 leaps)
                val edgeProximity = if (cell.distanceToEdgeM <= SHELTERBELT_EDGE_ZONE_M) {
                    SHELTERBELT_EDGE_BONUS
                } else {
                    SHELTERBELT_INTERIOR_SCORE
                }
                addContribution(
                    weights.coverAndEdgeWeight * edgeProximity,
                    "край лесополосы",
                    "shelterbelt edge",
                )
            }

            LandCoverType.TALL_WEEDS_VIRGIN -> {
                addContribution(
                    weights.coverAndEdgeWeight * TALL_WEEDS_BASE_BONUS,
                    "целина / густой бурьян",
                    "virgin steppe & tall weeds",
                )
            }

            LandCoverType.ARTIFICIAL_RELIEF -> {
                addContribution(
                    weights.coverAndEdgeWeight * ARTIFICIAL_RELIEF_BASE_BONUS,
                    "дамба / канал / микрорельеф",
                    "dam / canal micro-relief",
                )
            }

            LandCoverType.WINTER_CROPS,
            LandCoverType.STUBBLE,
            -> {
                // Feeding stations: hare feeds here at night, leaves for daytime bedding nearby
                val transitionEdgeRelief = if (hasEdgeShelterbelt && cell.distanceToEdgeM < 55.0) 0.04 else 0.0
                val penalty = -weights.openFeedingFieldPenaltyWeight * FEEDING_FIELD_DAY_PENALTY + transitionEdgeRelief
                addContribution(penalty, "кормовое поле (жировка)", "feeding field")
            }

            LandCoverType.MIXED_AGRO_STEPPE -> {
                val edgeBonus = if (hasEdgeShelterbelt && cell.distanceToEdgeM in 40.0..170.0) 0.09 else -0.03
                addContribution(weights.coverAndEdgeWeight * edgeBonus, "кромка угодий", "habitat edge")
            }
        }

        // 6. Altitude preference (Section 3.1: plains to foothills up to ~500 m a.s.l.)
        if (cell.elevationM > OPTIMAL_MAX_ELEVATION_M) {
            val excessRatio = ((cell.elevationM - OPTIMAL_MAX_ELEVATION_M) / ELEVATION_FALLOFF_SPAN_M)
                .coerceIn(0.0, 1.0)
            score -= excessRatio * HIGH_ALTITUDE_MAX_PENALTY
        }

        // 7. Daytime vs nocturnal feeding activity adjustment (Section 3.1)
        val circadianMultiplier = if (weather.isDaytimeBeddingHours) {
            1.0
        } else {
            NOCTURNAL_BEDDING_FACTOR
        }

        val clampedProbability = (score * circadianMultiplier).coerceIn(MIN_PROBABILITY, MAX_PROBABILITY)

        return ProbabilityCell(
            row = cell.row,
            col = cell.col,
            center = cell.center,
            probability = clampedProbability,
            insidePolygon = cell.insidePolygon,
            dominantFactorRu = topFactorRu,
            dominantFactorEn = topFactorEn,
        )
    }

    fun classifyWeatherRegime(weather: WeatherSnapshot): WeatherRegime {
        val isFrostOrSnow = weather.temperatureC <= FROST_TEMP_THRESHOLD_C ||
            weather.precipitationType == PrecipitationType.SNOW ||
            weather.snowDepthM >= SNOW_COVER_THRESHOLD_M
        if (isFrostOrSnow) return WeatherRegime.FROST_SNOW

        val isRainOrDamp = weather.precipitationMm >= RAIN_RATE_THRESHOLD_MM_H ||
            weather.precipitationType in setOf(
                PrecipitationType.RAIN,
                PrecipitationType.HEAVY_RAIN,
                PrecipitationType.SLEET,
                PrecipitationType.DRIZZLE,
            ) ||
            (weather.humidityPercent >= DAMP_HUMIDITY_THRESHOLD_PCT && weather.temperatureC > 0.5)
        if (isRainOrDamp && weather.windSpeedMs < GALE_OVERRIDE_WIND_MS) {
            return WeatherRegime.RAIN_DAMP
        }

        if (weather.windSpeedMs >= STRONG_WIND_THRESHOLD_MS) {
            return WeatherRegime.STRONG_WIND
        }

        if (weather.temperatureC >= DRY_WARM_TEMP_THRESHOLD_C &&
            weather.humidityPercent < DRY_WARM_MAX_HUMIDITY_PCT &&
            weather.precipitationMm < 0.1
        ) {
            return WeatherRegime.DRY_WARM
        }

        return WeatherRegime.MILD_TRANSITION
    }

    private fun computeWindStrengthFactor(windSpeedMs: Double): Double =
        ((windSpeedMs - MODERATE_WIND_START_MS) / (STRONG_WIND_FULL_MS - MODERATE_WIND_START_MS))
            .coerceIn(0.0, 1.25)

    private fun computeDampnessFactor(weather: WeatherSnapshot): Double {
        if (weather.temperatureC <= -2.0 && weather.precipitationType == PrecipitationType.SNOW) return 0.0
        val precipComponent = (weather.precipitationMm / 2.0).coerceIn(0.0, 1.0)
        val humidityComponent = ((weather.humidityPercent - 78) / 20.0).coerceIn(0.0, 0.85)
        return max(precipComponent, humidityComponent).coerceIn(0.0, 1.2)
    }

    /**
     * Detects soggy/sticky chernozem soil after rainfall in the preceding 12 hours or high soil moisture.
     * Frozen ground (<= -2 °C) is hard and non-sticky.
     */
    private fun computeWetSoilFactor(weather: WeatherSnapshot): Double {
        if (weather.temperatureC <= -2.0) return 0.0
        val recentRainFactor = ((weather.recentPrecip12hMm - 1.5) / 6.0).coerceIn(0.0, 1.0)
        val soilMoistureFactor = ((weather.soilMoistureTop - 0.31) / 0.14).coerceIn(0.0, 1.0)
        return max(recentRainFactor, soilMoistureFactor).coerceIn(0.0, 1.1)
    }

    private fun computeFrostAndSnowFactor(weather: WeatherSnapshot): Double {
        val coldComponent = ((-weather.temperatureC - 2.0) / 10.0).coerceIn(0.0, 1.1)
        val snowComponent = max(
            (weather.snowfallCm / 1.0).coerceIn(0.0, 1.0),
            (weather.snowDepthM / 0.12).coerceIn(0.0, 1.0),
        )
        return max(coldComponent, snowComponent).coerceIn(0.0, 1.25)
    }

    private fun computeDryWarmFactor(
        weather: WeatherSnapshot,
        dampnessFactor: Double,
        frostFactor: Double,
    ): Double {
        if (dampnessFactor > 0.2 || frostFactor > 0.1 || weather.precipitationMm >= 0.15) return 0.0
        val warmth = ((weather.temperatureC - 6.0) / 14.0).coerceIn(0.0, 1.0)
        val dryness = ((78 - weather.humidityPercent) / 35.0).coerceIn(0.1, 1.0)
        return (warmth * dryness).coerceIn(0.0, 1.15)
    }

    private fun determineConfidence(
        maxProbability: Double,
        isDaytime: Boolean,
    ): ConfidenceLevel {
        if (!isDaytime) {
            return if (maxProbability >= 0.52) ConfidenceLevel.MEDIUM else ConfidenceLevel.LOW
        }
        return when {
            maxProbability >= HIGH_CONFIDENCE_THRESHOLD -> ConfidenceLevel.HIGH
            maxProbability >= MEDIUM_CONFIDENCE_THRESHOLD -> ConfidenceLevel.MEDIUM
            else -> ConfidenceLevel.LOW
        }
    }

    private fun buildExplanation(
        confidence: ConfidenceLevel,
        regime: WeatherRegime,
        weather: WeatherSnapshot,
        bestTerrainCell: TerrainCell?,
        bestLandType: LandCoverType,
        hasEdgeShelter: Boolean,
    ): Pair<String, String> {
        val confRu = when (confidence) {
            ConfidenceLevel.HIGH -> "Высокая вероятность"
            ConfidenceLevel.MEDIUM -> "Средняя вероятность"
            ConfidenceLevel.LOW -> "Низкая вероятность"
        }
        val confEn = when (confidence) {
            ConfidenceLevel.HIGH -> "High probability"
            ConfidenceLevel.MEDIUM -> "Medium probability"
            ConfidenceLevel.LOW -> "Low probability"
        }

        val landRu = when (bestLandType) {
            LandCoverType.OLD_PLOWED -> if (hasEdgeShelter && (bestTerrainCell?.distanceToEdgeM ?: 120.0) in 65.0..175.0) {
                "старая пахота (100–150 м от посадки)"
            } else {
                "старая пахота"
            }
            LandCoverType.SHELTERBELT -> "край лесополосы"
            LandCoverType.TALL_WEEDS_VIRGIN -> "целина и густой бурьян"
            LandCoverType.WINTER_CROPS -> "кромка озими у соседних укрытий"
            LandCoverType.STUBBLE -> "край стерни у посадки"
            LandCoverType.ARTIFICIAL_RELIEF -> "дамба / бровка канала"
            LandCoverType.MIXED_AGRO_STEPPE -> "переход поле–посадка"
        }

        val landEn = when (bestLandType) {
            LandCoverType.OLD_PLOWED -> "weathered plowed soil (100–150 m from tree line)"
            LandCoverType.SHELTERBELT -> "shelterbelt edge"
            LandCoverType.TALL_WEEDS_VIRGIN -> "virgin steppe & tall weeds"
            LandCoverType.WINTER_CROPS -> "winter crop border near cover"
            LandCoverType.STUBBLE -> "stubble edge near cover"
            LandCoverType.ARTIFICIAL_RELIEF -> "dam / canal bank"
            LandCoverType.MIXED_AGRO_STEPPE -> "field–shelterbelt transition"
        }

        val reliefRu = when {
            weather.windSpeedMs >= STRONG_WIND_THRESHOLD_MS ->
                "подветренный склон (${weather.leewardCompassRu()})"
            regime == WeatherRegime.RAIN_DAMP -> "сухая возвышенность / склон"
            regime == WeatherRegime.DRY_WARM -> "тенистая низина / балка"
            regime == WeatherRegime.FROST_SNOW -> "защищённая балка / канава"
            bestTerrainCell?.landform == LandformType.RAVINE -> "склон балки"
            bestTerrainCell?.landform == LandformType.HILLTOP -> "бровка бугра"
            else -> "спокойный микрорельеф"
        }

        val reliefEn = when {
            weather.windSpeedMs >= STRONG_WIND_THRESHOLD_MS ->
                "leeward slope (${weather.leewardCompassEn()})"
            regime == WeatherRegime.RAIN_DAMP -> "dry knoll / drained slope"
            regime == WeatherRegime.DRY_WARM -> "shaded lowland / gully"
            regime == WeatherRegime.FROST_SNOW -> "sheltered ditch / gully"
            else -> "micro-relief cover"
        }

        val weatherTagRu = buildString {
            append("${weather.temperatureC.roundToInt()}°C, ")
            append("ветер ${"%.1f".format(java.util.Locale.US, weather.windSpeedMs)} м/с ${weather.windCompassRu()}")
            if (weather.precipitationMm >= 0.15) {
                append(", осадки ${"%.1f".format(java.util.Locale.US, weather.precipitationMm)} мм/ч")
            }
            if (!weather.isDaytimeBeddingHours) {
                append(" • часы жировки")
            }
        }

        val weatherTagEn = buildString {
            append("${weather.temperatureC.roundToInt()}°C, ")
            append("wind ${"%.1f".format(java.util.Locale.US, weather.windSpeedMs)} m/s ${weather.windCompassEn()}")
            if (weather.precipitationMm >= 0.15) {
                append(", precip ${"%.1f".format(java.util.Locale.US, weather.precipitationMm)} mm/h")
            }
            if (!weather.isDaytimeBeddingHours) {
                append(" • feeding hours")
            }
        }

        return "$confRu: $landRu, $reliefRu, $weatherTagRu" to
            "$confEn: $landEn, $reliefEn, $weatherTagEn"
    }

    private fun buildTacticalAdvice(
        weather: WeatherSnapshot,
        regime: WeatherRegime,
        bestLandType: LandCoverType,
    ): Pair<String, String> {
        val ru = when {
            weather.windSpeedMs >= STRONG_WIND_THRESHOLD_MS ->
                "Русак лежит головой против ветра (${weather.windCompassRu()}) в затишье: проверяйте подветренные опушки и балки сбоку от ветра, готовясь к подъёму в 10–20 м."
            regime == WeatherRegime.RAIN_DAMP ->
                "В сырость заяц покинул низины и липкую пахоту: прочёсывайте сухие бугры, края лесополос и бурьян — русак подпускает вплотную."
            regime == WeatherRegime.FROST_SNOW ->
                "В мороз и снег ищите русака в канавах, балках с бурьяном и у дамб; обращайте внимание на «двойки» и скидки перед лёжкой."
            bestLandType in setOf(LandCoverType.WINTER_CROPS, LandCoverType.STUBBLE) ->
                "Озимь и стерня — место ночной жировки: обрежьте следы у кромки и ищите лёжку в 100–150 м на соседней пахоте или у края посадки."
            else ->
                "Держите дистанцию 80–150 м вдоль лесополосы по старой пахоте и бровкам балок; периодически останавливайтесь — затаившийся русак не выдерживает паузы."
        }

        val en = when {
            weather.windSpeedMs >= STRONG_WIND_THRESHOLD_MS ->
                "Hare beds facing into the ${weather.windCompassEn()} wind: work leeward edges and gullies cross-wind; expect close flushes."
            regime == WeatherRegime.RAIN_DAMP ->
                "In wet weather hares leave soggy gullies: check dry knolls, shelterbelt edges, and tall weeds."
            regime == WeatherRegime.FROST_SNOW ->
                "In frost/snow check ditches, reed canals, and dense weeds; watch for backtracking loops and side-leaps."
            else ->
                "Walk 80–150 m parallel to shelterbelts across weathered plowed soil and gully brows, pausing periodically to trigger tight-sitting hares."
        }

        return ru to en
    }

    private fun adaptCellForSpecies(
        base: ProbabilityCell,
        cell: TerrainCell,
        weather: WeatherSnapshot,
        species: GameSpeciesProfile,
    ): ProbabilityCell {
        var delta = 0.0
        var factorRu = base.dominantFactorRu
        var factorEn = base.dominantFactorEn

        // 1. Elevation belt fitness (e.g. Caucasian snowcock 1800-3800m, chukar 600-2600m, waterfowl lowlands)
        if (cell.elevationM < species.elevationMinM - 150.0 || cell.elevationM > species.elevationMaxM + 250.0) {
            delta -= 0.28
        } else if (cell.elevationM in species.elevationMinM..species.elevationMaxM) {
            delta += 0.08
        }

        // 2. Habitat geomorphology preference
        if (species.prefersWaterOrLowland) {
            when (cell.landform) {
                LandformType.RAVINE, LandformType.LOWLAND -> {
                    delta += 0.22
                    factorRu = "${species.nameRu}: низина / пойма / у воды"
                    factorEn = "${species.nameEn}: lowland / water edge"
                }
                LandformType.RIDGE, LandformType.HILLTOP -> delta -= 0.16
                else -> Unit
            }
        }
        if (species.prefersHighSunnyRidges) {
            val isSouthAspect = cell.aspectDegrees in 115.0..245.0
            if (cell.landform == LandformType.RIDGE || cell.landform == LandformType.HILLTOP || cell.normalizedRelief > 0.65) {
                delta += if (isSouthAspect) 0.28 else 0.18
                factorRu = "${species.nameRu}: солнечный гребень / верхний склон"
                factorEn = "${species.nameEn}: sunny upper ridge / slope"
            } else if (cell.landform == LandformType.RAVINE) {
                delta -= 0.14
            }
        }
        if (species.prefersShelterEdge && cell.distanceToEdgeM in 5.0..85.0) {
            delta += 0.14
        }

        // 3. Species diurnal activity cycle adjustment
        val hr = weather.localHourOfDay
        val cycleBoost = when (species.activityCycle) {
            ActivityCycle.DAWN_DUSK_FEEDING -> if (hr in 5..9 || hr in 15..19) 0.12 else -0.06
            ActivityCycle.CREPUSCULAR_NOCTURNAL -> if (hr >= 17 || hr <= 8) 0.14 else -0.05
            ActivityCycle.DIURNAL_SUNNY -> if (hr in 7..16 && weather.precipitationMm < 0.5) 0.12 else -0.08
            ActivityCycle.DAYTIME_BEDDING -> 0.0
        }
        delta += cycleBoost

        val adjusted = (base.probability + delta).coerceIn(MIN_PROBABILITY, MAX_PROBABILITY)
        return base.copy(
            probability = adjusted,
            dominantFactorRu = factorRu,
            dominantFactorEn = factorEn,
        )
    }

    companion object {
        // Baseline and probability bounds
        const val BASE_NEUTRAL_SCORE = 0.44
        const val MIN_PROBABILITY = 0.04
        const val MAX_PROBABILITY = 0.97

        // Confidence thresholds
        const val HIGH_CONFIDENCE_THRESHOLD = 0.68
        const val MEDIUM_CONFIDENCE_THRESHOLD = 0.45
        const val NOCTURNAL_BEDDING_FACTOR = 0.72

        // Weather regime thresholds
        const val DRY_WARM_TEMP_THRESHOLD_C = 8.0
        const val DRY_WARM_MAX_HUMIDITY_PCT = 75
        const val RAIN_RATE_THRESHOLD_MM_H = 0.2
        const val DAMP_HUMIDITY_THRESHOLD_PCT = 86
        const val MODERATE_WIND_START_MS = 3.5
        const val STRONG_WIND_THRESHOLD_MS = 6.0
        const val STRONG_WIND_FULL_MS = 10.5
        const val GALE_OVERRIDE_WIND_MS = 9.5
        const val FROST_TEMP_THRESHOLD_C = -4.0
        const val SNOW_COVER_THRESHOLD_M = 0.04

        // Dry & warm regime contributions
        const val DRY_RAVINE_BONUS = 0.24
        const val DRY_LOWLAND_BONUS = 0.18
        const val DRY_HILLTOP_PENALTY = -0.14
        const val DRY_RIDGE_PENALTY = -0.20
        const val DRY_SHADE_BONUS_MAX = 0.10
        const val SHADE_OPTIMAL_ASPECT_DEG = 25.0

        // Rain & damp regime contributions
        const val RAIN_WET_RAVINE_PENALTY = -0.28
        const val RAIN_WET_LOWLAND_PENALTY = -0.20
        const val RAIN_SLOPE_DRAINAGE_BONUS = 0.15
        const val RAIN_HILLTOP_BONUS = 0.22
        const val RAIN_RIDGE_BONUS = 0.19
        const val RAIN_SHELTERBELT_BONUS = 0.18
        const val RAIN_TALL_WEEDS_BONUS = 0.16
        const val RAIN_STICKY_PLOWED_PENALTY = -0.10

        // Strong wind regime contributions
        const val SLOPE_FOR_FULL_WIND_SHADOW_DEG = 5.5
        const val WIND_SLOPE_LEEWARD_MAX = 0.28
        const val WIND_EDGE_SHELTER_MAX = 0.16

        // Frost & snow regime contributions
        const val FROST_RAVINE_DITCH_BONUS = 0.24
        const val FROST_OPEN_PLAIN_PENALTY = -0.16
        const val FROST_WEEDS_BONUS = 0.18
        const val FROST_CANAL_DAM_BONUS = 0.18

        // Kuban & Stavropol tactical habitat constants (80–150 m from shelterbelt rule)
        const val PLOWED_OPTIMAL_EDGE_DIST_M = 115.0
        const val PLOWED_BAND_SIGMA_M = 65.0
        const val PLOWED_PEAK_BAND_BONUS = 0.22
        const val OPEN_FIELD_EXPOSURE_DIST_M = 270.0
        const val SHELTERBELT_EDGE_ZONE_M = 65.0
        const val SHELTERBELT_EDGE_BONUS = 0.19
        const val SHELTERBELT_INTERIOR_SCORE = 0.06
        const val TALL_WEEDS_BASE_BONUS = 0.17
        const val ARTIFICIAL_RELIEF_BASE_BONUS = 0.19
        const val FEEDING_FIELD_DAY_PENALTY = 0.22

        // Elevation preferences (up to 500 m a.s.l.)
        const val OPTIMAL_MAX_ELEVATION_M = 500.0
        const val ELEVATION_FALLOFF_SPAN_M = 500.0
        const val HIGH_ALTITUDE_MAX_PENALTY = 0.20

        // Minimum separation between Top-3 ranked hotspot pins (meters)
        const val HOTSPOT_MIN_SEPARATION_M = 350.0
    }
}
