package com.harpia.noticias.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.harpia.noticias.data.Store

@Immutable
data class NewsColors(
    val up: Color,
    val down: Color,
    val tickerBg: Color,
    val card: Color,
    val highlight: Color,
)

val LocalNewsColors = staticCompositionLocalOf {
    NewsColors(Color(0xFF1E8E3E), Color(0xFFD93025), Color(0xFFDDF0E2), Color.White, Color(0xFFE3EBF6))
}

private val Light = lightColorScheme(
    primary = Color(0xFF3F5878),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFD6E3F7),
    onPrimaryContainer = Color(0xFF14243A),
    secondaryContainer = Color(0xFFD6E3F7),
    onSecondaryContainer = Color(0xFF14243A),
    background = Color(0xFFF2F4F7),
    onBackground = Color(0xFF181C22),
    surface = Color(0xFFF2F4F7),
    onSurface = Color(0xFF181C22),
    surfaceVariant = Color(0xFFE2E7EE),
    onSurfaceVariant = Color(0xFF5B6470),
    surfaceContainer = Color(0xFFF7F8FA),
    outline = Color(0xFFB9C1CC),
    outlineVariant = Color(0xFFDCE1E8),
)

private val Dark = darkColorScheme(
    primary = Color(0xFFA8C7FA),
    onPrimary = Color(0xFF0B2342),
    primaryContainer = Color(0xFF2C3F5A),
    onPrimaryContainer = Color(0xFFD6E3F7),
    secondaryContainer = Color(0xFF2C3F5A),
    onSecondaryContainer = Color(0xFFD6E3F7),
    background = Color(0xFF111318),
    onBackground = Color(0xFFE3E5EA),
    surface = Color(0xFF111318),
    onSurface = Color(0xFFE3E5EA),
    surfaceVariant = Color(0xFF2A2E36),
    onSurfaceVariant = Color(0xFFAEB5C0),
    surfaceContainer = Color(0xFF1B1E24),
    outline = Color(0xFF4A505B),
    outlineVariant = Color(0xFF30343C),
)

private val AppTypography = Typography().let { t ->
    t.copy(
        headlineMedium = t.headlineMedium.copy(fontWeight = FontWeight.Medium, fontSize = 30.sp),
        titleLarge = t.titleLarge.copy(fontWeight = FontWeight.SemiBold, fontSize = 21.sp, lineHeight = 27.sp),
        titleMedium = t.titleMedium.copy(fontWeight = FontWeight.Medium, fontSize = 16.sp, lineHeight = 22.sp),
    )
}

@Composable
fun NewsTheme(content: @Composable () -> Unit) {
    val dark = when (Store.themeMode.value) {
        "light" -> false
        "dark" -> true
        else -> isSystemInDarkTheme()
    }
    val extra = if (dark) {
        NewsColors(Color(0xFF5FD38A), Color(0xFFFF7A6E), Color(0xFF1D3326), Color(0xFF1E2128), Color(0xFF243246))
    } else {
        NewsColors(Color(0xFF1E8E3E), Color(0xFFD93025), Color(0xFFDDF0E2), Color.White, Color(0xFFE3EBF6))
    }
    androidx.compose.runtime.CompositionLocalProvider(LocalNewsColors provides extra) {
        MaterialTheme(colorScheme = if (dark) Dark else Light, typography = AppTypography, content = content)
    }
}

val BrandText = TextStyle(fontWeight = FontWeight.Black, fontSize = 17.sp, letterSpacing = (-0.5).sp)
