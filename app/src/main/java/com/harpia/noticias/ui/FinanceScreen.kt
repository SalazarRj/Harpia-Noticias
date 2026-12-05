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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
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
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.harpia.noticias.data.Api
import com.harpia.noticias.data.Article
import com.harpia.noticias.data.CurrencyHistory
import com.harpia.noticias.data.ExchangeBoard
import com.harpia.noticias.data.FinanceSearchItem
import com.harpia.noticias.data.Mover
import com.harpia.noticias.data.PriceAlert
import com.harpia.noticias.data.Quote
import com.harpia.noticias.data.Store
import com.harpia.noticias.data.WalletAsset
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.AccountBalanceWallet
import com.harpia.noticias.push.PushWorker
import kotlinx.coroutines.launch
import java.util.Locale

/*
 * v0.41 — Tela Finanças separando Moedas de Bolsas (estilo escuro fosco limpo):
 *  - Termômetro de Moedas dedicado a moedas/cripto com detalhes didáticos (Comercial, Turismo, Compra/Venda),
 *    conversor sob demanda (com opção Comercial/Turismo) e novo modal pesquisável "Escolher moedas";
 *  - Carrossel deslizável de Bolsas (B3 · Ibovespa, Nasdaq, S&P 500, Dow Jones, Euro Stoxx, Nikkei)
 *    com pontinhos indicadores e modal "+ Bolsa" pesquisável;
 *  - Mercado e economia logo abaixo, mantendo 100% dos alertas e busca de ativos.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun FinanceScreen(state: FinanceState, onOpen: (Article) -> Unit, listState: LazyListState = rememberLazyListState()) {
    LaunchedEffect(state) { if (!state.loadedOnce) state.load() }
    val d = state.data
    var showIndicesDialog by remember { mutableStateOf(false) }
    var showExchangesDialog by remember { mutableStateOf(false) }
    var macro by remember { mutableStateOf<com.harpia.noticias.data.MacroIndicators?>(null) }
    var usdtHist by remember { mutableStateOf<CurrencyHistory?>(null) }
    var usdHistQuick by remember { mutableStateOf<CurrencyHistory?>(null) }
    val finMode = Store.financeMode.value
    val isProUser = Store.isPro.value
    LaunchedEffect(Unit) {
        macro = Api.financeMacro()
        usdtHist = runCatching { Api.currencyHistory("USDT", "today") }.getOrNull()
        usdHistQuick = runCatching { Api.currencyHistory("USD", "today") }.getOrNull()
    }
    val context = LocalContext.current
    var alertTarget by remember { mutableStateOf<Pair<Triple<String, String, Double>, String>?>(null) }
    var editingAlert by remember { mutableStateOf<PriceAlert?>(null) }
    var showAlertsManager by remember { mutableStateOf(false) }

    fun openAlertFor(sym: String, name: String, curVal: Double, currency: String = "R$") {
        val existing = Store.priceAlerts.firstOrNull { it.symbol.equals(sym, ignoreCase = true) }
        if (existing != null) editingAlert = existing else alertTarget = Triple(sym, name, curVal) to currency
    }
    val selectedQuotes = Store.selectedQuotes.value

    alertTarget?.let { (triple, curSym) ->
        val (sym, name, curVal) = triple
        PriceAlertDialog(
            symbol = sym,
            name = name,
            currentPrice = curVal,
            currency = curSym,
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

    if (showExchangesDialog) {
        ExchangePickerModal(onDismiss = { showExchangesDialog = false })
    }

    if (showIndicesDialog && d != null) {
        val scope = rememberCoroutineScope()
        var searchQuery by remember { mutableStateOf("") }
        var searchResults by remember { mutableStateOf<List<FinanceSearchItem>>(emptyList()) }
        var searching by remember { mutableStateOf(false) }

        AlertDialog(
            onDismissRequest = { showIndicesDialog = false },
            title = { Text(tl("Pesquisar ativo ou bolsa")) },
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
                        label = { Text(tl("Pesquisar ativo, ação ou índice")) },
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
                    Text(tl("Monitorados:"), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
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

    val colors = LocalNewsColors.current
    val cardBg = colors.card
    val subtleBorder = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)

    val isFinScrolled by remember {
        derivedStateOf { listState.firstVisibleItemIndex > 0 || listState.firstVisibleItemScrollOffset > 24 }
    }
    val usdChipText = d?.quotes?.firstOrNull { it.symbol == "USD" }?.display?.let { "USD $it" } ?: ""
    Column(Modifier.fillMaxSize()) {
        StickyModernHeader(
            title = "Finanças",
            scrolled = isFinScrolled,
            subtitleChip = usdChipText,
        ) {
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
                            Icon(Icons.Outlined.Search, tl("Pesquisar ativo"), Modifier.size(19.dp))
                        }
                    }
                }
            }
        }
        PullToRefreshBox(isRefreshing = state.loading && d != null, onRefresh = { state.load() }, modifier = Modifier.weight(1f).fillMaxWidth()) {
            LazyColumn(Modifier.fillMaxSize(), state = listState, contentPadding = PaddingValues(bottom = 24.dp)) {

            // 1. Seletor de Perfil de Mercado dentro de Finanças: Clássico | Cripto 24h | Híbrido (padrão Híbrido)
            item(key = "finance_mode_selector") {
                val subtleB = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)
                Surface(
                    shape = RoundedCornerShape(50),
                    color = colors.card,
                    border = BorderStroke(1.dp, subtleB),
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
                ) {
                    Row(Modifier.fillMaxWidth().padding(4.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        listOf("traditional" to "Clássico", "crypto" to "Cripto 24h", "hybrid" to "Híbrido").forEach { (key, lbl) ->
                            val sel = finMode == key
                            Surface(
                                onClick = { Store.setFinanceMode(key) },
                                shape = RoundedCornerShape(50),
                                color = if (sel) MaterialTheme.colorScheme.primary else Color.Transparent,
                                modifier = Modifier.weight(1f),
                            ) {
                                Box(Modifier.padding(vertical = 8.dp), contentAlignment = Alignment.Center) {
                                    Text(
                                        lbl,
                                        fontSize = 12.sp,
                                        fontWeight = if (sel) FontWeight.Bold else FontWeight.Medium,
                                        color = if (sel) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // 1.2. Termômetro de Moedas (separado das Bolsas, com Comercial/Turismo/Compra/Venda)
            item(key = "currency_thermometer") {
                CurrencyThermometerCard(
                    fallbackUsd = d?.quotes?.firstOrNull { it.symbol == "USD" },
                    onCreateAlert = { sym, name, valCur -> openAlertFor(sym, name, valCur) },
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                )
            }

            // 1.5. Economia & Humor (Selic, CDI, IPCA + Medo & Ganância Cripto)
            macro?.let { mc ->
                item(key = "macro_br") {
                    val subtleB = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)
                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = colors.card,
                        border = BorderStroke(1.dp, subtleB),
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp),
                    ) {
                        Column(Modifier.padding(horizontal = 14.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text("Economia & Humor do Mercado", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                if (finMode != "crypto") {
                                    listOf(
                                        Triple("Selic", mc.selic, "Juros"),
                                        Triple("CDI", mc.cdi, "Renda fixa"),
                                        Triple("IPCA", mc.ipca, "Inflação"),
                                    ).forEach { (lbl, valStr, hint) ->
                                        Surface(
                                            shape = RoundedCornerShape(12.dp),
                                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                                            modifier = Modifier.weight(1f),
                                        ) {
                                            Column(Modifier.padding(horizontal = 6.dp, vertical = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                                                Text(lbl, fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                                                Text(valStr, fontSize = 14.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface, maxLines = 1)
                                                Text(hint, fontSize = 9.sp, color = MaterialTheme.colorScheme.primary, maxLines = 1)
                                            }
                                        }
                                    }
                                }
                                if (finMode != "traditional") {
                                    val fgColor = if (mc.fearGreedVal >= 55) Color(0xFFF59E0B) else if (mc.fearGreedVal <= 40) colors.down else MaterialTheme.colorScheme.primary
                                    Surface(
                                        shape = RoundedCornerShape(12.dp),
                                        color = fgColor.copy(alpha = 0.16f),
                                        border = BorderStroke(1.dp, fgColor.copy(alpha = 0.45f)),
                                        modifier = Modifier.weight(1f),
                                    ) {
                                        Column(Modifier.padding(horizontal = 6.dp, vertical = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                                            Text("Cripto", fontSize = 10.sp, color = fgColor, maxLines = 1)
                                            Text("${mc.fearGreedVal}", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = fgColor, maxLines = 1)
                                            Text(mc.fearGreedLabel, fontSize = 9.sp, color = MaterialTheme.colorScheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        }
                                    }
                                }
                            }
                            if (mc.focusNextYear.isNotBlank() && finMode != "crypto") {
                                Surface(
                                    shape = RoundedCornerShape(14.dp),
                                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.42f),
                                    border = BorderStroke(1.dp, subtleB),
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                        Text(
                                            "Projeções Futuras (Boletim Focus · BC · ${mc.focusYear} → ${mc.focusNextYear})",
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = MaterialTheme.colorScheme.primary,
                                        )
                                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                            listOf(
                                                Triple("Selic", mc.focusSelic, mc.focusSelicNext),
                                                Triple("IPCA", mc.focusIpca, mc.focusIpcaNext),
                                                Triple("Dólar", mc.focusUsd, mc.focusUsdNext),
                                                Triple("PIB", mc.focusPib, mc.focusPibNext),
                                            ).forEach { (k, curY, nxtY) ->
                                                Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                                                    Text(k, fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                                    Text(nxtY.ifBlank { curY }, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface, maxLines = 1)
                                                    Text(mc.focusNextYear, fontSize = 9.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                                }
                                            }
                                        }
                                        if (mc.outlookSummary.isNotBlank()) {
                                            Text(
                                                mc.outlookSummary,
                                                fontSize = 11.sp,
                                                lineHeight = 15.sp,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // 1.7. Comparador Dólar Comercial × USDT Binance 24h (Ágio Cripto) nos modos Híbrido e Cripto
            if (finMode != "traditional" && usdtHist != null && usdHistQuick != null && usdtHist!!.value > 0 && usdHistQuick!!.value > 0) {
                item(key = "usd_vs_usdt") {
                    val uCom = usdHistQuick!!
                    val uCripto = usdtHist!!
                    val diff = uCripto.value - uCom.value
                    val diffSign = if (diff >= 0) "+" else "-"
                    val diffFmt = String.format(Locale("pt", "BR"), "%.2f", kotlin.math.abs(diff))
                    val subtleB = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)
                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = colors.card,
                        border = BorderStroke(1.dp, subtleB),
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp),
                    ) {
                        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                                Text("Dólar Comercial × Cripto (USDT)", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
                                if (!isProUser) {
                                    Text("Pro ★", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                                }
                            }
                            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                                Column(Modifier.weight(1f)) {
                                    Text("Dólar Comercial", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    Text("${uCom.display} (${pct(uCom.change)})", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
                                }
                                Text("vs", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(horizontal = 6.dp))
                                Column(Modifier.weight(1f), horizontalAlignment = Alignment.End) {
                                    Text("USDT Binance 24h", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    Text("${uCripto.display} (${pct(uCripto.change)})", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = colors.up)
                                }
                            }
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Text(
                                    if (isProUser || !Store.proConfig.value.proUsdtComparator) "Ágio cripto agora: ${diffSign}R$ $diffFmt (Binance negocia 24h)"
                                    else "Assinantes Pro/VIP veem o cálculo de ágio cripto em tempo real e bolsas ilimitadas.",
                                    fontSize = 11.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    textAlign = TextAlign.Center,
                                    modifier = Modifier.padding(vertical = 6.dp, horizontal = 8.dp),
                                )
                            }
                        }
                    }
                }
            }

            // 1.8. Minha Carteira (100% local no aparelho) com alternância BRL <-> USD e aporte rápido
            item(key = "my_wallet_card") {
                val usdRate = usdHistQuick?.value?.takeIf { it > 0.0 }
                    ?: d?.quotes?.firstOrNull { it.symbol == "USD" }?.value?.takeIf { it > 0.0 }
                    ?: 5.70
                MyWalletCard(
                    quotes = d?.quotes.orEmpty(),
                    movers = d?.movers.orEmpty(),
                    usdRate = usdRate,
                    usdtRate = usdtHist?.value?.takeIf { it > 0.0 } ?: usdRate,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
                )
            }

            // 2. Carrossel deslizável de Bolsas (B3 · Ibovespa, Nasdaq, S&P 500, Dow, Euro Stoxx, Nikkei)
            item(key = "exchanges_carousel") {
                ExchangesCarouselSection(
                    b3FallbackQuotes = d?.quotes.orEmpty(),
                    b3FallbackMovers = d?.movers.orEmpty(),
                    onOpenPicker = { showExchangesDialog = true },
                    onAlert = { m, cur -> openAlertFor(m.symbol, m.name, m.value, cur) },
                    modifier = Modifier.padding(top = 10.dp, bottom = 6.dp),
                )
            }

            // 3. Mercado e economia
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
}

private val PERIODS = listOf("today" to "Hoje", "7d" to "7d", "30d" to "30d", "90d" to "90d", "1y" to "1A")

@Composable
private fun CurrencyPickerModal(onDismiss: () -> Unit) {
    val colors = LocalNewsColors.current
    val subtleBorder = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)
    val selected = Store.selectedCurrencies.value
    var query by remember { mutableStateOf("") }
    val filtered = remember(query) {
        val q = query.trim().foldAccents()
        if (q.isBlank()) Store.CURRENCY_PRESETS
        else Store.CURRENCY_PRESETS.filter {
            it.name.foldAccents().contains(q) || it.symbol.foldAccents().contains(q)
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = colors.card,
            border = BorderStroke(1.dp, subtleBorder),
            modifier = Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 24.dp),
        ) {
            Column(Modifier.padding(20.dp)) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        tl("Escolher moedas"),
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.weight(1f),
                    )
                    IconButton(onClick = onDismiss, modifier = Modifier.size(30.dp)) {
                        Icon(Icons.Filled.Close, tl("Fechar"), Modifier.size(18.dp))
                    }
                }
                Spacer(Modifier.height(10.dp))
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it.take(30) },
                    singleLine = true,
                    placeholder = { Text(tl("Pesquisar moeda ou cripto..."), fontSize = 13.sp) },
                    leadingIcon = { Icon(Icons.Outlined.Search, null, Modifier.size(18.dp)) },
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(10.dp))
                Column(
                    Modifier
                        .fillMaxWidth()
                        .heightIn(max = 360.dp)
                        .verticalScroll(rememberScrollState()),
                ) {
                    if (filtered.isEmpty()) {
                        Text(
                            tl("Nenhuma moeda encontrada."),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(vertical = 16.dp),
                        )
                    }
                    filtered.forEachIndexed { idx, cur ->
                        val sel = cur.symbol in selected
                        if (idx > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
                        Surface(
                            onClick = { Store.toggleCurrency(cur.symbol) },
                            color = Color.Transparent,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Row(
                                Modifier.fillMaxWidth().padding(vertical = 12.dp, horizontal = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    cur.symbol,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = if (sel) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.width(52.dp),
                                )
                                Text(
                                    cur.name,
                                    fontSize = 14.sp,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.weight(1f),
                                )
                                if (sel) {
                                    Icon(Icons.Filled.Check, "Selecionada", tint = colors.up, modifier = Modifier.size(19.dp))
                                }
                            }
                        }
                    }
                }
                Spacer(Modifier.height(12.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    Surface(
                        onClick = onDismiss,
                        shape = RoundedCornerShape(50),
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        border = BorderStroke(1.dp, subtleBorder),
                    ) {
                        Text(
                            tl("Concluir"),
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(horizontal = 20.dp, vertical = 9.dp),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ExchangePickerModal(onDismiss: () -> Unit) {
    val colors = LocalNewsColors.current
    val subtleBorder = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)
    val selected = Store.selectedExchanges.value
    var query by remember { mutableStateOf("") }
    val filtered = remember(query) {
        val q = query.trim().foldAccents()
        if (q.isBlank()) Store.EXCHANGE_PRESETS
        else Store.EXCHANGE_PRESETS.filter {
            it.name.foldAccents().contains(q) || it.symbol.foldAccents().contains(q)
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = colors.card,
            border = BorderStroke(1.dp, subtleBorder),
            modifier = Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 24.dp),
        ) {
            Column(Modifier.padding(20.dp)) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        tl("Escolher bolsas"),
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.weight(1f),
                    )
                    IconButton(onClick = onDismiss, modifier = Modifier.size(30.dp)) {
                        Icon(Icons.Filled.Close, tl("Fechar"), Modifier.size(18.dp))
                    }
                }
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it.take(30) },
                    singleLine = true,
                    placeholder = { Text(tl("Pesquisar bolsa..."), fontSize = 13.sp) },
                    leadingIcon = { Icon(Icons.Outlined.Search, null, Modifier.size(18.dp)) },
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(10.dp))
                Column(
                    Modifier
                        .fillMaxWidth()
                        .heightIn(max = 320.dp)
                        .verticalScroll(rememberScrollState()),
                ) {
                    if (filtered.isEmpty()) {
                        Text(
                            tl("Nenhuma bolsa encontrada."),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(vertical = 16.dp),
                        )
                    }
                    filtered.forEachIndexed { idx, ex ->
                        val sel = ex.symbol in selected
                        if (idx > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
                        Surface(
                            onClick = { Store.toggleExchange(ex.symbol) },
                            color = Color.Transparent,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Row(
                                Modifier.fillMaxWidth().padding(vertical = 13.dp, horizontal = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    ex.name,
                                    fontSize = 14.sp,
                                    fontWeight = if (sel) FontWeight.SemiBold else FontWeight.Normal,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.weight(1f),
                                )
                                if (sel) {
                                    Icon(Icons.Filled.Check, "Selecionada", tint = colors.up, modifier = Modifier.size(19.dp))
                                }
                            }
                        }
                    }
                }
                Spacer(Modifier.height(12.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    Surface(
                        onClick = onDismiss,
                        shape = RoundedCornerShape(50),
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        border = BorderStroke(1.dp, subtleBorder),
                    ) {
                        Text(
                            tl("Concluir"),
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(horizontal = 20.dp, vertical = 9.dp),
                        )
                    }
                }
            }
        }
    }
}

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
    var useTourismRate by rememberSaveable { mutableStateOf(false) }
    var brlInput by rememberSaveable { mutableStateOf("100") }

    LaunchedEffect(currencies) {
        if (activeSymbol !in currencies && currencies.isNotEmpty()) {
            activeSymbol = currencies.first()
            useTourismRate = false
        }
    }

    LaunchedEffect(activeSymbol, activeRange) {
        if (hist?.symbol != activeSymbol) hist = null
        loading = true
        hist = runCatching { Api.currencyHistory(activeSymbol, activeRange) }.getOrNull()
        loading = false
    }

    if (showAddCurrency) {
        CurrencyPickerModal(onDismiss = { showAddCurrency = false })
    }

    val displayName = hist?.name ?: Store.CURRENCY_PRESETS.firstOrNull { it.symbol == activeSymbol }?.name ?: activeSymbol
    val curValue = hist?.value ?: if (activeSymbol == "USD") (fallbackUsd?.value ?: 0.0) else 0.0
    val displayPrice = hist?.display ?: if (activeSymbol == "USD") (fallbackUsd?.display ?: "—") else "—"
    val changeVal = hist?.change ?: if (activeSymbol == "USD") (fallbackUsd?.change ?: 0.0) else 0.0
    val pts = hist?.points?.takeIf { it.size >= 2 } ?: if (activeSymbol == "USD") fallbackUsd?.points.orEmpty() else emptyList()
    val minVal = hist?.min ?: pts.minOrNull() ?: curValue
    val maxVal = hist?.max ?: pts.maxOrNull() ?: curValue
    val commercialVal = hist?.commercial?.takeIf { it > 0.0 } ?: curValue
    val tourismVal = hist?.tourism?.takeIf { it > 0.0 } ?: 0.0
    val bidVal = hist?.bid?.takeIf { it > 0.0 } ?: 0.0
    val askVal = hist?.ask?.takeIf { it > 0.0 } ?: 0.0
    val note = hist?.note.orEmpty()

    val up = changeVal >= 0
    val trendColor = if (kotlin.math.abs(changeVal) < 0.05) MaterialTheme.colorScheme.onSurfaceVariant else if (up) colors.up else colors.down
    val rangeLabel = PERIODS.firstOrNull { it.first == activeRange }?.second ?: "Hoje"
    val changeSummary = if (activeRange == "today") "${pct(changeVal)} hoje" else "${pct(changeVal)} ($rangeLabel)"

    Surface(
        shape = RoundedCornerShape(22.dp),
        color = colors.card,
        border = BorderStroke(1.dp, subtleBorder),
        modifier = modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(18.dp)) {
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

            // Barra segmentada fosca de moedas (sem azul forte!)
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
                            onClick = { activeSymbol = sym; useTourismRate = false },
                            shape = RoundedCornerShape(50),
                            color = if (sel) MaterialTheme.colorScheme.surfaceVariant else Color.Transparent,
                            border = if (sel) BorderStroke(1.dp, subtleBorder) else null,
                        ) {
                            Text(
                                sym,
                                fontSize = 13.sp,
                                fontWeight = if (sel) FontWeight.Bold else FontWeight.Medium,
                                color = if (sel) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 15.dp, vertical = 7.dp),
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

            // Cotação principal + botão Converter
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(Modifier.weight(1f)) {
                    Text(displayName, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            displayPrice,
                            fontSize = 26.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        if (loading) CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp)
                    }
                    Text(changeSummary, color = trendColor, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                }
                if (curValue > 0) {
                    Surface(
                        onClick = { showConverter = !showConverter },
                        shape = RoundedCornerShape(50),
                        color = if (showConverter) MaterialTheme.colorScheme.surfaceVariant else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                        border = BorderStroke(1.dp, subtleBorder),
                    ) {
                        Text(
                            tl("Converter"),
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                        )
                    }
                }
            }

            // Detalhes didáticos automáticos em letras miúdas (Comercial · Turismo · Compra/Venda)
            if (tourismVal > 0.0 || (bidVal > 0.0 && askVal > 0.0)) {
                Spacer(Modifier.height(10.dp))
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (tourismVal > 0.0) {
                        DetailMiniPill("Comercial R$ ${fmtCurrencyValue(commercialVal)}")
                        DetailMiniPill("Turismo R$ ${fmtCurrencyValue(tourismVal)}")
                    } else if (bidVal > 0.0 && askVal > 0.0) {
                        DetailMiniPill("Compra R$ ${fmtCurrencyValue(bidVal)}")
                        DetailMiniPill("Venda R$ ${fmtCurrencyValue(askVal)}")
                    }
                }
            }
            if (note.isNotBlank()) {
                Spacer(Modifier.height(6.dp))
                Text(
                    note,
                    fontSize = 11.sp,
                    lineHeight = 15.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            // Conversor expansível sob demanda (com opção Comercial/Turismo quando disponível)
            AnimatedVisibility(showConverter && curValue > 0) {
                val effectiveRate = if (useTourismRate && tourismVal > 0.0) tourismVal else curValue
                val brlNum = brlInput.replace(",", ".").toDoubleOrNull() ?: 0.0
                val converted = if (effectiveRate > 0) brlNum / effectiveRate else 0.0
                Column(Modifier.fillMaxWidth().padding(top = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (tourismVal > 0.0) {
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            FilterChip(
                                selected = !useTourismRate,
                                onClick = { useTourismRate = false },
                                label = { Text("Comercial", fontSize = 11.sp) },
                                shape = RoundedCornerShape(50),
                            )
                            FilterChip(
                                selected = useTourismRate,
                                onClick = { useTourismRate = true },
                                label = { Text("Turismo", fontSize = 11.sp) },
                                shape = RoundedCornerShape(50),
                            )
                        }
                    }
                    Row(
                        Modifier.fillMaxWidth(),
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
                            "= ${String.format(Locale("pt", "BR"), if (activeSymbol == "BTC" || activeSymbol == "ETH") "%.6f" else "%.2f", converted)} $activeSymbol",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                }
            }

            // Gráfico + Mín / Máx
            if (pts.size >= 2) {
                Spacer(Modifier.height(14.dp))
                Sparkline(pts, height = 62.dp)
                Spacer(Modifier.height(8.dp))
                Text(
                    "${tl("Mín")} ${fmtCurrencyValue(minVal)} · ${tl("Máx")} ${fmtCurrencyValue(maxVal)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.align(Alignment.CenterHorizontally),
                )
            }

            // Períodos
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

            // Alertas ativos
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

private fun fmtCurrencyValue(v: Double): String {
    val loc = Locale("pt", "BR")
    return when {
        v > 0 && v < 0.01 -> String.format(loc, "%.5f", v)
        v > 0 && v < 0.1 -> String.format(loc, "%.4f", v)
        v > 0 && v < 1.0 -> String.format(loc, "%.3f", v)
        else -> String.format(loc, "%,.2f", v)
    }
}

@Composable
private fun DetailMiniPill(text: String) {
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)),
    ) {
        Text(
            text,
            fontSize = 11.sp,
            fontWeight = FontWeight.Medium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
            maxLines = 1,
        )
    }
}

@Composable
private fun ExchangesCarouselSection(
    b3FallbackQuotes: List<Quote>,
    b3FallbackMovers: List<Mover>,
    onOpenPicker: () -> Unit,
    onAlert: (Mover, String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val finMode = Store.financeMode.value
    val isProUser = Store.isPro.value
    val baseEx = Store.selectedExchanges.value.ifEmpty { Store.DEFAULT_EXCHANGES }
    val modeEx = when (finMode) {
        "crypto" -> (listOf("BINANCE") + baseEx.filter { it != "BINANCE" }).distinct()
        "traditional" -> baseEx.filter { it != "BINANCE" }.ifEmpty { listOf("B3", "NASDAQ") }
        else -> (baseEx + if ("BINANCE" !in baseEx) listOf("BINANCE") else emptyList()).distinct()
    }
    val exchanges = if (isProUser) modeEx else modeEx.take(2)
    val pagerState = rememberPagerState(pageCount = { exchanges.size })
    val boards = remember { mutableStateMapOf<String, ExchangeBoard>() }
    val loadingIds = remember { mutableStateMapOf<String, Boolean>() }

    LaunchedEffect(exchanges.size) {
        if (pagerState.currentPage >= exchanges.size) {
            pagerState.scrollToPage((exchanges.size - 1).coerceAtLeast(0))
        }
    }

    // Preenche/atualiza B3 com os dados do /api/finance (inclusive em pull-to-refresh)
    LaunchedEffect(b3FallbackQuotes, b3FallbackMovers) {
        if (b3FallbackMovers.isNotEmpty()) {
            val ibov = b3FallbackQuotes.firstOrNull { it.symbol == "IBOV" }
            boards["B3"] = ExchangeBoard(
                id = "B3",
                name = "B3 · Ibovespa",
                indexName = "Ibovespa",
                indexDisplay = ibov?.display ?: "—",
                indexChange = ibov?.change ?: 0.0,
                currency = "R$",
                movers = b3FallbackMovers,
            )
        }
    }

    val currentExId = exchanges.getOrNull(pagerState.currentPage) ?: exchanges.firstOrNull() ?: "B3"
    LaunchedEffect(currentExId) {
        if (currentExId !in boards) {
            loadingIds[currentExId] = true
            runCatching { Api.exchangeBoard(currentExId) }.getOrNull()?.let { boards[currentExId] = it }
            loadingIds[currentExId] = false
        }
    }

    Column(modifier.fillMaxWidth()) {
        HorizontalPager(
            state = pagerState,
            key = { idx -> exchanges.getOrNull(idx) ?: idx },
            contentPadding = PaddingValues(horizontal = 16.dp),
            pageSpacing = 12.dp,
            modifier = Modifier.fillMaxWidth(),
        ) { page ->
            val exId = exchanges.getOrNull(page) ?: return@HorizontalPager
            val presetName = Store.EXCHANGE_PRESETS.firstOrNull { it.symbol == exId }?.name?.substringBefore(" (") ?: exId
            val board = boards[exId]
            val curSym = board?.currency ?: "R$"
            val isLoading = loadingIds[exId] == true && board == null
            ExchangeBoardCard(
                title = board?.name ?: presetName,
                indexDisplay = board?.indexDisplay ?: "—",
                indexChange = board?.indexChange ?: 0.0,
                currency = curSym,
                movers = board?.movers.orEmpty(),
                loading = isLoading,
                onOpenPicker = onOpenPicker,
                onAlert = { m -> onAlert(m, curSym) },
            )
        }

        if (exchanges.size > 1) {
            Spacer(Modifier.height(10.dp))
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                repeat(exchanges.size) { idx ->
                    val active = idx == pagerState.currentPage
                    Box(
                        Modifier
                            .padding(horizontal = 3.dp)
                            .size(width = if (active) 16.dp else 6.dp, height = 6.dp)
                            .clip(CircleShape)
                            .background(if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant),
                    )
                }
            }
        }
    }
}

@Composable
private fun ExchangeBoardCard(
    title: String,
    indexDisplay: String,
    indexChange: Double,
    currency: String,
    movers: List<Mover>,
    loading: Boolean,
    onOpenPicker: () -> Unit,
    onAlert: (Mover) -> Unit,
) {
    val colors = LocalNewsColors.current
    val subtleBorder = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)
    var filterTab by rememberSaveable(title) { mutableIntStateOf(0) }
    var pageIdx by rememberSaveable(title, filterTab) { mutableIntStateOf(0) }
    val filtered = when (filterTab) {
        1 -> movers.filter { it.change > 0 }
        2 -> movers.filter { it.change < 0 }.sortedBy { it.change }
        else -> movers
    }
    val pageSize = 4
    val totalPages = ((filtered.size + pageSize - 1) / pageSize).coerceAtLeast(1)
    val safePage = pageIdx.coerceIn(0, totalPages - 1)
    val pageItems = filtered.drop(safePage * pageSize).take(pageSize)
    val idxUp = indexChange >= 0
    val idxBadgeBg = if (kotlin.math.abs(indexChange) < 0.05) MaterialTheme.colorScheme.surfaceVariant else if (idxUp) colors.up.copy(alpha = 0.18f) else colors.down.copy(alpha = 0.18f)
    val idxBadgeFg = if (kotlin.math.abs(indexChange) < 0.05) MaterialTheme.colorScheme.onSurfaceVariant else if (idxUp) colors.up else colors.down

    Surface(
        shape = RoundedCornerShape(22.dp),
        color = colors.card,
        border = BorderStroke(1.dp, subtleBorder),
        modifier = Modifier.fillMaxWidth().height(348.dp),
    ) {
        Column(Modifier.fillMaxSize().padding(horizontal = 18.dp, vertical = 14.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Surface(
                    onClick = onOpenPicker,
                    shape = RoundedCornerShape(50),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
                    border = BorderStroke(1.dp, subtleBorder),
                ) {
                    Text(
                        "+ ${tl("Bolsa")}",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                    )
                }
            }

            Spacer(Modifier.height(8.dp))

            // Linha do índice + filtro inline Tudo | Altas | Baixas
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(idxBadgeBg)
                        .padding(horizontal = 7.dp, vertical = 3.dp),
                ) {
                    Text(pct(indexChange), color = idxBadgeFg, fontSize = 11.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                }
                Spacer(Modifier.width(8.dp))
                Text(
                    indexDisplay,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    modifier = Modifier.weight(1f),
                )
                Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                    listOf("Tudo", "Altas", "Baixas").forEachIndexed { i, label ->
                        val sel = filterTab == i
                        Surface(
                            onClick = { filterTab = i },
                            shape = RoundedCornerShape(50),
                            color = if (sel) MaterialTheme.colorScheme.surfaceVariant else Color.Transparent,
                        ) {
                            Text(
                                tl(label),
                                fontSize = 11.sp,
                                fontWeight = if (sel) FontWeight.Bold else FontWeight.Medium,
                                color = if (sel) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                            )
                        }
                    }
                }
            }

            Spacer(Modifier.height(8.dp))

            Box(Modifier.fillMaxWidth().weight(1f)) {
                if (loading) {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.dp)
                    }
                } else if (filtered.isEmpty()) {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Text(
                            when (filterTab) {
                                1 -> "Nenhuma ação em alta nesta bolsa no momento."
                                2 -> "Nenhuma ação em baixa nesta bolsa no momento."
                                else -> "Cotações indisponíveis no momento."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                        )
                    }
                } else {
                    Column(Modifier.fillMaxWidth()) {
                        pageItems.forEachIndexed { i, m ->
                            if (i > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
                            Row(
                                Modifier.fillMaxWidth().padding(vertical = 9.dp),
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
                                    "$currency " + String.format(Locale("pt", "BR"), "%,.2f", m.value),
                                    fontSize = 13.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                Spacer(Modifier.width(10.dp))
                                val up = m.change >= 0
                                Text(
                                    pct(m.change),
                                    color = if (kotlin.math.abs(m.change) < 0.05) MaterialTheme.colorScheme.onSurfaceVariant else if (up) colors.up else colors.down,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    softWrap = false,
                                    modifier = Modifier.widthIn(min = 54.dp),
                                    textAlign = TextAlign.End,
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

            // Rodapé fixo de paginação interna (mantém todos os cards exatamente do mesmo tamanho)
            Row(
                Modifier.fillMaxWidth().padding(top = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    if (filtered.isEmpty()) "" else "${filtered.size} ativos",
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (totalPages > 1) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Surface(
                            onClick = { if (safePage > 0) pageIdx = safePage - 1 },
                            enabled = safePage > 0,
                            shape = RoundedCornerShape(50),
                            color = if (safePage > 0) MaterialTheme.colorScheme.surfaceVariant else Color.Transparent,
                            border = BorderStroke(1.dp, subtleBorder),
                        ) {
                            Text(
                                "‹",
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (safePage > 0) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f),
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 2.dp),
                            )
                        }
                        Text(
                            "${safePage + 1} / $totalPages",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Surface(
                            onClick = { if (safePage < totalPages - 1) pageIdx = safePage + 1 },
                            enabled = safePage < totalPages - 1,
                            shape = RoundedCornerShape(50),
                            color = if (safePage < totalPages - 1) MaterialTheme.colorScheme.surfaceVariant else Color.Transparent,
                            border = BorderStroke(1.dp, subtleBorder),
                        ) {
                            Text(
                                "›",
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (safePage < totalPages - 1) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f),
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 2.dp),
                            )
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
    currency: String = "R$",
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
                    "Valor atual: $currency " + fmtCurrencyValue(currentPrice),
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
                    label = { Text("Valor alvo ($currency)") },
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


// ---------------------------------------------------------------- v0.50 — Minha Carteira (BRL <-> USD + Aporte rápido)

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MyWalletCard(
    quotes: List<Quote>,
    movers: List<Mover>,
    usdRate: Double,
    usdtRate: Double,
    modifier: Modifier = Modifier,
) {
    val colors = LocalNewsColors.current
    val subtleB = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)
    val assets = Store.walletAssets
    val curMode = Store.walletCurrency.value // "BRL" | "USD"
    val isProUser = Store.isPro.value
    val freeLimit = Store.proConfig.value.freeMaxWalletAssets
    var showAddDialog by remember { mutableStateOf(false) }
    var topUpTarget by remember { mutableStateOf<WalletAsset?>(null) }
    var limitNotice by remember { mutableStateOf("") }

    // Mapa ao vivo de preços em BRL (cotações + movers + USD/USDT)
    fun livePriceBrl(symbol: String, fallback: Double): Double {
        val sym = symbol.uppercase()
        if (sym == "BRL") return 1.0
        if (sym == "USD") return usdRate
        if (sym == "USDT" || sym == "USDC") return usdtRate
        quotes.firstOrNull { it.symbol.equals(sym, true) && it.value > 0.0 }?.let { return it.value }
        movers.firstOrNull { it.symbol.equals(sym, true) && it.value > 0.0 }?.let { return it.value }
        return fallback.takeIf { it > 0.0 } ?: 0.0
    }

    fun fmtMoney(brlVal: Double): String {
        val br = Locale("pt", "BR")
        return if (curMode == "USD") {
            val usd = if (usdRate > 0.0) brlVal / usdRate else 0.0
            "US$ " + String.format(br, "%,.2f", usd)
        } else {
            "R$ " + String.format(br, "%,.2f", brlVal)
        }
    }

    fun fmtQty(q: Double): String {
        val br = Locale("pt", "BR")
        return when {
            q >= 100.0 -> String.format(br, "%,.2f", q).trimEnd('0').trimEnd(',')
            q >= 1.0 -> String.format(br, "%,.4f", q).trimEnd('0').trimEnd(',')
            else -> String.format(br, "%.6f", q).trimEnd('0').trimEnd(',')
        }
    }

    val totalBrl = assets.sumOf { a -> a.quantity * livePriceBrl(a.symbol, a.fallbackPriceBrl) }

    // Diálogo "+ Aportar" rápido em um ativo já existente (por quantidade, R$ ou US$)
    topUpTarget?.let { target ->
        var inputMode by remember(target.symbol) { mutableStateOf("BRL") } // "BRL" | "USD" | "QTY"
        var amountStr by remember(target.symbol) { mutableStateOf("") }
        var isWithdraw by remember(target.symbol) { mutableStateOf(false) }
        val unitBrl = livePriceBrl(target.symbol, target.fallbackPriceBrl)
        AlertDialog(
            onDismissRequest = { topUpTarget = null },
            title = { Text("${if (isWithdraw) "Retirar de" else "Aportar em"} ${target.symbol}") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        "Saldo atual: ${fmtQty(target.quantity)} ${target.symbol} (${fmtMoney(target.quantity * unitBrl)})",
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        FilterChip(selected = !isWithdraw, onClick = { isWithdraw = false }, label = { Text("+ Aportar") }, shape = RoundedCornerShape(50))
                        FilterChip(selected = isWithdraw, onClick = { isWithdraw = true }, label = { Text("- Retirar") }, shape = RoundedCornerShape(50))
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("BRL" to "Em R$", "USD" to "Em US$", "QTY" to "Unidades").forEach { (k, lbl) ->
                            FilterChip(selected = inputMode == k, onClick = { inputMode = k }, label = { Text(lbl, fontSize = 11.sp) }, shape = RoundedCornerShape(50))
                        }
                    }
                    OutlinedTextField(
                        value = amountStr,
                        onValueChange = { amountStr = it.filter { ch -> ch.isDigit() || ch == '.' || ch == ',' } },
                        label = { Text(when (inputMode) { "BRL" -> "Valor em Reais (R$)"; "USD" -> "Valor em Dólares (US$)"; else -> "Quantidade de ${target.symbol}" }) },
                        placeholder = { Text(if (inputMode == "QTY") "Ex: 0.01" else "Ex: 500") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val raw = amountStr.replace(',', '.').toDoubleOrNull() ?: 0.0
                        if (raw > 0.0) {
                            val qtyDelta = when (inputMode) {
                                "BRL" -> if (unitBrl > 0.0) raw / unitBrl else raw
                                "USD" -> if (unitBrl > 0.0) (raw * usdRate) / unitBrl else raw
                                else -> raw
                            }
                            Store.addOrTopUpWalletAsset(
                                symbol = target.symbol,
                                name = target.name,
                                deltaQty = if (isWithdraw) -qtyDelta else qtyDelta,
                                fallbackPriceBrl = unitBrl,
                            )
                            topUpTarget = null
                        }
                    },
                ) { Text("Confirmar", fontWeight = FontWeight.Bold) }
            },
            dismissButton = {
                TextButton(onClick = { topUpTarget = null }) { Text("Cancelar") }
            },
        )
    }

    // Diálogo "+ Adicionar ativo"
    if (showAddDialog) {
        var sym by remember { mutableStateOf("BTC") }
        var name by remember { mutableStateOf("Bitcoin") }
        var inputMode by remember { mutableStateOf("BRL") } // "BRL" | "USD" | "QTY"
        var amountStr by remember { mutableStateOf("") }
        var unitPriceStr by remember { mutableStateOf("") }
        val presets = remember {
            listOf(
                "BTC" to "Bitcoin",
                "USDT" to "Tether USD",
                "USD" to "Dólar",
                "ETH" to "Ethereum",
                "SOL" to "Solana",
                "EUR" to "Euro",
                "PETR4" to "Petrobras",
                "VALE3" to "Vale",
                "MXRF11" to "Maxi Renda FII",
            )
        }
        val detectedPrice = livePriceBrl(sym, unitPriceStr.replace(',', '.').toDoubleOrNull() ?: 0.0)
        AlertDialog(
            onDismissRequest = { showAddDialog = false },
            title = { Text("Adicionar à Carteira") },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Escolha um ativo ou digite o código:", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        presets.forEach { (ps, pn) ->
                            FilterChip(
                                selected = sym.equals(ps, true),
                                onClick = { sym = ps; name = pn },
                                label = { Text(ps, fontSize = 11.sp) },
                                shape = RoundedCornerShape(50),
                            )
                        }
                    }
                    OutlinedTextField(
                        value = sym,
                        onValueChange = { sym = it.uppercase().take(10); name = sym },
                        label = { Text("Código do ativo") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("BRL" to "Em R$", "USD" to "Em US$", "QTY" to "Unidades").forEach { (k, lbl) ->
                            FilterChip(selected = inputMode == k, onClick = { inputMode = k }, label = { Text(lbl, fontSize = 11.sp) }, shape = RoundedCornerShape(50))
                        }
                    }
                    OutlinedTextField(
                        value = amountStr,
                        onValueChange = { amountStr = it.filter { ch -> ch.isDigit() || ch == '.' || ch == ',' } },
                        label = { Text(when (inputMode) { "BRL" -> "Quanto você tem em R$"; "USD" -> "Quanto você tem em US$"; else -> "Quantidade" }) },
                        placeholder = { Text(if (inputMode == "QTY") "Ex: 0.05" else "Ex: 1000") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    if (detectedPrice <= 0.0) {
                        OutlinedTextField(
                            value = unitPriceStr,
                            onValueChange = { unitPriceStr = it.filter { ch -> ch.isDigit() || ch == '.' || ch == ',' } },
                            label = { Text("Preço unitário estimado em R$") },
                            placeholder = { Text("Ex: 38.50") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    } else {
                        Text(
                            "Cotação atual: R$ ${String.format(Locale("pt", "BR"), "%,.2f", detectedPrice)}",
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val raw = amountStr.replace(',', '.').toDoubleOrNull() ?: 0.0
                        val unitBrl = detectedPrice.takeIf { it > 0.0 } ?: (unitPriceStr.replace(',', '.').toDoubleOrNull() ?: 1.0)
                        if (sym.isNotBlank() && raw > 0.0) {
                            val qty = when (inputMode) {
                                "BRL" -> if (unitBrl > 0.0) raw / unitBrl else raw
                                "USD" -> if (unitBrl > 0.0) (raw * usdRate) / unitBrl else raw
                                else -> raw
                            }
                            Store.addOrTopUpWalletAsset(sym, name, qty, unitBrl)
                            showAddDialog = false
                            limitNotice = ""
                        }
                    },
                ) { Text("Salvar", fontWeight = FontWeight.Bold) }
            },
            dismissButton = {
                TextButton(onClick = { showAddDialog = false }) { Text("Cancelar") }
            },
        )
    }

    Surface(
        shape = RoundedCornerShape(22.dp),
        color = colors.card,
        border = BorderStroke(1.dp, subtleB),
        modifier = modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Icon(Icons.Outlined.AccountBalanceWallet, null, Modifier.size(18.dp), tint = MaterialTheme.colorScheme.primary)
                    Text("Minha Carteira", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
                }
                // Alternância rápida R$ BRL <-> US$ USD
                Surface(
                    shape = RoundedCornerShape(50),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
                    border = BorderStroke(1.dp, subtleB),
                ) {
                    Row(Modifier.padding(2.dp), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                        listOf("BRL" to "R$", "USD" to "US$").forEach { (k, lbl) ->
                            val sel = curMode == k
                            Surface(
                                onClick = { Store.setWalletCurrency(k) },
                                shape = RoundedCornerShape(50),
                                color = if (sel) MaterialTheme.colorScheme.primary else Color.Transparent,
                            ) {
                                Text(
                                    lbl,
                                    fontSize = 11.sp,
                                    fontWeight = if (sel) FontWeight.Bold else FontWeight.Medium,
                                    color = if (sel) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                )
                            }
                        }
                    }
                }
            }

            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                Icon(Icons.Outlined.Lock, null, Modifier.size(12.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(
                    "Salvo só no aparelho · 1 US$ = R$ ${String.format(Locale("pt", "BR"), "%.2f", usdRate)}",
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            if (assets.isEmpty()) {
                Text(
                    "Adicione seus ativos (Bitcoin, Dólar, USDT, ações) para ver seu total em Reais e em Dólar na hora.",
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
                        Text("Patrimônio estimado (${if (curMode == "USD") "em Dólar" else "em Reais"})", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(fmtMoney(totalBrl), fontSize = 22.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
                        val altText = if (curMode == "USD") "≈ R$ ${String.format(Locale("pt", "BR"), "%,.2f", totalBrl)}"
                        else "≈ US$ ${String.format(Locale("pt", "BR"), "%,.2f", if (usdRate > 0.0) totalBrl / usdRate else 0.0)}"
                        Text(altText, fontSize = 11.sp, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Medium)
                    }
                }

                assets.forEach { a ->
                    val unitBrl = livePriceBrl(a.symbol, a.fallbackPriceBrl)
                    val posBrl = a.quantity * unitBrl
                    Row(
                        Modifier.fillMaxWidth().padding(vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text("${a.symbol} · ${fmtQty(a.quantity)}", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurface)
                            Text(fmtMoney(posBrl), fontSize = 12.sp, color = colors.up, fontWeight = FontWeight.Medium)
                        }
                        Surface(
                            onClick = { topUpTarget = a },
                            shape = RoundedCornerShape(50),
                            color = MaterialTheme.colorScheme.primary.copy(alpha = 0.14f),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)),
                        ) {
                            Text(
                                "+ Aportar",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                            )
                        }
                        IconButton(onClick = { Store.removeWalletAsset(a.symbol) }, modifier = Modifier.size(28.dp)) {
                            Icon(Icons.Filled.Delete, "Remover", Modifier.size(16.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }

            if (limitNotice.isNotBlank()) {
                Text(limitNotice, fontSize = 11.sp, color = MaterialTheme.colorScheme.primary)
            }

            Surface(
                onClick = {
                    if (!isProUser && assets.size >= freeLimit) {
                        limitNotice = "No plano Gratuito você acompanha até $freeLimit ativos na Carteira. Assine Pro ★ para carteira ilimitada."
                    } else {
                        limitNotice = ""
                        showAddDialog = true
                    }
                },
                shape = RoundedCornerShape(50),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                border = BorderStroke(1.dp, subtleB),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(Modifier.padding(vertical = 9.dp), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Filled.Add, null, Modifier.size(16.dp), tint = MaterialTheme.colorScheme.primary)
                    Spacer(Modifier.width(4.dp))
                    Text(
                        if (!isProUser) "Adicionar ativo (${assets.size}/$freeLimit grátis)" else "Adicionar ativo na carteira",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                }
            }
        }
    }
}
