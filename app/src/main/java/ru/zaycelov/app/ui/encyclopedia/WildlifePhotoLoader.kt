package ru.zaycelov.app.ui.encyclopedia

import android.graphics.BitmapFactory
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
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

data class SpeciesPhotoItem(
    val bitmap: ImageBitmap,
    val captionRu: String,
)

/**
 * Loads up to 3 real zoological photographs per species via the official Wikipedia REST API
 * (`/page/summary/` + `/page/media-list/`) using exact Latin binomial names and a Wikimedia-compliant
 * User-Agent, caching every JPEG permanently on disk (`filesDir/wildlife_photos/`) for 100% offline use.
 */
object WildlifePhotoLoader {

    private const val WIKI_USER_AGENT =
        "ZaycelovHunterGuide/3.8 (https://github.com/goodbrat-lab/Zaycelov; Android)"
    private const val MAX_PHOTOS_PER_SPECIES = 3

    private val galleryMemoryCache = ConcurrentHashMap<String, List<SpeciesPhotoItem>>()

    /**
     * Exact English Wikipedia article titles for primary + optional secondary species in compound entries.
     * Guarantees 100% reliable lookup (fixes `mallard` whose latinName had parenthetical Russian text!).
     */
    private val exactWikiTitlesBySpeciesId: Map<String, List<String>> = mapOf(
        "hare_european" to listOf("European_hare"),
        "hare_mountain" to listOf("Mountain_hare"),
        "fox_red" to listOf("Red_fox"),
        "fox_corsac" to listOf("Corsac_fox"),
        "jackal" to listOf("Golden_jackal"),
        "wolf" to listOf("Wolf"),
        "raccoon_dog" to listOf("Common_raccoon_dog"),
        "marten_stone_pine" to listOf("Beech_marten", "European_pine_marten"),
        "badger" to listOf("European_badger"),
        "raccoon" to listOf("Raccoon"),
        "polecat_steppe" to listOf("Steppe_polecat", "European_polecat"),
        "marmot_bobak" to listOf("Bobak_marmot"),
        "beaver_muskrat" to listOf("Eurasian_beaver", "Muskrat"),
        "pheasant" to listOf("Common_pheasant"),
        "partridge_grey" to listOf("Grey_partridge"),
        "quail" to listOf("Common_quail"),
        "wood_pigeon" to listOf("Common_wood_pigeon", "Eurasian_collared_dove"),
        "goose_whitefronted" to listOf("Greater_white-fronted_goose", "Taiga_bean_goose"),
        "mallard" to listOf("Mallard", "Eurasian_wigeon"),
        "teal" to listOf("Eurasian_teal", "Garganey"),
        "pochard_coot" to listOf("Common_pochard", "Eurasian_coot"),
        "woodcock" to listOf("Eurasian_woodcock"),
        "snipe_corncrake" to listOf("Common_snipe", "Corn_crake"),
        "chukar" to listOf("Chukar_partridge"),
        "caucasian_snowcock" to listOf("Caucasian_snowcock"),
    )

    internal fun resolvePrimaryWikipediaTitle(species: GameSpeciesProfile): String {
        exactWikiTitlesBySpeciesId[species.id]?.firstOrNull()?.let { return it }
        return species.latinName
            .substringBefore('(')
            .substringBefore('/')
            .substringBefore(',')
            .trim()
            .replace(' ', '_')
    }

    @Composable
    fun rememberSpeciesPhoto(
        species: GameSpeciesProfile,
        okHttpClient: OkHttpClient?,
    ): State<ImageBitmap?> {
        val gallery by rememberSpeciesGallery(species, okHttpClient, maxPhotos = 1)
        return remember(gallery) { mutableStateOf(gallery.firstOrNull()?.bitmap) }
    }

    @Composable
    fun rememberSpeciesGallery(
        species: GameSpeciesProfile,
        okHttpClient: OkHttpClient?,
        maxPhotos: Int = MAX_PHOTOS_PER_SPECIES,
    ): State<List<SpeciesPhotoItem>> {
        val context = LocalContext.current
        val state = remember(species.id, maxPhotos) {
            mutableStateOf(galleryMemoryCache[species.id]?.take(maxPhotos).orEmpty())
        }

        LaunchedEffect(species.id, okHttpClient, maxPhotos) {
            val cached = galleryMemoryCache[species.id]
            if (cached != null && cached.size >= maxPhotos) {
                state.value = cached.take(maxPhotos)
                return@LaunchedEffect
            }
            val loaded = withContext(Dispatchers.IO) {
                loadOrFetchGallery(
                    cacheDir = File(context.filesDir, "wildlife_photos_v2").apply { mkdirs() },
                    species = species,
                    okHttpClient = okHttpClient,
                    maxPhotos = maxPhotos,
                )
            }
            if (loaded.isNotEmpty()) {
                val existing = galleryMemoryCache[species.id].orEmpty()
                if (loaded.size >= existing.size) {
                    galleryMemoryCache[species.id] = loaded
                }
                state.value = (galleryMemoryCache[species.id] ?: loaded).take(maxPhotos)
            }
        }
        return state
    }

    private fun loadOrFetchGallery(
        cacheDir: File,
        species: GameSpeciesProfile,
        okHttpClient: OkHttpClient?,
        maxPhotos: Int,
    ): List<SpeciesPhotoItem> {
        val captions = listOf(
            "${species.nameRu} — внешний вид",
            "${species.nameRu} — в природе (ракурс 2)",
            "${species.nameRu} — дополнительное фото",
        )
        val result = mutableListOf<SpeciesPhotoItem>()

        // 1. Load any already-cached JPEGs from disk immediately
        for (idx in 0 until maxPhotos) {
            val diskFile = File(cacheDir, "${species.id}_$idx.jpg")
            if (diskFile.exists() && diskFile.length() > 2048L) {
                val bmp = runCatching {
                    BitmapFactory.decodeFile(diskFile.absolutePath)?.asImageBitmap()
                }.getOrNull()
                if (bmp != null) {
                    result.add(SpeciesPhotoItem(bmp, captions.getOrElse(idx) { species.nameRu }))
                }
            }
        }
        if (result.size >= maxPhotos || okHttpClient == null) {
            return result
        }

        // 2. Collect candidate photo URLs from Wikipedia summary & media-list APIs
        val candidateUrls = LinkedHashSet<String>()
        val wikiTitles = exactWikiTitlesBySpeciesId[species.id]
            ?: listOf(resolvePrimaryWikipediaTitle(species))

        for (title in wikiTitles) {
            fetchSummaryPhotoUrl(okHttpClient, "en", title)?.let { candidateUrls.add(it) }
            if (candidateUrls.size < maxPhotos + 2) {
                fetchMediaListPhotoUrls(okHttpClient, "en", title, limit = 5).forEach { candidateUrls.add(it) }
            }
        }

        // Russian Wikipedia fallback if English returned too few images
        if (candidateUrls.isEmpty()) {
            val ruTitle = species.nameRu.substringBefore('(').substringBefore(" и ").trim().replace(' ', '_')
            fetchSummaryPhotoUrl(okHttpClient, "ru", ruTitle)?.let { candidateUrls.add(it) }
        }

        // 3. Download and persist up to maxPhotos crisp JPEGs
        var slotIndex = result.size
        for (rawUrl in candidateUrls) {
            if (slotIndex >= maxPhotos) break
            // Upgrade thumbnail width safely to 800px so photos are sharp even when zoomed!
            val hiResUrl = rawUrl.replace(Regex("/\\d+px-"), "/800px-")
            val bytes = fetchBytes(okHttpClient, hiResUrl) ?: fetchBytes(okHttpClient, rawUrl) ?: continue
            if (bytes.size < 2048) continue
            val decoded = runCatching {
                BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap()
            }.getOrNull() ?: continue

            val diskFile = File(cacheDir, "${species.id}_$slotIndex.jpg")
            runCatching { diskFile.writeBytes(bytes) }
            result.add(SpeciesPhotoItem(decoded, captions.getOrElse(slotIndex) { species.nameRu }))
            slotIndex++
        }

        return result
    }

    private fun fetchSummaryPhotoUrl(client: OkHttpClient, lang: String, title: String): String? = runCatching {
        val encoded = URLEncoder.encode(title, "UTF-8")
        val req = Request.Builder()
            .url("https://$lang.wikipedia.org/api/rest_v1/page/summary/$encoded")
            .header("User-Agent", WIKI_USER_AGENT)
            .header("Accept", "application/json")
            .build()
        client.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) return@use null
            val json = JSONObject(resp.body?.string().orEmpty())
            val orig = json.optJSONObject("originalimage")?.optString("source")
            val thumb = json.optJSONObject("thumbnail")?.optString("source")
            val chosen = thumb?.takeIf { it.startsWith("https://") }
                ?: orig?.takeIf { it.startsWith("https://") }
            chosen?.takeIf { isWildlifePhotoUrl(it) }
        }
    }.getOrNull()

    private fun fetchMediaListPhotoUrls(
        client: OkHttpClient,
        lang: String,
        title: String,
        limit: Int,
    ): List<String> = runCatching {
        val encoded = URLEncoder.encode(title, "UTF-8")
        val req = Request.Builder()
            .url("https://$lang.wikipedia.org/api/rest_v1/page/media-list/$encoded")
            .header("User-Agent", WIKI_USER_AGENT)
            .header("Accept", "application/json")
            .build()
        client.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) return@use emptyList()
            val root = JSONObject(resp.body?.string().orEmpty())
            val items = root.optJSONArray("items") ?: return@use emptyList()
            val urls = mutableListOf<String>()
            for (i in 0 until items.length()) {
                if (urls.size >= limit) break
                val item = items.optJSONObject(i) ?: continue
                if (item.optString("type") != "image") continue
                val srcset = item.optJSONArray("srcset")
                val src = srcset?.optJSONObject(srcset.length() - 1)?.optString("src")
                    ?: item.optJSONObject("original")?.optString("source")
                    ?: continue
                val fullUrl = if (src.startsWith("//")) "https:$src" else src
                if (fullUrl.startsWith("https://") && isWildlifePhotoUrl(fullUrl)) {
                    urls.add(fullUrl)
                }
            }
            urls
        }
    }.getOrDefault(emptyList())

    private fun isWildlifePhotoUrl(url: String): Boolean {
        val lower = url.lowercase()
        if (!lower.contains(".jpg") && !lower.contains(".jpeg")) return false
        val bannedKeywords = listOf(
            "map", "range", "distribution", "areal", "status_iucn", "icon", "logo",
            "flag", "coat_of_arms", "diagram", "skull", "skeleton", "stamp", "coin",
            "commons-logo", "wikidata", "edit-clear", "disambig", "red_pencil",
        )
        return bannedKeywords.none { lower.contains(it) }
    }

    private fun fetchBytes(client: OkHttpClient, url: String): ByteArray? = runCatching {
        val req = Request.Builder()
            .url(url)
            .header("User-Agent", WIKI_USER_AGENT)
            .build()
        client.newCall(req).execute().use { resp ->
            if (resp.isSuccessful) resp.body?.bytes() else null
        }
    }.getOrNull()
}
