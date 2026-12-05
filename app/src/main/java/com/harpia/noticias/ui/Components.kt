package com.harpia.noticias.ui

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.browser.customtabs.CustomTabsIntent
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Article as ArticleIcon
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.harpia.noticias.data.Article
import com.harpia.noticias.data.Store
import java.util.Locale
import kotlin.math.abs

// ---------------------------------------------------------------- helpers

fun timeAgo(ms: Long): String {
    if (ms <= 0) return ""
    val diff = (System.currentTimeMillis() - ms).coerceAtLeast(0)
    val min = diff / 60_000
    return when (I18n.activeLang()) {
        "en" -> when {
            min < 1 -> "now"
            min < 60 -> "${min}m ago"
            min < 60 * 24 -> "${min / 60}h ago"
            min < 60 * 24 * 2 -> "yesterday"
            else -> "${min / (60 * 24)}d ago"
        }
        "es" -> when {
            min < 1 -> "ahora"
            min < 60 -> "hace $min min"
            min < 60 * 24 -> "hace ${min / 60} h"
            min < 60 * 24 * 2 -> "ayer"
            else -> "hace ${min / (60 * 24)} días"
        }
        "ja" -> when {
            min < 1 -> "今"
            min < 60 -> "${min}分前"
            min < 60 * 24 -> "${min / 60}時間前"
            min < 60 * 24 * 2 -> "昨日"
            else -> "${min / (60 * 24)}日前"
        }
        else -> when {
            min < 1 -> "agora"
            min < 60 -> "há $min min"
            min < 60 * 24 -> "há ${min / 60} h"
            min < 60 * 24 * 2 -> "ontem"
            else -> "há ${min / (60 * 24)} dias"
        }
    }
}

fun pct(v: Double): String {
    if (!v.isFinite() || abs(v) < 0.05) return "0,0%"
    val s = String.format(Locale("pt", "BR"), "%.1f%%", abs(v))
    return (if (v > 0) "+" else "-") + s
}

fun parseHex(hex: String, fallback: Color = Color(0xFF3F5878)): Color =
    runCatching { Color(android.graphics.Color.parseColor(hex)) }.getOrDefault(fallback)

fun openLink(context: Context, url: String) {
    if (url.isBlank()) return
    val uri = Uri.parse(url)
    try {
        CustomTabsIntent.Builder().setShowTitle(true).build().launchUrl(context, uri)
    } catch (_: Exception) {
        runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, uri).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
    }
}

fun shareLink(context: Context, a: Article) {
    val src = a.brand.ifBlank { a.source }.ifBlank { "Harpia Notícias" }
    val msg = "*${a.title}*\n$src · Via Harpia Notícias\n${a.link}"
    val i = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, msg)
    runCatching { context.startActivity(Intent.createChooser(i, "Compartilhar").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
}

// ---------------------------------------------------------------- cabeçalho

@Composable
fun ScreenHeader(title: String, modifier: Modifier = Modifier, action: @Composable (() -> Unit)? = null) {
    val g = glassPalette()
    Row(
        modifier.fillMaxWidth().padding(start = 20.dp, end = 16.dp, top = 14.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            title,
            style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold, fontSize = 27.sp),
            color = g.textPrimary,
            modifier = Modifier.weight(1f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        action?.invoke()
    }
}

/**
 * v0.50 — Cabeçalho fixo moderno com transição suave ao rolar:
 * compacto no scroll, fundo fosco translúcido, linha divisória sutil e pílula contextual (ex.: temperatura ou dólar).
 */
@Composable
fun StickyModernHeader(
    title: String,
    scrolled: Boolean,
    subtitleChip: String = "",
    modifier: Modifier = Modifier,
    action: @Composable (() -> Unit)? = null,
) {
    val g = glassPalette()
    val bgColor by androidx.compose.animation.animateColorAsState(
        targetValue = if (scrolled) MaterialTheme.colorScheme.background.copy(alpha = 0.95f) else Color.Transparent,
        animationSpec = androidx.compose.animation.core.tween(200),
        label = "hdr_bg",
    )
    val divAlpha by androidx.compose.animation.core.animateFloatAsState(
        targetValue = if (scrolled) 0.55f else 0f,
        animationSpec = androidx.compose.animation.core.tween(200),
        label = "hdr_div",
    )
    val topPad by androidx.compose.animation.core.animateDpAsState(
        targetValue = if (scrolled) 8.dp else 14.dp,
        animationSpec = androidx.compose.animation.core.tween(200),
        label = "hdr_top",
    )
    val bottomPad by androidx.compose.animation.core.animateDpAsState(
        targetValue = if (scrolled) 8.dp else 10.dp,
        animationSpec = androidx.compose.animation.core.tween(200),
        label = "hdr_bot",
    )
    val titleSize by androidx.compose.animation.core.animateFloatAsState(
        targetValue = if (scrolled) 21f else 27f,
        animationSpec = androidx.compose.animation.core.tween(200),
        label = "hdr_sz",
    )
    val elev by androidx.compose.animation.core.animateDpAsState(
        targetValue = if (scrolled) 6.dp else 0.dp,
        animationSpec = androidx.compose.animation.core.tween(200),
        label = "hdr_elev",
    )
    Surface(
        color = bgColor,
        shadowElevation = elev,
        modifier = modifier.fillMaxWidth(),
    ) {
        Column(Modifier.fillMaxWidth()) {
            Row(
                Modifier.fillMaxWidth().padding(start = 20.dp, end = 16.dp, top = topPad, bottom = bottomPad),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        title,
                        style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold, fontSize = titleSize.sp),
                        color = g.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (scrolled && subtitleChip.isNotBlank()) {
                        Surface(
                            shape = RoundedCornerShape(50),
                            color = g.surface,
                            border = androidx.compose.foundation.BorderStroke(1.dp, g.border),
                        ) {
                            Text(
                                subtitleChip,
                                color = g.accent,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                            )
                        }
                    }
                }
                action?.invoke()
            }
            if (divAlpha > 0.01f) {
                Box(
                    Modifier
                        .fillMaxWidth()
                        .height(1.dp)
                        .background(MaterialTheme.colorScheme.outlineVariant.copy(alpha = divAlpha))
                )
            }
        }
    }
}

@Composable
fun RoundIconButton(icon: androidx.compose.ui.graphics.vector.ImageVector, contentDescription: String, onClick: () -> Unit) {
    val g = glassPalette()
    Surface(
        onClick = onClick,
        shape = CircleShape,
        color = g.surface,
        border = androidx.compose.foundation.BorderStroke(1.dp, g.border),
        modifier = Modifier.size(42.dp),
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(icon, contentDescription, tint = g.textPrimary, modifier = Modifier.size(21.dp))
        }
    }
}

// ---------------------------------------------------------------- marca da fonte

@Composable
fun BrandLabel(a: Article, size: Int = 17) {
    Text(
        a.brand.ifBlank { a.source },
        style = BrandText.copy(fontSize = size.sp),
        color = parseHex(a.color),
        maxLines = 1,
    )
}

@Composable
fun SourceChip(a: Article) {
    Surface(shape = RoundedCornerShape(50), color = MaterialTheme.colorScheme.surfaceVariant) {
        Row(Modifier.padding(horizontal = 10.dp, vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(
                if (a.pinned) Icons.Outlined.PushPin else Icons.Outlined.ArticleIcon,
                null,
                Modifier.size(15.dp),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.width(6.dp))
            Text(a.source.ifBlank { a.brand }, style = MaterialTheme.typography.labelLarge, maxLines = 1)
        }
    }
}

@Composable
fun CategoryChip(text: String) {
    Surface(shape = RoundedCornerShape(50), color = MaterialTheme.colorScheme.surfaceVariant) {
        Text(text, Modifier.padding(horizontal = 12.dp, vertical = 5.dp), style = MaterialTheme.typography.labelLarge)
    }
}

// ---------------------------------------------------------------- cards

@Composable
fun ArticleCard(a: Article, onOpen: (Article) -> Unit, modifier: Modifier = Modifier, showBrand: Boolean = true) {
    val saved = Store.isSaved(a)
    val read = Store.isRead(a.link)
    val haptic = LocalHapticFeedback.current
    val ctx = androidx.compose.ui.platform.LocalContext.current
    Surface(
        onClick = { onOpen(a) },
        shape = RoundedCornerShape(22.dp),
        color = LocalNewsColors.current.card,
        modifier = modifier.fillMaxWidth().heightIn(min = 148.dp),
    ) {
        Column(Modifier.fillMaxWidth().heightIn(min = 148.dp).padding(start = 18.dp, top = 16.dp, bottom = 8.dp, end = 16.dp), verticalArrangement = Arrangement.SpaceBetween) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
                Column(Modifier.weight(1f)) {
                    if (showBrand) {
                        BrandLabel(a)
                        Spacer(Modifier.height(4.dp))
                    }
                    Text(a.title, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface.copy(alpha = if (read) 0.62f else 1f), maxLines = 4, overflow = TextOverflow.Ellipsis)
                }
                if (a.image.isNotBlank()) {
                    Spacer(Modifier.width(14.dp))
                    AsyncImage(
                        model = a.image,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.padding(top = 2.dp).size(104.dp).clip(RoundedCornerShape(14.dp))
                            .background(MaterialTheme.colorScheme.surfaceVariant),
                    )
                }
            }
            Spacer(Modifier.height(6.dp))
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        timeAgo(a.published),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    if (read) {
                        Surface(shape = RoundedCornerShape(50), color = MaterialTheme.colorScheme.surfaceVariant) {
                            Text(
                                tr("already_read"),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                            )
                        }
                    }
                }
                IconButton(onClick = { haptic.performHapticFeedback(HapticFeedbackType.LongPress); Store.toggleSaved(a); toastSaved(ctx, Store.isSaved(a)) }, modifier = Modifier.size(36.dp)) {
                    Icon(
                        if (saved) Icons.Filled.Bookmark else Icons.Outlined.BookmarkBorder,
                        if (saved) "Remover dos salvos" else "Salvar",
                        tint = if (saved) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

@Composable
fun HeroCard(a: Article, onOpen: (Article) -> Unit, modifier: Modifier = Modifier) {
    Surface(
        onClick = { onOpen(a) },
        shape = RoundedCornerShape(26.dp),
        color = LocalNewsColors.current.card,
        modifier = modifier.fillMaxWidth().height(384.dp),
    ) {
        Column(Modifier.fillMaxSize()) {
            Box(Modifier.fillMaxWidth().height(190.dp).background(MaterialTheme.colorScheme.surfaceVariant)) {
                if (a.image.isNotBlank()) {
                    AsyncImage(a.image, null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                }
            }
            Column(Modifier.fillMaxSize().padding(start = 20.dp, end = 20.dp, top = 14.dp, bottom = 16.dp)) {
                SourceChip(a)
                Spacer(Modifier.height(8.dp))
                Text(a.title, style = MaterialTheme.typography.titleLarge, maxLines = 2, overflow = TextOverflow.Ellipsis)
                if (a.summary.isNotBlank()) {
                    Spacer(Modifier.height(6.dp))
                    Text(
                        a.summary,
                        style = MaterialTheme.typography.bodyMedium,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.85f),
                    )
                }
                Spacer(Modifier.weight(1f))
                Text(timeAgo(a.published), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

/** Card de notícia estilo "Finanças": título grande, chip de categoria e imagem à direita. */
@Composable
fun CompactNewsCard(a: Article, onOpen: (Article) -> Unit, modifier: Modifier = Modifier) {
    Surface(onClick = { onOpen(a) }, shape = RoundedCornerShape(22.dp), color = LocalNewsColors.current.card, modifier = modifier.fillMaxWidth()) {
        Row(Modifier.padding(18.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(a.title, style = MaterialTheme.typography.titleLarge.copy(fontSize = 19.sp, lineHeight = 25.sp), maxLines = 3, overflow = TextOverflow.Ellipsis)
                Spacer(Modifier.height(10.dp))
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    CategoryChip(a.category)
                    Text(timeAgo(a.published), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            if (a.image.isNotBlank()) {
                Spacer(Modifier.width(14.dp))
                AsyncImage(
                    a.image, null, contentScale = ContentScale.Crop,
                    modifier = Modifier.size(104.dp).clip(RoundedCornerShape(14.dp)).background(MaterialTheme.colorScheme.surfaceVariant),
                )
            }
        }
    }
}

// ---------------------------------------------------------------- estados

@Composable
fun MessageState(title: String, subtitle: String, onRetry: (() -> Unit)? = null, modifier: Modifier = Modifier) {
    Column(modifier.fillMaxWidth().padding(32.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Icon(Icons.Outlined.CloudOff, null, Modifier.size(48.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(12.dp))
        Text(title, style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
        Spacer(Modifier.height(4.dp))
        Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
        if (onRetry != null) {
            Spacer(Modifier.height(16.dp))
            Button(onClick = onRetry) { Text(tl("Tentar de novo")) }
        }
    }
}

// ---------------------------------------------------------------- gráficos

/** Linha que fica verde acima do primeiro ponto e vermelha abaixo, com preenchimento suave. */
@Composable
fun Sparkline(points: List<Double>, modifier: Modifier = Modifier, height: Dp = 56.dp) {
    val up = LocalNewsColors.current.up
    val down = LocalNewsColors.current.down
    Canvas(modifier.fillMaxWidth().height(height)) {
        if (points.size < 2) {
            drawLine(up.copy(alpha = 0.5f), Offset(0f, size.height / 2), Offset(size.width, size.height / 2), strokeWidth = 4f, cap = StrokeCap.Round)
            return@Canvas
        }
        val min = points.min()
        val max = points.max()
        val range = (max - min).takeIf { it > 0 } ?: 1.0
        val stepX = size.width / (points.size - 1)
        val pad = 4f
        fun y(v: Double) = (pad + (1 - ((v - min) / range)) * (size.height - pad * 2)).toFloat()
        val base = points.first()
        val last = points.last()
        // preenchimento
        val fill = Path().apply {
            moveTo(0f, size.height)
            points.forEachIndexed { i, v -> lineTo(i * stepX, y(v)) }
            lineTo(size.width, size.height)
            close()
        }
        val fillColor = if (last >= base) up else down
        drawPath(fill, Brush.verticalGradient(listOf(fillColor.copy(alpha = 0.22f), Color.Transparent)))
        // segmentos coloridos
        for (i in 1 until points.size) {
            val c = if (points[i] >= base) up else down
            drawLine(c, Offset((i - 1) * stepX, y(points[i - 1])), Offset(i * stepX, y(points[i])), strokeWidth = 5f, cap = StrokeCap.Round)
        }
    }
}

/** Ilustração simples de clima desenhada em Canvas (sol, nuvem, chuva...). */
@Composable
fun WeatherArt(icon: String, isDay: Boolean, modifier: Modifier = Modifier) {
    val sun = Color(0xFFFFC107)
    val moon = Color(0xFFB0BEC5)
    val cloud = Color(0xFFD5DAE1)
    val cloudDark = Color(0xFF9AA4B1)
    val drop = Color(0xFF4A90E2)
    Canvas(modifier.size(76.dp, 64.dp)) {
        val w = size.width
        val h = size.height
        val showSun = icon == "sun" || icon == "partly"
        val showCloud = icon != "sun"
        if (showSun) {
            val c = if (icon == "sun") Offset(w * 0.5f, h * 0.5f) else Offset(w * 0.62f, h * 0.36f)
            val r = if (icon == "sun") h * 0.32f else h * 0.26f
            drawCircle(if (isDay) sun else moon, r, c)
        }
        if (showCloud) {
            val col = if (icon == "rain" || icon == "storm" || icon == "drizzle") cloudDark else cloud
            val baseY = if (icon == "rain" || icon == "storm" || icon == "drizzle" || icon == "snow") h * 0.55f else h * 0.68f
            drawCircle(col, h * 0.2f, Offset(w * 0.3f, baseY))
            drawCircle(col, h * 0.26f, Offset(w * 0.5f, baseY - h * 0.1f))
            drawCircle(col, h * 0.19f, Offset(w * 0.7f, baseY))
            drawRoundRect(
                col,
                topLeft = Offset(w * 0.3f, baseY - h * 0.02f),
                size = Size(w * 0.4f, h * 0.2f),
                cornerRadius = androidx.compose.ui.geometry.CornerRadius(h * 0.1f),
            )
            if (icon == "rain" || icon == "drizzle" || icon == "storm") {
                for (k in 0..2) {
                    val x = w * (0.35f + k * 0.15f)
                    drawLine(drop, Offset(x, baseY + h * 0.24f), Offset(x - w * 0.04f, baseY + h * 0.40f), strokeWidth = 5f, cap = StrokeCap.Round)
                }
            }
            if (icon == "snow") {
                for (k in 0..2) drawCircle(Color.White, h * 0.05f, Offset(w * (0.35f + k * 0.15f), baseY + h * 0.32f))
            }
            if (icon == "storm") {
                val bolt = Path().apply {
                    moveTo(w * 0.52f, baseY + h * 0.18f); lineTo(w * 0.44f, baseY + h * 0.34f)
                    lineTo(w * 0.52f, baseY + h * 0.34f); lineTo(w * 0.46f, baseY + h * 0.46f)
                }
                drawPath(bolt, sun, style = Stroke(width = 5f, cap = StrokeCap.Round, join = StrokeJoin.Round))
            }
            if (icon == "fog") {
                for (k in 0..1) {
                    val yy = baseY + h * (0.24f + k * 0.12f)
                    drawLine(cloudDark, Offset(w * 0.25f, yy), Offset(w * 0.75f, yy), strokeWidth = 5f, cap = StrokeCap.Round)
                }
            }
        }
    }
}

@Composable
fun SectionTitle(text: String, modifier: Modifier = Modifier) {
    Text(text, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold, modifier = modifier.padding(horizontal = 20.dp, vertical = 8.dp))
}

fun Modifier.clickableNoRipple(onClick: () -> Unit): Modifier = this.clickable(onClick = onClick)


@Composable
fun SkeletonCard(modifier: Modifier = Modifier) {
    val transition = rememberInfiniteTransition(label = "skeleton")
    val alpha by transition.animateFloat(
        initialValue = 0.25f,
        targetValue = 0.6f,
        animationSpec = infiniteRepeatable(tween(850), RepeatMode.Reverse),
        label = "alpha",
    )
    val fill = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = alpha)
    Surface(
        shape = RoundedCornerShape(22.dp),
        color = LocalNewsColors.current.card,
        modifier = modifier.fillMaxWidth().height(136.dp),
    ) {
        Row(Modifier.fillMaxSize().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Box(Modifier.width(84.dp).height(12.dp).clip(RoundedCornerShape(6.dp)).background(fill))
                Box(Modifier.fillMaxWidth().height(16.dp).clip(RoundedCornerShape(6.dp)).background(fill))
                Box(Modifier.fillMaxWidth(0.75f).height(16.dp).clip(RoundedCornerShape(6.dp)).background(fill))
                Box(Modifier.width(64.dp).height(10.dp).clip(RoundedCornerShape(5.dp)).background(fill))
            }
            Spacer(Modifier.width(14.dp))
            Box(Modifier.size(92.dp).clip(RoundedCornerShape(14.dp)).background(fill))
        }
    }
}
