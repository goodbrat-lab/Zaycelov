package ru.zaycelov.app.data.ai

import okhttp3.OkHttpClient
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import ru.zaycelov.app.data.local.AppLanguage
import ru.zaycelov.app.data.local.HuntingMethod
import ru.zaycelov.app.data.local.UserSettings
import ru.zaycelov.app.domain.model.FieldWaypoint
import ru.zaycelov.app.domain.model.FieldWaypointType
import ru.zaycelov.app.domain.model.GeoPoint
import ru.zaycelov.app.domain.model.LandCoverType
import ru.zaycelov.app.domain.model.PrecipitationType
import ru.zaycelov.app.domain.model.WeatherSnapshot
import ru.zaycelov.app.ui.map.MapUiState

class Stage6AiRangerTest {

    @Test
    fun fieldNoteParserExtractsMultiplePoisWithSpeciesAndCropOverride() {
        val note = "Добыл фазана у камыша; оставил машину на съезде; видел 2 русака, поле озимь; лисья нора на склоне"
        val parsed = FieldNotePoiParser.parseNoteToCandidates(note, defaultSpeciesId = "hare_european")

        assertEquals(4, parsed.size)

        assertEquals(FieldWaypointType.GAME_HARVESTED, parsed[0].type)
        assertEquals("pheasant", parsed[0].speciesId)
        assertEquals(LandCoverType.TALL_WEEDS_VIRGIN, parsed[0].fieldCropOverride)

        assertEquals(FieldWaypointType.CAR_PARKING, parsed[1].type)
        assertEquals(null, parsed[1].speciesId)

        assertEquals(FieldWaypointType.HARE_FLUSH, parsed[2].type)
        assertEquals("hare_european", parsed[2].speciesId)
        assertEquals(LandCoverType.WINTER_CROPS, parsed[2].fieldCropOverride)

        assertEquals(FieldWaypointType.PREDATOR_DEN, parsed[3].type)
        assertEquals("fox_red", parsed[3].speciesId)
    }

    @Test
    fun huntContextBuilderIncludesSpeciesWeatherSolarAndWaypoints() {
        val state = MapUiState(
            heatmapGeoJson = "",
            isolinesGeoJson = "",
            zonesGeoJson = "",
            boundaryGeoJson = "",
            hourlyForecast = listOf(
                WeatherSnapshot(
                    hourOffset = 0,
                    isoTime = "2026-12-03T07:00",
                    epochMillis = 1_796_270_400_000L,
                    temperatureC = 2.5,
                    humidityPercent = 72,
                    precipitationMm = 0.0,
                    snowfallCm = 0.0,
                    snowDepthM = 0.06,
                    windSpeedMs = 9.4,
                    windDirectionDeg = 270.0,
                    weatherCode = 2,
                    precipitationType = PrecipitationType.NONE,
                    windGustsMs = 13.0,
                ),
            ),
            waypoints = listOf(
                FieldWaypoint(
                    id = "wp_1",
                    type = FieldWaypointType.CAR_PARKING,
                    title = "Машина у посадки",
                    location = GeoPoint(45.05, 41.95),
                    createdAtEpochMillis = 1L,
                ),
            ),
            userSettings = UserSettings(
                targetSpeciesId = "pheasant",
                huntingMethod = HuntingMethod.WITH_DOG,
            ),
        )

        val prompt = AiHuntContextBuilder.buildSystemPrompt(state, AppLanguage.RU)
        assertTrue(prompt.contains("Фазан"))
        assertTrue(prompt.contains("С собакой"))
        assertTrue(prompt.contains("9.4 м/с"))
        assertTrue(prompt.contains("Машина у посадки"))

        val offlineBrief = AiHuntContextBuilder.buildOfflineTacticalBriefing(state, AppLanguage.RU)
        assertTrue(offlineBrief.contains("ОФЛАЙН-БРИФИНГ"))
        assertTrue(offlineBrief.contains("против ветра"))
        assertTrue(offlineBrief.contains("Машина у посадки"))
    }

    @Test
    fun aiRangerClientResolvesEndpointsAndExtractsJwtTokens() {
        val client = AiRangerClient(OkHttpClient())

        val openAiCfg = AiRangerConfig(provider = AiProviderFamily.CHATGPT)
        assertEquals("https://api.openai.com/v1/chat/completions", client.resolveOpenAiEndpoint(openAiCfg))

        val openWebUiCfg = AiRangerConfig(
            provider = AiProviderFamily.CUSTOM_LOGIN_SERVER,
            serverBaseUrl = "https://my-ai.local/",
        )
        assertEquals("https://my-ai.local/api/chat/completions", client.resolveOpenAiEndpoint(openWebUiCfg))

        val jwt = client.extractTokenFromAuthResponse("""{"token":"eyJhbGciOiJIUzI1NiJ9.payload.sig","token_type":"Bearer"}""")
        assertNotNull(jwt)
        assertEquals("eyJhbGciOiJIUzI1NiJ9.payload.sig", jwt)

        // Verify December 2026 frontier model IDs (including Google Gemini 4 Hydrogen)
        assertEquals("gemini-4-hydrogen", AiProviderFamily.GEMINI.defaultModel)
        assertTrue(AiProviderFamily.GEMINI.availableModels.contains("gemini-4-hydrogen"))
        assertTrue(AiProviderFamily.GEMINI.availableModels.contains("gemini-4-neon"))
        assertTrue(AiProviderFamily.GEMINI.availableModels.contains("gemini-4-carbon"))
        assertEquals("gpt-6.2-sol", AiProviderFamily.CHATGPT.defaultModel)
        assertEquals("claude-sonnet-5-5", AiProviderFamily.CLAUDE.defaultModel)
    }
}
