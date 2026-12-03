package ru.zaycelov.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import ru.zaycelov.app.data.ai.AiProviderFamily
import ru.zaycelov.app.data.ai.AiProxyConfig
import ru.zaycelov.app.data.ai.AiProxyHttpClientBuilder
import ru.zaycelov.app.data.ai.AiProxyType
import ru.zaycelov.app.data.maps.MbtilesTileReader
import ru.zaycelov.app.data.spots.Mpr26OfficialMapHelper
import ru.zaycelov.app.data.spots.Mpr26TileInterceptor
import ru.zaycelov.app.data.spots.OfficialHuntingGroundsRegistry
import ru.zaycelov.app.data.spots.PresetSpotsCatalog
import ru.zaycelov.app.data.spots.PrivateHuntingGroundsCatalog

class Stage7UxMapsProxyTest {

    @Test
    fun officialRegistryCoversAll26StavropolDistrictsAndEliminatesCatalogDiscrepancy() {
        val records = OfficialHuntingGroundsRegistry.allRecords
        // Every district 26:01 .. 26:26 must have at least one official ODOU (:10) and unique IDs/codes
        for (district in 1..26) {
            val prefix = "26:%02d:".format(district)
            val districtRecords = records.filter { it.code.startsWith(prefix) }
            assertTrue("District $prefix missing from OfficialHuntingGroundsRegistry", districtRecords.isNotEmpty())
            assertTrue(
                "District $prefix must contain public ODOU (:10)",
                districtRecords.any { it.isPublicOdou },
            )
        }

        // Unique IDs and codes across the entire registry
        assertEquals(records.size, records.map { it.id }.toSet().size)
        assertEquals(records.size, records.map { it.code }.toSet().size)

        // PresetSpotsCatalog and PrivateHuntingGroundsCatalog both read from the single source of truth
        assertEquals(records.size, PresetSpotsCatalog.presets.size)
        assertEquals(records.size, PrivateHuntingGroundsCatalog.regionalLeasedGrounds.size)
    }

    @Test
    fun mpr26ChromaKeyStripsWhitePaperAndPreservesBordersAndZones() {
        // Pure white paper background outside hunting zones -> 100% transparent
        assertEquals(0, Mpr26TileInterceptor.computeOverlayAlphaForRgb(255, 255, 255))
        assertEquals(0, Mpr26TileInterceptor.computeOverlayAlphaForRgb(240, 242, 241))

        // Dark borders & `26:XX:YY` text codes -> crisp opaque visibility
        val borderAlpha = Mpr26TileInterceptor.computeOverlayAlphaForRgb(32, 32, 32)
        assertTrue("Expected crisp border alpha >= 230, got $borderAlpha", borderAlpha >= 230)

        // Coral pink ODOU fill -> translucent wash preserving satellite / topo details underneath
        val odouAlpha = Mpr26TileInterceptor.computeOverlayAlphaForRgb(250, 120, 130)
        assertTrue("Expected vivid zone alpha in 140..225, got $odouAlpha", odouAlpha in 140..225)

        // Pastel leased fill -> soft translucent wash
        val pastelAlpha = Mpr26TileInterceptor.computeOverlayAlphaForRgb(235, 220, 195)
        assertTrue("Expected pastel zone alpha in 120..180, got $pastelAlpha", pastelAlpha in 120..180)

        // Official URL templates must route through transparent PNG interceptor endpoints
        assertTrue(Mpr26OfficialMapHelper.URL_LAYER3_ZOOR_3857.contains("transparent3857"))
        assertTrue(Mpr26OfficialMapHelper.URL_LAYER3_ZOOR_3857.endsWith(".png"))
        assertTrue(Mpr26OfficialMapHelper.URL_LAYER1_REPROJECTED_3857.contains("reproject3857"))
        assertTrue(Mpr26OfficialMapHelper.URL_LAYER1_REPROJECTED_3857.endsWith(".png"))
    }

    @Test
    fun hdOfflineTileEnumeratorGeneratesZoom11To16ForHuntingGround() {
        // Shpakovsky ODOU 26:26:10 bounding box (~5x6 km)
        val tiles = MbtilesTileReader.enumerateTilesForBounds(
            minLat = 45.03,
            maxLat = 45.08,
            minLon = 41.91,
            maxLon = 41.99,
            minZoom = 11,
            maxZoom = 16,
            maxTiles = 900,
        )
        assertTrue("Expected non-empty HD tile list", tiles.isNotEmpty())
        assertTrue("Expected tiles capped at maxTiles", tiles.size <= 900)
        assertTrue("Expected Zoom 11 tiles", tiles.any { it.first == 11 })
        assertTrue("Expected Zoom 16 HD tiles", tiles.any { it.first == 16 })
    }

    @Test
    fun geminiHydrogenAndSelectiveAiProxyRoutingWorkCorrectly() {
        // Gemini 4 Hydrogen is present in both Gemini and OpenRouter catalogs
        assertEquals("gemini-4-hydrogen", AiProviderFamily.GEMINI.defaultModel)
        assertTrue(AiProviderFamily.QWEN_OPENROUTER.availableModels.contains("google/gemini-4-hydrogen"))

        // Foreign AI hosts must be routed through proxy when onlyForForeignAi = true
        assertTrue(AiProxyHttpClientBuilder.shouldProxyHost("generativelanguage.googleapis.com", onlyForForeignAi = true))
        assertTrue(AiProxyHttpClientBuilder.shouldProxyHost("api.openai.com", onlyForForeignAi = true))
        assertTrue(AiProxyHttpClientBuilder.shouldProxyHost("api.anthropic.com", onlyForForeignAi = true))
        assertTrue(AiProxyHttpClientBuilder.shouldProxyHost("openrouter.ai", onlyForForeignAi = true))

        // Russian hunting ministry maps, local offline server, and GigaChat must NOT be proxied
        assertFalse(AiProxyHttpClientBuilder.shouldProxyHost("mpr26.ru", onlyForForeignAi = true))
        assertFalse(AiProxyHttpClientBuilder.shouldProxyHost("mpr26.ru", onlyForForeignAi = false))
        assertFalse(AiProxyHttpClientBuilder.shouldProxyHost("local.zaycelov.map", onlyForForeignAi = false))
        assertFalse(AiProxyHttpClientBuilder.shouldProxyHost("gigachat.devices.sberbank.ru", onlyForForeignAi = true))

        // Proxy config validation
        assertFalse(AiProxyConfig(enabled = true, host = "", port = 1080).isValidConfigured)
        assertFalse(AiProxyConfig(enabled = true, host = "proxy.example.com", port = 0).isValidConfigured)
        assertTrue(
            AiProxyConfig(
                enabled = true,
                type = AiProxyType.SOCKS5,
                host = "proxy.example.com",
                port = 1080,
            ).isValidConfigured,
        )
    }
}
