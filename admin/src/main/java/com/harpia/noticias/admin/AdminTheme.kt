package com.harpia.noticias.admin

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

object AdminColors {
    val bg = Color(0xFF121419)
    val panel = Color(0xFF1E2129)
    val tile = Color(0xFF2A2E38)
    val ok = Color(0xFF4CD07D)
    val warn = Color(0xFFFFB74D)
    val error = Color(0xFFFF6B6B)
    val accent = Color(0xFFA8C7FA)
    val teal = Color(0xFF7FE0EE)
    val muted = Color(0xFFAEB4C0)
    val pinActive = Color(0xFF23485A)

    /** Cor do chip por categoria (como no mockup: Economia/Futebol em ciano, Geral em cinza). */
    fun category(cat: String): Color = when (cat) {
        "Economia", "Mercados" -> Color(0xFF7EE3EC)
        "Futebol", "Esportes", "F1" -> Color(0xFF6FE0D0)
        "Brasil" -> Color(0xFFA8C7FA)
        "Mundo" -> Color(0xFFC9B6FF)
        "Tecnologia" -> Color(0xFFFFD580)
        else -> Color(0xFFC4C8D0)
    }
}

private val Scheme = darkColorScheme(
    primary = AdminColors.accent,
    onPrimary = Color(0xFF0B1E3A),
    primaryContainer = Color(0xFF2C3F5A),
    onPrimaryContainer = Color(0xFFD6E3F7),
    secondary = AdminColors.teal,
    onSecondary = Color(0xFF00363D),
    secondaryContainer = AdminColors.teal,
    onSecondaryContainer = Color(0xFF00363D),
    background = AdminColors.bg,
    onBackground = Color(0xFFE6E8EE),
    surface = AdminColors.bg,
    onSurface = Color(0xFFE6E8EE),
    surfaceVariant = AdminColors.tile,
    onSurfaceVariant = AdminColors.muted,
    surfaceContainer = AdminColors.panel,
    surfaceContainerHigh = AdminColors.tile,
    surfaceContainerLow = AdminColors.panel,
    outline = Color(0xFF6B7280),
    outlineVariant = Color(0xFF353A45),
    error = AdminColors.error,
)

private val Type = Typography().let { t ->
    t.copy(
        titleLarge = t.titleLarge.copy(fontSize = 24.sp, fontWeight = FontWeight.Normal),
        titleMedium = t.titleMedium.copy(fontSize = 17.sp),
    )
}

@Composable
fun AdminTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = Scheme, typography = Type, content = content)
}

@Composable
fun Panel(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Surface(shape = RoundedCornerShape(24.dp), color = AdminColors.panel, modifier = modifier.fillMaxWidth()) {
        Column(Modifier.padding(20.dp), content = content)
    }
}

@Composable
fun CategoryPill(cat: String) {
    Surface(shape = RoundedCornerShape(50), color = AdminColors.category(cat)) {
        Text(
            cat,
            color = Color(0xFF0F1A1C),
            fontWeight = FontWeight.Medium,
            fontSize = 14.sp,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp),
        )
    }
}

@Composable
fun Avatar(letter: String, onClick: () -> Unit) {
    Surface(onClick = onClick, shape = CircleShape, color = AdminColors.accent, modifier = Modifier.size(44.dp)) {
        Box(contentAlignment = Alignment.Center) {
            Text(letter, color = Color(0xFF0B1E3A), fontWeight = FontWeight.Bold, fontSize = 18.sp)
        }
    }
}

fun ago(ms: Long, now: Long = System.currentTimeMillis()): String {
    if (ms <= 0) return "nunca"
    val min = ((now - ms) / 60_000).coerceAtLeast(0)
    return when {
        min < 1 -> "agora"
        min < 60 -> "há $min min"
        min < 60 * 24 -> "há ${min / 60} h"
        else -> "há ${min / (60 * 24)} d"
    }
}
