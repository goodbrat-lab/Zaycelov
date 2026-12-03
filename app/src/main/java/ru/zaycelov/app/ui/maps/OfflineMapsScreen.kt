package ru.zaycelov.app.ui.maps

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.FileOpen
import androidx.compose.material.icons.filled.Map
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import ru.zaycelov.app.AppContainer
import ru.zaycelov.app.data.local.AppLanguage
import ru.zaycelov.app.data.maps.FederalDistrict
import ru.zaycelov.app.data.maps.InstalledLocalMap
import ru.zaycelov.app.data.maps.LocalMapFormat
import ru.zaycelov.app.data.maps.LocalMapsRepository
import ru.zaycelov.app.data.maps.RegionMapPack
import ru.zaycelov.app.data.maps.SouthCaucasusRegionsCatalog
import ru.zaycelov.app.domain.model.GeoPoint
import java.io.InputStream

data class OfflineMapsUiState(
    val downloadingRegionId: String? = null,
    val downloadProgress: Float = 0f,
    val statusBanner: String? = null,
)

class OfflineMapsViewModel(
    private val localMapsRepository: LocalMapsRepository,
) : ViewModel() {

    val installedMaps: StateFlow<List<InstalledLocalMap>> = localMapsRepository.installedMapsFlow

    private val _uiState = MutableStateFlow(OfflineMapsUiState())
    val uiState: StateFlow<OfflineMapsUiState> = _uiState.asStateFlow()

    fun downloadHighDetailSpot(spotId: String, spotTitle: String, center: GeoPoint, isSatellite: Boolean) {
        if (_uiState.value.downloadingRegionId != null) return
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    downloadingRegionId = spotId,
                    downloadProgress = 0.02f,
                    statusBanner = "Загрузка HD-карты (Zoom 11–16): $spotTitle…",
                )
            }
            runCatching {
                localMapsRepository.downloadHighDetailSpotPack(
                    spotId = spotId,
                    spotTitle = spotTitle,
                    center = center,
                    isSatellite = isSatellite,
                ) { done, total ->
                    val frac = if (total > 0) done.toFloat() / total.toFloat() else 0f
                    _uiState.update { it.copy(downloadProgress = frac) }
                }
            }.onSuccess { installed ->
                _uiState.update {
                    it.copy(
                        downloadingRegionId = null,
                        downloadProgress = 0f,
                        statusBanner = "HD-карта сохранена: ${installed.title} (${installed.featureCount} тайлов)",
                    )
                }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        downloadingRegionId = null,
                        downloadProgress = 0f,
                        statusBanner = "Ошибка HD-загрузки: ${err.message ?: "нет сети"}",
                    )
                }
            }
        }
    }

    fun downloadRegion(region: RegionMapPack) {
        if (_uiState.value.downloadingRegionId != null) return
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    downloadingRegionId = region.id,
                    downloadProgress = 0.02f,
                    statusBanner = "Загрузка ТОПО-карты: ${region.nameRu}…",
                )
            }
            runCatching {
                localMapsRepository.downloadRegionPack(region) { done, total ->
                    val frac = if (total > 0) done.toFloat() / total.toFloat() else 0f
                    _uiState.update { it.copy(downloadProgress = frac) }
                }
            }.onSuccess { installed ->
                _uiState.update {
                    it.copy(
                        downloadingRegionId = null,
                        downloadProgress = 0f,
                        statusBanner = "Карта сохранена: ${installed.title} (${installed.featureCount} тайлов)",
                    )
                }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        downloadingRegionId = null,
                        downloadProgress = 0f,
                        statusBanner = "Ошибка загрузки: ${err.message ?: "нет сети"}",
                    )
                }
            }
        }
    }

    fun importFile(
        fileName: String,
        streamProvider: () -> InputStream?,
        onImported: (InstalledLocalMap) -> Unit,
    ) {
        viewModelScope.launch {
            _uiState.update { it.copy(statusBanner = "Индексация файла $fileName…") }
            runCatching {
                val stream = streamProvider() ?: error("Не удалось открыть файл")
                stream.use { localMapsRepository.importLocalMapFile(fileName, it) }
            }.onSuccess { installed ->
                val note = installed.warningNote?.let { "\n$it" } ?: ""
                _uiState.update {
                    it.copy(statusBanner = "Импортировано [${installed.format.badge}]: ${installed.title}$note")
                }
                onImported(installed)
            }.onFailure { err ->
                _uiState.update { it.copy(statusBanner = "Ошибка импорта: ${err.message}") }
            }
        }
    }

    fun toggleMap(mapId: String, active: Boolean) {
        localMapsRepository.toggleMapActive(mapId, active)
    }

    fun deleteMap(mapId: String) {
        localMapsRepository.deleteMap(mapId)
    }

    companion object {
        fun factory(container: AppContainer): ViewModelProvider.Factory =
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T {
                    return OfflineMapsViewModel(container.localMapsRepository) as T
                }
            }
    }
}

private enum class DistrictFilter { ALL, SKFO, UFO }

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun OfflineMapsScreen(
    viewModel: OfflineMapsViewModel,
    language: AppLanguage,
    activeSpotId: String = "",
    activeSpotName: String = "",
    activeSpotCenter: GeoPoint? = null,
    onOpenMapItem: (InstalledLocalMap) -> Unit,
    onOpenRegionCenter: (GeoPoint) -> Unit,
    modifier: Modifier = Modifier,
) {
    val isEn = language == AppLanguage.EN
    val context = LocalContext.current
    val installed by viewModel.installedMaps.collectAsStateWithLifecycle()
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    var filter by rememberSaveable { mutableStateOf(DistrictFilter.ALL) }

    val importLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri != null) {
            val fileName = resolveFileName(context, uri) ?: "map.mbtiles"
            viewModel.importFile(
                fileName = fileName,
                streamProvider = { context.contentResolver.openInputStream(uri) },
                onImported = { map ->
                    onOpenMapItem(map)
                },
            )
        }
    }

    val regions = when (filter) {
        DistrictFilter.ALL -> SouthCaucasusRegionsCatalog.allRegions
        DistrictFilter.SKFO -> SouthCaucasusRegionsCatalog.allRegions.filter { it.district == FederalDistrict.SKFO }
        DistrictFilter.UFO -> SouthCaucasusRegionsCatalog.allRegions.filter { it.district == FederalDistrict.UFO }
    }
    val installedById = installed.associateBy { it.id }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                shape = RoundedCornerShape(14.dp),
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = if (isEn) {
                            "Offline Topo Maps (South Russia & Caucasus)"
                        } else {
                            "Офлайн ТОПО-карты Юга и Кавказа РФ"
                        },
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                    )
                    Text(
                        text = if (isEn) {
                            "Import ready-made .mbtiles / .sqlitedb (SAS.Planet), .osm / .osm.gz (tracks, shelterbelts, water, 200m zones), or unlocked Garmin .img files, or download individual ЮФО/СКФО regions below."
                        } else {
                            "Поддерживается импорт .mbtiles / .sqlitedb (SAS.Планета / ГГЦ), векторных .osm / .osm.gz (дороги, посадки, каналы и 200 м зоны офлайн) и Garmin .img, а также выборочная загрузка любого из 15 регионов ЮФО и СКФО."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    if (activeSpotCenter != null && activeSpotName.isNotBlank()) {
                        Text(
                            text = if (isEn) {
                                "HD Offline Download for Active Ground (Zoom 11–16 — every track & shelterbelt!):"
                            } else {
                                "Максимальная детализация для текущего угодья (Zoom 11–16 — видны все колеи и посадки):"
                            },
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary,
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            FilledTonalButton(
                                onClick = {
                                    viewModel.downloadHighDetailSpot(activeSpotId, activeSpotName, activeSpotCenter, isSatellite = false)
                                },
                                enabled = uiState.downloadingRegionId == null,
                                modifier = Modifier.weight(1f),
                            ) {
                                Text("Топо HD (Z16)", style = MaterialTheme.typography.labelSmall)
                            }
                            FilledTonalButton(
                                onClick = {
                                    viewModel.downloadHighDetailSpot(activeSpotId, activeSpotName, activeSpotCenter, isSatellite = true)
                                },
                                enabled = uiState.downloadingRegionId == null,
                                modifier = Modifier.weight(1f),
                            ) {
                                Text("Спутник HD (Z16)", style = MaterialTheme.typography.labelSmall)
                            }
                        }
                    }

                    FilledTonalButton(
                        onClick = { importLauncher.launch(arrayOf("*/*")) },
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Icon(Icons.Default.FileOpen, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = if (isEn) {
                                "Import .mbtiles / .osm / Garmin .img"
                            } else {
                                "Импорт .mbtiles / .sqlitedb / .osm / Garmin .img"
                            },
                        )
                    }
                    uiState.statusBanner?.let { msg ->
                        Text(
                            text = msg,
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                    if (uiState.downloadingRegionId != null) {
                        LinearProgressIndicator(
                            progress = { uiState.downloadProgress.coerceIn(0f, 1f) },
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
            }
        }

        if (installed.isNotEmpty()) {
            item {
                Text(
                    text = if (isEn) "Installed Local Maps (${installed.size})" else "Установленные локальные карты (${installed.size})",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
            items(installed, key = { it.id }) { map ->
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                    shape = RoundedCornerShape(12.dp),
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = MaterialTheme.colorScheme.primaryContainer,
                            ) {
                                Text(
                                    text = map.format.badge,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                )
                            }
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = map.title,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.weight(1f),
                            )
                            Switch(
                                checked = map.isActive,
                                onCheckedChange = { viewModel.toggleMap(map.id, it) },
                            )
                        }
                        val sizeMb = "%.1f".format(java.util.Locale.US, map.sizeBytes / (1024.0 * 1024.0))
                        Text(
                            text = "$sizeMb МБ • объектов/тайлов: ${map.featureCount}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        map.warningNote?.let { warn ->
                            Text(
                                text = warn,
                                style = MaterialTheme.typography.labelSmall,
                                color = Color(0xFFFFB74D),
                            )
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            FilledTonalButton(
                                onClick = { onOpenMapItem(map) },
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                            ) {
                                Icon(Icons.Default.Map, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(if (isEn) "Open on Map" else "Открыть на карте", style = MaterialTheme.typography.labelSmall)
                            }
                            IconButton(onClick = { viewModel.deleteMap(map.id) }) {
                                Icon(Icons.Default.DeleteOutline, contentDescription = null)
                            }
                        }
                    }
                }
            }
        }

        item {
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = if (isEn) "15 Regions of South Russia & Caucasus" else "15 регионов Юга и Кавказа России (ЮФО + СКФО)",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary,
            )
            FlowRow(
                modifier = Modifier.padding(top = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                FilterChip(
                    selected = filter == DistrictFilter.ALL,
                    onClick = { filter = DistrictFilter.ALL },
                    label = { Text(if (isEn) "All (15)" else "Все (15)") },
                )
                FilterChip(
                    selected = filter == DistrictFilter.SKFO,
                    onClick = { filter = DistrictFilter.SKFO },
                    label = { Text("СКФО (7)") },
                )
                FilterChip(
                    selected = filter == DistrictFilter.UFO,
                    onClick = { filter = DistrictFilter.UFO },
                    label = { Text("ЮФО (8)") },
                )
            }
        }

        items(regions, key = { it.id }) { region ->
            val already = installedById["pack_${region.id}"]
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                shape = RoundedCornerShape(12.dp),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "${if (isEn) region.nameEn else region.nameRu} (${region.district.titleRu})",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                        )
                        Text(
                            text = if (isEn) region.huntingNotesEn else region.huntingNotesRu,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    if (already != null) {
                        FilledTonalButton(
                            onClick = { onOpenRegionCenter(region.center) },
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                        ) {
                            Icon(Icons.Default.Map, contentDescription = null, modifier = Modifier.size(16.dp))
                        }
                    } else {
                        FilledTonalButton(
                            onClick = { viewModel.downloadRegion(region) },
                            enabled = uiState.downloadingRegionId == null,
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                        ) {
                            Icon(Icons.Default.CloudDownload, contentDescription = null, modifier = Modifier.size(16.dp))
                        }
                    }
                }
            }
        }
    }
}

private fun resolveFileName(context: Context, uri: Uri): String? {
    return runCatching {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
            ?.use { c -> if (c.moveToFirst()) c.getString(0) else null }
    }.getOrNull() ?: uri.lastPathSegment
}
