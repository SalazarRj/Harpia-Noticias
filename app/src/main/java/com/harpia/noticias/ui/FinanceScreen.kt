package com.harpia.noticias.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.EuroSymbol
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.MonetizationOn
import androidx.compose.material.icons.filled.ShowChart
import androidx.compose.material.icons.outlined.AttachMoney
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.OutlinedTextField
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.rememberCoroutineScope
import com.harpia.noticias.data.Api
import com.harpia.noticias.data.FinanceSearchItem
import kotlinx.coroutines.launch
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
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
import com.harpia.noticias.data.Store
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun FinanceScreen(state: FinanceState, onOpen: (Article) -> Unit) {
    LaunchedEffect(state) { if (!state.loadedOnce) state.load() }
    val d = state.data
    var moversOpen by rememberSaveable { mutableStateOf(true) }
    var showIndicesDialog by remember { mutableStateOf(false) }
    val selectedQuotes = Store.selectedQuotes.value

    if (showIndicesDialog && d != null) {
        val scope = rememberCoroutineScope()
        var searchQuery by remember { mutableStateOf("") }
        var searchResults by remember { mutableStateOf<List<FinanceSearchItem>>(emptyList()) }
        var searching by remember { mutableStateOf(false) }

        AlertDialog(
            onDismissRequest = { showIndicesDialog = false },
            title = { Text("Bolsas e cotações") },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = {
                            searchQuery = it
                            if (it.trim().length >= 2) {
                                scope.launch {
                                    searching = true
                                    searchResults = runCatching { Api.searchFinance(it) }.getOrDefault(emptyList())
                                    searching = false
                                }
                            } else {
                                searchResults = emptyList()
                            }
                        },
                        label = { Text("Pesquisar outra bolsa ou ativo") },
                        placeholder = { Text("Ex: Nikkei, FTSE, AAPL, IFIX...") },
                        leadingIcon = { Icon(Icons.Outlined.Search, null) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    if (searching) {
                        Spacer(Modifier.height(8.dp))
                        CircularProgressIndicator(Modifier.size(20.dp))
                    }
                    if (searchResults.isNotEmpty()) {
                        Spacer(Modifier.height(8.dp))
                        searchResults.take(5).forEach { item ->
                            Surface(
                                onClick = {
                                    Store.addCustomQuoteSymbol(item.symbol)
                                    searchQuery = ""
                                    searchResults = emptyList()
                                    state.load()
                                },
                                color = LocalNewsColors.current.card,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp),
                            ) {
                                Row(Modifier.padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Column(Modifier.weight(1f)) {
                                        Text("${item.name} (${item.symbol})", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                                        if (item.exchange.isNotBlank()) {
                                            Text(item.exchange, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        }
                                    }
                                    Icon(Icons.Filled.Add, "Adicionar", Modifier.size(18.dp), tint = MaterialTheme.colorScheme.primary)
                                }
                            }
                        }
                    }
                    Spacer(Modifier.height(12.dp))
                    Text(
                        "Selecionados:",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(6.dp))
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        d.quotes.forEach { q ->
                            val sel = q.symbol in selectedQuotes
                            FilterChip(
                                selected = sel,
                                onClick = { Store.toggleQuoteSymbol(q.symbol) },
                                label = { Text("${q.name} (${q.symbol})") },
                                leadingIcon = if (sel) { { Icon(Icons.Filled.Check, null) } } else null,
                                shape = RoundedCornerShape(50),
                            )
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showIndicesDialog = false }) { Text("Pronto") }
            },
        )
    }

    PullToRefreshBox(isRefreshing = state.loading && d != null, onRefresh = { state.load() }, modifier = Modifier.fillMaxSize()) {
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 24.dp)) {
            item(key = "h") {
                ScreenHeader("Finanças") {
                    if (d != null && d.quotes.isNotEmpty()) {
                        FilterChip(
                            selected = false,
                            onClick = { showIndicesDialog = true },
                            label = { Text("Bolsas (${selectedQuotes.size})") },
                            leadingIcon = { Icon(Icons.Filled.Add, null, Modifier.size(18.dp)) },
                            shape = RoundedCornerShape(50),
                        )
                    }
                }
            }
            if (!d?.quotes.isNullOrEmpty()) {
                val visibleQuotes = d!!.quotes.filter { it.symbol in selectedQuotes }.ifEmpty { d.quotes.take(1) }
                item(key = "quotes") {
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.padding(top = 8.dp, bottom = 8.dp),
                    ) {
                        items(visibleQuotes, key = { it.symbol }) { q -> QuoteCard(q, highlight = q.symbol == visibleQuotes.first().symbol) }
                    }
                }
                val usd = d.quotes.firstOrNull { it.symbol == "USD" }
                if (usd != null) {
                    item(key = "usd_hist") {
                        DollarHistoryCard(usd, Modifier.padding(horizontal = 16.dp, vertical = 6.dp))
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
            Text(q.name, style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Medium), maxLines = 1)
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
private fun DollarHistoryCard(usd: Quote, modifier: Modifier = Modifier) {
    val colors = LocalNewsColors.current
    val up = usd.change >= 0
    val trendColor = if (up) colors.up else colors.down
    val statusText = when {
        usd.change > 0.05 -> "Subindo hoje"
        usd.change < -0.05 -> "Caindo hoje"
        else -> "Estável hoje"
    }
    val pts = usd.points
    val minVal = pts.minOrNull() ?: usd.value
    val maxVal = pts.maxOrNull() ?: usd.value

    Surface(shape = RoundedCornerShape(24.dp), color = colors.card, modifier = modifier.fillMaxWidth()) {
        Column(Modifier.padding(18.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.weight(1f)) {
                    Text("Termômetro do Dólar", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(usd.display, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                        Icon(if (up) Icons.Filled.ArrowUpward else Icons.Filled.ArrowDownward, null, Modifier.size(16.dp), tint = trendColor)
                        Text("$statusText (${pct(usd.change)})", color = trendColor, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                    }
                }
            }
            if (pts.size >= 2) {
                Spacer(Modifier.height(10.dp))
                Sparkline(pts, height = 48.dp)
                Spacer(Modifier.height(6.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(
                        "Mín. período: R$ " + String.format(Locale("pt", "BR"), "%.2f", minVal),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        "Máx. período: R$ " + String.format(Locale("pt", "BR"), "%.2f", maxVal),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

@Composable
private fun MoversCard(movers: List<Mover>, open: Boolean, onToggle: () -> Unit, modifier: Modifier = Modifier) {
    val colors = LocalNewsColors.current
    var filterTab by rememberSaveable { mutableIntStateOf(0) } // 0=Tudo, 1=Altas, 2=Baixas
    val filtered = when (filterTab) {
        1 -> movers.filter { it.change > 0 }
        2 -> movers.filter { it.change < 0 }.sortedBy { it.change }
        else -> movers
    }

    Surface(shape = RoundedCornerShape(26.dp), color = colors.card, modifier = modifier.fillMaxWidth()) {
        Column(Modifier.padding(horizontal = 20.dp, vertical = 8.dp)) {
            Surface(onClick = onToggle, color = colors.card) {
                Row(Modifier.fillMaxWidth().padding(vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("Destaques da B3", style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Medium), modifier = Modifier.weight(1f))
                    Icon(if (open) Icons.Filled.KeyboardArrowUp else Icons.Filled.KeyboardArrowDown, if (open) "Recolher" else "Expandir")
                }
            }
            AnimatedVisibility(open) {
                Column {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(bottom = 8.dp)) {
                        listOf("Tudo", "Altas", "Baixas").forEachIndexed { i, label ->
                            FilterChip(
                                selected = filterTab == i,
                                onClick = { filterTab = i },
                                label = { Text(label) },
                                shape = RoundedCornerShape(50),
                            )
                        }
                    }
                    if (filtered.isEmpty()) {
                        Text(
                            if (filterTab == 1) "Nenhuma ação monitorada em alta no momento." else "Nenhuma ação monitorada em baixa no momento.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(vertical = 14.dp),
                        )
                    } else {
                        filtered.take(8).forEachIndexed { i, m ->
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
                    }
                    Spacer(Modifier.height(8.dp))
                }
            }
        }
    }
}
