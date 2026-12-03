package ru.zaycelov.app

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity

/**
 * Dedicated OAuth redirect receiver (`zaycelov://oauth`).
 * Kept separate from [MainActivity] so [MainActivity] retains a pure `MAIN / LAUNCHER`
 * intent-filter with zero `<data>` tags — guaranteeing `launchable-activity` recognition
 * across all Android OEM launchers (MIUI/HyperOS, OneUI, Pixel, AOSP).
 */
class OAuthCallbackActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val forward = Intent(this, MainActivity::class.java).apply {
            data = intent?.data
            addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        }
        startActivity(forward)
        finish()
    }
}
