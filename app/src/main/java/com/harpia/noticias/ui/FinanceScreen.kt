package com.harpia.noticias.ui

import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.MonetizationOn
import androidx.compose.material.icons.filled.EuroSymbol
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.ShowChart
import androidx.compose.material.icons.outlined.AttachMoney
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.harpia.noticias.data.Article
import com.harpia.noticias.data.Mover
import com.harpia.noticias.data.Quote
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FinanceScreen(state: FinanceState, onOpen: (Article) -> Unit) {
    LaunchedEffect(state) { if (!state.loadedOnce) state.load() }
    val d = state.data
    var moversOpen by rememberSaveable { mutableStateOf(true) }

    PullToRefreshBox(isRefreshing = state.loading && d != null, onRefresh = { state.load() }, modifier = Modifier.fillMaxSize()) {
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 24.dp)) {
            item(key = "h") { ScreenHeader("Finanças") }
            if (!d?.quotes.isNullOrEmpty()) {
                item(key = "quotes") {
                    val qs = d!!.quotes
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.padding(top = 8.dp, bottom = 8.dp),
                    ) {
                        items(qs, key = { it.symbol }) { q -> QuoteCard(q, highlight = q.symbol == qs.first().symbol) }
                    }
                }
            }
            if (!d?.movers.isNullOrEmpty()) {
                item(key = "movers") {
                    MoversCard(d!!.movers, moversOpen, { moversOpen = !moversOpen }, Modifier.padding(horizontal = 16.dp, vertical = 8.dp))
                }
            }
            if (!d?.news.isNullOrEmpty()) {
                item(key = "nt") { SectionTitle("Mercado e economia", Modifier.padding(top = 8.dp)) }
                items(d!!.news, key = { "f" + it.id }) { a ->
                    CompactNewsCard(a, onOpen, Modifier.padding(horizontal = 16.dp, vertical = 6.dp))
                }
            }
            if (d == null && state.loading) {
                item(key = "l") { Box(Modifier.fillMaxWidth().padding(48.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator() } }
            }
            if (d == null && state.error != null) {
                item(key = "e") { MessageState("Não deu para carregar", state.error ?: "", onRetry = { state.load() }) }
            }
        }
    }
}

private fun iconFor(symbol: String): ImageVector = when (symbol) {
    "USD" -> Icons.Outlined.AttachMoney
    "EUR" -> Icons.Filled.EuroSymbol
    "BTC" -> Icons.Filled.MonetizationOn
    else -> Icons.Filled.ShowChart
}

@Composable
private fun QuoteCard(q: Quote, highlight: Boolean) {
    val colors = LocalNewsColors.current
    val changeColor = if (q.change >= 0) colors.up else colors.down
    Surface(
        shape = RoundedCornerShape(26.dp),
        color = if (highlight) colors.highlight else colors.card,
        modifier = Modifier.width(206.dp),
    ) {
        Column(Modifier.padding(20.dp)) {
            Surface(shape = RoundedCornerShape(12.dp), color = MaterialTheme.colorScheme.primary) {
                Row(Modifier.padding(horizontal = 10.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(iconFor(q.symbol), null, Modifier.size(18.dp), tint = MaterialTheme.colorScheme.onPrimary)
                    Spacer(Modifier.width(4.dp))
                    Text(q.symbol, color = MaterialTheme.colorScheme.onPrimary, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                }
            }
            Spacer(Modifier.height(14.dp))
            Text(q.name, style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Medium))
            Text(
                q.display.ifBlank { String.format(Locale("pt", "BR"), "%,.2f", q.value) },
                style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.SemiBold),
                maxLines = 1,
            )
            Text("(${pct(q.change)})", color = changeColor, style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(10.dp))
            Sparkline(q.points, height = 52.dp)
        }
    }
}

@Composable
private fun MoversCard(movers: List<Mover>, open: Boolean, onToggle: () -> Unit, modifier: Modifier = Modifier) {
    val colors = LocalNewsColors.current
    Surface(shape = RoundedCornerShape(26.dp), color = colors.card, modifier = modifier.fillMaxWidth()) {
        Column(Modifier.padding(horizontal = 20.dp, vertical = 8.dp)) {
            Surface(onClick = onToggle, color = colors.card) {
                Row(Modifier.fillMaxWidth().padding(vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("Maiores Altas", style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Medium), modifier = Modifier.weight(1f))
                    Icon(if (open) Icons.Filled.KeyboardArrowUp else Icons.Filled.KeyboardArrowDown, if (open) "Recolher" else "Expandir")
                }
            }
            AnimatedVisibility(open) {
                Column {
                    movers.take(8).forEachIndexed { i, m ->
                        if (i > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        Row(Modifier.fillMaxWidth().padding(vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(m.symbol, style = MaterialTheme.typography.titleMedium)
                                Text(
                                    "R$ " + String.format(Locale("pt", "BR"), "%,.2f", m.value),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            val up = m.change >= 0
                            Text(pct(m.change), color = if (up) colors.up else colors.down, style = MaterialTheme.typography.titleMedium)
                            Spacer(Modifier.width(6.dp))
                            Icon(
                                if (up) Icons.Filled.ArrowUpward else Icons.Filled.ArrowDownward,
                                null,
                                Modifier.size(18.dp),
                                tint = if (up) colors.up else colors.down,
                            )
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                }
            }
        }
    }
}
