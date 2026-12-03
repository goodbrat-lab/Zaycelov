package ru.zaycelov.app.data.ai

import ru.zaycelov.app.domain.model.FieldWaypointType
import ru.zaycelov.app.domain.model.LandCoverType
import java.util.UUID

/**
 * Deterministic offline parser that converts free-text hunter field notes (typed or dictated via keyboard mic)
 * into structured [SuggestedPoiCandidate] items ready to add directly onto the map.
 */
object FieldNotePoiParser {

    private val speciesKeywords: List<Pair<String, List<String>>> = listOf(
        "hare_european" to listOf("русак", "заяц", "зайц", "косой", "hare"),
        "hare_mountain" to listOf("беляк"),
        "fox_red" to listOf("лиса", "лисиц", "лись", "рыжая", "fox"),
        "fox_corsac" to listOf("корсак", "corsac"),
        "jackal" to listOf("шакал", "jackal"),
        "wolf" to listOf("волк", "волч", "wolf"),
        "badger" to listOf("барсук", "барсуч", "badger"),
        "raccoon_dog" to listOf("енотовидн", "raccoon dog"),
        "raccoon" to listOf("полоскун", "енот", "raccoon"),
        "marten_stone_pine" to listOf("куниц", "marten"),
        "polecat_steppe" to listOf("хорь", "хорёк", "хорек", "polecat"),
        "marmot_bobak" to listOf("сурок", "байбак", "marmot"),
        "beaver_muskrat" to listOf("бобр", "бобер", "ондатр", "beaver", "muskrat"),
        "pheasant" to listOf("фазан", "pheasant"),
        "partridge_grey" to listOf("куропатк", "partridge"),
        "quail" to listOf("перепел", "quail"),
        "chukar" to listOf("кеклик", "каменная куропатка", "chukar"),
        "caucasian_snowcock" to listOf("улар", "snowcock"),
        "mallard" to listOf("крякв", "утк", "уток", "утка", "duck", "mallard"),
        "teal" to listOf("чирок", "чирк", "teal"),
        "goose_whitefronted" to listOf("гусь", "гус", "goose"),
        "pochard_coot" to listOf("лысух", "нырок", "гидроворона", "coot"),
        "woodcock" to listOf("вальдшнеп", "woodcock"),
        "snipe_corncrake" to listOf("бекас", "коростел", "гаршнеп", "дупель", "snipe"),
        "wood_pigeon" to listOf("вяхир", "витютен", "голуб", "горлиц", "pigeon", "dove"),
    )

    private val cropKeywords: List<Pair<LandCoverType, List<String>>> = listOf(
        LandCoverType.WINTER_CROPS to listOf("озим", "пшениц", "всходы", "winter wheat"),
        LandCoverType.OLD_PLOWED to listOf("пашн", "пахот", "перепахан", "зяб", "plowed"),
        LandCoverType.STUBBLE to listOf("стерн", "убран", "кукуруз", "подсолнеч", "stubble"),
        LandCoverType.SHELTERBELT to listOf("лесополос", "посадк", "лесок", "shelterbelt"),
        LandCoverType.TALL_WEEDS_VIRGIN to listOf("бурьян", "залеж", "целин", "камыш", "болот", "плавн", "fallow", "reed"),
        LandCoverType.ARTIFICIAL_RELIEF to listOf("дамб", "канал", "ров", "карьер", "балк", "овраг", "ravine"),
    )

    /**
     * Parses a multi-clause hunter note (e.g. "Добыл фазана у камыша; оставил машину на съезде; поле озимь")
     * into 1 or more structured POI candidates.
     */
    fun parseNoteToCandidates(rawText: String, defaultSpeciesId: String): List<SuggestedPoiCandidate> {
        val cleaned = rawText.trim()
        if (cleaned.isBlank()) return emptyList()

        // Split on semicolons or newlines if the hunter dictated several observations at once
        val clauses = cleaned
            .split(Regex("[;\n]+"))
            .map { it.trim() }
            .filter { it.length >= 3 }

        return clauses.mapNotNull { clause ->
            parseSingleClause(clause, defaultSpeciesId)
        }
    }

    private fun parseSingleClause(clause: String, defaultSpeciesId: String): SuggestedPoiCandidate? {
        val lower = clause.lowercase()

        val detectedSpecies = speciesKeywords.firstOrNull { (_, words) ->
            words.any { lower.contains(it) }
        }?.first

        val detectedCrop = cropKeywords.firstOrNull { (_, words) ->
            words.any { lower.contains(it) }
        }?.first

        val type = when {
            containsAny(lower, listOf("машин", "авто", "стоянк", "парковк", "нива", "уаз", "car", "park")) ->
                FieldWaypointType.CAR_PARKING

            containsAny(lower, listOf("добыл", "взял", "трофей", "стрельнул", "подстрелил", "harvest", "bagged")) ->
                FieldWaypointType.GAME_HARVESTED

            containsAny(lower, listOf("нора", "нору", "норы", "логово", "выводок хищн", "den")) ->
                FieldWaypointType.PREDATOR_DEN

            containsAny(lower, listOf("след", "малик", "жировк", "помёт", "помет", "натоптан", "track", "sign")) ->
                FieldWaypointType.TRACKS_FEEDING

            containsAny(lower, listOf("видел", "поднял", "подъём", "подъем", "выскочил", "взлетел", "сидел", "лёжк", "лежк", "flush", "saw")) ->
                FieldWaypointType.HARE_FLUSH

            detectedCrop != null ->
                FieldWaypointType.FIELD_NOTE

            detectedSpecies != null ->
                FieldWaypointType.HARE_FLUSH

            else ->
                FieldWaypointType.FIELD_NOTE
        }

        val speciesId = when (type) {
            FieldWaypointType.CAR_PARKING -> null
            FieldWaypointType.FIELD_NOTE -> detectedSpecies
            else -> detectedSpecies ?: defaultSpeciesId
        }

        val shortTitle = clause.take(48).trim().replaceFirstChar { it.uppercase() }
        return SuggestedPoiCandidate(
            id = "poi_cand_${UUID.randomUUID().toString().take(8)}",
            type = type,
            title = shortTitle,
            speciesId = speciesId,
            fieldCropOverride = detectedCrop,
            notes = clause,
        )
    }

    private fun containsAny(text: String, needles: List<String>): Boolean =
        needles.any { text.contains(it) }
}
