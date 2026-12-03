package com.harpia.noticias.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/*
 * v0.39 — Sistema visual Glassmorphism unificado (adaptável a tema escuro e claro).
 * Vidro fosco translúcido, bordas finas iluminadas e brilho suave azul/ciano.
 */

@Immutable
data class GlassPalette(
    val isDark: Boolean,
    val bgTop: Color,
    val bgMid: Color,
    val bgBottom: Color,
    val ambientGlow: Color,
    val surface: Color,
    val surfaceElevated: Color,
    val surfaceActive: Color,
    val border: Color,
    val borderActive: Color,
    val accent: Color,
    val accentSoft: Color,
    val gold: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val textMuted: Color,
    val dangerSurface: Color,
    val dangerBorder: Color,
    val dangerText: Color,
)

private val DarkGlassPalette = GlassPalette(
    isDark = true,
    bgTop = Color(0xFF07111F),
    bgMid = Color(0xFF0B1628),
    bgBottom = Color(0xFF060B15),
    ambientGlow = Color(0x3038BDF8),
    surface = Color(0xB8142136),
    surfaceElevated = Color(0xD9172740),
    surfaceActive = Color(0x3838BDF8),
    border = Color(0x28FFFFFF),
    borderActive = Color(0xAA38BDF8),
    accent = Color(0xFF38BDF8),
    accentSoft = Color(0x2E38BDF8),
    gold = Color(0xFFFACC15),
    textPrimary = Color(0xFFF8FAFC),
    textSecondary = Color(0xFFCBD5E1),
    textMuted = Color(0xFF8A99B0),
    dangerSurface = Color(0x28EF4444),
    dangerBorder = Color(0x66EF4444),
    dangerText = Color(0xFFFCA5A5),
)

private val LightGlassPalette = GlassPalette(
    isDark = false,
    bgTop = Color(0xFFEEF4FB),
    bgMid = Color(0xFFF4F7FC),
    bgBottom = Color(0xFFE9F0FA),
    ambientGlow = Color(0x221A73E8),
    surface = Color(0xE8FFFFFF),
    surfaceElevated = Color(0xF5FFFFFF),
    surfaceActive = Color(0x1E1A73E8),
    border = Color(0x22182C4C),
    borderActive = Color(0x991A73E8),
    accent = Color(0xFF1A73E8),
    accentSoft = Color(0x1F1A73E8),
    gold = Color(0xFFD97706),
    textPrimary = Color(0xFF0F172A),
    textSecondary = Color(0xFF334155),
    textMuted = Color(0xFF64748B),
    dangerSurface = Color(0x18DC2626),
    dangerBorder = Color(0x55DC2626),
    dangerText = Color(0xFFB91C1C),
)

@Composable
fun glassPalette(): GlassPalette =
    if (MaterialTheme.colorScheme.background.luminance() < 0.5f) DarkGlassPalette else LightGlassPalette

@Composable
fun GlassBackground(
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit,
) {
    val g = glassPalette()
    Box(
        modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(g.bgTop, g.bgMid, g.bgBottom)))
            .drawBehind {
                drawRect(
                    brush = Brush.radialGradient(
                        colors = listOf(g.ambientGlow, Color.Transparent),
                        center = Offset(size.width * 0.85f, size.height * 0.10f),
                        radius = size.width * 0.78f,
                    ),
                )
            },
        content = content,
    )
}

@Composable
fun GlassCard(
    modifier: Modifier = Modifier,
    active: Boolean = false,
    shape: Shape = RoundedCornerShape(20.dp),
    borderWidth: Dp = if (active) 1.3.dp else 1.dp,
    onClick: (() -> Unit)? = null,
    content: @Composable () -> Unit,
) {
    val g = glassPalette()
    val bg = if (active) g.surfaceActive else g.surface
    val border = BorderStroke(borderWidth, if (active) g.borderActive else g.border)
    if (onClick != null) {
        Surface(
            onClick = onClick,
            shape = shape,
            color = bg,
            border = border,
            modifier = modifier,
            content = content,
        )
    } else {
        Surface(
            shape = shape,
            color = bg,
            border = border,
            modifier = modifier,
            content = content,
        )
    }
}
