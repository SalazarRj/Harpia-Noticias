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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.outlined.AccountCircle
import androidx.compose.material.icons.outlined.Notifications
import com.harpia.noticias.data.AlertHistoryItem
import androidx.compose.material.icons.outlined.LocationOn
import androidx.compose.material.icons.outlined.MyLocation
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.filled.Warning
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextOverflow
import coil.compose.AsyncImage
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.IconButton
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.TextButton
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import com.harpia.noticias.data.Api
import com.harpia.noticias.data.CityOption
import com.harpia.noticias.data.Store
import kotlinx.coroutines.launch
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.harpia.noticias.data.Article
import com.harpia.noticias.data.SportMatch
import com.harpia.noticias.data.TickerItem
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.graphics.Color
import com.harpia.noticias.data.Weather

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun HomeScreen(
    state: HomeState,
    hasLocation: Boolean,
    expandWeatherSignal: Int = 0,
    onReloadHome: (Boolean) -> Unit = {},
    onProfile: () -> Unit,
    onPro: () -> Unit,
    onOpen: (Article) -> Unit,
    onOpenWeather: () -> Unit = {},
    onOpenMatch: (SportMatch) -> Unit = {},
    onOpenMyTeam: () -> Unit = {},
    onOpenStory: (com.harpia.noticias.data.Story) -> Unit = {},
    onOpenAudio: () -> Unit = {},
    onOpenSaved: () -> Unit = {},
    onOpenRoundPanel: (String) -> Unit = {},
    onAlertClick: (AlertHistoryItem) -> Unit = {},
    onRequestLocation: () -> Unit,
    listState: LazyListState = rememberLazyListState(),
) {
    val d = state.data
    val homeMatches = rememberLiveMatches()
    var shelfArticles by remember { mutableStateOf<Map<String, List<Article>>>(emptyMap()) }
    var showAlertsCenter by remember { mutableStateOf(false) }
    var showInterestsPicker by remember { mutableStateOf(false) }
    val selectedInterestIds = Store.userInterests.value
    val interestOrder = Store.userInterestsOrder.value
    val activeInterests = remember(selectedInterestIds, interestOrder, Store.dynamicCategories.value) {
        val byId = dynamicInterestOptions().associateBy { it.id }
        val ordered = interestOrder.mapNotNull { byId[it] }
        val extras = dynamicInterestOptions().filter { it.id in selectedInterestIds && it.id !in interestOrder }
        (ordered + extras).ifEmpty { dynamicInterestOptions().filter { it.id in selectedInterestIds } }
    }

    LaunchedEffect(selectedInterestIds, Store.dynamicCategories.value) {
        val map = mutableMapOf<String, List<Article>>()
        // Mantém em tela apenas fileiras ainda selecionadas enquanto recarrega
        shelfArticles = shelfArticles.filterKeys { it in selectedInterestIds }
        activeInterests.forEach { opt ->
            val items = runCatching {
                when (opt.id) {
                    "Esportes" -> Api.news(null, "sports", null, null)
                    "Finanças" -> Api.news(null, "finance", null, null)
                    else -> Api.news(opt.categories.joinToString(","), null, null, null)
                }
            }.getOrDefault(emptyList())
            if (items.isNotEmpty()) {
                map[opt.id] = items.take(8)
                shelfArticles = map.toMap()
            }
        }
        shelfArticles = map.toMap()
    }

    if (showAlertsCenter) {
        val alerts = Store.alertHistory.toList()
        val activeWeatherAlert = d?.weather?.alert
        AlertDialog(
            onDismissRequest = { Store.markAllAlertsRead(); showAlertsCenter = false },
            title = {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text(tr("alerts_center"), modifier = Modifier.weight(1f))
                    if (alerts.isNotEmpty()) {
                        TextButton(onClick = { Store.clearAlertHistory() }) { Text(tl("Limpar"), fontSize = 12.sp) }
                    }
                }
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (activeWeatherAlert != null) {
                        Surface(
                            onClick = { showAlertsCenter = false; onOpenWeather() },
                            shape = RoundedCornerShape(14.dp),
                            color = Color(0x33FBC02D),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(Modifier.padding(12.dp)) {
                                Text("⛈️ ${activeWeatherAlert.title} (ativo agora)", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold, color = Color(0xFFFFD54F))
                                Text(activeWeatherAlert.message, style = MaterialTheme.typography.bodySmall)
                            }
                        }
                    }
                    if (alerts.isEmpty() && activeWeatherAlert == null) {
                        Text(
                            tl("Nenhum alerta recebido ainda. Alertas de temporal, cotações, jogos dos seus times e pushes ficam salvos aqui mesmo se você limpar a barra do Android."),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    } else {
                        alerts.take(15).forEach { item ->
                            Surface(
                                onClick = {
                                    Store.markAllAlertsRead()
                                    showAlertsCenter = false
                                    onAlertClick(item)
                                },
                                shape = RoundedCornerShape(14.dp),
                                color = if (!item.read) MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.45f) else LocalNewsColors.current.card,
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Column(Modifier.padding(12.dp)) {
                                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                        Text(item.title, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                                        Text(timeAgo(item.timestamp), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                    Spacer(Modifier.height(2.dp))
                                    Text(item.body, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { Store.markAllAlertsRead(); showAlertsCenter = false }) { Text(tl("Fechar")) }
            },
        )
    }


    if (showInterestsPicker) {
        InterestsPickerDialog(onDismiss = { showInterestsPicker = false })
    }

    val isHomeScrolled by remember {
        derivedStateOf { listState.firstVisibleItemIndex > 0 || listState.firstVisibleItemScrollOffset > 24 }
    }
    Column(Modifier.fillMaxSize()) {
        StickyModernHeader(
            title = tr("tab_home"),
            scrolled = isHomeScrolled,
            subtitleChip = d?.weather?.let { "${it.temp}°" } ?: "",
        ) {
            val g = glassPalette()
            val isProPlan = Store.isPro.value
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                Surface(
                    onClick = onPro,
                    shape = RoundedCornerShape(50),
                    color = if (isProPlan) g.surfaceActive else g.surface,
                    border = androidx.compose.foundation.BorderStroke(1.dp, if (isProPlan) g.borderActive else g.border),
                ) {
                    Text(
                        Store.planBadgeLabel(),
                        color = if (isProPlan) g.accent else g.textSecondary,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                    )
                }
                val unread = Store.unreadAlertsCount() + (if (d?.weather?.alert != null) 1 else 0)
                Box {
                    RoundIconButton(Icons.Outlined.Notifications, "Central de Alertas") { showAlertsCenter = true }
                    if (unread > 0) {
                        Box(
                            Modifier
                                .align(Alignment.TopEnd)
                                .padding(top = 5.dp, end = 5.dp)
                                .size(9.dp)
                                .clip(CircleShape)
                                .background(Color(0xFFEF4444)),
                        )
                    }
                }
                RoundIconButton(Icons.Outlined.Tune, "Personalizar app") { showInterestsPicker = true }
                RoundIconButton(Icons.Outlined.AccountCircle, "Perfil", onProfile)
            }
        }
        PullToRefreshBox(
            isRefreshing = state.loading && d != null,
            onRefresh = { onReloadHome(Store.manualCity.value.isBlank()) },
            modifier = Modifier.weight(1f).fillMaxWidth(),
        ) {
            LazyColumn(Modifier.fillMaxSize(), state = listState, contentPadding = PaddingValues(bottom = 24.dp)) {
            item(key = "weather") {
                WeatherCard(
                    w = d?.weather,
                    hasLocation = hasLocation,
                    expandSignal = expandWeatherSignal,
                    onOpenWeather = onOpenWeather,
                    onPro = onPro,
                    onRequestLocation = onRequestLocation,
                    onReload = { forceGps -> onReloadHome(forceGps) },
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                )
            }
            val showSports = Store.hasSportsInterest()
            val showFinance = Store.hasFinanceInterest()
            // v0.15 — Meu time (contagem regressiva / ao vivo) e "Harpia em 5 minutos"
            if (showSports) {
                item(key = "myteam_banner") {
                    MyTeamBanner(onOpenMyTeam = onOpenMyTeam, modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp))
                }
            }
            item(key = "daily_audio") {
                DailyAudioCard(onOpen = onOpenAudio, modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp))
            }
            if (showFinance && !d?.ticker.isNullOrEmpty()) {
                item(key = "ticker") { TickerStrip(d!!.ticker, Modifier.padding(start = 16.dp, top = 8.dp, bottom = 12.dp)) }
            }
            if (showSports && homeMatches.isNotEmpty()) {
                item(key = "home_matches") {
                    val todayOnly = remember(homeMatches) {
                        homeMatches.filter { m ->
                            m.state == "in" ||
                                m.statusText.startsWith("Hoje", ignoreCase = true) ||
                                (m.state == "post" && !m.statusText.startsWith("Ontem", ignoreCase = true) && !m.statusText.startsWith("Amanhã", ignoreCase = true))
                        }
                    }
                    val hasToday = todayOnly.isNotEmpty()
                    val displayMatches = if (hasToday) todayOnly else homeMatches
                    val (ordered, focusIdx) = remember(displayMatches, Store.selectedLeagues.value, Store.favoriteTeams.value) {
                        orderMatchesWithFocus(displayMatches, Store.selectedLeagues.value, Store.favoriteTeams.value)
                    }
                    val matchRowState = rememberLazyListState()
                    LaunchedEffect(ordered.size, focusIdx) {
                        if (focusIdx in ordered.indices) matchRowState.scrollToItem(focusIdx)
                    }
                    val liveMatchesHome = ordered.filter { it.state == "in" }
                    Column(Modifier.padding(top = 4.dp, bottom = 8.dp)) {
                        Row(
                            Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                if (hasToday) tr("matches_today") else tl("Próximos jogos"),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.weight(1f),
                            )
                            if (liveMatchesHome.isNotEmpty()) {
                                val liveSlug = liveMatchesHome.first().leagueSlug.ifBlank { "bra.1" }
                                Surface(
                                    onClick = { onOpenRoundPanel(liveSlug) },
                                    shape = RoundedCornerShape(50),
                                    color = Color(0x22E53935),
                                    border = androidx.compose.foundation.BorderStroke(1.dp, Color(0x88E53935)),
                                ) {
                                    Row(
                                        Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Box(Modifier.size(7.dp).background(Color(0xFFE53935), CircleShape))
                                        Spacer(Modifier.width(6.dp))
                                        Text(
                                            "Painel da Rodada ›",
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = MaterialTheme.colorScheme.onSurface,
                                        )
                                    }
                                }
                            }
                        }
                        LazyRow(
                            state = matchRowState,
                            contentPadding = PaddingValues(horizontal = 16.dp),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            items(ordered, key = { "hm_" + it.id }) { m ->
                                MatchCard(m, onOpenMatch)
                            }
                        }
                    }
                }
            }
            val favTeamsList = Store.favoriteTeams.value.toList()
            if (showSports && favTeamsList.isNotEmpty()) {
                item(key = "fav_team_news") {
                    TeamNewsHomeStrip(
                        teams = favTeamsList,
                        onOpen = onOpen,
                        onOpenMyTeam = onOpenMyTeam,
                    )
                }
            }
            if (Store.saved.any { !Store.isRead(it.link) }) {
                item(key = "saved_strip") { SavedHomeStrip(onOpenSaved = onOpenSaved, onOpen = onOpen) }
            }
            val recent = Store.continueReading.toList()
            if (recent.isNotEmpty()) {
                item(key = "continue_reading") {
                    Column(Modifier.padding(top = 4.dp, bottom = 6.dp)) {
                        Row(
                            Modifier.fillMaxWidth().padding(horizontal = 20.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(tr("continue_reading"), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                            TextButton(onClick = { Store.clearContinueReading() }) { Text(tl("Limpar")) }
                        }
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = 16.dp),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            items(recent, key = { "cr_" + it.link }) { art ->
                                Surface(
                                    onClick = { onOpen(art) },
                                    shape = RoundedCornerShape(18.dp),
                                    color = LocalNewsColors.current.card,
                                    modifier = Modifier.width(224.dp).height(94.dp),
                                ) {
                                    Column(Modifier.padding(14.dp)) {
                                        Text(art.brand.ifBlank { art.source }, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary, maxLines = 1)
                                        Spacer(Modifier.height(4.dp))
                                        Text(art.title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, maxLines = 2)
                                    }
                                }
                            }
                        }
                    }
                }
            }
            val filteredFeatured = d?.featured?.filter { Store.matchesUserInterests(it) }.orEmpty()
                .ifEmpty { d?.featured.orEmpty() }
            if (filteredFeatured.isNotEmpty()) {
                item(key = "featured") {
                    Column(Modifier.padding(top = 8.dp)) {
                        SectionTitle(tr("featured"))
                        FeaturedPager(filteredFeatured, onOpen)
                    }
                }
            }
            item(key = "stories") {
                StoriesShelf(onOpenStory = onOpenStory, modifier = Modifier.padding(top = 14.dp, bottom = 4.dp))
            }
            if (activeInterests.any { shelfArticles[it.id]?.isNotEmpty() == true }) {
                item(key = "shelves_header") {
                    Row(
                        Modifier.fillMaxWidth().padding(start = 20.dp, end = 16.dp, top = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(tr("your_sections"), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                        TextButton(onClick = { showInterestsPicker = true }) {
                            Text(tl("Alterar"), fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }
            activeInterests.forEach { opt ->
                val list = shelfArticles[opt.id].orEmpty()
                if (list.isNotEmpty()) {
                    item(key = "shelf_${opt.id}") {
                        Column(Modifier.padding(top = 6.dp, bottom = 6.dp)) {
                            SectionTitle("${opt.emoji} ${opt.label}")
                            LazyRow(
                                contentPadding = PaddingValues(horizontal = 16.dp),
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                items(list, key = { "sh_${opt.id}_${it.id}" }) { art ->
                                    ShelfNewsCard(art, onOpen)
                                }
                            }
                        }
                    }
                }
            }
            val filteredLatest = d?.latest?.filter { Store.matchesUserInterests(it) }.orEmpty()
                .ifEmpty { d?.latest.orEmpty() }
            if (filteredLatest.isNotEmpty()) {
                item(key = "latest-title") { SectionTitle(tr("latest"), Modifier.padding(top = 12.dp)) }
                items(filteredLatest, key = { "l" + it.id }) { a ->
                    ArticleCard(a, onOpen, Modifier.padding(horizontal = 16.dp, vertical = 6.dp))
                }
            }
            if (d == null && state.loading) {
                items(3) { idx ->
                    SkeletonCard(Modifier.padding(horizontal = 16.dp, vertical = 6.dp))
                }
            }
            if (state.error != null && (d == null || (d.featured.isEmpty() && d.latest.isEmpty()))) {
                item(key = "error") { MessageState("Não deu para carregar", state.error ?: "", onRetry = { onReloadHome(false) }) }
            } else if (d != null && !state.loading && d.featured.isEmpty() && d.latest.isEmpty()) {
                item(key = "empty") {
                    MessageState(tl("Ainda sem notícias"), tl("O servidor está buscando as primeiras notícias. Puxe para atualizar em instantes."), onRetry = { onReloadHome(false) })
                }
            }
        }
    }
    }
}

@Composable
private fun WeatherCard(
    w: Weather?,
    hasLocation: Boolean,
    expandSignal: Int = 0,
    isLoading: Boolean = false,
    isWeatherFromGps: Boolean = true,
    onOpenWeather: () -> Unit = {},
    onPro: () -> Unit = {},
    onRequestLocation: () -> Unit,
    onReload: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    var expanded by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(expandSignal) { if (expandSignal > 0) expanded = true }
    var forecastTab by rememberSaveable { mutableIntStateOf(0) } // 0=Por hora, 1=Por dia
    var showCityDialog by remember { mutableStateOf(false) }
    val manualCity = Store.manualCity.value

    if (showCityDialog) {
        val scope = rememberCoroutineScope()
        var query by remember { mutableStateOf("") }
        var results by remember { mutableStateOf<List<CityOption>>(emptyList()) }
        var searching by remember { mutableStateOf(false) }
        var limitMsg by remember { mutableStateOf("") }

        AlertDialog(
            onDismissRequest = { showCityDialog = false },
            title = { Text(tl("Cidade do Clima")) },
            text = {
                Column {
                    OutlinedTextField(
                        value = query,
                        onValueChange = {
                            query = it
                            if (it.trim().length >= 2) {
                                scope.launch {
                                    searching = true
                                    results = runCatching { Api.searchCities(it) }.getOrDefault(emptyList())
                                    searching = false
                                }
                            } else {
                                results = emptyList()
                            }
                        },
                        label = { Text(tl("Buscar cidade")) },
                        placeholder = { Text(tl("Ex: Nova Iguaçu, São Paulo...")) },
                        leadingIcon = { Icon(Icons.Outlined.Search, null) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Spacer(Modifier.height(8.dp))
                    if (limitMsg.isNotBlank()) {
                        Text(limitMsg, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                        TextButton(onClick = { showCityDialog = false; onPro() }) { Text("Conhecer Harpia Pro ★") }
                    }
                    if (Store.savedCities.isNotEmpty()) {
                        Text("Suas cidades (${Store.savedCities.size}/${Store.maxExtraCities()})", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Spacer(Modifier.height(4.dp))
                        Store.savedCities.toList().forEach { sc ->
                            Row(Modifier.fillMaxWidth().padding(vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                                TextButton(onClick = { Store.setManualCity(sc.name, sc.lat, sc.lon); showCityDialog = false; onReload(false) }, modifier = Modifier.weight(1f)) {
                                    Text(sc.name, maxLines = 1)
                                }
                                TextButton(onClick = { Store.removeSavedCity(sc.name); onReload(false) }) { Text("Remover", fontSize = 11.sp, color = MaterialTheme.colorScheme.error) }
                            }
                        }
                        Spacer(Modifier.height(6.dp))
                    }
                    if (searching) {
                        CircularProgressIndicator(Modifier.size(22.dp))
                    }
                    results.forEach { c ->
                        val label = listOf(c.name, c.state, c.country).filter { it.isNotBlank() }.joinToString(", ")
                        Surface(
                            onClick = {
                                val ok = Store.addSavedCity(com.harpia.noticias.data.SavedCity(c.name, c.state, c.lat, c.lon))
                                if (ok) {
                                    showCityDialog = false
                                    onReload(false)
                                } else {
                                    limitMsg = "Limite de ${Store.maxExtraCities()} cidade(s) no seu plano. Com o Harpia Pro você salva até ${Store.proConfig.value.proMaxCities} cidades!"
                                }
                            },
                            color = LocalNewsColors.current.card,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp),
                        ) {
                            Row(Modifier.padding(horizontal = 12.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Outlined.LocationOn, null, Modifier.size(18.dp), tint = MaterialTheme.colorScheme.primary)
                                Spacer(Modifier.width(8.dp))
                                Text(label, style = MaterialTheme.typography.bodyMedium)
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    Store.clearManualCity()
                    showCityDialog = false
                    if (!hasLocation) onRequestLocation() else onReload(true)
                }) { Text(tl("Usar GPS")) }
            },
            dismissButton = {
                TextButton(onClick = { showCityDialog = false }) { Text(tl("Fechar")) }
            },
        )
    }

    Surface(
        onClick = { if (w != null) onOpenWeather() else showCityDialog = true },
        shape = RoundedCornerShape(26.dp),
        color = LocalNewsColors.current.card,
        modifier = modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(horizontal = 20.dp, vertical = 16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                WeatherArt(w?.icon ?: "partly", w?.isDay ?: true)
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    if (w != null) {
                        Text("${w.temp}°C", style = MaterialTheme.typography.displaySmall.copy(fontWeight = FontWeight.Medium, fontSize = 40.sp))
                        Text("${w.description} · Sensação ${w.feels}°", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.85f))
                    } else {
                        Text("--°C", style = MaterialTheme.typography.displaySmall.copy(fontWeight = FontWeight.Medium, fontSize = 40.sp))
                        Text(tl("Toque para escolher cidade"), style = MaterialTheme.typography.titleMedium)
                    }
                    val exactGpsCity = w?.city?.takeIf { it.isNotBlank() && !it.contains("Região Metropolitana", true) } ?: Store.lastGpsCity.value.takeIf { it.isNotBlank() }
                    val displayLoc = when {
                        manualCity.isNotBlank() -> manualCity
                        isWeatherFromGps && !isLoading -> exactGpsCity?.let { "$it · GPS" } ?: ""
                        isLoading -> tl("Atualizando GPS...")
                        else -> ""
                    }
                    if (displayLoc.isNotBlank()) {
                        Text(displayLoc, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
                Column(horizontalAlignment = Alignment.End) {
                    if (w != null) {
                        Text("↑ ${w.max}°", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text("↓ ${w.min}°", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(onClick = { showCityDialog = true }, modifier = Modifier.size(32.dp)) {
                            Icon(
                                if (manualCity.isNotBlank()) Icons.Outlined.LocationOn else Icons.Outlined.MyLocation,
                                "Alterar cidade",
                                Modifier.size(18.dp),
                                tint = MaterialTheme.colorScheme.primary,
                            )
                        }
                        if (w != null) {
                            Icon(
                                if (expanded) Icons.Filled.KeyboardArrowUp else Icons.Filled.KeyboardArrowDown,
                                "Previsão detalhada",
                                Modifier.size(20.dp),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }

            Spacer(Modifier.height(10.dp))
            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                item(key = "city_gps") {
                    val isGps = manualCity.isBlank()
                    val freshGps = isGps && isWeatherFromGps && !isLoading
                    FilterChip(
                        selected = isGps,
                        onClick = {
                            Store.clearManualCity()
                            if (!hasLocation) onRequestLocation() else onReload(true)
                        },
                        label = {
                            val gpsCityClean = w?.city?.takeIf { it.isNotBlank() && !it.contains("Região Metropolitana", true) } ?: Store.lastGpsCity.value.takeIf { it.isNotBlank() }
                            val gpsLbl = gpsCityClean?.takeIf { freshGps }?.substringBefore(",") ?: "GPS"
                            Text("📍 $gpsLbl", fontSize = 11.sp)
                        },
                        shape = RoundedCornerShape(50),
                    )
                }
                items(Store.savedCities.toList(), key = { "sc_${it.name}_${it.state}" }) { sc ->
                    val active = manualCity.equals(sc.name, true)
                    FilterChip(
                        selected = active,
                        onClick = {
                            if (!active) {
                                Store.setManualCity(sc.name, sc.lat, sc.lon)
                                onReload(false)
                            }
                        },
                        label = { Text(sc.name, fontSize = 11.sp) },
                        shape = RoundedCornerShape(50),
                    )
                }
                item(key = "city_add") {
                    FilterChip(
                        selected = false,
                        onClick = { showCityDialog = true },
                        label = { Text("+ Cidade", fontSize = 11.sp) },
                        shape = RoundedCornerShape(50),
                    )
                }
            }

            w?.alert?.let { al ->
                val bg = when (al.level) {
                    "severe" -> Color(0x33E53935)
                    "heat" -> Color(0x33FB8C00)
                    else -> Color(0x33FBC02D)
                }
                val fg = when (al.level) {
                    "severe" -> Color(0xFFFF7A6E)
                    "heat" -> Color(0xFFFFB74D)
                    else -> Color(0xFFFFD54F)
                }
                Spacer(Modifier.height(10.dp))
                Surface(shape = RoundedCornerShape(14.dp), color = bg, modifier = Modifier.fillMaxWidth()) {
                    Row(Modifier.padding(horizontal = 12.dp, vertical = 9.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Filled.Warning, null, Modifier.size(18.dp), tint = fg)
                        Spacer(Modifier.width(8.dp))
                        Column {
                            Text(al.title, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold, color = fg)
                            Text(al.message, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.9f))
                        }
                    }
                }
            }

            AnimatedVisibility(visible = expanded && w != null) {
                Column(Modifier.padding(top = 12.dp)) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    Spacer(Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = forecastTab == 0,
                            onClick = { forecastTab = 0 },
                            label = { Text(tl("Por hora")) },
                            shape = RoundedCornerShape(50),
                        )
                        FilterChip(
                            selected = forecastTab == 1,
                            onClick = { forecastTab = 1 },
                            label = { Text(tl("Por dia (7d)")) },
                            shape = RoundedCornerShape(50),
                        )
                    }
                    Spacer(Modifier.height(8.dp))
                    if (forecastTab == 0) {
                        if (w?.hourly.isNullOrEmpty()) {
                            Text(tl("Previsão horária indisponível no momento."), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        } else {
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                items(w!!.hourly) { h ->
                                    Surface(
                                        shape = RoundedCornerShape(16.dp),
                                        color = MaterialTheme.colorScheme.surface,
                                    ) {
                                        Column(
                                            Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                            horizontalAlignment = Alignment.CenterHorizontally,
                                        ) {
                                            Text(h.time, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                            Spacer(Modifier.height(4.dp))
                                            Text("${h.temp}°", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                                            if (h.rain > 0) {
                                                Text("${h.rain}% chuva", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    } else {
                        if (w?.daily.isNullOrEmpty()) {
                            Text(tl("Previsão diária indisponível no momento."), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        } else {
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                w!!.daily.forEach { day ->
                                    val label = if (day.date.length >= 10) "${day.date.substring(8, 10)}/${day.date.substring(5, 7)}" else day.date
                                    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                                        Text(label, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium, modifier = Modifier.width(52.dp))
                                        Text(day.description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f))
                                        if (day.rain > 0) {
                                            Text("${day.rain}% ", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                                        }
                                        Text("${day.min}° / ${day.max}°", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                                    }
                                }
                            }
                        }
                    }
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

@Composable
private fun ShelfNewsCard(a: Article, onOpen: (Article) -> Unit) {
    val read = Store.isRead(a.link)
    Surface(
        onClick = { onOpen(a) },
        shape = RoundedCornerShape(20.dp),
        color = LocalNewsColors.current.card,
        modifier = Modifier.width(236.dp).height(210.dp),
    ) {
        Column(Modifier.fillMaxSize()) {
            Box(Modifier.fillMaxWidth().height(104.dp).background(MaterialTheme.colorScheme.surfaceVariant)) {
                if (a.image.isNotBlank()) {
                    AsyncImage(a.image, null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                }
            }
            Column(Modifier.fillMaxSize().padding(12.dp), verticalArrangement = Arrangement.SpaceBetween) {
                Text(
                    a.title,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = if (read) 0.62f else 1f),
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                )
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text(a.brand.ifBlank { a.source }, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary, modifier = Modifier.weight(1f), maxLines = 1)
                    Text(timeAgo(a.published), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}


@Composable
private fun TeamNewsHomeStrip(
    teams: List<String>,
    onOpen: (Article) -> Unit,
    onOpenMyTeam: () -> Unit,
) {
    var selectedTeam by remember(teams) { mutableStateOf(teams.firstOrNull().orEmpty()) }
    var articles by remember { mutableStateOf<List<Article>>(emptyList()) }
    var loading by remember { mutableStateOf(false) }

    LaunchedEffect(selectedTeam) {
        if (selectedTeam.isBlank()) return@LaunchedEffect
        loading = true
        articles = runCatching { Api.teamNews(selectedTeam) }.getOrDefault(emptyList()).take(10)
        loading = false
    }

    if (!loading && articles.isEmpty()) return

    Column(Modifier.padding(top = 4.dp, bottom = 8.dp)) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 20.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                "Notícias do $selectedTeam",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                modifier = Modifier.weight(1f),
            )
            TextButton(onClick = onOpenMyTeam) { Text(tl("Ver tudo")) }
        }
        if (teams.size > 1) {
            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.padding(bottom = 6.dp),
            ) {
                items(teams, key = { "tn_chip_$it" }) { tm ->
                    FilterChip(
                        selected = tm == selectedTeam,
                        onClick = { selectedTeam = tm },
                        label = { Text(tm, fontSize = 12.sp) },
                        shape = RoundedCornerShape(50),
                    )
                }
            }
        }
        if (loading && articles.isEmpty()) {
            Box(Modifier.fillMaxWidth().padding(vertical = 18.dp), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.dp)
            }
        } else {
            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                items(articles, key = { "tn_" + it.link }) { art ->
                    Surface(
                        onClick = { onOpen(art) },
                        shape = RoundedCornerShape(18.dp),
                        color = LocalNewsColors.current.card,
                        modifier = Modifier.width(236.dp).height(104.dp),
                    ) {
                        Column(Modifier.fillMaxSize().padding(14.dp), verticalArrangement = Arrangement.SpaceBetween) {
                            Text(
                                art.brand.ifBlank { art.source },
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                            )
                            Text(
                                art.title,
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 3,
                            )
                        }
                    }
                }
            }
        }
    }
}
