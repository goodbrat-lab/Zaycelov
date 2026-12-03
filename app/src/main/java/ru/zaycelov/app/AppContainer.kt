package ru.zaycelov.app

import android.content.Context
import kotlinx.serialization.json.Json
import okhttp3.Cache
import okhttp3.CacheControl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import retrofit2.Retrofit
import retrofit2.converter.kotlinx.serialization.asConverterFactory
import ru.zaycelov.app.data.ai.AiCredentialsStore
import ru.zaycelov.app.data.ai.AiRangerClient
import ru.zaycelov.app.data.local.DataStoreLocalCacheDataSource
import ru.zaycelov.app.data.local.LocalCacheDataSource
import ru.zaycelov.app.data.local.SettingsDataStore
import ru.zaycelov.app.data.maps.LocalMapsRepository
import ru.zaycelov.app.data.maps.LocalMbtilesInterceptor
import ru.zaycelov.app.data.spots.Mpr26RasterZoneSampler
import ru.zaycelov.app.data.spots.Mpr26TileInterceptor
import ru.zaycelov.app.data.spots.OsmOverpassClient
import ru.zaycelov.app.data.spots.SpotsRepository
import ru.zaycelov.app.data.terrain.NetworkDemClient
import ru.zaycelov.app.data.terrain.OfflineTilePrefetcher
import ru.zaycelov.app.data.terrain.TerrainRepository
import ru.zaycelov.app.data.update.AppUpdateManager
import ru.zaycelov.app.data.weather.OpenMeteoApi
import ru.zaycelov.app.data.weather.WeatherRepository
import ru.zaycelov.app.domain.logic.HareBeddingProbabilityEngine
import java.io.File
import java.util.concurrent.TimeUnit

/**
 * Manual Dependency Injection container providing singleton repositories, API clients, and domain engine.
 */
class AppContainer(context: Context) {

    val appContext: Context = context.applicationContext

    private val json: Json = Json {
        ignoreUnknownKeys = true
        isLenient = true
        encodeDefaults = true
    }

    val localMbtilesInterceptor: LocalMbtilesInterceptor = LocalMbtilesInterceptor()

    val okHttpClient: OkHttpClient = OkHttpClient.Builder()
        .cache(Cache(File(appContext.cacheDir, "http_tile_cache"), 150L * 1024L * 1024L))
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .addInterceptor(localMbtilesInterceptor)
        .addInterceptor(Mpr26TileInterceptor())
        .addInterceptor { chain ->
            val request = chain.request().newBuilder()
                .header("User-Agent", "ZaycelovHunterAssistant/2.0 (Android; OpenSource)")
                .build()
            try {
                chain.proceed(request)
            } catch (ioe: java.io.IOException) {
                // Offline fallback: serve prefetched map tiles directly from OkHttp disk cache
                val cachedReq = request.newBuilder()
                    .cacheControl(CacheControl.FORCE_CACHE)
                    .build()
                val cachedResp = chain.proceed(cachedReq)
                if (cachedResp.code != 504) cachedResp else throw ioe
            }
        }
        .build()

    val openMeteoApi: OpenMeteoApi = Retrofit.Builder()
        .baseUrl(OpenMeteoApi.BASE_URL)
        .client(okHttpClient)
        .addConverterFactory(json.asConverterFactory("application/json".toMediaType()))
        .build()
        .create(OpenMeteoApi::class.java)

    val settingsDataStore: SettingsDataStore = SettingsDataStore(appContext)

    val localCache: LocalCacheDataSource = DataStoreLocalCacheDataSource(
        storageFile = File(appContext.filesDir, "zaycelov_local_store.json"),
    )

    val spotsRepository: SpotsRepository = SpotsRepository(localCache = localCache)

    val weatherRepository: WeatherRepository = WeatherRepository(
        api = openMeteoApi,
        localCache = localCache,
    )

    val osmOverpassClient: OsmOverpassClient = OsmOverpassClient(
        okHttpClient = okHttpClient,
        json = json,
    )

    val terrainRepository: TerrainRepository = TerrainRepository(
        demDataSource = NetworkDemClient(
            okHttpClient = okHttpClient,
            openTopographyApiKey = BuildConfig.OPENTOPOGRAPHY_API_KEY,
            json = json,
        ),
        localCache = localCache,
        osmShelterbeltSource = osmOverpassClient,
    )

    val offlineTilePrefetcher: OfflineTilePrefetcher = OfflineTilePrefetcher(okHttpClient)

    val mpr26ZoneSampler: Mpr26RasterZoneSampler = Mpr26RasterZoneSampler(okHttpClient)

    val localMapsRepository: LocalMapsRepository = LocalMapsRepository(
        context = appContext,
        okHttpClient = okHttpClient,
        mbtilesInterceptor = localMbtilesInterceptor,
        json = json,
    )

    val probabilityEngine: HareBeddingProbabilityEngine = HareBeddingProbabilityEngine()

    val aiCredentialsStore: AiCredentialsStore = AiCredentialsStore(appContext)

    val aiRangerClient: AiRangerClient = AiRangerClient(
        baseHttpClient = okHttpClient,
        json = json,
    )

    val appUpdateManager: AppUpdateManager = AppUpdateManager(
        appContext = appContext,
        baseHttpClient = okHttpClient,
        settingsDataStore = settingsDataStore,
        json = json,
    )
}
