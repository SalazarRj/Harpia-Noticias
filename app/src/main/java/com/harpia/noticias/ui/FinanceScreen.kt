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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.EuroSymbol
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.MonetizationOn
import androidx.compose.material.icons.filled.ShowChart
import androidx.compose.material.icons.outlined.AttachMoney
import androidx.compose.material.icons.outlined.NotificationsActive
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.harpia.noticias.data.Api
import com.harpia.noticias.data.Article
import com.harpia.noticias.data.CurrencyHistory
import com.harpia.noticias.data.FinanceSearchItem
import com.harpia.noticias.data.Mover
import com.harpia.noticias.data.Quote
import com.harpia.noticias.data.Store
import kotlinx.coroutines.launch
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun FinanceScreen(state: FinanceState, onOpen: (Article) -> Unit) {
    LaunchedEffect(state) { if (!state.loadedOnce) state.load() }
    val d = state.data
    var moversOpen by rememberSaveable { mutableStateOf(true) }
    var showIndicesDialog by remember { mutableStateOf(false) }
    var alertTarget by remember { mutableStateOf<Triple<String, String, Double>?>(null) }
    val selectedQuotes = Store.selectedQuotes.value

    alertTarget?.let { (sym, name, curVal) ->
        PriceAlertDialog(
            symbol = sym,
            name = name,
            currentPrice = curVal,
            onDismiss = { alertTarget = null },
        )
    }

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
                    Text("Selecionados:", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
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
                        items(visibleQuotes, key = { it.symbol }) { q ->
                            QuoteCard(
                                q = q,
                                highlight = q.symbol == visibleQuotes.first().symbol,
                                onAlert = { alertTarget = Triple(q.symbol, q.name, q.value) },
                            )
                        }
                    }
                }
            }
            item(key = "currency_thermometer") {
                CurrencyThermometerCard(
                    fallbackUsd = d?.quotes?.firstOrNull { it.symbol == "USD" },
                    onCreateAlert = { sym, name, valCur -> alertTarget = Triple(sym, name, valCur) },
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
                )
            }
            if (!d?.movers.isNullOrEmpty()) {
                item(key = "movers") {
                    MoversCard(
                        movers = d!!.movers,
                        open = moversOpen,
                        onToggle = { moversOpen = !moversOpen },
                        onAlert = { m -> alertTarget = Triple(m.symbol, m.name, m.value) },
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                    )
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
private fun QuoteCard(q: Quote, highlight: Boolean, onAlert: () -> Unit) {
    val colors = LocalNewsColors.current
    val changeColor = if (q.change >= 0) colors.up else colors.down
    Surface(
        shape = RoundedCornerShape(26.dp),
        color = if (highlight) colors.highlight else colors.card,
        modifier = Modifier.width(206.dp),
    ) {
        Column(Modifier.padding(20.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Surface(shape = RoundedCornerShape(12.dp), color = MaterialTheme.colorScheme.primary) {
                    Row(Modifier.padding(horizontal = 10.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(iconFor(q.symbol), null, Modifier.size(18.dp), tint = MaterialTheme.colorScheme.onPrimary)
                        Spacer(Modifier.width(4.dp))
                        Text(q.symbol, color = MaterialTheme.colorScheme.onPrimary, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                    }
                }
                Spacer(Modifier.weight(1f))
                IconButton(onClick = onAlert, modifier = Modifier.size(28.dp)) {
                    Icon(Icons.Outlined.NotificationsActive, "Criar alerta", Modifier.size(18.dp), tint = MaterialTheme.colorScheme.primary)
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

private val PERIODS = listOf("today" to "Hoje", "7d" to "7d", "30d" to "30d", "90d" to "90d", "1y" to "1A")

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CurrencyThermometerCard(
    fallbackUsd: Quote?,
    onCreateAlert: (String, String, Double) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalNewsColors.current
    val currencies = Store.selectedCurrencies.value
    var activeSymbol by rememberSaveable { mutableStateOf(currencies.firstOrNull() ?: "USD") }
    var activeRange by rememberSaveable { mutableStateOf("today") }
    var hist by remember { mutableStateOf<CurrencyHistory?>(null) }
    var loading by remember { mutableStateOf(false) }
    var showAddCurrency by remember { mutableStateOf(false) }
    var brlInput by rememberSaveable { mutableStateOf("100") }

    if (activeSymbol !in currencies && currencies.isNotEmpty()) {
        activeSymbol = currencies.first()
    }

    LaunchedEffect(activeSymbol, activeRange) {
        loading = true
        hist = runCatching { Api.currencyHistory(activeSymbol, activeRange) }.getOrNull()
        loading = false
    }

    if (showAddCurrency) {
        AlertDialog(
            onDismissRequest = { showAddCurrency = false },
            title = { Text("Moedas no Termômetro") },
            text = {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Store.CURRENCY_PRESETS.forEach { cur ->
                        val sel = cur.symbol in currencies
                        FilterChip(
                            selected = sel,
                            onClick = { Store.toggleCurrency(cur.symbol) },
                            label = { Text("${cur.name} (${cur.symbol})") },
                            leadingIcon = if (sel) { { Icon(Icons.Filled.Check, null) } } else null,
                            shape = RoundedCornerShape(50),
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showAddCurrency = false }) { Text("Pronto") }
            },
        )
    }

    val displayName = hist?.name ?: Store.CURRENCY_PRESETS.firstOrNull { it.symbol == activeSymbol }?.name ?: activeSymbol
    val curValue = hist?.value ?: if (activeSymbol == "USD") (fallbackUsd?.value ?: 0.0) else 0.0
    val displayPrice = hist?.display ?: if (activeSymbol == "USD") (fallbackUsd?.display ?: "—") else "—"
    val changeVal = hist?.change ?: if (activeSymbol == "USD") (fallbackUsd?.change ?: 0.0) else 0.0
    val pts = hist?.points?.takeIf { it.size >= 2 } ?: if (activeSymbol == "USD") fallbackUsd?.points.orEmpty() else emptyList()
    val minVal = hist?.min ?: pts.minOrNull() ?: curValue
    val maxVal = hist?.max ?: pts.maxOrNull() ?: curValue

    val up = changeVal >= 0
    val trendColor = if (up) colors.up else colors.down
    val rangeLabel = PERIODS.firstOrNull { it.first == activeRange }?.second ?: "Hoje"
    val statusText = when {
        activeRange == "today" && changeVal > 0.05 -> "Subindo hoje"
        activeRange == "today" && changeVal < -0.05 -> "Caindo hoje"
        activeRange == "today" -> "Estável hoje"
        changeVal >= 0 -> "Subiu no período ($rangeLabel)"
        else -> "Caiu no período ($rangeLabel)"
    }

    Surface(shape = RoundedCornerShape(24.dp), color = colors.card, modifier = modifier.fillMaxWidth()) {
        Column(Modifier.padding(18.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                Text("Termômetro de Moedas", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                if (curValue > 0) {
                    IconButton(onClick = { onCreateAlert(activeSymbol, displayName, curValue) }, modifier = Modifier.size(32.dp)) {
                        Icon(Icons.Outlined.NotificationsActive, "Alerta de compra/venda", Modifier.size(20.dp), tint = MaterialTheme.colorScheme.primary)
                    }
                }
            }

            Spacer(Modifier.height(8.dp))
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(currencies) { sym ->
                    FilterChip(
                        selected = activeSymbol == sym,
                        onClick = { activeSymbol = sym },
                        label = { Text(sym) },
                        shape = RoundedCornerShape(50),
                    )
                }
                item {
                    FilterChip(
                        selected = false,
                        onClick = { showAddCurrency = true },
                        label = { Text("+ Moedas") },
                        shape = RoundedCornerShape(50),
                    )
                }
            }

            Spacer(Modifier.height(10.dp))
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("$displayName:", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(displayPrice, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                if (loading) CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp)
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                Icon(if (up) Icons.Filled.ArrowUpward else Icons.Filled.ArrowDownward, null, Modifier.size(16.dp), tint = trendColor)
                Text("$statusText (${pct(changeVal)})", color = trendColor, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
            }

            Spacer(Modifier.height(10.dp))
            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                items(PERIODS) { (key, label) ->
                    FilterChip(
                        selected = activeRange == key,
                        onClick = { activeRange = key },
                        label = { Text(label, fontSize = 12.sp) },
                        shape = RoundedCornerShape(50),
                    )
                }
            }

            if (pts.size >= 2) {
                Spacer(Modifier.height(10.dp))
                Sparkline(pts, height = 52.dp)
                Spacer(Modifier.height(6.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Mín.: R$ " + String.format(Locale("pt", "BR"), "%.2f", minVal), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text("Máx.: R$ " + String.format(Locale("pt", "BR"), "%.2f", maxVal), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }

            if (curValue > 0) {
                Spacer(Modifier.height(10.dp))
                val brlNum = brlInput.replace(",", ".").toDoubleOrNull() ?: 0.0
                val converted = if (curValue > 0) brlNum / curValue else 0.0
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = brlInput,
                        onValueChange = { if (it.length <= 10) brlInput = it },
                        label = { Text("Converter R$") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.width(125.dp),
                    )
                    Text(
                        "= ${String.format(Locale("pt", "BR"), if (activeSymbol == "BTC") "%.6f" else "%.2f", converted)} $activeSymbol",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }

            val alerts = Store.priceAlerts.toList()
            if (alerts.isNotEmpty()) {
                Spacer(Modifier.height(12.dp))
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Spacer(Modifier.height(8.dp))
                Text("Seus alertas de preço", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(4.dp))
                alerts.forEach { al ->
                    val kind = if (al.isBuyBelow) "Compra ≤" else "Venda ≥"
                    val targetFmt = "R$ " + String.format(Locale("pt", "BR"), "%,.2f", al.targetPrice)
                    Row(Modifier.fillMaxWidth().padding(vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            "${al.symbol} · $kind $targetFmt" + if (!al.enabled) " (disparado)" else "",
                            style = MaterialTheme.typography.bodySmall,
                            color = if (al.enabled) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.weight(1f),
                        )
                        IconButton(onClick = { Store.removePriceAlert(al.id) }, modifier = Modifier.size(26.dp)) {
                            Icon(Icons.Filled.Close, "Remover alerta", Modifier.size(16.dp))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PriceAlertDialog(
    symbol: String,
    name: String,
    currentPrice: Double,
    onDismiss: () -> Unit,
) {
    var isBuyBelow by remember { mutableStateOf(true) }
    var targetText by remember {
        mutableStateOf(String.format(Locale.US, "%.2f", currentPrice * if (isBuyBelow) 0.98 else 1.02))
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Alerta: $name ($symbol)") },
        text = {
            Column {
                Text(
                    "Valor atual: R$ " + String.format(Locale("pt", "BR"), "%,.2f", currentPrice),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = isBuyBelow,
                        onClick = { isBuyBelow = true },
                        label = { Text("Compra (cair até)") },
                        shape = RoundedCornerShape(50),
                    )
                    FilterChip(
                        selected = !isBuyBelow,
                        onClick = { isBuyBelow = false },
                        label = { Text("Venda (subir até)") },
                        shape = RoundedCornerShape(50),
                    )
                }
                Spacer(Modifier.height(10.dp))
                OutlinedTextField(
                    value = targetText,
                    onValueChange = { targetText = it },
                    label = { Text("Valor alvo (R$)") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            TextButton(onClick = {
                val parsed = targetText.replace(",", ".").toDoubleOrNull()
                if (parsed != null && parsed > 0) {
                    Store.addPriceAlert(symbol, name, parsed, isBuyBelow)
                    onDismiss()
                }
            }) { Text("Salvar alerta") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancelar") }
        },
    )
}

@Composable
private fun MoversCard(
    movers: List<Mover>,
    open: Boolean,
    onToggle: () -> Unit,
    onAlert: (Mover) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalNewsColors.current
    var filterTab by rememberSaveable { mutableIntStateOf(0) }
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
                            Row(Modifier.fillMaxWidth().padding(vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f)) {
                                    Text(m.symbol, style = MaterialTheme.typography.titleMedium)
                                    Text(
                                        "R$ " + String.format(Locale("pt", "BR"), "%,.2f", m.value),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                IconButton(onClick = { onAlert(m) }, modifier = Modifier.size(30.dp)) {
                                    Icon(Icons.Outlined.NotificationsActive, "Criar alerta", Modifier.size(17.dp), tint = MaterialTheme.colorScheme.primary)
                                }
                                Spacer(Modifier.width(6.dp))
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
