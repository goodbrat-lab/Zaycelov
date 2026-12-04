package ru.zaycelov.app.ui.map

import android.content.Context
import android.speech.tts.TextToSpeech
import java.util.Locale

/**
 * 100% offline Russian Voice Navigation Assistant powered by Android's built-in TextToSpeech engine.
 * Announces route start, waypoint approaches (300 m / 100 m), arrivals, and return-to-car guidance.
 */
class VoiceNavigationAssistant(context: Context) {

    private var tts: TextToSpeech? = null
    @Volatile
    private var isReady: Boolean = false
    private var pendingUtterance: String? = null

    init {
        tts = TextToSpeech(context.applicationContext) { status ->
            if (status == TextToSpeech.SUCCESS) {
                val engine = tts ?: return@TextToSpeech
                val ruRes = engine.setLanguage(Locale("ru", "RU"))
                if (ruRes == TextToSpeech.LANG_MISSING_DATA || ruRes == TextToSpeech.LANG_NOT_SUPPORTED) {
                    engine.setLanguage(Locale.getDefault())
                }
                engine.setSpeechRate(1.02f)
                isReady = true
                pendingUtterance?.let { text ->
                    pendingUtterance = null
                    engine.speak(text, TextToSpeech.QUEUE_FLUSH, null, "okhotgid_nav")
                }
            }
        }
    }

    fun speak(text: String) {
        if (text.isBlank()) return
        if (isReady) {
            tts?.speak(text, TextToSpeech.QUEUE_FLUSH, null, "okhotgid_nav_${System.currentTimeMillis()}")
        } else {
            pendingUtterance = text
        }
    }

    fun stop() {
        pendingUtterance = null
        tts?.stop()
    }

    fun shutdown() {
        pendingUtterance = null
        isReady = false
        tts?.stop()
        tts?.shutdown()
        tts = null
    }
}
