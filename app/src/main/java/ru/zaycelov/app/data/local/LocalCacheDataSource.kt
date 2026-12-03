package ru.zaycelov.app.data.local

import androidx.datastore.core.DataStore
import androidx.datastore.core.DataStoreFactory
import androidx.datastore.core.Serializer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import ru.zaycelov.app.domain.model.FieldWaypoint
import ru.zaycelov.app.domain.model.GeoPoint
import ru.zaycelov.app.domain.model.HuntScenario
import ru.zaycelov.app.domain.model.HuntingSpot
import ru.zaycelov.app.domain.model.HuntingZonePolygon
import ru.zaycelov.app.domain.model.TerrainGrid
import ru.zaycelov.app.domain.model.WeatherSnapshot
import java.io.File
import java.io.InputStream
import java.io.OutputStream

/**
 * Cached 48-hour weather forecast record for a hunting ground.
 */
@Serializable
data class CachedWeatherRecord(
    val spotId: String,
    val fetchedAtEpochMillis: Long,
    val hourlySnapshots: List<WeatherSnapshot>,
)

/**
 * Lightweight Typed Jetpack DataStore document holding user polygons and saved scenarios.
 * Heavy per-spot DEM grids and weather caches are stored in separate per-spot files so startup stays fast.
 */
@Serializable
data class LocalStoreSnapshot(
    val weatherBySpot: Map<String, CachedWeatherRecord> = emptyMap(),
    val demBySpot: Map<String, TerrainGrid> = emptyMap(),
    val customSpots: List<HuntingSpot> = emptyList(),
    val scenarios: List<HuntScenario> = emptyList(),
    val waypoints: List<FieldWaypoint> = emptyList(),
    val regionalZones: List<HuntingZonePolygon> = emptyList(),
)

object LocalStoreSnapshotSerializer : Serializer<LocalStoreSnapshot> {
    internal val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    override val defaultValue: LocalStoreSnapshot = LocalStoreSnapshot()

    override suspend fun readFrom(input: InputStream): LocalStoreSnapshot {
        return runCatching {
            val bytes = input.readBytes()
            if (bytes.isEmpty()) defaultValue
            else json.decodeFromString(LocalStoreSnapshot.serializer(), bytes.decodeToString())
        }.getOrDefault(defaultValue)
    }

    override suspend fun writeTo(t: LocalStoreSnapshot, output: OutputStream) {
        val encoded = json.encodeToString(LocalStoreSnapshot.serializer(), t)
        output.write(encoded.encodeToByteArray())
    }
}

interface LocalCacheDataSource {
    val customSpotsFlow: Flow<List<HuntingSpot>>
    val scenariosFlow: Flow<List<HuntScenario>>
    val waypointsFlow: Flow<List<FieldWaypoint>>
    val regionalZonesFlow: Flow<List<HuntingZonePolygon>>

    suspend fun getWeatherCache(spotId: String): CachedWeatherRecord?
    suspend fun saveWeatherCache(record: CachedWeatherRecord)

    suspend fun getDemCache(spotId: String): TerrainGrid?
    suspend fun saveDemCache(grid: TerrainGrid)

    suspend fun getOsmZonesCache(spotId: String): List<HuntingZonePolygon>?
    suspend fun saveOsmZonesCache(spotId: String, zones: List<HuntingZonePolygon>)

    suspend fun getOsmSheltersCache(spotId: String): List<List<GeoPoint>>?
    suspend fun saveOsmSheltersCache(spotId: String, lines: List<List<GeoPoint>>)

    suspend fun saveCustomSpot(spot: HuntingSpot)
    suspend fun deleteCustomSpot(spotId: String)

    suspend fun saveScenario(scenario: HuntScenario)
    suspend fun deleteScenario(scenarioId: String)

    suspend fun saveWaypoint(waypoint: FieldWaypoint)
    suspend fun deleteWaypoint(waypointId: String)

    suspend fun saveRegionalZones(zones: List<HuntingZonePolygon>)
    suspend fun deleteRegionalZone(zoneId: String)
}

/**
 * Official Jetpack Typed [DataStore] implementation of [LocalCacheDataSource] with split per-spot
 * cache files for heavy DEM and weather payloads (keeps startup fast even with 30+ cached OOU).
 */
class DataStoreLocalCacheDataSource(
    private val dataStore: DataStore<LocalStoreSnapshot>,
    private val cacheRootDir: File? = null,
) : LocalCacheDataSource {

    constructor(
        storageFile: File,
        scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.IO),
    ) : this(
        dataStore = DataStoreFactory.create(
            serializer = LocalStoreSnapshotSerializer,
            scope = scope,
            produceFile = { storageFile },
        ),
        cacheRootDir = File(storageFile.parentFile, "zaycelov_split_cache"),
    )

    private fun safeKey(spotId: String): String =
        spotId.replace(Regex("[^a-zA-Z0-9_-]"), "_")

    private fun demFile(spotId: String): File? =
        cacheRootDir?.let { File(File(it, "dem"), "${safeKey(spotId)}.json") }

    private fun weatherFile(spotId: String): File? =
        cacheRootDir?.let { File(File(it, "weather"), "${safeKey(spotId)}.json") }

    private fun osmZonesFile(spotId: String): File? =
        cacheRootDir?.let { File(File(it, "osm_zones"), "${safeKey(spotId)}.json") }

    private fun osmSheltersFile(spotId: String): File? =
        cacheRootDir?.let { File(File(it, "osm_shelters"), "${safeKey(spotId)}.json") }

    override val customSpotsFlow: Flow<List<HuntingSpot>> =
        dataStore.data.map { it.customSpots }

    override val scenariosFlow: Flow<List<HuntScenario>> =
        dataStore.data.map { snapshot ->
            snapshot.scenarios.sortedByDescending { it.savedAtEpochMillis }
        }

    override val waypointsFlow: Flow<List<FieldWaypoint>> =
        dataStore.data.map { snapshot ->
            snapshot.waypoints.sortedByDescending { it.createdAtEpochMillis }
        }

    override val regionalZonesFlow: Flow<List<HuntingZonePolygon>> =
        dataStore.data.map { it.regionalZones }

    override suspend fun getWeatherCache(spotId: String): CachedWeatherRecord? {
        val splitFile = weatherFile(spotId)
        if (splitFile != null && splitFile.exists()) {
            val fromFile = withContext(Dispatchers.IO) {
                runCatching {
                    LocalStoreSnapshotSerializer.json.decodeFromString(
                        CachedWeatherRecord.serializer(),
                        splitFile.readText(),
                    )
                }.getOrNull()
            }
            if (fromFile != null) return fromFile
        }
        return dataStore.data.first().weatherBySpot[spotId]
    }

    override suspend fun saveWeatherCache(record: CachedWeatherRecord) {
        val splitFile = weatherFile(record.spotId)
        if (splitFile != null) {
            withContext(Dispatchers.IO) {
                splitFile.parentFile?.mkdirs()
                val tmp = File(splitFile.parentFile, "${splitFile.name}.tmp")
                tmp.writeText(
                    LocalStoreSnapshotSerializer.json.encodeToString(CachedWeatherRecord.serializer(), record),
                )
                if (!tmp.renameTo(splitFile)) {
                    splitFile.writeText(tmp.readText())
                    tmp.delete()
                }
            }
        } else {
            dataStore.updateData { current ->
                current.copy(weatherBySpot = current.weatherBySpot + (record.spotId to record))
            }
        }
    }

    override suspend fun getDemCache(spotId: String): TerrainGrid? {
        val splitFile = demFile(spotId)
        if (splitFile != null && splitFile.exists()) {
            val fromFile = withContext(Dispatchers.IO) {
                runCatching {
                    LocalStoreSnapshotSerializer.json.decodeFromString(
                        TerrainGrid.serializer(),
                        splitFile.readText(),
                    )
                }.getOrNull()
            }
            if (fromFile != null) return fromFile
        }
        return dataStore.data.first().demBySpot[spotId]
    }

    override suspend fun saveDemCache(grid: TerrainGrid) {
        val splitFile = demFile(grid.spotId)
        if (splitFile != null) {
            withContext(Dispatchers.IO) {
                splitFile.parentFile?.mkdirs()
                val tmp = File(splitFile.parentFile, "${splitFile.name}.tmp")
                tmp.writeText(
                    LocalStoreSnapshotSerializer.json.encodeToString(TerrainGrid.serializer(), grid),
                )
                if (!tmp.renameTo(splitFile)) {
                    splitFile.writeText(tmp.readText())
                    tmp.delete()
                }
            }
        } else {
            dataStore.updateData { current ->
                current.copy(demBySpot = current.demBySpot + (grid.spotId to grid))
            }
        }
    }

    override suspend fun getOsmZonesCache(spotId: String): List<HuntingZonePolygon>? {
        val file = osmZonesFile(spotId) ?: return null
        if (!file.exists()) return null
        return withContext(Dispatchers.IO) {
            runCatching {
                LocalStoreSnapshotSerializer.json.decodeFromString(
                    ListSerializer(HuntingZonePolygon.serializer()),
                    file.readText(),
                )
            }.getOrNull()
        }
    }

    override suspend fun saveOsmZonesCache(spotId: String, zones: List<HuntingZonePolygon>) {
        val file = osmZonesFile(spotId) ?: return
        withContext(Dispatchers.IO) {
            file.parentFile?.mkdirs()
            val tmp = File(file.parentFile, "${file.name}.tmp")
            tmp.writeText(
                LocalStoreSnapshotSerializer.json.encodeToString(
                    ListSerializer(HuntingZonePolygon.serializer()),
                    zones,
                ),
            )
            if (!tmp.renameTo(file)) {
                file.writeText(tmp.readText())
                tmp.delete()
            }
        }
    }

    override suspend fun getOsmSheltersCache(spotId: String): List<List<GeoPoint>>? {
        val file = osmSheltersFile(spotId) ?: return null
        if (!file.exists()) return null
        return withContext(Dispatchers.IO) {
            runCatching {
                LocalStoreSnapshotSerializer.json.decodeFromString(
                    ListSerializer(ListSerializer(GeoPoint.serializer())),
                    file.readText(),
                )
            }.getOrNull()
        }
    }

    override suspend fun saveOsmSheltersCache(spotId: String, lines: List<List<GeoPoint>>) {
        val file = osmSheltersFile(spotId) ?: return
        withContext(Dispatchers.IO) {
            file.parentFile?.mkdirs()
            val tmp = File(file.parentFile, "${file.name}.tmp")
            tmp.writeText(
                LocalStoreSnapshotSerializer.json.encodeToString(
                    ListSerializer(ListSerializer(GeoPoint.serializer())),
                    lines,
                ),
            )
            if (!tmp.renameTo(file)) {
                file.writeText(tmp.readText())
                tmp.delete()
            }
        }
    }

    override suspend fun saveCustomSpot(spot: HuntingSpot) {
        dataStore.updateData { current ->
            val updated = current.customSpots.filterNot { it.id == spot.id } + spot
            current.copy(customSpots = updated)
        }
    }

    override suspend fun deleteCustomSpot(spotId: String) {
        dataStore.updateData { current ->
            current.copy(customSpots = current.customSpots.filterNot { it.id == spotId })
        }
        withContext(Dispatchers.IO) {
            demFile(spotId)?.delete()
            weatherFile(spotId)?.delete()
        }
    }

    override suspend fun saveScenario(scenario: HuntScenario) {
        dataStore.updateData { current ->
            val updated = (current.scenarios.filterNot { it.id == scenario.id } + scenario)
                .sortedByDescending { it.savedAtEpochMillis }
            current.copy(scenarios = updated)
        }
    }

    override suspend fun deleteScenario(scenarioId: String) {
        dataStore.updateData { current ->
            current.copy(scenarios = current.scenarios.filterNot { it.id == scenarioId })
        }
    }

    override suspend fun saveWaypoint(waypoint: FieldWaypoint) {
        dataStore.updateData { current ->
            val updated = (current.waypoints.filterNot { it.id == waypoint.id } + waypoint)
                .sortedByDescending { it.createdAtEpochMillis }
            current.copy(waypoints = updated)
        }
    }

    override suspend fun deleteWaypoint(waypointId: String) {
        dataStore.updateData { current ->
            current.copy(waypoints = current.waypoints.filterNot { it.id == waypointId })
        }
    }

    override suspend fun saveRegionalZones(zones: List<HuntingZonePolygon>) {
        val newIds = zones.map { it.id }.toSet()
        dataStore.updateData { current ->
            val updated = current.regionalZones.filterNot { it.id in newIds } + zones
            current.copy(regionalZones = updated)
        }
    }

    override suspend fun deleteRegionalZone(zoneId: String) {
        dataStore.updateData { current ->
            current.copy(regionalZones = current.regionalZones.filterNot { it.id == zoneId })
        }
    }
}
