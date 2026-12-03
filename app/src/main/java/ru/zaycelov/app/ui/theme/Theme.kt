package ru.zaycelov.app.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

// Field-tested steppe & forest-steppe palette with high legibility outdoors
val ForestDark = Color(0xFF131D16)
val ForestSurface = Color(0xFF1C2A20)
val ForestSurfaceVariant = Color(0xFF27392C)
val SteppeAmber = Color(0xFFE5A93C)
val SteppeGold = Color(0xFFF4C96B)
val MossGreen = Color(0xFF68B684)
val ClayTerracotta = Color(0xFFE06D53)
val OffWhite = Color(0xFFECEFE9)
val MutedSage = Color(0xFFAAB8AE)

private val FieldDarkColorScheme = darkColorScheme(
    primary = SteppeAmber,
    onPrimary = Color(0xFF261900),
    primaryContainer = Color(0xFF4A350A),
    onPrimaryContainer = SteppeGold,
    secondary = MossGreen,
    onSecondary = Color(0xFF092916),
    secondaryContainer = Color(0xFF20452E),
    onSecondaryContainer = Color(0xFFBDF0CE),
    tertiary = ClayTerracotta,
    background = ForestDark,
    onBackground = OffWhite,
    surface = ForestSurface,
    onSurface = OffWhite,
    surfaceVariant = ForestSurfaceVariant,
    onSurfaceVariant = MutedSage,
    error = Color(0xFFFFB4AB),
)

private val FieldLightColorScheme = lightColorScheme(
    primary = Color(0xFF8A5A00),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFFFDEA6),
    onPrimaryContainer = Color(0xFF2C1A00),
    secondary = Color(0xFF2C6A43),
    onSecondary = Color.White,
    background = Color(0xFFF6F7F2),
    onBackground = Color(0xFF181D18),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF181D18),
    surfaceVariant = Color(0xFFE1E6DF),
    onSurfaceVariant = Color(0xFF424942),
)

@Composable
fun ZaycelovTheme(
    darkTheme: Boolean = true,
    content: @Composable () -> Unit,
) {
    MaterialTheme(
        colorScheme = if (darkTheme) FieldDarkColorScheme else FieldLightColorScheme,
        content = content,
    )
}
