package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.example.data.model.ThemeMode

private val AtelierLightColorScheme = lightColorScheme(
    primary = SapphireRoyal,
    onPrimary = Color.White,
    primaryContainer = SapphireSoft,
    onPrimaryContainer = SapphireDeep,
    secondary = GoldBurnished,
    onSecondary = Color.White,
    secondaryContainer = GoldContainerLight,
    onSecondaryContainer = Color(0xFF3E2C00),
    tertiary = EmeraldBuilt,
    onTertiary = Color.White,
    tertiaryContainer = EmeraldSoft,
    onTertiaryContainer = Color(0xFF083824),
    background = IvoryBackground,
    onBackground = InkPrimary,
    surface = IvorySurface,
    onSurface = InkPrimary,
    surfaceVariant = IvorySurfaceVariant,
    onSurfaceVariant = InkSecondary,
    outline = Color(0xFFD5CBB8),
    error = RubyHeart,
    onError = Color.White
)

private val AtelierDarkColorScheme = darkColorScheme(
    primary = GoldBright,
    onPrimary = Color(0xFF281D00),
    primaryContainer = SapphireRoyal,
    onPrimaryContainer = Color(0xFFE0ECFF),
    secondary = GoldBurnished,
    onSecondary = Color.White,
    secondaryContainer = GoldContainerDark,
    onSecondaryContainer = GoldBright,
    tertiary = Color(0xFF5CE0A8),
    onTertiary = Color(0xFF003823),
    tertiaryContainer = Color(0xFF144D36),
    onTertiaryContainer = Color(0xFFD7F4E6),
    background = ObsidianBackground,
    onBackground = ParchmentText,
    surface = ObsidianSurface,
    onSurface = ParchmentText,
    surfaceVariant = ObsidianSurfaceVariant,
    onSurfaceVariant = ParchmentMuted,
    outline = Color(0xFF344564),
    error = Color(0xFFFF7A85),
    onError = Color(0xFF47000A)
)

private val AtelierShapes = Shapes(
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(30.dp)
)

@Composable
fun AtelierTheme(
    themeMode: ThemeMode = ThemeMode.DARK,
    seniorLargeText: Boolean = false,
    content: @Composable () -> Unit
) {
    val useDark = when (themeMode) {
        ThemeMode.AUTO -> isSystemInDarkTheme()
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }
    val colorScheme = if (useDark) AtelierDarkColorScheme else AtelierLightColorScheme
    val typography = buildAppTypography(seniorLargeText = seniorLargeText)

    MaterialTheme(
        colorScheme = colorScheme,
        typography = typography,
        shapes = AtelierShapes,
        content = content
    )
}
