package com.harpia.noticias.admin

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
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
    val bg = Color(0xFF0B0E14)
    val panel = Color(0xFF131822)
    val tile = Color(0xFF1A2130)
    val border = Color(0xFF242D3F)
    val gold = Color(0xFFE2B857)
    val goldBg = Color(0x26E2B857)
    val ok = Color(0xFF22C55E)
    val okBg = Color(0x2422C55E)
    val warn = Color(0xFFF59E0B)
    val error = Color(0xFFEF4444)
    val accent = Color(0xFF5B9BFF)
    val teal = Color(0xFF38BDF8)
    val muted = Color(0xFF94A3B8)
    val pinActive = Color(0xFF1E3A5F)

    fun category(cat: String): Color = when (cat) {
        "Economia", "Mercados" -> Color(0xFF38BDF8)
        "Futebol", "Esportes", "F1" -> Color(0xFF34D399)
        "Brasil" -> Color(0xFF60A5FA)
        "Mundo" -> Color(0xFFA78BFA)
        "Tecnologia" -> Color(0xFFFBBF24)
        else -> Color(0xFFCBD5E1)
    }
}

private val Scheme = darkColorScheme(
    primary = AdminColors.gold,
    onPrimary = Color(0xFF141007),
    primaryContainer = Color(0xFF2C2516),
    onPrimaryContainer = Color(0xFFFDE68A),
    secondary = AdminColors.accent,
    onSecondary = Color(0xFF061630),
    secondaryContainer = Color(0xFF1B2B48),
    onSecondaryContainer = Color(0xFFDBEAFE),
    background = AdminColors.bg,
    onBackground = Color(0xFFF1F5F9),
    surface = AdminColors.bg,
    onSurface = Color(0xFFF1F5F9),
    surfaceVariant = AdminColors.tile,
    onSurfaceVariant = AdminColors.muted,
    surfaceContainer = AdminColors.panel,
    surfaceContainerHigh = AdminColors.tile,
    surfaceContainerLow = AdminColors.panel,
    outline = AdminColors.border,
    outlineVariant = AdminColors.border,
    error = AdminColors.error,
)

private val Type = Typography().let { t ->
    t.copy(
        titleLarge = t.titleLarge.copy(fontSize = 20.sp, fontWeight = FontWeight.SemiBold),
        titleMedium = t.titleMedium.copy(fontSize = 16.sp, fontWeight = FontWeight.SemiBold),
    )
}

@Composable
fun AdminTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = Scheme, typography = Type, content = content)
}

@Composable
fun Panel(
    modifier: Modifier = Modifier,
    borderColor: Color = AdminColors.border,
    content: @Composable ColumnScope.() -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = AdminColors.panel,
        border = BorderStroke(1.dp, borderColor),
        modifier = modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(16.dp), content = content)
    }
}

@Composable
fun SegmentedBar(options: List<String>, selected: Int, onSelect: (Int) -> Unit, modifier: Modifier = Modifier) {
    Surface(
        shape = RoundedCornerShape(50),
        color = AdminColors.panel,
        border = BorderStroke(1.dp, AdminColors.border),
        modifier = modifier.fillMaxWidth(),
    ) {
        Row(Modifier.padding(4.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            options.forEachIndexed { idx, label ->
                val active = idx == selected
                Surface(
                    onClick = { onSelect(idx) },
                    shape = RoundedCornerShape(50),
                    color = if (active) AdminColors.tile else Color.Transparent,
                    border = if (active) BorderStroke(1.dp, AdminColors.gold.copy(alpha = 0.5f)) else null,
                    modifier = Modifier.weight(1f),
                ) {
                    Box(Modifier.padding(vertical = 9.dp, horizontal = 8.dp), contentAlignment = Alignment.Center) {
                        Text(
                            label,
                            color = if (active) AdminColors.gold else AdminColors.muted,
                            fontSize = 13.sp,
                            fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                            maxLines = 1,
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun CategoryPill(cat: String) {
    Surface(shape = RoundedCornerShape(50), color = AdminColors.category(cat).copy(alpha = 0.22f)) {
        Text(
            cat,
            color = AdminColors.category(cat),
            fontWeight = FontWeight.SemiBold,
            fontSize = 12.sp,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
        )
    }
}

@Composable
fun Avatar(letter: String, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        shape = CircleShape,
        color = AdminColors.goldBg,
        border = BorderStroke(1.dp, AdminColors.gold.copy(alpha = 0.5f)),
        modifier = Modifier.size(38.dp),
    ) {
        Box(contentAlignment = Alignment.Center) {
            Text(letter, color = AdminColors.gold, fontWeight = FontWeight.Bold, fontSize = 15.sp)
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
