package ru.zaycelov.app.ui.encyclopedia

import android.graphics.BitmapFactory
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import ru.zaycelov.app.domain.model.GameSpeciesProfile
import java.io.File
import java.net.URLEncoder
import java.util.concurrent.ConcurrentHashMap

/**
 * Loads real zoological photographs via the official Wikipedia REST Summary API by exact Latin taxon
 * (e.g. `Lepus_europaeus`, `Phasianus_colchicus`, `Vulpes_vulpes`, `Tetraogallus_caucasicus`)
 * and caches the JPEGs permanently on disk (`filesDir/wildlife_photos/`) so they work 100% offline thereafter.
 */
object WildlifePhotoLoader {

    private val memoryCache = ConcurrentHashMap<String, ImageBitmap>()

    @Composable
    fun rememberSpeciesPhoto(
        species: GameSpeciesProfile,
        okHttpClient: OkHttpClient?,
    ): State<ImageBitmap?> {
        val context = LocalContext.current
        val state = remember(species.id) { mutableStateOf(memoryCache[species.id]) }

        LaunchedEffect(species.id, okHttpClient) {
            if (state.value != null) return@LaunchedEffect
            val loaded = withContext(Dispatchers.IO) {
                loadOrFetchPhoto(
                    cacheDir = File(context.filesDir, "wildlife_photos").apply { mkdirs() },
                    species = species,
                    okHttpClient = okHttpClient,
                )
            }
            if (loaded != null) {
                memoryCache[species.id] = loaded
                state.value = loaded
            }
        }
        return state
    }

    private fun loadOrFetchPhoto(
        cacheDir: File,
        species: GameSpeciesProfile,
        okHttpClient: OkHttpClient?,
    ): ImageBitmap? {
        val diskFile = File(cacheDir, "${species.id}.jpg")
        if (diskFile.exists() && diskFile.length() > 1024L) {
            runCatching {
                BitmapFactory.decodeFile(diskFile.absolutePath)?.asImageBitmap()
            }.getOrNull()?.let { return it }
        }

        val client = okHttpClient ?: return null
        val primaryLatin = species.latinName.substringBefore('/').substringBefore(',').trim().replace(' ', '_')
        val summaryUrls = listOf(
            "https://en.wikipedia.org/api/rest_v1/page/summary/${URLEncoder.encode(primaryLatin, "UTF-8")}",
            "https://ru.wikipedia.org/api/rest_v1/page/summary/${URLEncoder.encode(species.nameRu.substringBefore('(').trim().replace(' ', '_'), "UTF-8")}",
        )

        for (summaryUrl in summaryUrls) {
            val imageUrl = runCatching {
                val req = Request.Builder()
                    .url(summaryUrl)
                    .header("Accept", "application/json")
                    .build()
                client.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) return@use null
                    val body = resp.body?.string() ?: return@use null
                    val json = JSONObject(body)
                    json.optJSONObject("thumbnail")?.optString("source")?.takeIf { it.startsWith("https://") }
                }
            }.getOrNull() ?: continue

            val hiResUrl = imageUrl.replace(Regex("/\\d+px-"), "/640px-")
            val imgBytes = fetchBytes(client, hiResUrl) ?: fetchBytes(client, imageUrl) ?: continue
            if (imgBytes.size > 1024) {
                runCatching { diskFile.writeBytes(imgBytes) }
                val decoded = BitmapFactory.decodeByteArray(imgBytes, 0, imgBytes.size)?.asImageBitmap()
                if (decoded != null) return decoded
            }
        }
        return null
    }

    private fun fetchBytes(client: OkHttpClient, url: String): ByteArray? = runCatching {
        val req = Request.Builder().url(url).build()
        client.newCall(req).execute().use { resp ->
            if (resp.isSuccessful) resp.body?.bytes() else null
        }
    }.getOrNull()
}
