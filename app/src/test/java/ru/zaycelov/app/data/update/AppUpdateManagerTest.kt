package ru.zaycelov.app.data.update

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AppUpdateManagerTest {

    @Test
    fun versionComparisonDetectsNewerSemanticReleasesCorrectly() {
        assertTrue(AppUpdateManager.isRemoteVersionNewer("3.6.0", "v3.7.0"))
        assertTrue(AppUpdateManager.isRemoteVersionNewer("3.6.0", "3.6.1"))
        assertTrue(AppUpdateManager.isRemoteVersionNewer("3.6.0-alpha5", "3.6.0"))
        assertFalse(AppUpdateManager.isRemoteVersionNewer("3.6.0", "v3.6.0"))
        assertFalse(AppUpdateManager.isRemoteVersionNewer("3.6.0", "v3.5.0"))
    }

    @Test
    fun parseReleaseJsonExtractsVersionChangelogAndSignedApkAsset() {
        val sampleJson = """
            {
              "tag_name": "v3.7.0",
              "name": "Охотничий помощник v3.7.0",
              "body": "Добавлены новые офлайн-карты и улучшения компаса.",
              "html_url": "https://github.com/hunter/Zaycelov/releases/tag/v3.7.0",
              "assets": [
                {
                  "name": "Zaycelov-v3.7.0.apk",
                  "size": 18450000,
                  "browser_download_url": "https://github.com/hunter/Zaycelov/releases/download/v3.7.0/Zaycelov-v3.7.0.apk"
                }
              ]
            }
        """.trimIndent()

        val parsed = AppUpdateManager.parseReleaseJson(sampleJson)
        assertEquals("3.7.0", parsed.cleanVersion)
        assertEquals("Zaycelov-v3.7.0.apk", parsed.apkFileName)
        assertEquals(18450000L, parsed.apkSizeBytes)
        assertEquals(
            "https://github.com/hunter/Zaycelov/releases/download/v3.7.0/Zaycelov-v3.7.0.apk",
            parsed.apkDownloadUrl,
        )
        assertTrue(parsed.changelog.contains("офлайн-карты"))
    }
}
