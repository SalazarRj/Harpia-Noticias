package com.harpia.noticias.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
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
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.StarOutline
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.harpia.noticias.data.Api
import com.harpia.noticias.data.Article
import com.harpia.noticias.data.Store
import com.harpia.noticias.data.TeamInfo
import com.harpia.noticias.data.SportMatch
import com.harpia.noticias.data.StandingsData
import com.harpia.noticias.data.TeamSearchResult
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.material.icons.outlined.Leaderboard
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun NewsScreen(
    title: String,
    state: NewsState,
    onOpen: (Article) -> Unit,
    onOpenMatch: (SportMatch) -> Unit = {},
    onOpenMyTeam: () -> Unit = {},
    onOpenBolao: () -> Unit = {},
    onOpenRoundPanel: (String) -> Unit = {},
    listState: LazyListState = rememberLazyListState(),
) {
    LaunchedEffect(state) { if (!state.loadedOnce) state.load() }
    var searching by rememberSaveable { mutableStateOf(state.query.isNotBlank()) }
    var draft by rememberSaveable { mutableStateOf(state.query) }
    var showTeamDialog by remember { mutableStateOf(false) }
    var showStandingsDialog by remember { mutableStateOf(false) }
    var showLeaguesDialog by remember { mutableStateOf(false) }
    var quickFilter by rememberSaveable { mutableStateOf("all") } // all | today | saved
    val haptic = LocalHapticFeedback.current
    val focus = LocalFocusManager.current
    // v0.47 — listState recebido do MainActivity preserva posição exata ao voltar da matéria
    val isSports = title == tr("tab_sports") || title == "Esportes"
    val favTeams = Store.favoriteTeams.value
    val badges = Store.teamBadges.value
    // v0.17 — jogos por data: Ontem / Hoje / Amanhã / calendário
    var dayOffset by rememberSaveable { mutableStateOf(0) }
    var customDate by rememberSaveable { mutableStateOf("") }
    var showDatePicker by remember { mutableStateOf(false) }
    val selectedKey = when {
        customDate.isNotBlank() -> customDate
        dayOffset == 0 -> ""
        else -> com.harpia.noticias.data.MatchTime.dateKey(dayOffset)
    }
    val liveMatches = rememberLiveMatches(enabled = isSports)
    var dayMatches by remember { mutableStateOf<List<SportMatch>>(emptyList()) }
    var dayLoading by remember { mutableStateOf(false) }
    LaunchedEffect(selectedKey) {
        if (selectedKey.isNotBlank()) {
            dayLoading = true
            dayMatches = runCatching { Api.sportsFeed(date = selectedKey).items }.getOrDefault(emptyList())
            dayLoading = false
        }
    }
    val matches = if (selectedKey.isBlank()) liveMatches else dayMatches

    if (showDatePicker) {
        val dpState = androidx.compose.material3.rememberDatePickerState(initialSelectedDateMillis = System.currentTimeMillis())
        androidx.compose.material3.DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(onClick = {
                    dpState.selectedDateMillis?.let { ms ->
                        val key = com.harpia.noticias.data.MatchTime.dateKeyUtc(ms)
                        customDate = if (key == com.harpia.noticias.data.MatchTime.dateKey(0)) "" else key
                        dayOffset = 0
                    }
                    showDatePicker = false
                }) { Text(tl("Ver jogos")) }
            },
            dismissButton = { TextButton(onClick = { showDatePicker = false }) { Text(tl("Cancelar")) } },
        ) {
            androidx.compose.material3.DatePicker(state = dpState)
        }
    }

    if (isSports && badges.isEmpty()) {
        LaunchedEffect(Unit) {
            val fetched = runCatching { Api.teamBadges() }.getOrDefault(emptyMap())
            if (fetched.isNotEmpty()) Store.saveTeamBadges(fetched)
        }
    }

    if (showLeaguesDialog) {
        val selLeagues = Store.selectedLeagues.value
        AlertDialog(
            onDismissRequest = { showLeaguesDialog = false },
            title = { Text(tl("Campeonatos exibidos")) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        tl("Escolha quais campeonatos aparecem nos cards de jogos na Home e em Esportes:"),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Store.ALL_LEAGUES.forEach { (slug, label) ->
                        val active = slug in selLeagues
                        FilterChip(
                            selected = active,
                            onClick = { Store.toggleLeague(slug) },
                            label = { Text(tl(label)) },
                            shape = RoundedCornerShape(50),
                        )
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showLeaguesDialog = false }) { Text(tl("Pronto")) } },
        )
    }

    if (showStandingsDialog) {
        androidx.compose.ui.window.Dialog(
            onDismissRequest = { showStandingsDialog = false },
            properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false),
        ) {
            StandingsScreen(onBack = { showStandingsDialog = false })
        }
    }

    if (showTeamDialog) {
        val scope = rememberCoroutineScope()
        var teamQuery by remember { mutableStateOf("") }
        var selectedLeague by remember { mutableStateOf("Todos") }
        var remoteTeams by remember { mutableStateOf<List<TeamSearchResult>>(emptyList()) }
        var searchingRemote by remember { mutableStateOf(false) }

        val filteredCatalog = Store.TEAM_CATALOG.filter { t ->
            (selectedLeague == "Todos" || t.league == selectedLeague) &&
                (teamQuery.isBlank() || t.name.contains(teamQuery, ignoreCase = true) || t.abbr.contains(teamQuery, ignoreCase = true))
        }

        AlertDialog(
            onDismissRequest = { showTeamDialog = false },
            title = { Text(tl("Seguir times (Multipipe)")) },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    OutlinedTextField(
                        value = teamQuery,
                        onValueChange = {
                            teamQuery = it
                            if (it.trim().length >= 3) {
                                scope.launch {
                                    searchingRemote = true
                                    remoteTeams = runCatching { Api.searchTeams(it) }.getOrDefault(emptyList())
                                    searchingRemote = false
                                }
                            } else {
                                remoteTeams = emptyList()
                            }
                        },
                        label = { Text(tl("Buscar qualquer clube")) },
                        placeholder = { Text(tl("Ex: Flamengo, Real Madrid...")) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Spacer(Modifier.height(10.dp))
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(Store.TEAM_LEAGUES) { league ->
                            FilterChip(
                                selected = selectedLeague == league,
                                onClick = { selectedLeague = league },
                                label = { Text(league) },
                                shape = RoundedCornerShape(50),
                            )
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    if (searchingRemote) {
                        CircularProgressIndicator(Modifier.size(20.dp))
                    }
                    if (remoteTeams.isNotEmpty()) {
                        remoteTeams.forEach { rt ->
                            val sel = rt.name in favTeams
                            Surface(
                                onClick = {
                                    if (rt.badge.isNotBlank()) Store.saveTeamBadges(mapOf(rt.name to rt.badge))
                                    Store.toggleFavoriteTeam(rt.name)
                                },
                                color = if (sel) MaterialTheme.colorScheme.secondaryContainer else LocalNewsColors.current.card,
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp),
                            ) {
                                Row(Modifier.padding(horizontal = 12.dp, vertical = 9.dp), verticalAlignment = Alignment.CenterVertically) {
                                    TeamCrest(rt.name.take(3).uppercase(), 0xFF3F5878, 0xFFFFFFFF, rt.badge)
                                    Spacer(Modifier.width(10.dp))
                                    Column(Modifier.weight(1f)) {
                                        Text(rt.name, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                                        Text(rt.league, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                    if (sel) Icon(Icons.Filled.Star, null, Modifier.size(18.dp), tint = MaterialTheme.colorScheme.primary)
                                }
                            }
                        }
                    }
                    filteredCatalog.forEach { team ->
                        val sel = team.name in favTeams
                        val badgeUrl = Store.badgeFor(team)
                        Surface(
                            onClick = { haptic.performHapticFeedback(HapticFeedbackType.LongPress); Store.toggleFavoriteTeam(team.name) },
                            color = if (sel) MaterialTheme.colorScheme.secondaryContainer else LocalNewsColors.current.card,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp),
                        ) {
                            Row(Modifier.padding(horizontal = 12.dp, vertical = 9.dp), verticalAlignment = Alignment.CenterVertically) {
                                TeamCrest(team.abbr, team.primaryHex, team.secondaryHex, badgeUrl)
                                Spacer(Modifier.width(10.dp))
                                Column(Modifier.weight(1f)) {
                                    Text(team.name, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                                    Text(team.league, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                if (sel) Icon(Icons.Filled.Star, null, Modifier.size(18.dp), tint = MaterialTheme.colorScheme.primary)
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showTeamDialog = false }) { Text("Pronto (${favTeams.size})") }
            },
            dismissButton = {
                if (favTeams.isNotEmpty()) {
                    TextButton(onClick = {
                        Store.clearFavoriteTeams()
                        showTeamDialog = false
                        state.search("")
                    }) { Text(tl("Limpar")) }
                } else {
                    TextButton(onClick = { showTeamDialog = false }) { Text(tl("Fechar")) }
                }
            },
        )
    }

    val nearEnd by remember {
        derivedStateOf {
            val info = listState.layoutInfo
            val last = info.visibleItemsInfo.lastOrNull()?.index ?: 0
            info.totalItemsCount > 0 && last >= info.totalItemsCount - 4
        }
    }
    LaunchedEffect(nearEnd, state.items.size, state.loading) { if (nearEnd) state.loadMore() }

    Column(Modifier.fillMaxSize()) {
        if (searching) {
            val fr = remember { FocusRequester() }
            LaunchedEffect(Unit) { runCatching { fr.requestFocus() } }
            OutlinedTextField(
                value = draft,
                onValueChange = { draft = it },
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp).focusRequester(fr),
                placeholder = { Text(tr("search_news")) },
                leadingIcon = { Icon(Icons.Outlined.Search, null) },
                trailingIcon = {
                    IconButton(onClick = {
                        searching = false
                        draft = ""
                        focus.clearFocus()
                        if (state.query.isNotBlank()) state.search("")
                    }) { Icon(Icons.Outlined.Close, "Fechar busca") }
                },
                singleLine = true,
                shape = RoundedCornerShape(28.dp),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = {
                    focus.clearFocus()
                    state.search(draft)
                }),
                colors = OutlinedTextFieldDefaults.colors(
                    unfocusedContainerColor = LocalNewsColors.current.card,
                    focusedContainerColor = LocalNewsColors.current.card,
                ),
            )
        } else {
            ScreenHeader(title) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    if (isSports) {
                        FilterChip(
                            selected = favTeams.isNotEmpty(),
                            onClick = { showTeamDialog = true },
                            label = { Text(if (favTeams.isEmpty()) tl("Meus Times") else "Times (${favTeams.size})") },
                            leadingIcon = {
                                Icon(if (favTeams.isNotEmpty()) Icons.Filled.Star else Icons.Outlined.StarOutline, null, Modifier.size(18.dp))
                            },
                            shape = RoundedCornerShape(50),
                        )
                    }
                    RoundIconButton(Icons.Outlined.Search, "Buscar") { searching = true }
                }
            }
        }

        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.padding(bottom = 8.dp),
        ) {
            if (isSports && favTeams.isNotEmpty()) {
                items(favTeams.toList(), key = { "team_$it" }) { tName ->
                    val active = state.query.equals(tName, ignoreCase = true)
                    FilterChip(
                        selected = active,
                        onClick = { if (active) state.search("") else state.search(tName) },
                        label = { Text("★ $tName", style = MaterialTheme.typography.titleSmall) },
                        shape = RoundedCornerShape(50),
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = MaterialTheme.colorScheme.primary,
                            selectedLabelColor = MaterialTheme.colorScheme.onPrimary,
                        ),
                    )
                }
            }
            item(key = "quick_today") {
                val sel = quickFilter == "today"
                FilterChip(
                    selected = sel,
                    onClick = { quickFilter = if (sel) "all" else "today" },
                    label = { Text(tr("today"), style = MaterialTheme.typography.titleSmall) },
                    shape = RoundedCornerShape(50),
                )
            }
            item(key = "quick_saved") {
                val sel = quickFilter == "saved"
                FilterChip(
                    selected = sel,
                    onClick = { quickFilter = if (sel) "all" else "saved" },
                    label = { Text(tr("saved"), style = MaterialTheme.typography.titleSmall) },
                    shape = RoundedCornerShape(50),
                )
            }
            item(key = "hide_read_chip") {
                val hide = Store.hideRead.value
                FilterChip(
                    selected = hide,
                    onClick = { Store.setHideRead(!hide) },
                    label = { Text(if (hide) tr("hiding_read") else tr("hide_read"), style = MaterialTheme.typography.titleSmall) },
                    shape = RoundedCornerShape(50),
                )
            }
            items(state.chips, key = { it.label }) { c ->
                val isSelected = state.selected == c && !(isSports && favTeams.any { it.equals(state.query, ignoreCase = true) })
                FilterChip(
                    selected = isSelected,
                    onClick = {
                        if (favTeams.any { it.equals(state.query, ignoreCase = true) }) state.query = ""
                        state.select(c)
                    },
                    label = { Text(tl(c.label), style = MaterialTheme.typography.titleSmall) },
                    shape = RoundedCornerShape(50),
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = MaterialTheme.colorScheme.primary,
                        selectedLabelColor = MaterialTheme.colorScheme.onPrimary,
                    ),
                )
            }
        }

        PullToRefreshBox(
            isRefreshing = state.loading && state.items.isNotEmpty(),
            onRefresh = { state.load() },
            modifier = Modifier.fillMaxSize(),
        ) {
            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                if (isSports && state.query.isBlank() && (matches.isNotEmpty() || selectedKey.isNotBlank())) {
                    item(key = "matches_strip") {
                        val (ordered, focusIdx) = remember(matches, Store.selectedLeagues.value, favTeams) {
                            orderMatchesWithFocus(matches, Store.selectedLeagues.value, favTeams)
                        }
                        val rowState = rememberLazyListState()
                        LaunchedEffect(ordered.size, focusIdx) {
                            if (focusIdx in ordered.indices) rowState.scrollToItem(focusIdx)
                        }
                        Column(Modifier.padding(bottom = 4.dp)) {
                            Row(
                                Modifier.fillMaxWidth().padding(bottom = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Text(
                                    tr("schedule_scores"),
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.weight(1f),
                                )
                                FilterChip(
                                    selected = false,
                                    onClick = { showLeaguesDialog = true },
                                    label = { Text(tr("leagues"), fontSize = 12.sp) },
                                    shape = RoundedCornerShape(50),
                                )
                                FilterChip(
                                    selected = false,
                                    onClick = { showStandingsDialog = true },
                                    label = { Text(tr("standings"), fontSize = 12.sp) },
                                    leadingIcon = { Icon(Icons.Outlined.Leaderboard, null, Modifier.size(16.dp)) },
                                    shape = RoundedCornerShape(50),
                                )
                            }
                            // Seletor de dia
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.padding(bottom = 8.dp)) {
                                item {
                                    FilterChip(selected = customDate.isBlank() && dayOffset == -1, onClick = { customDate = ""; dayOffset = -1 }, label = { Text(tl("Ontem"), fontSize = 12.sp) }, shape = RoundedCornerShape(50))
                                }
                                item {
                                    FilterChip(selected = customDate.isBlank() && dayOffset == 0, onClick = { customDate = ""; dayOffset = 0 }, label = { Text(tl("Hoje"), fontSize = 12.sp) }, shape = RoundedCornerShape(50))
                                }
                                item {
                                    FilterChip(selected = customDate.isBlank() && dayOffset == 1, onClick = { customDate = ""; dayOffset = 1 }, label = { Text(tl("Amanhã"), fontSize = 12.sp) }, shape = RoundedCornerShape(50))
                                }
                                item {
                                    FilterChip(
                                        selected = customDate.isNotBlank(),
                                        onClick = { showDatePicker = true },
                                        label = { Text("📅 " + if (customDate.isNotBlank()) com.harpia.noticias.data.MatchTime.shortLabel(customDate) else tl("Outro dia"), fontSize = 12.sp) },
                                        shape = RoundedCornerShape(50),
                                    )
                                }
                            }
                            when {
                                selectedKey.isNotBlank() && dayLoading -> Box(Modifier.fillMaxWidth().padding(20.dp), contentAlignment = Alignment.Center) {
                                    CircularProgressIndicator(Modifier.size(24.dp))
                                }
                                ordered.isEmpty() -> Text(
                                    tl("Nenhum jogo dos campeonatos escolhidos neste dia."),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(vertical = 12.dp),
                                )
                                else -> LazyRow(state = rowState, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                    items(ordered, key = { it.id }) { m -> MatchCard(m, onOpenMatch) }
                                }
                            }
                        }
                    }
                }
                if (isSports && state.query.isBlank()) {
                    val liveCount = matches.count { it.state == "in" }
                    if (liveCount > 0) {
                        val firstLiveSlug = matches.firstOrNull { it.state == "in" && it.leagueSlug.isNotBlank() }?.leagueSlug ?: "bra.1"
                        item(key = "round_panel_banner") {
                            Surface(
                                onClick = { onOpenRoundPanel(firstLiveSlug) },
                                shape = RoundedCornerShape(18.dp),
                                color = Color(0x1FE53935),
                                border = androidx.compose.foundation.BorderStroke(1.dp, Color(0x77E53935)),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Row(Modifier.padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Box(Modifier.size(9.dp).background(Color(0xFFE53935), CircleShape))
                                    Spacer(Modifier.width(10.dp))
                                    Column(Modifier.weight(1f)) {
                                        Text(
                                            "Painel da Rodada · $liveCount ${if (liveCount == 1) "jogo ao vivo" else "jogos ao vivo"}",
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.Bold,
                                        )
                                        Text(
                                            "Placares + elevador da tabela em tempo real",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                    Text("›", style = MaterialTheme.typography.titleLarge, color = Color(0xFFE53935))
                                }
                            }
                        }
                    }
                    item(key = "myteam_banner") {
                        MyTeamBanner(onOpenMyTeam = onOpenMyTeam)
                    }
                    item(key = "bolao_entry") {
                        BolaoEntryCard(onOpen = onOpenBolao)
                    }
                    item(key = "tables_entry") {
                        Surface(
                            onClick = { showStandingsDialog = true },
                            shape = RoundedCornerShape(18.dp),
                            color = LocalNewsColors.current.card,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Row(Modifier.padding(horizontal = 16.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Outlined.Leaderboard, null, tint = MaterialTheme.colorScheme.primary)
                                Spacer(Modifier.width(12.dp))
                                Column(Modifier.weight(1f)) {
                                    Text(tl("Tabelas do futebol"), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                                    Text(
                                        tl("Escolha o país e o campeonato: classificação, zonas e regras"),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                Text("›", style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
                if (state.query.isNotBlank()) {
                    item(key = "q") {
                        Text(
                            "Resultados para “${state.query}”",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                val dayAgo = System.currentTimeMillis() - 24 * 3600_000L
                val baseList = when (quickFilter) {
                    "saved" -> Store.saved.toList()
                    "today" -> state.items.filter { it.published >= dayAgo }
                    else -> state.items
                }
                val visibleItems = if (Store.hideRead.value && quickFilter != "saved") baseList.filterNot { Store.isRead(it.link) } else baseList
                items(visibleItems, key = { it.id }) { a -> ArticleCard(a, onOpen) }
                if (state.loading && state.items.isEmpty()) {
                    items(4) { SkeletonCard() }
                } else if (state.loadingMore) {
                    item(key = "loading") {
                        Box(Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) {
                            CircularProgressIndicator(Modifier.size(32.dp))
                        }
                    }
                }
                if (!state.loading && state.items.isEmpty()) {
                    item(key = "empty") {
                        if (state.error != null) {
                            MessageState("Não deu para carregar", state.error ?: "", onRetry = { state.load() })
                        } else {
                            MessageState("Nada por aqui", if (state.query.isNotBlank()) "Nenhuma notícia com esse termo." else "Ainda não há notícias nesta categoria.")
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TeamCrest(abbr: String, primaryHex: Long, secondaryHex: Long, badgeUrl: String?) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .size(34.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(Color(primaryHex))
            .border(1.dp, Color(secondaryHex).copy(alpha = 0.7f), RoundedCornerShape(8.dp)),
    ) {
        Text(abbr, color = Color(secondaryHex), fontSize = 10.sp, fontWeight = FontWeight.Bold)
        if (!badgeUrl.isNullOrBlank()) {
            AsyncImage(
                model = badgeUrl,
                contentDescription = abbr,
                contentScale = ContentScale.Fit,
                modifier = Modifier.fillMaxSize().background(Color.Transparent).padding(2.dp),
            )
        }
    }
}

fun orderMatchesWithFocus(
    matches: List<SportMatch>,
    selectedLeagues: Set<String>,
    favTeams: Set<String>,
): Pair<List<SportMatch>, Int> {
    val filtered = matches.filter { it.leagueSlug.isBlank() || it.leagueSlug in selectedLeagues }
        .ifEmpty { matches }
    fun priority(m: SportMatch): Int {
        val isFav = favTeams.any { t -> m.home.contains(t, true) || m.away.contains(t, true) }
        val isBr = m.leagueSlug.startsWith("bra.") || m.leagueSlug == "conmebol.libertadores"
        return (if (isFav) 0 else 2) + (if (isBr) 0 else 1)
    }
    val finished = filtered.filter { it.state == "post" }.sortedBy { priority(it) }
    val live = filtered.filter { it.state == "in" }.sortedBy { priority(it) }
    val upcoming = filtered.filter { it.state != "post" && it.state != "in" }.sortedBy { priority(it) }
    val ordered = finished + live + upcoming
    // Foco inicial sempre no 1º jogo AO VIVO (ou 1º próximo se não houver ao vivo); encerrados ficam à esquerda!
    val focusIdx = when {
        live.isNotEmpty() -> finished.size
        upcoming.isNotEmpty() -> finished.size
        else -> 0
    }
    return ordered to focusIdx
}

@Composable
fun MatchCard(m: SportMatch, onClick: (SportMatch) -> Unit = {}) {
    val live = m.state == "in"
    val headerLabel = if (m.stage.isNotBlank()) "${m.league} · ${m.stage}" else m.league
    Surface(
        onClick = { onClick(m) },
        shape = RoundedCornerShape(18.dp),
        color = LocalNewsColors.current.card,
        modifier = Modifier.width(236.dp).height(118.dp),
    ) {
        Column(Modifier.fillMaxSize().padding(12.dp), verticalArrangement = Arrangement.SpaceBetween) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    headerLabel,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    modifier = Modifier.weight(1f),
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    if (live) tl("AO VIVO") + " · " + localizeStatus(m.statusText) else localizeStatus(m.statusText),
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = if (live) FontWeight.Bold else FontWeight.Medium,
                    color = if (live) Color(0xFFE53935) else MaterialTheme.colorScheme.primary,
                    maxLines = 1,
                )
            }
            MatchTeamRow(m.home, m.homeLogo, if (m.state == "pre") "" else m.homeScore, m.homeRank, m.homeDelta)
            MatchTeamRow(m.away, m.awayLogo, if (m.state == "pre") "" else m.awayScore, m.awayRank, m.awayDelta)
            if (m.broadcast.isNotBlank()) {
                Text(
                    "TV: ${m.broadcast}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                )
            }
        }
    }
}

@Composable
private fun MatchTeamRow(name: String, logo: String, score: String, rank: Int = 0, delta: Int = 0) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        if (logo.isNotBlank()) {
            AsyncImage(
                model = logo,
                contentDescription = name,
                contentScale = ContentScale.Fit,
                modifier = Modifier.size(20.dp),
            )
            Spacer(Modifier.width(6.dp))
        }
        if (rank > 0) {
            Text(
                "${rank}º",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontWeight = FontWeight.SemiBold,
            )
            if (delta != 0) {
                Spacer(Modifier.width(2.dp))
                Text(
                    if (delta > 0) "▲" else "▼",
                    fontSize = 8.sp,
                    color = if (delta > 0) Color(0xFF22C55E) else Color(0xFFEF4444),
                    fontWeight = FontWeight.Bold,
                )
            }
            Spacer(Modifier.width(5.dp))
        }
        Text(name, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f), maxLines = 1)
        if (score.isNotBlank()) {
            Text(score, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
        }
    }
}
