package ru.zaycelov.app.domain.logic

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import ru.zaycelov.app.domain.model.FieldWaypoint
import ru.zaycelov.app.domain.model.FieldWaypointType
import ru.zaycelov.app.domain.model.GeoPoint
import ru.zaycelov.app.domain.model.LandCoverType
import ru.zaycelov.app.ui.compass.evaluateWindApproachZone

class Stage5CompassAndPoiFeedbackTest {

    @Test
    fun fieldFeedbackEngine_boostsMatchingSpeciesHarvestAndPenalizesPredatorDenForPrey() {
        val pt = GeoPoint(45.100, 42.000)

        val hareHarvest = FieldWaypoint(
            id = "wp1",
            type = FieldWaypointType.GAME_HARVESTED,
            title = "Добыл русака",
            location = pt,
            speciesId = "hare_european",
        )
        val (boost, _) = FieldFeedbackEngine.computeProbabilityDelta(pt, "hare_european", listOf(hareHarvest))
        assertTrue("Confirmed harvest must boost nearby probability, got $boost", boost > 0.15)

        val foxDen = FieldWaypoint(
            id = "wp2",
            type = FieldWaypointType.PREDATOR_DEN,
            title = "Лисья нора",
            location = pt,
            speciesId = "fox_red",
        )
        val (harePenalty, _) = FieldFeedbackEngine.computeProbabilityDelta(pt, "hare_european", listOf(foxDen))
        assertTrue("Predator den must reduce hare bedding probability, got $harePenalty", harePenalty < -0.15)

        val (foxBoost, _) = FieldFeedbackEngine.computeProbabilityDelta(pt, "fox_red", listOf(foxDen))
        assertTrue("Predator den must boost fox hunting probability, got $foxBoost", foxBoost > 0.15)

        val cropNote = FieldWaypoint(
            id = "wp3",
            type = FieldWaypointType.FIELD_NOTE,
            title = "Посеяли озимь",
            location = pt,
            fieldCropOverride = LandCoverType.WINTER_CROPS,
        )
        assertEquals(LandCoverType.WINTER_CROPS, FieldFeedbackEngine.resolveCropOverride(pt, listOf(cropNote)))
    }

    @Test
    fun windApproachZone_classifiesIntoWindCrosswindAndDownwind() {
        // Wind blowing FROM North (0°): facing North (10°) = into wind (0)
        assertEquals(0, evaluateWindApproachZone(10f, 0.0))
        // Facing East (90°) = crosswind (1)
        assertEquals(1, evaluateWindApproachZone(90f, 0.0))
        // Facing South (185°) = wind at back (2)
        assertEquals(2, evaluateWindApproachZone(185f, 0.0))
    }
}
