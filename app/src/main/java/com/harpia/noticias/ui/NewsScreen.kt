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
import androidx.compose.foundation.layout.size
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
        AlertDialog(
            onDismissRequest = { showTeamDialog = false },
            title = { Text("Seguir time favorito") },
            text = {
                Column {
                    OutlinedTextField(
                        value = customTeam,
                        onValueChange = { customTeam = it },
                        label = { Text("Nome do time") },
                        placeholder = { Text("Ex: Flamengo, Palmeiras...") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Spacer(Modifier.height(10.dp))
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Store.POPULAR_TEAMS.forEach { team ->
                            FilterChip(
                                selected = customTeam.equals(team, ignoreCase = true),
                                onClick = { customTeam = team },
                                label = { Text(team) },
                                shape = RoundedCornerShape(50),
                            )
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
