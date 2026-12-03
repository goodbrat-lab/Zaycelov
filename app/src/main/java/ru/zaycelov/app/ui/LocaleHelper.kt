package ru.zaycelov.app.ui

import android.content.res.Configuration
import androidx.activity.compose.LocalActivityResultRegistryOwner
import androidx.activity.compose.LocalOnBackPressedDispatcherOwner
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ProvidedValue
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import ru.zaycelov.app.data.local.AppLanguage
import java.util.Locale

/**
 * Provides in-app localized [android.content.Context] and [Configuration] so Russian is primary
 * by default on any device locale, while preserving Activity-bound CompositionLocals
 * (such as [LocalActivityResultRegistryOwner]) for runtime permission launchers.
 */
@Composable
fun LocalizedAppContent(
    language: AppLanguage,
    content: @Composable () -> Unit,
) {
    val baseContext = LocalContext.current
    val baseConfiguration = LocalConfiguration.current
    val activityResultOwner = LocalActivityResultRegistryOwner.current
    val backPressedOwner = LocalOnBackPressedDispatcherOwner.current

    val (localizedContext, localizedConfig) = remember(baseContext, baseConfiguration, language) {
        val locale = Locale.forLanguageTag(language.tag)
        Locale.setDefault(locale)
        val config = Configuration(baseConfiguration).apply {
            setLocale(locale)
        }
        baseContext.createConfigurationContext(config) to config
    }

    val providers = buildList<ProvidedValue<*>> {
        add(LocalContext provides localizedContext)
        add(LocalConfiguration provides localizedConfig)
        if (activityResultOwner != null) {
            add(LocalActivityResultRegistryOwner provides activityResultOwner)
        }
        if (backPressedOwner != null) {
            add(LocalOnBackPressedDispatcherOwner provides backPressedOwner)
        }
    }

    CompositionLocalProvider(*providers.toTypedArray()) {
        content()
    }
}
