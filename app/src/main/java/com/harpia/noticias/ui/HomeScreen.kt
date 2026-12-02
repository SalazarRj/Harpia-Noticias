package com.harpia.noticias.ui

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AccountCircle
import androidx.compose.material.icons.outlined.MyLocation
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.harpia.noticias.data.Article
import com.harpia.noticias.data.TickerItem
import com.harpia.noticias.data.Weather

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    state: HomeState,
    hasLocation: Boolean,
    onProfile: () -> Unit,
    onOpen: (Article) -> Unit,
    onRequestLocation: () -> Unit,
) {
    val d = state.data
    PullToRefreshBox(
        isRefreshing = state.loading && d != null,
        onRefresh = { state.load() },
        modifier = Modifier.fillMaxSize(),
    ) {
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 24.dp)) {
            item(key = "header") {
                ScreenHeader("Início") { RoundIconButton(Icons.Outlined.AccountCircle, "Perfil e salvos", onProfile) }
            }
            item(key = "weather") {
                WeatherCard(d?.weather, hasLocation, onRequestLocation, Modifier.padding(horizontal = 16.dp, vertical = 8.dp))
            }
            if (!d?.ticker.isNullOrEmpty()) {
                item(key = "ticker") { TickerStrip(d!!.ticker, Modifier.padding(start = 16.dp, top = 8.dp, bottom = 12.dp)) }
            }
            if (!d?.featured.isNullOrEmpty()) {
                item(key = "featured") { FeaturedPager(d!!.featured, onOpen) }
            }
            if (!d?.latest.isNullOrEmpty()) {
                item(key = "latest-title") { SectionTitle("Últimas", Modifier.padding(top = 12.dp)) }
                items(d!!.latest, key = { "l" + it.id }) { a ->
                    ArticleCard(a, onOpen, Modifier.padding(horizontal = 16.dp, vertical = 6.dp))
                }
            }
            if (d == null && state.loading) {
                item(key = "loading") {
                    Box(Modifier.fillMaxWidth().padding(48.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
                }
            }
            if (state.error != null && (d == null || (d.featured.isEmpty() && d.latest.isEmpty()))) {
                item(key = "error") { MessageState("Não deu para carregar", state.error ?: "", onRetry = { state.load() }) }
            } else if (d != null && !state.loading && d.featured.isEmpty() && d.latest.isEmpty()) {
                item(key = "empty") {
                    MessageState("Ainda sem notícias", "O servidor está buscando as primeiras notícias. Puxe para atualizar em instantes.", onRetry = { state.load() })
                }
            }
        }
    }
}

@Composable
private fun WeatherCard(w: Weather?, hasLocation: Boolean, onRequestLocation: () -> Unit, modifier: Modifier = Modifier) {
    Surface(
        onClick = { if (!hasLocation) onRequestLocation() },
        shape = RoundedCornerShape(26.dp),
        color = LocalNewsColors.current.card,
        modifier = modifier.fillMaxWidth(),
    ) {
        Row(Modifier.padding(horizontal = 20.dp, vertical = 18.dp), verticalAlignment = Alignment.CenterVertically) {
            WeatherArt(w?.icon ?: "partly", w?.isDay ?: true)
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                if (w != null) {
                    Text("${w.temp}°C", style = MaterialTheme.typography.displaySmall.copy(fontWeight = FontWeight.Medium, fontSize = 40.sp))
                    Text(w.description, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.85f))
                } else {
                    Text("--°C", style = MaterialTheme.typography.displaySmall.copy(fontWeight = FontWeight.Medium, fontSize = 40.sp))
                    Text("Clima indisponível", style = MaterialTheme.typography.titleMedium)
                }
            }
            Column(horizontalAlignment = Alignment.End) {
                if (w != null) {
                    Text("↑ ${w.max}°", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text("↓ ${w.min}°", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                if (!hasLocation) {
                    Spacer(Modifier.height(4.dp))
                    Icon(Icons.Outlined.MyLocation, "Usar minha localização", Modifier.size(18.dp), tint = MaterialTheme.colorScheme.primary)
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun TickerStrip(items: List<TickerItem>, modifier: Modifier = Modifier) {
    val colors = LocalNewsColors.current
    val onBg = MaterialTheme.colorScheme.onSurface
    val text = buildAnnotatedString {
        items.forEachIndexed { i, t ->
            if (i > 0) withStyle(SpanStyle(color = onBg.copy(alpha = 0.45f))) { append("   |   ") }
            withStyle(SpanStyle(color = onBg)) {
                append(t.label)
                if (t.value.isNotBlank()) append(" " + t.value)
            }
            append(" ")
            withStyle(SpanStyle(color = if (t.change >= 0) colors.up else colors.down, fontWeight = FontWeight.Medium)) { append(pct(t.change)) }
        }
        append("        ")
    }
    Surface(
        shape = RoundedCornerShape(topStart = 18.dp, bottomStart = 18.dp),
        color = colors.tickerBg,
        modifier = modifier.fillMaxWidth(),
    ) {
        Text(
            text,
            style = MaterialTheme.typography.titleMedium.copy(fontSize = 17.sp),
            maxLines = 1,
            modifier = Modifier.padding(vertical = 13.dp).padding(start = 18.dp).basicMarquee(iterations = Int.MAX_VALUE),
        )
    }
}

@Composable
private fun FeaturedPager(items: List<Article>, onOpen: (Article) -> Unit) {
    val pager = rememberPagerState(pageCount = { items.size })
    Column {
        HorizontalPager(
            state = pager,
            contentPadding = PaddingValues(start = 16.dp, end = 40.dp),
            pageSpacing = 12.dp,
            verticalAlignment = Alignment.Top,
        ) { page ->
            HeroCard(items[page], onOpen)
        }
        if (items.size > 1) {
            Row(Modifier.fillMaxWidth().padding(top = 12.dp), horizontalArrangement = Arrangement.Center) {
                repeat(items.size) { i ->
                    val active = i == pager.currentPage
                    Box(
                        Modifier.padding(horizontal = 3.dp)
                            .size(if (active) 8.dp else 6.dp)
                            .background(
                                if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline.copy(alpha = 0.6f),
                                CircleShape,
                            ),
                    )
                }
            }
        }
    }
}
