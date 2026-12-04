package ru.zaycelov.app.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import ru.zaycelov.app.AppContainer
import ru.zaycelov.app.BuildConfig
import ru.zaycelov.app.R
import ru.zaycelov.app.data.local.AppLanguage
import ru.zaycelov.app.data.local.SettingsDataStore
import ru.zaycelov.app.data.local.UserSettings
import ru.zaycelov.app.data.local.WindSpeedUnit
import ru.zaycelov.app.data.update.AppUpdateManager
import ru.zaycelov.app.data.update.AppUpdateState
import ru.zaycelov.app.domain.model.HeuristicWeights
import ru.zaycelov.app.ui.ai.AiAndProxySettingsSection
import ru.zaycelov.app.ui.ai.AiRangerViewModel
import java.util.Locale

class SettingsViewModel(
    private val settingsDataStore: SettingsDataStore,
    val appUpdateManager: AppUpdateManager,
) : ViewModel() {

    val settings: StateFlow<UserSettings> = settingsDataStore.settingsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), UserSettings())

    val updateState: StateFlow<AppUpdateState> = appUpdateManager.stateFlow

    fun updateWeights(transform: (HeuristicWeights) -> HeuristicWeights) {
        val updated = transform(settings.value.weights)
        viewModelScope.launch {
            settingsDataStore.updateWeights(updated)
        }
    }

    fun resetWeights() {
        viewModelScope.launch {
            settingsDataStore.resetWeights()
        }
    }

    fun setWindUnit(unit: WindSpeedUnit) {
        viewModelScope.launch {
            settingsDataStore.setWindUnit(unit)
        }
    }

    fun setLanguage(language: AppLanguage) {
        viewModelScope.launch {
            settingsDataStore.setLanguage(language)
        }
    }

    fun setShowHuntingZonesLayer(visible: Boolean) {
        viewModelScope.launch {
            settingsDataStore.setShowHuntingZonesLayer(visible)
        }
    }

    fun setCustomWmsOverlayUrl(url: String) {
        viewModelScope.launch {
            settingsDataStore.setCustomWmsOverlayUrl(url)
        }
    }

    fun setGithubRepoSlug(slug: String) {
        viewModelScope.launch {
            settingsDataStore.setGithubRepoSlug(slug)
        }
    }

    fun reopenOnboardingProfile() {
        viewModelScope.launch {
            settingsDataStore.setOnboardingCompleted(false)
        }
    }

    fun checkUpdatesNow(slug: String) {
        viewModelScope.launch {
            settingsDataStore.setGithubRepoSlug(slug)
            appUpdateManager.checkForUpdatesAsync(slug, silentOnUpToDate = false)
        }
    }

    companion object {
        fun factory(container: AppContainer): ViewModelProvider.Factory =
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T {
                    return SettingsViewModel(
                        settingsDataStore = container.settingsDataStore,
                        appUpdateManager = container.appUpdateManager,
                    ) as T
                }
            }
    }
}

@Composable
fun SettingsScreen(
    viewModel: SettingsViewModel,
    aiViewModel: AiRangerViewModel? = null,
    modifier: Modifier = Modifier,
) {
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val updateState by viewModel.updateState.collectAsStateWithLifecycle()
    val weights = settings.weights
    var repoSlugInput by rememberSaveable(settings.githubRepoSlug) { mutableStateOf(settings.githubRepoSlug) }

    Column(
        modifier = modifier
            .fillMaxSize()
            .imePadding()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Text(
            text = if (settings.language == AppLanguage.EN) "Settings & App Info" else "Настройки и о приложении",
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
        )

        // ==================== 0. HUNTER PROFILE CARD ====================
        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(14.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (settings.hunterName.isNotBlank()) "Профиль: ${settings.hunterName}" else "Профиль охотника",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                    )
                    Text(
                        text = "Имя, домашний регион и угодье по умолчанию",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                    )
                }
                OutlinedButton(onClick = viewModel::reopenOnboardingProfile) {
                    Text("Настроить")
                }
            }
        }

        // ==================== 1. AI RANGER & PROXY (SOCKS5 / HTTP) ====================
        aiViewModel?.let { aiVm ->
            AiAndProxySettingsSection(
                aiViewModel = aiVm,
                isEn = settings.language == AppLanguage.EN,
            )
        }

        // ==================== 2. APP INFO & OTA UPDATE FROM GITHUB CARD ====================
        Card(
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.secondaryContainer,
            ),
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Default.SystemUpdate,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                        )
                        Column {
                            Text(
                                text = "Обновление приложения",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                            )
                            Text(
                                text = "Текущая версия: v${BuildConfig.VERSION_NAME} (сборка ${BuildConfig.VERSION_CODE})",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                            )
                        }
                    }
                }

                OutlinedTextField(
                    value = repoSlugInput,
                    onValueChange = { repoSlugInput = it },
                    label = { Text("Репозиторий GitHub (owner/repo)") },
                    placeholder = { Text("username/Zaycelov") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )

                when (val st = updateState) {
                    AppUpdateState.Idle -> Unit
                    AppUpdateState.Checking -> {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                            Text("Проверка релизов на GitHub...", style = MaterialTheme.typography.bodySmall)
                        }
                    }

                    is AppUpdateState.UpToDate -> {
                        Text(
                            text = "✓ У вас установлена самая свежая версия (v${st.currentVersion}).",
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }

                    is AppUpdateState.UpdateAvailable -> {
                        val sizeStr = if (st.release.apkSizeBytes > 0L) {
                            " (%.1f МБ)".format(Locale.US, st.release.apkSizeBytes / (1024.0 * 1024.0))
                        } else {
                            ""
                        }
                        Text(
                            text = "Доступна новая версия: v${st.release.cleanVersion}$sizeStr",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary,
                        )
                        if (st.release.changelog.isNotBlank()) {
                            Text(
                                text = st.release.changelog.take(360),
                                style = MaterialTheme.typography.bodySmall,
                            )
                        }
                        Button(
                            onClick = { viewModel.appUpdateManager.downloadAndInstall(st.release) },
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Icon(Icons.Default.CloudDownload, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("Скачать и установить v${st.release.cleanVersion}")
                        }
                    }

                    is AppUpdateState.Downloading -> {
                        Text(
                            text = "Скачивание v${st.release.cleanVersion}: ${"%.1f".format(Locale.US, st.downloadedMb)} / ${"%.1f".format(Locale.US, st.totalMb)} МБ",
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.SemiBold,
                        )
                        LinearProgressIndicator(
                            progress = { st.progress },
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }

                    is AppUpdateState.ReadyToInstall -> {
                        Text(
                            text = "✓ Пакет v${st.release.cleanVersion} скачан и готов к установке!",
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary,
                        )
                        Button(
                            onClick = { viewModel.appUpdateManager.triggerPackageInstaller(st.apkFile) },
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text("Установить обновление APK")
                        }
                    }

                    is AppUpdateState.Error -> {
                        Text(
                            text = st.message,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error,
                        )
                    }
                }

                FilledTonalButton(
                    onClick = { viewModel.checkUpdatesNow(repoSlugInput) },
                    enabled = updateState !is AppUpdateState.Checking && updateState !is AppUpdateState.Downloading,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Проверить наличие обновлений")
                }
            }
        }

        // ==================== 2. MODEL WEIGHTS CARD ====================
        Card(
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.surfaceVariant,
            ),
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Text(
                    text = stringResource(R.string.settings_weights_title),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    text = stringResource(R.string.settings_weights_subtitle),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(modifier = Modifier.height(12.dp))

                WeightSliderRow(
                    label = stringResource(R.string.weight_dry_lowland),
                    value = weights.dryWarmLowlandWeight,
                    onValueChange = { v -> viewModel.updateWeights { it.copy(dryWarmLowlandWeight = v) } },
                )
                WeightSliderRow(
                    label = stringResource(R.string.weight_rain_highground),
                    value = weights.rainHighGroundWeight,
                    onValueChange = { v -> viewModel.updateWeights { it.copy(rainHighGroundWeight = v) } },
                )
                WeightSliderRow(
                    label = stringResource(R.string.weight_wind_leeward),
                    value = weights.strongWindLeewardWeight,
                    onValueChange = { v -> viewModel.updateWeights { it.copy(strongWindLeewardWeight = v) } },
                )
                WeightSliderRow(
                    label = stringResource(R.string.weight_frost_shelter),
                    value = weights.frostShelterWeight,
                    onValueChange = { v -> viewModel.updateWeights { it.copy(frostShelterWeight = v) } },
                )
                WeightSliderRow(
                    label = stringResource(R.string.weight_plowed_edge),
                    value = weights.oldPlowedOptimalBandWeight,
                    onValueChange = { v -> viewModel.updateWeights { it.copy(oldPlowedOptimalBandWeight = v) } },
                )
                WeightSliderRow(
                    label = stringResource(R.string.weight_shelterbelt_edge),
                    value = weights.coverAndEdgeWeight,
                    onValueChange = { v -> viewModel.updateWeights { it.copy(coverAndEdgeWeight = v) } },
                )
                WeightSliderRow(
                    label = stringResource(R.string.weight_feeding_penalty),
                    value = weights.openFeedingFieldPenaltyWeight,
                    onValueChange = { v -> viewModel.updateWeights { it.copy(openFeedingFieldPenaltyWeight = v) } },
                )

                Spacer(modifier = Modifier.height(8.dp))
                OutlinedButton(
                    onClick = viewModel::resetWeights,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(stringResource(R.string.reset_weights))
                }
            }
        }

        // ==================== 3. UNITS & LANGUAGE ====================
        Card(
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.surfaceVariant,
            ),
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(
                    text = stringResource(R.string.settings_units_title),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(stringResource(R.string.settings_wind_unit))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = settings.windUnit == WindSpeedUnit.MS,
                            onClick = { viewModel.setWindUnit(WindSpeedUnit.MS) },
                            label = { Text(stringResource(R.string.unit_ms)) },
                        )
                        FilterChip(
                            selected = settings.windUnit == WindSpeedUnit.KMH,
                            onClick = { viewModel.setWindUnit(WindSpeedUnit.KMH) },
                            label = { Text(stringResource(R.string.unit_kmh)) },
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(stringResource(R.string.settings_language))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = settings.language == AppLanguage.RU,
                            onClick = { viewModel.setLanguage(AppLanguage.RU) },
                            label = { Text(stringResource(R.string.lang_ru)) },
                        )
                        FilterChip(
                            selected = settings.language == AppLanguage.EN,
                            onClick = { viewModel.setLanguage(AppLanguage.EN) },
                            label = { Text(stringResource(R.string.lang_en)) },
                        )
                    }
                }
            }
        }

        // ==================== 4. HUNTING ZONES & WMS ====================
        Card(
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.surfaceVariant,
            ),
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(
                    text = stringResource(R.string.settings_zones_wms_title),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = stringResource(R.string.settings_show_zones_layer),
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.weight(1f),
                    )
                    Switch(
                        checked = settings.showHuntingZonesLayer,
                        onCheckedChange = viewModel::setShowHuntingZonesLayer,
                    )
                }
                OutlinedTextField(
                    value = settings.customWmsOverlayUrl,
                    onValueChange = viewModel::setCustomWmsOverlayUrl,
                    label = { Text(stringResource(R.string.settings_wms_url_label)) },
                    placeholder = { Text("https://.../wms?...&bbox={bbox-epsg-3857}") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
}

@Composable
private fun WeightSliderRow(
    label: String,
    value: Double,
    onValueChange: (Double) -> Unit,
) {
    Column(modifier = Modifier.padding(vertical = 4.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.weight(1f),
            )
            Text(
                text = "×${"%.2f".format(Locale.US, value)}",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.primary,
            )
        }
        Slider(
            value = value.toFloat(),
            onValueChange = { onValueChange(it.toDouble()) },
            valueRange = HeuristicWeights.MIN_USER_WEIGHT.toFloat()..HeuristicWeights.MAX_USER_WEIGHT.toFloat(),
        )
    }
}
