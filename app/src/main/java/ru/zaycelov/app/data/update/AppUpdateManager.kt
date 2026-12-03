package ru.zaycelov.app.data.update

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import android.widget.Toast
import androidx.core.content.FileProvider
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import ru.zaycelov.app.BuildConfig
import ru.zaycelov.app.data.local.SettingsDataStore
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.util.concurrent.TimeUnit

data class GithubReleaseInfo(
    val versionTag: String,
    val cleanVersion: String,
    val releaseTitle: String,
    val changelog: String,
    val htmlUrl: String,
    val apkDownloadUrl: String?,
    val apkFileName: String,
    val apkSizeBytes: Long,
)

sealed interface AppUpdateState {
    data object Idle : AppUpdateState
    data object Checking : AppUpdateState
    data class UpToDate(val currentVersion: String) : AppUpdateState
    data class UpdateAvailable(
        val release: GithubReleaseInfo,
        val bannerDismissed: Boolean = false,
    ) : AppUpdateState
    data class Downloading(
        val release: GithubReleaseInfo,
        val progress: Float,
        val downloadedMb: Double,
        val totalMb: Double,
    ) : AppUpdateState
    data class ReadyToInstall(
        val release: GithubReleaseInfo,
        val apkFile: File,
    ) : AppUpdateState
    data class Error(val message: String) : AppUpdateState
}

/**
 * Over-The-Air (OTA) self-updater backed by official GitHub Releases API:
 * - Automatically checks `https://api.github.com/repos/{owner}/{repo}/releases/latest` on startup
 * - Surfaces an in-app update notification banner when a newer semantic version is published
 * - Downloads the `.apk` asset with live progress, validates ZIP/APK magic bytes, and launches Android PackageInstaller.
 */
class AppUpdateManager(
    private val appContext: Context,
    baseHttpClient: OkHttpClient,
    private val settingsDataStore: SettingsDataStore,
    private val json: Json = Json { ignoreUnknownKeys = true; isLenient = true },
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    // Dedicated non-cached HTTP client for fresh release metadata & large streaming APK downloads
    private val updateHttpClient: OkHttpClient = baseHttpClient.newBuilder()
        .cache(null)
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(90, TimeUnit.SECONDS)
        .followRedirects(true)
        .followSslRedirects(true)
        .build()

    private val _state = MutableStateFlow<AppUpdateState>(AppUpdateState.Idle)
    val stateFlow: StateFlow<AppUpdateState> = _state.asStateFlow()

    fun checkForUpdatesAsync(repoSlug: String, silentOnUpToDate: Boolean = false) {
        val cleanSlug = repoSlug.trim()
            .removePrefix("https://github.com/")
            .removePrefix("http://github.com/")
            .trim('/')
        if (!cleanSlug.contains("/") || cleanSlug.startsWith("YOUR_GITHUB_USER")) {
            if (!silentOnUpToDate) {
                _state.value = AppUpdateState.Error("Укажите GitHub-репозиторий (формат owner/repo) в настройках обновления.")
            }
            return
        }
        if (_state.value is AppUpdateState.Downloading) return

        scope.launch {
            if (!silentOnUpToDate) {
                _state.value = AppUpdateState.Checking
            }
            val result = fetchLatestRelease(cleanSlug)
            result.fold(
                onSuccess = { release ->
                    val currentVer = BuildConfig.VERSION_NAME
                    if (isRemoteVersionNewer(currentVersion = currentVer, remoteVersion = release.cleanVersion)) {
                        _state.value = AppUpdateState.UpdateAvailable(release = release, bannerDismissed = false)
                    } else if (!silentOnUpToDate) {
                        _state.value = AppUpdateState.UpToDate(currentVersion = currentVer)
                    } else {
                        _state.value = AppUpdateState.Idle
                    }
                },
                onFailure = { err ->
                    if (!silentOnUpToDate) {
                        _state.value = AppUpdateState.Error(err.message ?: "Не удалось проверить обновления на GitHub")
                    }
                },
            )
        }
    }

    fun dismissBanner() {
        val cur = _state.value
        if (cur is AppUpdateState.UpdateAvailable) {
            _state.value = cur.copy(bannerDismissed = true)
        }
    }

    fun downloadAndInstall(release: GithubReleaseInfo) {
        val apkUrl = release.apkDownloadUrl
        if (apkUrl.isNullOrBlank()) {
            openReleasePageInBrowser(release.htmlUrl)
            return
        }
        if (_state.value is AppUpdateState.Downloading) return

        scope.launch {
            _state.value = AppUpdateState.Downloading(
                release = release,
                progress = 0.01f,
                downloadedMb = 0.0,
                totalMb = release.apkSizeBytes / (1024.0 * 1024.0),
            )
            val downloadResult = withContext(Dispatchers.IO) {
                downloadApkToCache(release, apkUrl) { doneBytes, totalBytes ->
                    val frac = if (totalBytes > 0L) (doneBytes.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f) else 0.5f
                    _state.value = AppUpdateState.Downloading(
                        release = release,
                        progress = frac,
                        downloadedMb = doneBytes / (1024.0 * 1024.0),
                        totalMb = (if (totalBytes > 0L) totalBytes else release.apkSizeBytes) / (1024.0 * 1024.0),
                    )
                }
            }
            downloadResult.fold(
                onSuccess = { apkFile ->
                    _state.value = AppUpdateState.ReadyToInstall(release = release, apkFile = apkFile)
                    triggerPackageInstaller(apkFile)
                },
                onFailure = { err ->
                    _state.value = AppUpdateState.Error("Ошибка скачивания APK: ${err.message}")
                },
            )
        }
    }

    fun triggerPackageInstaller(apkFile: File) {
        if (!apkFile.exists()) {
            _state.value = AppUpdateState.Error("Файл обновления не найден в кэше.")
            return
        }
        if (!appContext.packageManager.canRequestPackageInstalls()) {
            Toast.makeText(
                appContext,
                "Разрешите установку обновлений для «Охотничьего помощника», затем нажмите «Установить APK»",
                Toast.LENGTH_LONG,
            ).show()
            val permIntent = Intent(
                Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                Uri.parse("package:${appContext.packageName}"),
            ).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            runCatching { appContext.startActivity(permIntent) }
            return
        }

        runCatching {
            val contentUri = FileProvider.getUriForFile(
                appContext,
                "${appContext.packageName}.fileprovider",
                apkFile,
            )
            val installIntent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(contentUri, "application/vnd.android.package-archive")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            appContext.startActivity(installIntent)
        }.onFailure { err ->
            _state.value = AppUpdateState.Error("Не удалось запустить установщик: ${err.message}")
        }
    }

    fun openReleasePageInBrowser(url: String) {
        runCatching {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            appContext.startActivity(intent)
        }
    }

    private suspend fun fetchLatestRelease(repoSlug: String): Result<GithubReleaseInfo> = withContext(Dispatchers.IO) {
        try {
            val req = Request.Builder()
                .url("https://api.github.com/repos/$repoSlug/releases/latest")
                .header("Accept", "application/vnd.github+json")
                .build()

            updateHttpClient.newCall(req).execute().use { resp ->
                val raw = resp.body?.string().orEmpty()
                if (resp.code == 404) {
                    return@withContext Result.failure(
                        IOException("В репозитории $repoSlug пока нет опубликованных релизов (Releases)."),
                    )
                }
                if (!resp.isSuccessful) {
                    return@withContext Result.failure(
                        IOException("GitHub API HTTP ${resp.code}"),
                    )
                }
                Result.success(parseReleaseJson(raw))
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private fun downloadApkToCache(
        release: GithubReleaseInfo,
        apkUrl: String,
        onProgress: (Long, Long) -> Unit,
    ): Result<File> {
        return try {
            val updatesDir = File(appContext.cacheDir, "updates").apply { mkdirs() }
            // Remove older cached APKs to save phone storage
            updatesDir.listFiles()?.forEach { runCatching { it.delete() } }

            val safeName = release.apkFileName.replace(Regex("[^a-zA-Z0-9._-]"), "_").ifBlank {
                "Zaycelov-${release.cleanVersion}.apk"
            }
            val targetFile = File(updatesDir, safeName)

            val req = Request.Builder()
                .url(apkUrl)
                .header("Accept", "application/octet-stream")
                .build()

            updateHttpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) {
                    return Result.failure(IOException("HTTP ${resp.code}"))
                }
                val body = resp.body ?: return Result.failure(IOException("Пустой ответ сервера"))
                val total = body.contentLength()
                var downloaded = 0L
                val buf = ByteArray(32 * 1024)
                var lastReportMs = 0L

                body.byteStream().use { input ->
                    FileOutputStream(targetFile).use { output ->
                        while (true) {
                            val read = input.read(buf)
                            if (read <= 0) break
                            output.write(buf, 0, read)
                            downloaded += read
                            val now = System.currentTimeMillis()
                            if (now - lastReportMs >= 120L || downloaded == total) {
                                lastReportMs = now
                                onProgress(downloaded, total)
                            }
                        }
                    }
                }
            }

            // Verify valid ZIP/APK header ("PK\x03\x04")
            if (targetFile.length() < 4096L || !hasZipMagicHeader(targetFile)) {
                targetFile.delete()
                return Result.failure(IOException("Скачанный файл повреждён или не является APK"))
            }

            Result.success(targetFile)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private fun hasZipMagicHeader(file: File): Boolean = runCatching {
        file.inputStream().use { ins ->
            val hdr = ByteArray(4)
            ins.read(hdr) == 4 &&
                hdr[0] == 0x50.toByte() &&
                hdr[1] == 0x4B.toByte() &&
                hdr[2] == 0x03.toByte() &&
                hdr[3] == 0x04.toByte()
        }
    }.getOrDefault(false)

    companion object {
        internal fun parseReleaseJson(rawJson: String): GithubReleaseInfo {
            val json = Json { ignoreUnknownKeys = true; isLenient = true }
            val obj = json.parseToJsonElement(rawJson).jsonObject
            val tag = obj["tag_name"]?.jsonPrimitive?.contentOrNull.orEmpty()
            val cleanVer = normalizeVersionString(tag)
            val title = obj["name"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() } ?: tag
            val body = obj["body"]?.jsonPrimitive?.contentOrNull.orEmpty().trim()
            val htmlUrl = obj["html_url"]?.jsonPrimitive?.contentOrNull.orEmpty()

            val assets = obj["assets"]?.jsonArray.orEmpty()
            val apkAssets = assets.map { it.jsonObject }.filter { asset ->
                val name = asset["name"]?.jsonPrimitive?.contentOrNull.orEmpty().lowercase()
                name.endsWith(".apk")
            }
            // Prefer non-unsigned APK asset
            val chosenApk = apkAssets.firstOrNull {
                !it["name"]!!.jsonPrimitive.content.lowercase().contains("unsigned")
            } ?: apkAssets.firstOrNull()

            val apkUrl = chosenApk?.get("browser_download_url")?.jsonPrimitive?.contentOrNull
            val apkName = chosenApk?.get("name")?.jsonPrimitive?.contentOrNull ?: "Zaycelov-$cleanVer.apk"
            val apkSize = chosenApk?.get("size")?.jsonPrimitive?.longOrNull ?: 0L

            return GithubReleaseInfo(
                versionTag = tag,
                cleanVersion = cleanVer,
                releaseTitle = title,
                changelog = body,
                htmlUrl = htmlUrl,
                apkDownloadUrl = apkUrl,
                apkFileName = apkName,
                apkSizeBytes = apkSize,
            )
        }

        internal fun normalizeVersionString(raw: String): String =
            raw.trim().removePrefix("v").removePrefix("V").trim()

        /**
         * Compares semantic versions (`major.minor.patch`, ignoring pre-release suffixes favorably toward stable).
         * E.g. `3.7.0 > 3.6.0`, `3.6.1 > 3.6.0`, `3.6.0 > 3.6.0-alpha5`.
         */
        internal fun isRemoteVersionNewer(currentVersion: String, remoteVersion: String): Boolean {
            val curClean = normalizeVersionString(currentVersion)
            val remClean = normalizeVersionString(remoteVersion)
            if (remClean.isEmpty() || curClean == remClean) return false

            val curBase = curClean.substringBefore('-')
            val remBase = remClean.substringBefore('-')
            val curParts = curBase.split('.').map { it.toIntOrNull() ?: 0 }
            val remParts = remBase.split('.').map { it.toIntOrNull() ?: 0 }
            val maxLen = maxOf(curParts.size, remParts.size)

            for (i in 0 until maxLen) {
                val c = curParts.getOrElse(i) { 0 }
                val r = remParts.getOrElse(i) { 0 }
                if (r > c) return true
                if (r < c) return false
            }

            // Same numeric core: stable ("3.6.0") is newer than pre-release ("3.6.0-alpha1")
            val curIsPre = curClean.contains('-')
            val remIsPre = remClean.contains('-')
            if (curIsPre && !remIsPre) return true
            return false
        }
    }
}
