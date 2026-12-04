package com.harpia.noticias.admin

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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.outlined.FilterList
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch

@Composable
fun SourcesScreen(snack: (String) -> Unit) {
    val scope = rememberCoroutineScope()
    var sources by remember { mutableStateOf<List<Source>>(emptyList()) }
    var loading by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var query by remember { mutableStateOf("") }
    var filter by remember { mutableStateOf<String?>(null) }
    var langFilter by remember { mutableStateOf("all") }
    var statusFilter by remember { mutableStateOf("all") } // all | active | catalog
    var filterOpen by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf<Source?>(null) }
    var creating by remember { mutableStateOf(false) }

    fun load() = scope.launch {
        loading = true
        try {
            sources = AdminApi.sources(); error = null
        } catch (e: Exception) {
            error = e.message
        } finally {
            loading = false
        }
    }
    LaunchedEffect(Unit) { load() }

    val shown = sources.filter {
        (filter == null || it.category == filter) &&
            (langFilter == "all" || it.lang.equals(langFilter, true)) &&
            (statusFilter == "all" || (statusFilter == "active" && it.enabled) || (statusFilter == "catalog" && !it.enabled)) &&
            (query.isBlank() || it.name.contains(query, true) || it.url.contains(query, true) || it.category.contains(query, true))
    }

    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize()) {
            Row(Modifier.padding(horizontal = 16.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                TextField(
                    value = query,
                    onValueChange = { query = it },
                    placeholder = { Text("Buscar", fontSize = 18.sp) },
                    leadingIcon = { Icon(Icons.Outlined.Search, null) },
                    singleLine = true,
                    shape = RoundedCornerShape(50),
                    colors = TextFieldDefaults.colors(
                        focusedContainerColor = AdminColors.panel,
                        unfocusedContainerColor = AdminColors.panel,
                        focusedIndicatorColor = Color.Transparent,
                        unfocusedIndicatorColor = Color.Transparent,
                    ),
                    modifier = Modifier.weight(1f),
                )
                Box {
                    IconButton(onClick = { filterOpen = true }) {
                        Icon(Icons.Outlined.FilterList, "Filtrar", tint = if (filter != null) AdminColors.teal else MaterialTheme.colorScheme.onSurface)
                    }
                    DropdownMenu(expanded = filterOpen, onDismissRequest = { filterOpen = false }) {
                        DropdownMenuItem(text = { Text("Todas as categorias") }, onClick = { filter = null; filterOpen = false })
                        AdminApi.CATEGORIES.forEach { c ->
                            DropdownMenuItem(text = { Text(c) }, onClick = { filter = c; filterOpen = false })
                        }
                    }
                }
            }
            Row(
                Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 2.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                listOf("all" to "Todos", "pt" to "PT", "en" to "EN", "es" to "ES").forEach { (code, lbl) ->
                    FilterChip(
                        selected = langFilter == code,
                        onClick = { langFilter = code },
                        label = { Text(lbl, fontSize = 12.sp) },
                        shape = RoundedCornerShape(50),
                    )
                }
            }
            Row(
                Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 2.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                val activeN = sources.count { it.enabled }
                val catalogN = sources.size - activeN
                listOf("all" to "Todas (${sources.size})", "active" to "Ativas ($activeN)", "catalog" to "Catálogo ($catalogN)").forEach { (k, lbl) ->
                    FilterChip(
                        selected = statusFilter == k,
                        onClick = { statusFilter = k },
                        label = { Text(lbl, fontSize = 11.sp) },
                        shape = RoundedCornerShape(50),
                    )
                }
            }
            if (filter != null) {
                Row(Modifier.padding(horizontal = 20.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("Filtro: ", color = AdminColors.muted)
                    CategoryPill(filter!!)
                    TextButton(onClick = { filter = null }) { Text("Limpar") }
                }
            }
            if (loading && sources.isEmpty()) {
                Box(Modifier.fillMaxWidth().padding(40.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
            }
            if (error != null && sources.isEmpty()) {
                Column(Modifier.padding(24.dp)) {
                    Text(error ?: "", color = AdminColors.muted)
                    TextButton(onClick = { load() }) { Text("Tentar de novo") }
                }
            }
            LazyColumn(
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 110.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                items(shown, key = { it.id }) { s ->
                    SourceCard(
                        s,
                        onClick = { editing = s },
                        onToggle = { on ->
                            sources = sources.map { if (it.id == s.id) it.copy(enabled = on) else it }
                            scope.launch {
                                try {
                                    AdminApi.updateSource(s.id, enabled = on)
                                    if (on) load()
                                } catch (e: Exception) {
                                    snack(e.message ?: "Erro")
                                    load()
                                }
                            }
                        },
                    )
                }
            }
        }
        ExtendedFloatingActionButton(
            onClick = { creating = true },
            icon = { Icon(Icons.Filled.Add, null) },
            text = { Text("Nova Fonte", fontSize = 18.sp) },
            containerColor = AdminColors.teal,
            contentColor = Color(0xFF00363D),
            shape = RoundedCornerShape(50),
            modifier = Modifier.align(Alignment.BottomEnd).padding(20.dp),
        )
    }

    if (creating || editing != null) {
        SourceDialog(
            initial = editing,
            onDismiss = { creating = false; editing = null },
            onSaved = { msg ->
                creating = false; editing = null
                snack(msg)
                load()
            },
        )
    }
}

@Composable
private fun SourceCard(s: Source, onClick: () -> Unit, onToggle: (Boolean) -> Unit) {
    Surface(onClick = onClick, shape = RoundedCornerShape(22.dp), color = AdminColors.panel, modifier = Modifier.fillMaxWidth()) {
        Row(Modifier.padding(horizontal = 20.dp, vertical = 18.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(s.name, style = MaterialTheme.typography.titleLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Spacer(Modifier.height(8.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    CategoryPill(s.category)
                    Spacer(Modifier.width(6.dp))
                    Surface(shape = RoundedCornerShape(50), color = AdminColors.goldBg) {
                        Text(s.lang.uppercase(), color = AdminColors.gold, fontSize = 11.sp, modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp))
                    }
                    Spacer(Modifier.width(8.dp))
                    val err = s.lastStatus.startsWith("Erro")
                    Text(
                        when {
                            !s.enabled -> "Pausada"
                            err -> "Falhou ${ago(s.lastFetch)}"
                            s.lastFetch > 0 -> "${s.itemCount} itens · ${ago(s.lastFetch)}"
                            else -> "Aguardando"
                        },
                        color = if (err && s.enabled) AdminColors.error else AdminColors.muted,
                        fontSize = 13.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            Switch(
                checked = s.enabled,
                onCheckedChange = onToggle,
                colors = SwitchDefaults.colors(
                    checkedTrackColor = Color(0xFF8AB4F8),
                    checkedThumbColor = Color(0xFF1E2129),
                ),
            )
        }
    }
}

@Composable
private fun SourceDialog(initial: Source?, onDismiss: () -> Unit, onSaved: (String) -> Unit) {
    val scope = rememberCoroutineScope()
    var name by remember { mutableStateOf(initial?.name ?: "") }
    var url by remember { mutableStateOf(initial?.url ?: "") }
    var category by remember { mutableStateOf(initial?.category ?: "Geral") }
    var lang by remember { mutableStateOf(initial?.lang ?: "pt") }
    var busy by remember { mutableStateOf(false) }
    var info by remember { mutableStateOf<String?>(null) }
    var confirmDelete by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = { if (!busy) onDismiss() },
        title = { Text(if (initial == null) "Nova Fonte" else "Editar Fonte") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(name, { name = it }, label = { Text("Nome (ex.: G1 - Economia)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(url, { url = it.trim() }, label = { Text("URL do feed RSS") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                Dropdown("Categoria", category, AdminApi.CATEGORIES) { category = it }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("Idioma:", color = AdminColors.muted, fontSize = 12.sp)
                    listOf("pt" to "PT", "en" to "EN", "es" to "ES").forEach { (code, lbl) ->
                        FilterChip(selected = lang == code, onClick = { lang = code }, label = { Text(lbl, fontSize = 11.sp) }, shape = RoundedCornerShape(50))
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    TextButton(enabled = !busy && url.startsWith("http"), onClick = {
                        scope.launch {
                            busy = true
                            info = try {
                                val t = AdminApi.testFeed(url)
                                if (t.ok) "✓ ${t.count} itens. Ex.: ${t.sample.firstOrNull() ?: ""}" else "✗ ${t.message}"
                            } catch (e: Exception) {
                                "✗ ${e.message}"
                            }
                            busy = false
                        }
                    }) { Text("Testar feed") }
                    if (busy) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                }
                info?.let { Text(it, fontSize = 13.sp, color = if (it.startsWith("✓")) AdminColors.ok else AdminColors.error) }
                if (initial != null) {
                    if (initial.lastStatus.isNotBlank()) Text("Último status: ${initial.lastStatus}", fontSize = 12.sp, color = AdminColors.muted)
                    TextButton(onClick = { confirmDelete = true }, enabled = !busy) { Text("Excluir fonte", color = AdminColors.error) }
                }
            }
        },
        confirmButton = {
            TextButton(enabled = !busy && name.isNotBlank() && url.startsWith("http"), onClick = {
                scope.launch {
                    busy = true
                    try {
                        if (initial == null) {
                            AdminApi.addSource(name.trim(), url.trim(), category, lang)
                            onSaved("Fonte adicionada")
                        } else {
                            AdminApi.updateSource(initial.id, name.trim(), url.trim(), category, lang = lang)
                            onSaved("Fonte atualizada")
                        }
                    } catch (e: Exception) {
                        info = "✗ ${e.message}"
                    }
                    busy = false
                }
            }) { Text("Salvar") }
        },
        dismissButton = { TextButton(onClick = onDismiss, enabled = !busy) { Text("Cancelar") } },
    )

    if (confirmDelete && initial != null) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("Excluir “${initial.name}”?") },
            text = { Text("As notícias dessa fonte saem do app (as fixadas ficam).") },
            confirmButton = {
                TextButton(onClick = {
                    confirmDelete = false
                    scope.launch {
                        try {
                            AdminApi.deleteSource(initial.id)
                            onSaved("Fonte excluída")
                        } catch (e: Exception) {
                            info = "✗ ${e.message}"
                        }
                    }
                }) { Text("Excluir", color = AdminColors.error) }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Cancelar") } },
        )
    }
}

/** Seletor simples (campo + menu) — evita APIs experimentais do ExposedDropdownMenu. */
@Composable
fun Dropdown(label: String, value: String, options: List<String>, modifier: Modifier = Modifier, onSelect: (String) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box(modifier.fillMaxWidth()) {
        OutlinedTextField(
            value = value,
            onValueChange = {},
            readOnly = true,
            label = { Text(label) },
            trailingIcon = { Icon(Icons.Filled.ArrowDropDown, null) },
            modifier = Modifier.fillMaxWidth(),
        )
        Surface(onClick = { open = true }, color = Color.Transparent, modifier = Modifier.matchParentSize()) {}
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            options.forEach { o -> DropdownMenuItem(text = { Text(o) }, onClick = { onSelect(o); open = false }) }
        }
    }
}
