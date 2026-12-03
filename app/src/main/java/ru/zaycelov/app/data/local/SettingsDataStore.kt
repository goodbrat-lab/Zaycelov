package ru.zaycelov.app.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.doublePreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import ru.zaycelov.app.BuildConfig
import ru.zaycelov.app.data.knowledge.GameSpeciesCatalog
import ru.zaycelov.app.data.spots.OfficialOverlayMode
import ru.zaycelov.app.domain.model.HeuristicWeights

private val Context.settingsDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "zaycelov_settings",
)

enum class WindSpeedUnit {
    MS,
    KMH,
}

enum class AppLanguage(val tag: String) {
    RU("ru"),
    EN("en"),
}

enum class HuntingMethod {
    /** Ходовая охота самотопом / троплением. */
    STALKING_SOLO,

    /** Охота с подружейной собакой (легавая, спаниель, гончая, норная). */
    WITH_DOG,

    /** Засидка / скрадок / с чучелами и манком. */
    BLIND_DECOY,
}

data class UserSettings(
    val weights: HeuristicWeights = HeuristicWeights(),
    val windUnit: WindSpeedUnit = WindSpeedUnit.MS,
    val language: AppLanguage = AppLanguage.RU,
    val huntingMethod: HuntingMethod = HuntingMethod.STALKING_SOLO,
    val targetSpeciesId: String = GameSpeciesCatalog.DEFAULT_SPECIES_ID,
    val darkTheme: Boolean = true,
    val showHuntingZonesLayer: Boolean = true,
    val officialOverlayMode: OfficialOverlayMode = OfficialOverlayMode.MPR26_ZOOR_OOPT,
    val officialOverlayOpacity: Float = 0.52f,
    val customWmsOverlayUrl: String = "",
    val githubRepoSlug: String = BuildConfig.GITHUB_REPO,
    val onboardingCompleted: Boolean = false,
    val hunterName: String = "",
    val homeRegionId: String = "26_stavropol",
    val defaultSpotId: String = "",
    val favoriteSpotIds: Set<String> = emptySet(),
)

class SettingsDataStore(
    private val context: Context,
) {
    val settingsFlow: Flow<UserSettings> = context.settingsDataStore.data.map { prefs ->
        UserSettings(
            weights = HeuristicWeights(
                dryWarmLowlandWeight = prefs[KEY_WEIGHT_DRY_LOWLAND]
                    ?: HeuristicWeights.DEFAULT_DRY_WARM_LOWLAND_WEIGHT,
                rainHighGroundWeight = prefs[KEY_WEIGHT_RAIN_HIGH]
                    ?: HeuristicWeights.DEFAULT_RAIN_HIGH_GROUND_WEIGHT,
                strongWindLeewardWeight = prefs[KEY_WEIGHT_WIND_LEEWARD]
                    ?: HeuristicWeights.DEFAULT_STRONG_WIND_LEEWARD_WEIGHT,
                frostShelterWeight = prefs[KEY_WEIGHT_FROST_SHELTER]
                    ?: HeuristicWeights.DEFAULT_FROST_SHELTER_WEIGHT,
                oldPlowedOptimalBandWeight = prefs[KEY_WEIGHT_PLOWED_BAND]
                    ?: HeuristicWeights.DEFAULT_OLD_PLOWED_BAND_WEIGHT,
                coverAndEdgeWeight = prefs[KEY_WEIGHT_COVER_EDGE]
                    ?: HeuristicWeights.DEFAULT_COVER_AND_EDGE_WEIGHT,
                openFeedingFieldPenaltyWeight = prefs[KEY_WEIGHT_FEEDING_PENALTY]
                    ?: HeuristicWeights.DEFAULT_FEEDING_FIELD_PENALTY_WEIGHT,
            ),
            windUnit = prefs[KEY_WIND_UNIT]?.let {
                runCatching { WindSpeedUnit.valueOf(it) }.getOrNull()
            } ?: WindSpeedUnit.MS,
            language = prefs[KEY_LANGUAGE]?.let {
                runCatching { AppLanguage.valueOf(it) }.getOrNull()
            } ?: AppLanguage.RU,
            huntingMethod = prefs[KEY_HUNTING_METHOD]?.let {
                runCatching { HuntingMethod.valueOf(it) }.getOrNull()
            } ?: HuntingMethod.STALKING_SOLO,
            targetSpeciesId = prefs[KEY_TARGET_SPECIES_ID] ?: GameSpeciesCatalog.DEFAULT_SPECIES_ID,
            darkTheme = prefs[KEY_DARK_THEME] ?: true,
            showHuntingZonesLayer = prefs[KEY_SHOW_ZONES_LAYER] ?: true,
            officialOverlayMode = prefs[KEY_OFFICIAL_OVERLAY_MODE]?.let {
                runCatching { OfficialOverlayMode.valueOf(it) }.getOrNull()
            } ?: OfficialOverlayMode.MPR26_ZOOR_OOPT,
            officialOverlayOpacity = (prefs[KEY_OFFICIAL_OVERLAY_OPACITY] ?: 0.52f).coerceIn(0.15f, 0.90f),
            customWmsOverlayUrl = prefs[KEY_CUSTOM_WMS_URL] ?: "",
            githubRepoSlug = prefs[KEY_GITHUB_REPO_SLUG]?.takeIf { it.isNotBlank() } ?: BuildConfig.GITHUB_REPO,
            onboardingCompleted = prefs[KEY_ONBOARDING_COMPLETED] ?: false,
            hunterName = prefs[KEY_HUNTER_NAME] ?: "",
            homeRegionId = prefs[KEY_HOME_REGION_ID] ?: "26_stavropol",
            defaultSpotId = prefs[KEY_DEFAULT_SPOT_ID] ?: "",
            favoriteSpotIds = prefs[KEY_FAVORITE_SPOT_IDS] ?: emptySet(),
        )
    }

    suspend fun updateWeights(weights: HeuristicWeights) {
        context.settingsDataStore.edit { prefs ->
            prefs[KEY_WEIGHT_DRY_LOWLAND] = weights.dryWarmLowlandWeight
            prefs[KEY_WEIGHT_RAIN_HIGH] = weights.rainHighGroundWeight
            prefs[KEY_WEIGHT_WIND_LEEWARD] = weights.strongWindLeewardWeight
            prefs[KEY_WEIGHT_FROST_SHELTER] = weights.frostShelterWeight
            prefs[KEY_WEIGHT_PLOWED_BAND] = weights.oldPlowedOptimalBandWeight
            prefs[KEY_WEIGHT_COVER_EDGE] = weights.coverAndEdgeWeight
            prefs[KEY_WEIGHT_FEEDING_PENALTY] = weights.openFeedingFieldPenaltyWeight
        }
    }

    suspend fun resetWeights() {
        updateWeights(HeuristicWeights())
    }

    suspend fun setWindUnit(unit: WindSpeedUnit) {
        context.settingsDataStore.edit { it[KEY_WIND_UNIT] = unit.name }
    }

    suspend fun setLanguage(language: AppLanguage) {
        context.settingsDataStore.edit { it[KEY_LANGUAGE] = language.name }
    }

    suspend fun setHuntingMethod(method: HuntingMethod) {
        context.settingsDataStore.edit { it[KEY_HUNTING_METHOD] = method.name }
    }

    suspend fun setTargetSpeciesId(speciesId: String) {
        context.settingsDataStore.edit { it[KEY_TARGET_SPECIES_ID] = speciesId }
    }

    suspend fun setDarkTheme(dark: Boolean) {
        context.settingsDataStore.edit { it[KEY_DARK_THEME] = dark }
    }

    suspend fun setShowHuntingZonesLayer(visible: Boolean) {
        context.settingsDataStore.edit { it[KEY_SHOW_ZONES_LAYER] = visible }
    }

    suspend fun setOfficialOverlayMode(mode: OfficialOverlayMode) {
        context.settingsDataStore.edit { it[KEY_OFFICIAL_OVERLAY_MODE] = mode.name }
    }

    suspend fun setOfficialOverlayOpacity(opacity: Float) {
        context.settingsDataStore.edit { it[KEY_OFFICIAL_OVERLAY_OPACITY] = opacity.coerceIn(0.15f, 0.90f) }
    }

    suspend fun setCustomWmsOverlayUrl(url: String) {
        context.settingsDataStore.edit {
            it[KEY_CUSTOM_WMS_URL] = url.trim()
            if (url.isNotBlank()) {
                it[KEY_OFFICIAL_OVERLAY_MODE] = OfficialOverlayMode.CUSTOM_WMS.name
            }
        }
    }

    suspend fun setGithubRepoSlug(slug: String) {
        val clean = slug.trim()
            .removePrefix("https://github.com/")
            .removePrefix("http://github.com/")
            .trim('/')
        context.settingsDataStore.edit {
            it[KEY_GITHUB_REPO_SLUG] = clean
        }
    }

    suspend fun saveHunterProfile(
        hunterName: String,
        homeRegionId: String,
        defaultSpotId: String,
        targetSpeciesId: String,
        huntingMethod: HuntingMethod,
        markOnboardingDone: Boolean = true,
    ) {
        context.settingsDataStore.edit { prefs ->
            prefs[KEY_HUNTER_NAME] = hunterName.trim()
            prefs[KEY_HOME_REGION_ID] = homeRegionId
            if (defaultSpotId.isNotBlank()) {
                prefs[KEY_DEFAULT_SPOT_ID] = defaultSpotId
                val favs = prefs[KEY_FAVORITE_SPOT_IDS].orEmpty() + defaultSpotId
                prefs[KEY_FAVORITE_SPOT_IDS] = favs
            }
            prefs[KEY_TARGET_SPECIES_ID] = targetSpeciesId
            prefs[KEY_HUNTING_METHOD] = huntingMethod.name
            if (markOnboardingDone) {
                prefs[KEY_ONBOARDING_COMPLETED] = true
            }
        }
    }

    suspend fun setDefaultSpotId(spotId: String) {
        context.settingsDataStore.edit { prefs ->
            prefs[KEY_DEFAULT_SPOT_ID] = spotId
            if (spotId.isNotBlank()) {
                prefs[KEY_FAVORITE_SPOT_IDS] = prefs[KEY_FAVORITE_SPOT_IDS].orEmpty() + spotId
            }
        }
    }

    suspend fun toggleFavoriteSpot(spotId: String) {
        context.settingsDataStore.edit { prefs ->
            val current = prefs[KEY_FAVORITE_SPOT_IDS].orEmpty()
            prefs[KEY_FAVORITE_SPOT_IDS] = if (spotId in current) current - spotId else current + spotId
        }
    }

    suspend fun setOnboardingCompleted(done: Boolean) {
        context.settingsDataStore.edit { it[KEY_ONBOARDING_COMPLETED] = done }
    }

    companion object {
        private val KEY_WEIGHT_DRY_LOWLAND = doublePreferencesKey("weight_dry_lowland")
        private val KEY_WEIGHT_RAIN_HIGH = doublePreferencesKey("weight_rain_high")
        private val KEY_WEIGHT_WIND_LEEWARD = doublePreferencesKey("weight_wind_leeward")
        private val KEY_WEIGHT_FROST_SHELTER = doublePreferencesKey("weight_frost_shelter")
        private val KEY_WEIGHT_PLOWED_BAND = doublePreferencesKey("weight_plowed_band")
        private val KEY_WEIGHT_COVER_EDGE = doublePreferencesKey("weight_cover_edge")
        private val KEY_WEIGHT_FEEDING_PENALTY = doublePreferencesKey("weight_feeding_penalty")
        private val KEY_WIND_UNIT = stringPreferencesKey("wind_unit")
        private val KEY_LANGUAGE = stringPreferencesKey("app_language")
        private val KEY_HUNTING_METHOD = stringPreferencesKey("hunting_method")
        private val KEY_TARGET_SPECIES_ID = stringPreferencesKey("target_species_id")
        private val KEY_DARK_THEME = booleanPreferencesKey("dark_theme")
        private val KEY_SHOW_ZONES_LAYER = booleanPreferencesKey("show_hunting_zones_layer")
        private val KEY_OFFICIAL_OVERLAY_MODE = stringPreferencesKey("official_overlay_mode")
        private val KEY_OFFICIAL_OVERLAY_OPACITY = floatPreferencesKey("official_overlay_opacity")
        private val KEY_CUSTOM_WMS_URL = stringPreferencesKey("custom_wms_overlay_url")
        private val KEY_GITHUB_REPO_SLUG = stringPreferencesKey("github_repo_slug")
        private val KEY_ONBOARDING_COMPLETED = booleanPreferencesKey("onboarding_completed")
        private val KEY_HUNTER_NAME = stringPreferencesKey("hunter_name")
        private val KEY_HOME_REGION_ID = stringPreferencesKey("home_region_id")
        private val KEY_DEFAULT_SPOT_ID = stringPreferencesKey("default_spot_id")
        private val KEY_FAVORITE_SPOT_IDS = stringSetPreferencesKey("favorite_spot_ids")
    }
}
