package com.harpia.noticias.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.outlined.NotificationsNone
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
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.harpia.noticias.data.Api
import com.harpia.noticias.data.Article
import com.harpia.noticias.data.CurrencyHistory
import com.harpia.noticias.data.FinanceSearchItem
import com.harpia.noticias.data.Mover
import com.harpia.noticias.data.PriceAlert
import com.harpia.noticias.data.Quote
import com.harpia.noticias.data.Store
import com.harpia.noticias.push.PushWorker
import kotlinx.coroutines.launch
import java.util.Locale

/*
 * v0.40 — Tela Finanças redesenhada em estilo fosco limpo e organizado (sem cara de formulário):
 *  - Faixa compacta de cotações no topo + botão "+" no cabeçalho;
 *  - Termômetro de Moedas com barra segmentada e conversor sob demanda;
 *  - Destaques da B3 em tabela limpa com filtro inline (Tudo | Altas | Baixas);
 *  - Mercado e economia logo abaixo, mantendo 100% das funções de alertas e busca.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun FinanceScreen(state: FinanceState, onOpen: (Article) -> Unit) {
    LaunchedEffect(state) { if (!state.loadedOnce) state.load() }
    val d = state.data
    var moversOpen by rememberSaveable { mutableStateOf(true) }
    var showIndicesDialog by remember { mutableStateOf(false) }
    val context = LocalContext.current
    var alertTarget by remember { mutableStateOf<Triple<String, String, Double>?>(null) }
    var editingAlert by remember { mutableStateOf<PriceAlert?>(null) }
    var showAlertsManager by remember { mutableStateOf(false) }

    fun openAlertFor(sym: String, name: String, curVal: Double) {
        val existing = Store.priceAlerts.firstOrNull { it.symbol.equals(sym, ignoreCase = true) }
        if (existing != null) editingAlert = existing else alertTarget = Triple(sym, name, curVal)
    }
    val selectedQuotes = Store.selectedQuotes.value

    alertTarget?.let { (sym, name, curVal) ->
        PriceAlertDialog(
            symbol = sym,
            name = name,
            currentPrice = curVal,
            existing = null,
            onSaved = { PushWorker.schedule(context) },
            onDismiss = { alertTarget = null },
        )
    }

    if (showAlertsManager) {
        val allAlerts = Store.priceAlerts.toList()
        AlertDialog(
            onDismissRequest = { showAlertsManager = false },
            title = { Text(tl("Meus alertas de preço")) },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    if (allAlerts.isEmpty()) {
                        Text(
                            tl("Nenhum alerta criado ainda. Toque no sininho em qualquer moeda ou ação para criar."),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    } else {
                        allAlerts.forEach { al ->
                            val kind = if (al.isBuyBelow) "Compra ≤" else "Venda ≥"
                            val targetFmt = "R$ " + String.format(Locale("pt", "BR"), "%,.2f", al.targetPrice)
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = LocalNewsColors.current.card,
                                modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                            ) {
                                Row(Modifier.padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Column(Modifier.weight(1f)) {
                                        Text("${al.name} (${al.symbol})", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                                        Text(
                                            "$kind $targetFmt" + if (!al.enabled) " · Pausado" else " · Ativo",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = if (al.enabled) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                    Switch(checked = al.enabled, onCheckedChange = {
                                        Store.togglePriceAlert(al.id)
                                        PushWorker.schedule(context)
                                    })
                                    IconButton(onClick = { editingAlert = al }, modifier = Modifier.size(32.dp)) {
                                        Icon(Icons.Filled.Edit, "Editar", Modifier.size(18.dp))
                                    }
                                    IconButton(onClick = { Store.removePriceAlert(al.id) }, modifier = Modifier.size(32.dp)) {
                                        Icon(Icons.Filled.Delete, "Excluir", Modifier.size(18.dp), tint = MaterialTheme.colorScheme.error)
                                    }
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showAlertsManager = false }) { Text(tl("Fechar")) }
            },
        )
    }

    editingAlert?.let { al ->
        val curPrice = d?.quotes?.firstOrNull { it.symbol.equals(al.symbol, true) }?.value
            ?: d?.movers?.firstOrNull { it.symbol.equals(al.symbol, true) }?.value
            ?: al.targetPrice
        PriceAlertDialog(
            symbol = al.symbol,
            name = al.name,
            currentPrice = curPrice,
            existing = al,
            onSaved = { PushWorker.schedule(context) },
            onDismiss = { editingAlert = null },
        )
    }

    if (showIndicesDialog && d != null) {
        val scope = rememberCoroutineScope()
        var searchQuery by remember { mutableStateOf("") }
        var searchResults by remember { mutableStateOf<List<FinanceSearchItem>>(emptyList()) }
        var searching by remember { mutableStateOf(false) }

        AlertDialog(
            onDismissRequest = { showIndicesDialog = false },
            title = { Text(tl("Bolsas e cotações")) },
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
                        label = { Text(tl("Pesquisar outra bolsa ou ativo")) },
                        placeholder = { Text(tl("Ex: Nikkei, FTSE, AAPL, IFIX...")) },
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
                    Text(tl("Selecionados:"), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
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
                TextButton(onClick = { showIndicesDialog = false }) { Text(tl("Pronto")) }
            },
        )
    }

    val cardBg = LocalNewsColors.current.card
    val subtleBorder = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)

    PullToRefreshBox(isRefreshing = state.loading && d != null, onRefresh = { state.load() }, modifier = Modifier.fillMaxSize()) {
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 24.dp)) {
            item(key = "h") {
                ScreenHeader("Finanças") {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        val activeCnt = Store.priceAlerts.count { it.enabled }
                        Surface(
                            onClick = { showAlertsManager = true },
                            shape = RoundedCornerShape(50),
                            color = cardBg,
                            border = BorderStroke(1.dp, if (activeCnt > 0) MaterialTheme.colorScheme.primary.copy(alpha = 0.7f) else subtleBorder),
                        ) {
                            Row(
                                Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Icon(
                                    if (activeCnt > 0) Icons.Filled.NotificationsActive else Icons.Outlined.NotificationsNone,
                                    null,
                                    Modifier.size(16.dp),
                                    tint = if (activeCnt > 0) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                                )
                                Text(
                                    if (activeCnt > 0) "${tl("Alertas")} ($activeCnt)" else tl("Alertas"),
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Medium,
                                )
                            }
                        }
                        if (d != null) {
                            Surface(
                                onClick = { showIndicesDialog = true },
                                shape = CircleShape,
                                color = cardBg,
                                border = BorderStroke(1.dp, subtleBorder),
                                modifier = Modifier.size(38.dp),
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(Icons.Filled.Add, tl("Adicionar bolsa ou ativo"), Modifier.size(20.dp))
                                }
                            }
                        }
                    }
                }
            }

            // 1. Faixa compacta de cotações no topo
            if (!d?.quotes.isNullOrEmpty()) {
                val visibleQuotes = d!!.quotes.filter { it.symbol in selectedQuotes }.ifEmpty { d.quotes.take(1) }
                item(key = "quotes") {
                    val quoteRowState = rememberLazyListState()
                    val showRightHint by remember { derivedStateOf { quoteRowState.canScrollForward } }
                    Box(Modifier.fillMaxWidth().padding(top = 2.dp, bottom = 10.dp)) {
                        LazyRow(
                            state = quoteRowState,
                            contentPadding = PaddingValues(horizontal = 16.dp),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            items(visibleQuotes, key = { it.symbol }) { q ->
                                CompactQuoteChipCard(
                                    q = q,
                                    onAlert = { openAlertFor(q.symbol, q.name, q.value) },
                                )
                            }
                        }
                        if (showRightHint) {
                            Box(
                                Modifier
                                    .align(Alignment.CenterEnd)
                                    .padding(end = 6.dp)
                                    .size(26.dp)
                                    .clip(CircleShape)
                                    .background(cardBg.copy(alpha = 0.88f)),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text("›", fontSize = 16.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
            }

            // 2. Termômetro de Moedas organizado (com conversor sob demanda)
            item(key = "currency_thermometer") {
                CurrencyThermometerCard(
                    fallbackUsd = d?.quotes?.firstOrNull { it.symbol == "USD" },
                    onCreateAlert = { sym, name, valCur -> openAlertFor(sym, name, valCur) },
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                )
            }

            // 3. Destaques da B3 em tabela limpa
            if (!d?.movers.isNullOrEmpty()) {
                item(key = "movers") {
                    MoversCard(
                        movers = d!!.movers,
                        open = moversOpen,
                        onToggle = { moversOpen = !moversOpen },
                        onAlert = { m -> openAlertFor(m.symbol, m.name, m.value) },
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                    )
                }
            }

            // 4. Mercado e economia
            if (!d?.news.isNullOrEmpty()) {
                item(key = "nt") { SectionTitle(tl("Mercado e economia"), Modifier.padding(top = 6.dp)) }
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

@Composable
private fun CompactQuoteChipCard(q: Quote, onAlert: () -> Unit) {
    val colors = LocalNewsColors.current
    val up = q.change >= 0
    val badgeBg = if (up) colors.up.copy(alpha = 0.18f) else colors.down.copy(alpha = 0.18f)
    val badgeFg = if (up) colors.up else colors.down
    val hasAlert = Store.hasActiveAlert(q.symbol)
    val borderColor = if (hasAlert) MaterialTheme.colorScheme.primary.copy(alpha = 0.65f) else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)

    Surface(
        onClick = onAlert,
        shape = RoundedCornerShape(16.dp),
        color = colors.card,
        border = BorderStroke(1.dp, borderColor),
    ) {
        Column(Modifier.padding(horizontal = 13.dp, vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    q.name.ifBlank { q.symbol },
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (hasAlert) {
                    Icon(Icons.Filled.NotificationsActive, null, Modifier.size(12.dp), tint = MaterialTheme.colorScheme.primary)
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    q.display.ifBlank { String.format(Locale("pt", "BR"), "%,.2f", q.value) },
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                )
                Box(
                    Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(badgeBg)
                        .padding(horizontal = 7.dp, vertical = 2.dp),
                ) {
                    Text(
                        pct(q.change),
                        color = badgeFg,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                    )
                }
            }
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
    val subtleBorder = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)
    val currencies = Store.selectedCurrencies.value
    var activeSymbol by rememberSaveable { mutableStateOf(currencies.firstOrNull() ?: "USD") }
    var activeRange by rememberSaveable { mutableStateOf("today") }
    var hist by remember { mutableStateOf<CurrencyHistory?>(null) }
    var loading by remember { mutableStateOf(false) }
    var showAddCurrency by remember { mutableStateOf(false) }
    var showConverter by rememberSaveable { mutableStateOf(false) }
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
            title = { Text(tl("Moedas no Termômetro")) },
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
                TextButton(onClick = { showAddCurrency = false }) { Text(tl("Pronto")) }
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
    val changeSummary = when {
        activeRange == "today" -> "${pct(changeVal)} hoje"
        else -> "${pct(changeVal)} ($rangeLabel)"
    }

    Surface(
        shape = RoundedCornerShape(22.dp),
        color = colors.card,
        border = BorderStroke(1.dp, subtleBorder),
        modifier = modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(18.dp)) {
            // Cabeçalho do card
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                Text(
                    tl("Termômetro de Moedas"),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f),
                )
                if (curValue > 0) {
                    val hasCurAlert = Store.hasActiveAlert(activeSymbol)
                    IconButton(onClick = { onCreateAlert(activeSymbol, displayName, curValue) }, modifier = Modifier.size(30.dp)) {
                        Icon(
                            if (hasCurAlert) Icons.Filled.NotificationsActive else Icons.Outlined.NotificationsNone,
                            "Alerta de compra/venda",
                            Modifier.size(19.dp),
                            tint = if (hasCurAlert) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }

            Spacer(Modifier.height(12.dp))

            // Barra segmentada limpa de moedas (USD | EUR | BTC | +)
            Surface(
                shape = RoundedCornerShape(50),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                modifier = Modifier.fillMaxWidth(),
            ) {
                LazyRow(
                    Modifier.fillMaxWidth().padding(4.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    items(currencies) { sym ->
                        val sel = activeSymbol == sym
                        Surface(
                            onClick = { activeSymbol = sym },
                            shape = RoundedCornerShape(50),
                            color = if (sel) MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.85f) else Color.Transparent,
                        ) {
                            Text(
                                sym,
                                fontSize = 13.sp,
                                fontWeight = if (sel) FontWeight.Bold else FontWeight.Medium,
                                color = if (sel) MaterialTheme.colorScheme.onSecondaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 7.dp),
                            )
                        }
                    }
                    item {
                        Surface(
                            onClick = { showAddCurrency = true },
                            shape = RoundedCornerShape(50),
                            color = Color.Transparent,
                        ) {
                            Text(
                                "+",
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                            )
                        }
                    }
                }
            }

            Spacer(Modifier.height(14.dp))

            // Preço em destaque + botão compacto Converter
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            displayPrice,
                            fontSize = 26.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        if (loading) CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp)
                    }
                    Text(
                        changeSummary,
                        color = trendColor,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium,
                    )
                }
                if (curValue > 0) {
                    Surface(
                        onClick = { showConverter = !showConverter },
                        shape = RoundedCornerShape(50),
                        color = if (showConverter) MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.8f) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                        border = BorderStroke(1.dp, subtleBorder),
                    ) {
                        Text(
                            tl("Converter"),
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = if (showConverter) MaterialTheme.colorScheme.onSecondaryContainer else MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                        )
                    }
                }
            }

            // Conversor expansível sob demanda (tira a cara de formulário fixo!)
            AnimatedVisibility(showConverter && curValue > 0) {
                val brlNum = brlInput.replace(",", ".").toDoubleOrNull() ?: 0.0
                val converted = if (curValue > 0) brlNum / curValue else 0.0
                Row(
                    Modifier
                        .fillMaxWidth()
                        .padding(top = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    OutlinedTextField(
                        value = brlInput,
                        onValueChange = { if (it.length <= 10) brlInput = it },
                        label = { Text("Valor em R$") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.width(130.dp),
                    )
                    Text(
                        "= ${String.format(Locale("pt", "BR"), if (activeSymbol == "BTC") "%.6f" else "%.2f", converted)} $activeSymbol",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                    )
                }
            }

            // Gráfico + Mín / Máx
            if (pts.size >= 2) {
                Spacer(Modifier.height(14.dp))
                Sparkline(pts, height = 64.dp)
                Spacer(Modifier.height(8.dp))
                Text(
                    "${tl("Mín")} ${String.format(Locale("pt", "BR"), "%.2f", minVal)} · ${tl("Máx")} ${String.format(Locale("pt", "BR"), "%.2f", maxVal)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.align(Alignment.CenterHorizontally),
                )
            }

            // Períodos limpos (Hoje · 7d · 30d · 90d · 1A)
            Spacer(Modifier.height(12.dp))
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                PERIODS.forEach { (key, label) ->
                    val sel = activeRange == key
                    Surface(
                        onClick = { activeRange = key },
                        shape = RoundedCornerShape(50),
                        color = if (sel) MaterialTheme.colorScheme.surfaceVariant else Color.Transparent,
                    ) {
                        Text(
                            tl(label),
                            fontSize = 12.sp,
                            fontWeight = if (sel) FontWeight.Bold else FontWeight.Medium,
                            color = if (sel) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                        )
                    }
                }
            }

            // Alertas ativos (se houver)
            val alerts = Store.priceAlerts.toList()
            if (alerts.isNotEmpty()) {
                Spacer(Modifier.height(12.dp))
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                Spacer(Modifier.height(8.dp))
                Text(tl("Seus alertas de preço"), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(4.dp))
                alerts.forEach { al ->
                    val kind = if (al.isBuyBelow) "Compra ≤" else "Venda ≥"
                    val targetFmt = "R$ " + String.format(Locale("pt", "BR"), "%,.2f", al.targetPrice)
                    Row(Modifier.fillMaxWidth().padding(vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            "${al.symbol} · $kind $targetFmt" + if (!al.enabled) " (disparado)" else "",
                            style = MaterialTheme.typography.bodySmall,
                            color = if (al.enabled) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.weight(1f),
                        )
                        IconButton(onClick = { Store.removePriceAlert(al.id) }, modifier = Modifier.size(26.dp)) {
                            Icon(Icons.Filled.Close, "Remover alerta", Modifier.size(15.dp))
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
    existing: PriceAlert?,
    onSaved: () -> Unit,
    onDismiss: () -> Unit,
) {
    var isBuyBelow by remember(symbol, existing?.id) { mutableStateOf(existing?.isBuyBelow ?: true) }
    var targetText by remember(symbol, existing?.id) {
        mutableStateOf(
            if (existing != null) String.format(Locale.US, "%.2f", existing.targetPrice)
            else String.format(Locale.US, "%.2f", currentPrice * 0.98)
        )
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (existing != null) "Editar alerta: $symbol" else "Alerta: $name ($symbol)") },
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
                        label = { Text(tl("Compra (cair até)")) },
                        shape = RoundedCornerShape(50),
                    )
                    FilterChip(
                        selected = !isBuyBelow,
                        onClick = { isBuyBelow = false },
                        label = { Text(tl("Venda (subir até)")) },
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
                    if (existing != null) {
                        Store.updatePriceAlert(existing.id, parsed, isBuyBelow)
                    } else {
                        Store.addPriceAlert(symbol, name, parsed, isBuyBelow)
                    }
                    onSaved()
                    onDismiss()
                }
            }) { Text(tl("Salvar alerta")) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(tl("Cancelar")) }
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
    val subtleBorder = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)
    var filterTab by rememberSaveable { mutableIntStateOf(0) }
    val filtered = when (filterTab) {
        1 -> movers.filter { it.change > 0 }
        2 -> movers.filter { it.change < 0 }.sortedBy { it.change }
        else -> movers
    }

    Surface(
        shape = RoundedCornerShape(22.dp),
        color = colors.card,
        border = BorderStroke(1.dp, subtleBorder),
        modifier = modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(horizontal = 18.dp, vertical = 12.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    tl("Destaques da B3"),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f),
                )
                Row(horizontalArrangement = Arrangement.spacedBy(2.dp), verticalAlignment = Alignment.CenterVertically) {
                    listOf("Tudo", "Altas", "Baixas").forEachIndexed { i, label ->
                        val sel = filterTab == i
                        Surface(
                            onClick = { filterTab = i; if (!open) onToggle() },
                            shape = RoundedCornerShape(50),
                            color = if (sel) MaterialTheme.colorScheme.surfaceVariant else Color.Transparent,
                        ) {
                            Text(
                                tl(label),
                                fontSize = 11.sp,
                                fontWeight = if (sel) FontWeight.Bold else FontWeight.Medium,
                                color = if (sel) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                            )
                        }
                    }
                    IconButton(onClick = onToggle, modifier = Modifier.size(28.dp)) {
                        Icon(
                            if (open) Icons.Filled.KeyboardArrowUp else Icons.Filled.KeyboardArrowDown,
                            if (open) "Recolher" else "Expandir",
                            Modifier.size(18.dp),
                        )
                    }
                }
            }
            AnimatedVisibility(open) {
                Column(Modifier.padding(top = 6.dp)) {
                    if (filtered.isEmpty()) {
                        Text(
                            if (filterTab == 1) "Nenhuma ação monitorada em alta no momento." else "Nenhuma ação monitorada em baixa no momento.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(vertical = 12.dp),
                        )
                    } else {
                        filtered.take(8).forEachIndexed { i, m ->
                            if (i > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
                            Row(
                                Modifier.fillMaxWidth().padding(vertical = 11.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    m.symbol,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.weight(1f),
                                )
                                Text(
                                    "R$ " + String.format(Locale("pt", "BR"), "%,.2f", m.value),
                                    fontSize = 14.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                Spacer(Modifier.width(12.dp))
                                val up = m.change >= 0
                                Text(
                                    pct(m.change),
                                    color = if (up) colors.up else colors.down,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    softWrap = false,
                                    modifier = Modifier.widthIn(min = 56.dp),
                                    textAlign = androidx.compose.ui.text.style.TextAlign.End,
                                )
                                Spacer(Modifier.width(4.dp))
                                val hasMoverAlert = Store.hasActiveAlert(m.symbol)
                                IconButton(onClick = { onAlert(m) }, modifier = Modifier.size(28.dp)) {
                                    Icon(
                                        if (hasMoverAlert) Icons.Filled.NotificationsActive else Icons.Outlined.NotificationsNone,
                                        "Alerta de preço",
                                        Modifier.size(16.dp),
                                        tint = if (hasMoverAlert) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
