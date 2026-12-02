package com.harpia.noticias.ui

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
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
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
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import com.harpia.noticias.data.Article
import com.harpia.noticias.data.Store
import com.harpia.noticias.data.TeamInfo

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
    val favTeam = Store.favoriteTeam.value

    if (showTeamDialog) {
        var customTeam by remember { mutableStateOf(favTeam) }
        var selectedLeague by remember { mutableStateOf("Todos") }
        val filteredTeams = Store.TEAM_CATALOG.filter { t ->
            (selectedLeague == "Todos" || t.league == selectedLeague) &&
                (customTeam.isBlank() || t.name.contains(customTeam, ignoreCase = true) || t.abbr.contains(customTeam, ignoreCase = true))
        }
        AlertDialog(
            onDismissRequest = { showTeamDialog = false },
            title = { Text("Seguir time favorito") },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    OutlinedTextField(
                        value = customTeam,
                        onValueChange = { customTeam = it },
                        label = { Text("Buscar ou digitar time") },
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
                    filteredTeams.forEach { team ->
                        val sel = customTeam.equals(team.name, ignoreCase = true)
                        androidx.compose.material3.Surface(
                            onClick = { customTeam = team.name },
                            color = if (sel) MaterialTheme.colorScheme.secondaryContainer else LocalNewsColors.current.card,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp),
                        ) {
                            Row(Modifier.padding(horizontal = 12.dp, vertical = 9.dp), verticalAlignment = Alignment.CenterVertically) {
                                TeamCrest(team)
                                Spacer(Modifier.width(10.dp))
                                Column(Modifier.weight(1f)) {
                                    Text(team.name, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                                    Text(team.league, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                if (sel) {
                                    Icon(Icons.Filled.Star, null, Modifier.size(18.dp), tint = MaterialTheme.colorScheme.primary)
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    Store.setFavoriteTeam(customTeam)
                    showTeamDialog = false
                    if (customTeam.isNotBlank()) state.search(customTeam.trim())
                }) { Text("Seguir") }
            },
            dismissButton = {
                if (favTeam.isNotBlank()) {
                    TextButton(onClick = {
                        Store.setFavoriteTeam("")
                        showTeamDialog = false
                        if (state.query.equals(favTeam, ignoreCase = true)) state.search("")
                    }) { Text("Limpar") }
                } else {
                    TextButton(onClick = { showTeamDialog = false }) { Text("Cancelar") }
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
                            selected = favTeam.isNotBlank(),
                            onClick = { showTeamDialog = true },
                            label = { Text(if (favTeam.isNotBlank()) favTeam else "Meu Time") },
                            leadingIcon = {
                                Icon(if (favTeam.isNotBlank()) Icons.Filled.Star else Icons.Outlined.StarOutline, null, Modifier.size(18.dp))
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
            if (isSports && favTeam.isNotBlank()) {
                item(key = "fav_team_chip") {
                    val active = state.query.equals(favTeam, ignoreCase = true)
                    FilterChip(
                        selected = active,
                        onClick = {
                            if (active) state.search("") else state.search(favTeam)
                        },
                        label = { Text("★ $favTeam", style = MaterialTheme.typography.titleSmall) },
                        shape = RoundedCornerShape(50),
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = MaterialTheme.colorScheme.primary,
                            selectedLabelColor = MaterialTheme.colorScheme.onPrimary,
                        ),
                    )
                }
            }
            items(state.chips, key = { it.label }) { c ->
                val isSelected = state.selected == c && !(isSports && favTeam.isNotBlank() && state.query.equals(favTeam, ignoreCase = true))
                FilterChip(
                    selected = isSelected,
                    onClick = {
                        if (state.query.isNotBlank() && state.query.equals(favTeam, ignoreCase = true)) {
                            state.query = ""
                        }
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
                if (state.query.isNotBlank()) {
                    item(key = "q") {
                        Text(
                            "Resultados para “${state.query}”",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                items(state.items, key = { it.id }) { a -> ArticleCard(a, onOpen) }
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
private fun TeamCrest(team: TeamInfo) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .size(32.dp)
            .clip(RoundedCornerShape(topStart = 8.dp, topEnd = 8.dp, bottomStart = 14.dp, bottomEnd = 14.dp))
            .background(Color(team.primaryHex))
            .border(1.5.dp, Color(team.secondaryHex), RoundedCornerShape(topStart = 8.dp, topEnd = 8.dp, bottomStart = 14.dp, bottomEnd = 14.dp)),
    ) {
        Text(
            team.abbr,
            color = Color(team.secondaryHex),
            fontSize = 10.sp,
            fontWeight = FontWeight.Bold,
        )
    }
}
