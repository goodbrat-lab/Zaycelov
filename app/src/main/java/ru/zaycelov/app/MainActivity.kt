package ru.zaycelov.app

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Map
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.viewmodel.compose.viewModel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import ru.zaycelov.app.data.local.AppLanguage
import ru.zaycelov.app.data.update.AppUpdateManager
import ru.zaycelov.app.data.update.AppUpdateState
import ru.zaycelov.app.ui.LocalizedAppContent
import ru.zaycelov.app.ui.ai.AiRangerScreen
import ru.zaycelov.app.ui.ai.AiRangerViewModel
import ru.zaycelov.app.ui.compass.CompassScreen
import ru.zaycelov.app.ui.encyclopedia.GameEncyclopediaScreen
import ru.zaycelov.app.ui.map.MapScreen
import ru.zaycelov.app.ui.map.MapViewModel
import ru.zaycelov.app.ui.maps.OfflineMapsScreen
import ru.zaycelov.app.ui.maps.OfflineMapsViewModel
import ru.zaycelov.app.ui.onboarding.OnboardingScreen
import ru.zaycelov.app.ui.scenarios.ScenariosScreen
import ru.zaycelov.app.ui.scenarios.ScenariosViewModel
import ru.zaycelov.app.ui.settings.SettingsScreen
import ru.zaycelov.app.ui.settings.SettingsViewModel
import ru.zaycelov.app.ui.theme.ZaycelovTheme

/**
 * Clean 3-tab primary navigation (no nested tab overload!):
 * 1. Карта (Hunting Map + 1-tap Compass + 1-tap Maps/Settings sheet)
 * 2. Справочник (Illustrated Wildlife Guide + Okhotminimum + Literature Excerpts)
 * 3. ИИ Егерь (Dec 2026 Models + Account Sign-In + Field Note Parser)
 */
private enum class AppDestination {
    MAP,
    ENCYCLOPEDIA,
    AI_RANGER,
    SETTINGS,
}

private enum class MapSubOverlay {
    NONE,
    COMPASS_FULL,
    OFFLINE_MAPS,
    SCENARIOS,
    SETTINGS,
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val container = (application as ZaycelovApplication).container
        handleOAuthCallbackIntent(intent, container)

        setContent {
            ZaycelovRootApp(container = container)
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        val container = (application as ZaycelovApplication).container
        handleOAuthCallbackIntent(intent, container)
    }

    private fun handleOAuthCallbackIntent(intent: Intent?, container: AppContainer) {
        val data = intent?.data ?: return
        if (data.scheme == "zaycelov" && data.host == "oauth") {
            val code = data.getQueryParameter("code") ?: return
            lifecycleScope.launch {
                container.aiRangerClient.completeOpenRouterOAuthCode(code, container.aiCredentialsStore)
            }
        }
    }
}

@Composable
private fun ZaycelovRootApp(container: AppContainer) {
    val mapViewModel: MapViewModel = viewModel(factory = MapViewModel.factory(container))
    val aiRangerViewModel: AiRangerViewModel = viewModel(factory = AiRangerViewModel.factory(container))
    val offlineMapsViewModel: OfflineMapsViewModel = viewModel(factory = OfflineMapsViewModel.factory(container))
    val scenariosViewModel: ScenariosViewModel = viewModel(factory = ScenariosViewModel.factory(container))
    val settingsViewModel: SettingsViewModel = viewModel(factory = SettingsViewModel.factory(container))

    val userSettings by settingsViewModel.settings.collectAsStateWithLifecycle()
    val mapUiState by mapViewModel.uiState.collectAsStateWithLifecycle()
    val updateState by container.appUpdateManager.stateFlow.collectAsStateWithLifecycle()
    var currentTab by rememberSaveable { mutableStateOf(AppDestination.MAP) }
    var mapOverlay by rememberSaveable { mutableStateOf(MapSubOverlay.NONE) }
    var greetingShown by rememberSaveable { mutableStateOf(false) }
    val coroutineScope = rememberCoroutineScope()
    val isEn = userSettings.language == AppLanguage.EN

    // Personalized greeting once after onboarding is completed
    LaunchedEffect(userSettings.onboardingCompleted, userSettings.hunterName) {
        if (userSettings.onboardingCompleted && !greetingShown && userSettings.hunterName.isNotBlank()) {
            greetingShown = true
            val hour = java.util.Calendar.getInstance().get(java.util.Calendar.HOUR_OF_DAY)
            val salutation = when (hour) {
                in 4..11 -> "Доброе утро"
                in 12..17 -> "Добрый день"
                in 18..22 -> "Добрый вечер"
                else -> "Доброй охоты"
            }
            mapViewModel.showTransientMessage("$salutation, ${userSettings.hunterName}! Ни пуха, ни пера!")
        }
    }

    // Non-blocking background check for new GitHub Release on app startup
    LaunchedEffect(userSettings.githubRepoSlug) {
        if (userSettings.githubRepoSlug.contains("/") && !userSettings.githubRepoSlug.startsWith("YOUR_")) {
            delay(2_200L)
            container.appUpdateManager.checkForUpdatesAsync(
                repoSlug = userSettings.githubRepoSlug,
                silentOnUpToDate = true,
            )
        }
    }

    BackHandler(enabled = mapOverlay != MapSubOverlay.NONE) {
        mapOverlay = MapSubOverlay.NONE
    }

    LocalizedAppContent(language = userSettings.language) {
        ZaycelovTheme(darkTheme = userSettings.darkTheme) {
            if (!userSettings.onboardingCompleted) {
                OnboardingScreen(
                    initialName = userSettings.hunterName,
                    initialRegionId = userSettings.homeRegionId,
                    initialSpotId = userSettings.defaultSpotId,
                    initialSpeciesId = userSettings.targetSpeciesId,
                    initialMethod = userSettings.huntingMethod,
                    onComplete = { name, regionId, defaultSpotId, speciesId, method ->
                        coroutineScope.launch {
                            container.settingsDataStore.saveHunterProfile(
                                hunterName = name,
                                homeRegionId = regionId,
                                defaultSpotId = defaultSpotId,
                                targetSpeciesId = speciesId,
                                huntingMethod = method,
                                markOnboardingDone = true,
                            )
                            mapUiState.allSpots.firstOrNull { it.id == defaultSpotId }?.let { chosen ->
                                mapViewModel.selectSpot(chosen)
                            }
                        }
                    },
                    onSkip = {
                        coroutineScope.launch {
                            container.settingsDataStore.setOnboardingCompleted(true)
                        }
                    },
                )
                return@ZaycelovTheme
            }
            Scaffold(
                bottomBar = {
                    NavigationBar {
                        NavigationBarItem(
                            selected = currentTab == AppDestination.MAP,
                            onClick = {
                                currentTab = AppDestination.MAP
                                mapOverlay = MapSubOverlay.NONE
                            },
                            icon = { Icon(Icons.Default.Map, contentDescription = null) },
                            label = { Text(stringResource(R.string.nav_map), maxLines = 1, overflow = TextOverflow.Ellipsis) },
                        )
                        NavigationBarItem(
                            selected = currentTab == AppDestination.ENCYCLOPEDIA,
                            onClick = { currentTab = AppDestination.ENCYCLOPEDIA },
                            icon = { Icon(Icons.AutoMirrored.Filled.MenuBook, contentDescription = null) },
                            label = { Text(if (isEn) "Wildlife & Law" else "Справочник", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                        )
                        NavigationBarItem(
                            selected = currentTab == AppDestination.AI_RANGER,
                            onClick = { currentTab = AppDestination.AI_RANGER },
                            icon = { Icon(Icons.Default.AutoAwesome, contentDescription = null) },
                            label = { Text(if (isEn) "AI Ranger" else "ИИ Егерь", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                        )
                        NavigationBarItem(
                            selected = currentTab == AppDestination.SETTINGS,
                            onClick = {
                                currentTab = AppDestination.SETTINGS
                                mapOverlay = MapSubOverlay.NONE
                            },
                            icon = { Icon(Icons.Default.Settings, contentDescription = null) },
                            label = { Text(stringResource(R.string.nav_settings), maxLines = 1, overflow = TextOverflow.Ellipsis) },
                        )
                    }
                },
            ) { innerPadding ->
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding),
                ) {
                    TopInAppUpdateNotificationBanner(
                        updateState = updateState,
                        updateManager = container.appUpdateManager,
                    )

                    // Keep MapScreen permanently mounted so MapLibre OpenGL context is NEVER destroyed on tab switch!
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f),
                    ) {
                    MapScreen(
                        viewModel = mapViewModel,
                        onDeleteCustomSpot = { id ->
                            coroutineScope.launch {
                                container.spotsRepository.deleteCustomSpot(id)
                            }
                        },
                        onOpenOfflineMaps = { mapOverlay = MapSubOverlay.OFFLINE_MAPS },
                        onOpenScenarios = { mapOverlay = MapSubOverlay.SCENARIOS },
                        onOpenSettings = {
                            mapOverlay = MapSubOverlay.NONE
                            currentTab = AppDestination.SETTINGS
                        },
                        onOpenCompassFull = { mapOverlay = MapSubOverlay.COMPASS_FULL },
                        modifier = Modifier.fillMaxSize(),
                    )

                    if (currentTab == AppDestination.MAP && mapOverlay != MapSubOverlay.NONE) {
                        Surface(
                            modifier = Modifier.fillMaxSize(),
                            color = MaterialTheme.colorScheme.background,
                        ) {
                            when (mapOverlay) {
                                MapSubOverlay.COMPASS_FULL -> CompassScreen(
                                    mapUiState = mapUiState,
                                    language = userSettings.language,
                                    onClose = { mapOverlay = MapSubOverlay.NONE },
                                    modifier = Modifier.fillMaxSize(),
                                )

                                MapSubOverlay.OFFLINE_MAPS -> SubScreenWithBackBar(
                                    title = if (isEn) "Offline Maps RU (.img / .mbtiles / .osm)" else "Карты регионов РФ (.img / .mbtiles / .osm)",
                                    onBack = { mapOverlay = MapSubOverlay.NONE },
                                ) {
                                    OfflineMapsScreen(
                                        viewModel = offlineMapsViewModel,
                                        language = userSettings.language,
                                        activeSpotId = mapUiState.selectedSpot.id,
                                        activeSpotName = mapUiState.selectedSpot.name,
                                        activeSpotCenter = mapUiState.selectedSpot.center,
                                        onOpenMapItem = { map ->
                                            mapViewModel.openLocalOfflineMap(map)
                                            mapOverlay = MapSubOverlay.NONE
                                        },
                                        onOpenRegionCenter = { center ->
                                            mapViewModel.openLocalOfflineMapAt(center, true)
                                            mapOverlay = MapSubOverlay.NONE
                                        },
                                        modifier = Modifier.fillMaxSize(),
                                    )
                                }

                                MapSubOverlay.SCENARIOS -> SubScreenWithBackBar(
                                    title = stringResource(R.string.nav_scenarios),
                                    onBack = { mapOverlay = MapSubOverlay.NONE },
                                ) {
                                    ScenariosScreen(
                                        viewModel = scenariosViewModel,
                                        userSettings = userSettings,
                                        onOpenScenario = { scenario ->
                                            mapViewModel.openScenario(scenario)
                                            mapOverlay = MapSubOverlay.NONE
                                        },
                                        modifier = Modifier.fillMaxSize(),
                                    )
                                }

                                MapSubOverlay.SETTINGS -> SubScreenWithBackBar(
                                    title = stringResource(R.string.nav_settings),
                                    onBack = { mapOverlay = MapSubOverlay.NONE },
                                ) {
                                    SettingsScreen(
                                        viewModel = settingsViewModel,
                                        modifier = Modifier.fillMaxSize(),
                                    )
                                }

                                MapSubOverlay.NONE -> Unit
                            }
                        }
                    }

                    if (currentTab != AppDestination.MAP) {
                        Surface(
                            modifier = Modifier.fillMaxSize(),
                            color = MaterialTheme.colorScheme.background,
                        ) {
                            when (currentTab) {
                                AppDestination.ENCYCLOPEDIA -> GameEncyclopediaScreen(
                                    language = userSettings.language,
                                    activeSpeciesId = userSettings.targetSpeciesId,
                                    okHttpClient = container.okHttpClient,
                                    onSelectSpeciesForMap = { spId ->
                                        mapViewModel.setTargetSpeciesId(spId)
                                        currentTab = AppDestination.MAP
                                    },
                                    modifier = Modifier.fillMaxSize(),
                                )

                                AppDestination.AI_RANGER -> AiRangerScreen(
                                    viewModel = aiRangerViewModel,
                                    mapUiState = mapUiState,
                                    language = userSettings.language,
                                    onAddSuggestedPoiToMap = { candidate ->
                                        mapViewModel.addFieldWaypoint(
                                            type = candidate.type,
                                            speciesId = candidate.speciesId ?: userSettings.targetSpeciesId,
                                            notes = candidate.notes,
                                            fieldCropOverride = candidate.fieldCropOverride,
                                            useGpsLocation = false,
                                        )
                                    },
                                    onOpenAiSettings = { currentTab = AppDestination.SETTINGS },
                                    modifier = Modifier.fillMaxSize(),
                                )

                                AppDestination.SETTINGS -> SettingsScreen(
                                    viewModel = settingsViewModel,
                                    aiViewModel = aiRangerViewModel,
                                    modifier = Modifier.fillMaxSize(),
                                )

                                AppDestination.MAP -> Unit
                            }
                        }
                    }
                    }
                }
            }
        }
    }
}

@Composable
private fun TopInAppUpdateNotificationBanner(
    updateState: AppUpdateState,
    updateManager: AppUpdateManager,
) {
    when (updateState) {
        is AppUpdateState.UpdateAvailable -> {
            if (updateState.bannerDismissed) return
            Surface(
                color = MaterialTheme.colorScheme.primaryContainer,
                tonalElevation = 6.dp,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        imageVector = Icons.Default.SystemUpdate,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(22.dp),
                    )
                    Spacer(Modifier.width(8.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Доступна новая версия v${updateState.release.cleanVersion}!",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                        )
                        if (updateState.release.changelog.isNotBlank()) {
                            Text(
                                text = updateState.release.changelog.lineSequence().firstOrNull().orEmpty(),
                                style = MaterialTheme.typography.labelSmall,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                            )
                        }
                    }
                    Spacer(Modifier.width(6.dp))
                    Button(
                        onClick = { updateManager.downloadAndInstall(updateState.release) },
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                    ) {
                        Text("Обновить", style = MaterialTheme.typography.labelMedium)
                    }
                    IconButton(
                        onClick = { updateManager.dismissBanner() },
                        modifier = Modifier.size(28.dp),
                    ) {
                        Icon(Icons.Default.Close, contentDescription = null, modifier = Modifier.size(16.dp))
                    }
                }
            }
        }

        is AppUpdateState.Downloading -> {
            Surface(
                color = MaterialTheme.colorScheme.secondaryContainer,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                ) {
                    Text(
                        text = "Загрузка обновления v${updateState.release.cleanVersion}: ${(updateState.progress * 100).toInt()}%",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                    )
                    LinearProgressIndicator(
                        progress = { updateState.progress },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        }

        is AppUpdateState.ReadyToInstall -> {
            Surface(
                color = MaterialTheme.colorScheme.tertiaryContainer,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "✓ Обновление v${updateState.release.cleanVersion} скачано",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.weight(1f),
                    )
                    Button(
                        onClick = { updateManager.triggerPackageInstaller(updateState.apkFile) },
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                    ) {
                        Text("Установить", style = MaterialTheme.typography.labelMedium)
                    }
                }
            }
        }

        else -> Unit
    }
}

@Composable
private fun SubScreenWithBackBar(
    title: String,
    onBack: () -> Unit,
    content: @Composable () -> Unit,
) {
    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 6.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = null)
            }
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        HorizontalDivider()
        Box(modifier = Modifier.weight(1f)) {
            content()
        }
    }
}
