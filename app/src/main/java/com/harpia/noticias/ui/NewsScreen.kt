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
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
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
import com.harpia.noticias.data.TeamSearchResult
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun NewsScreen(title: String, state: NewsState, onOpen: (Article) -> Unit) {
    LaunchedEffect(state) { if (!state.loadedOnce) state.load() }
    var searching by rememberSaveable { mutableStateOf(state.query.isNotBlank()) }
    var draft by rememberSaveable { mutableStateOf(state.query) }
    var showTeamDialog by remember { mutableStateOf(false) }
    val focus = LocalFocusManager.current
    val listState = rememberLazyListState()
    val isSports = title == "Esportes"
    val favTeams = Store.favoriteTeams.value
    val badges = Store.teamBadges.value
    var matches by remember { mutableStateOf<List<SportMatch>>(emptyList()) }

    if (isSports) {
        LaunchedEffect(Unit) {
            matches = runCatching { Api.sportsMatches() }.getOrDefault(emptyList())
        }
    }

    if (isSports && badges.isEmpty()) {
        LaunchedEffect(Unit) {
            val fetched = runCatching { Api.teamBadges() }.getOrDefault(emptyMap())
            if (fetched.isNotEmpty()) Store.saveTeamBadges(fetched)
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
            title = { Text("Seguir times (Multipipe)") },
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
                        label = { Text("Buscar qualquer clube") },
                        placeholder = { Text("Ex: Flamengo, Real Madrid...") },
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
                            onClick = { Store.toggleFavoriteTeam(team.name) },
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
                    }) { Text("Limpar") }
                } else {
                    TextButton(onClick = { showTeamDialog = false }) { Text("Fechar") }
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
                placeholder = { Text("Buscar notícias") },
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
                            label = { Text(if (favTeams.isEmpty()) "Meus Times" else "Times (${favTeams.size})") },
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
            item(key = "hide_read_chip") {
                val hide = Store.hideRead.value
                FilterChip(
                    selected = hide,
                    onClick = { Store.setHideRead(!hide) },
                    label = { Text(if (hide) "Ocultando lidas" else "Ocultar lidas", style = MaterialTheme.typography.titleSmall) },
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
                    label = { Text(c.label, style = MaterialTheme.typography.titleSmall) },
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
                if (isSports && matches.isNotEmpty() && state.query.isBlank()) {
                    item(key = "matches_strip") {
                        Column(Modifier.padding(bottom = 4.dp)) {
                            Text(
                                "Agenda e placares",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.padding(bottom = 8.dp),
                            )
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                items(matches, key = { it.id }) { m -> MatchCard(m) }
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
                val visibleItems = if (Store.hideRead.value) state.items.filterNot { Store.isRead(it.link) } else state.items
                items(visibleItems, key = { it.id }) { a -> ArticleCard(a, onOpen) }
                if (state.loadingMore || (state.loading && state.items.isEmpty())) {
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

@Composable
fun MatchCard(m: SportMatch) {
    val live = m.state == "in"
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = LocalNewsColors.current.card,
        modifier = Modifier.width(210.dp),
    ) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    m.league,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    if (live) "AO VIVO · ${m.statusText}" else m.statusText,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = if (live) FontWeight.Bold else FontWeight.Medium,
                    color = if (live) Color(0xFFE53935) else MaterialTheme.colorScheme.primary,
                )
            }
            MatchTeamRow(m.home, m.homeLogo, if (m.state == "pre") "" else m.homeScore)
            MatchTeamRow(m.away, m.awayLogo, if (m.state == "pre") "" else m.awayScore)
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
private fun MatchTeamRow(name: String, logo: String, score: String) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        if (logo.isNotBlank()) {
            AsyncImage(
                model = logo,
                contentDescription = name,
                contentScale = ContentScale.Fit,
                modifier = Modifier.size(20.dp),
            )
            Spacer(Modifier.width(8.dp))
        }
        Text(name, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f), maxLines = 1)
        if (score.isNotBlank()) {
            Text(score, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
        }
    }
}
