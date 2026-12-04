package ru.zaycelov.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import ru.zaycelov.app.data.knowledge.GameSpeciesCatalog
import ru.zaycelov.app.data.knowledge.OkhotminimumLibrary
import ru.zaycelov.app.ui.encyclopedia.WildlifePhotoLoader

class Stage8AiProxyAndEncyclopediaTest {

    @Test
    fun everySpeciesHasItsOwnUniqueAccurateLiteraryExcerptAndLookalikeGuide() {
        val allSpecies = GameSpeciesCatalog.allSpecies
        assertEquals(25, allSpecies.size)

        val excerpts = allSpecies.map { sp ->
            sp.id to OkhotminimumLibrary.getLiteraryExcerptForSpecies(sp.id)
        }
        // Every single species must have its OWN unique literary excerpt (zero shared copy-paste!)
        assertEquals(25, excerpts.map { it.second }.toSet().size)

        // Specifically verify marten, polecat, raccoon, raccoon_dog NEVER mention badger ("Барсук")!
        for (id in listOf("marten_stone_pine", "polecat_steppe", "raccoon", "raccoon_dog")) {
            val text = OkhotminimumLibrary.getLiteraryExcerptForSpecies(id)
            assertFalse("Species $id must not contain badger excerpt!", text.contains("Барсук"))
        }

        // Every species must have its own unique lookalike comparison block
        val comparisons = allSpecies.map { sp ->
            OkhotminimumLibrary.getLookalikeComparisonForSpecies(sp.id)
        }
        assertEquals(25, comparisons.toSet().size)
        assertTrue(comparisons.all { it.length >= 80 })
    }

    @Test
    fun wildlifePhotoLoaderResolvesCleanWikipediaTitlesForMallardAndCorsac() {
        val mallard = GameSpeciesCatalog.byId("mallard")
        val corsac = GameSpeciesCatalog.byId("fox_corsac")

        val mallardTitle = WildlifePhotoLoader.resolvePrimaryWikipediaTitle(mallard)
        val corsacTitle = WildlifePhotoLoader.resolvePrimaryWikipediaTitle(corsac)

        assertEquals("Mallard", mallardTitle)
        assertEquals("Corsac_fox", corsacTitle)

        // Every species must resolve to an ASCII Wikipedia title without parentheses or spaces
        for (sp in GameSpeciesCatalog.allSpecies) {
            val title = WildlifePhotoLoader.resolvePrimaryWikipediaTitle(sp)
            assertTrue("Title for ${sp.id} must be non-blank", title.isNotBlank())
            assertFalse("Title for ${sp.id} must not contain '(': $title", title.contains("("))
            assertFalse("Title for ${sp.id} must not contain spaces: $title", title.contains(" "))
        }
    }
}
