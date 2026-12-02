package com.harpia.noticias.admin

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.outlined.Link
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch

@Composable
fun CurationScreen(snack: (String) -> Unit) {
    val scope = rememberCoroutineScope()
    var list by remember { mutableStateOf<List<AdminArticle>>(emptyList()) }
    var loading by remember { mutableStateOf(false) }
    var picker by remember { mutableStateOf(false) }
    var history by remember { mutableStateOf<List<SentPush>>(emptyList()) }

    var title by remember { mutableStateOf("") }
    var message by remember { mutableStateOf("") }
    var topic by remember { mutableStateOf("Geral") }
    var link by remember { mutableStateOf("") }
    var sending by remember { mutableStateOf(false) }

    fun load() = scope.launch {
        loading = true
        try {
            val pinned = AdminApi.articles(pinnedOnly = true, limit = 20)
            val recent = AdminApi.articles(limit = 12)
            val ids = pinned.map { it.id }.toSet()
            list = pinned + recent.filter { it.id !in ids }.take((8 - pinned.size).coerceAtLeast(3))
            history = runCatching { AdminApi.pushes() }.getOrDefault(history)
        } catch (e: Exception) {
            snack(e.message ?: "Erro ao carregar")
        } finally {
            loading = false
        }
    }
    LaunchedEffect(Unit) { load() }

    fun togglePin(a: AdminArticle) {
        list = list.map { if (it.id == a.id) it.copy(pinned = !a.pinned) else it }
        scope.launch {
            try {
                AdminApi.setPinned(a.id, !a.pinned)
                snack(if (a.pinned) "Desafixada" else "Fixada no topo do app")
            } catch (e: Exception) {
                snack(e.message ?: "Erro")
            }
            load()
        }
    }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Spacer(Modifier.height(2.dp))
        Panel {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Fixados no Topo", style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
                Surface(onClick = { picker = true }, shape = RoundedCornerShape(50), color = AdminColors.tile) {
                    Text("Fixar no topo", Modifier.padding(horizontal = 14.dp, vertical = 8.dp), fontSize = 14.sp)
                }
            }
            Spacer(Modifier.height(10.dp))
            if (loading && list.isEmpty()) {
                Box(Modifier.fillMaxWidth().padding(20.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
            }
            if (!loading && list.isEmpty()) {
                Text("Nenhuma notícia ainda. Force uma atualização no Painel.", color = AdminColors.muted)
            }
            list.forEachIndexed { i, a ->
                if (i > 0) HorizontalDivider(color = AdminColors.tile)
                PinRow(
                    a,
                    onPin = { togglePin(a) },
                    onUse = {
                        title = a.title.take(120)
                        link = a.link
                        if (message.isBlank()) message = "Toque para ler a matéria completa."
                        topic = if (a.category in AdminApi.TOPICS) a.category else "Geral"
                        snack("Notícia usada no push abaixo")
                    },
                )
            }
            Text(
                "Toque no texto de uma notícia para usá-la no push.",
                color = AdminColors.muted,
                fontSize = 12.sp,
                modifier = Modifier.padding(top = 6.dp),
            )
        }

        Panel {
            Text("Disparar Notificação", style = MaterialTheme.typography.titleLarge)
            Spacer(Modifier.height(14.dp))
            OutlinedTextField(title, { title = it }, placeholder = { Text("Título") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            Spacer(Modifier.height(12.dp))
            OutlinedTextField(message, { message = it }, placeholder = { Text("Mensagem") }, minLines = 1, maxLines = 4, modifier = Modifier.fillMaxWidth())
            Spacer(Modifier.height(12.dp))
            Dropdown("Tópico", topic, AdminApi.TOPICS) { topic = it }
            if (link.isNotBlank()) {
                Row(Modifier.padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Outlined.Link, null, Modifier.size(16.dp), tint = AdminColors.muted)
                    Spacer(Modifier.width(6.dp))
                    Text(link, color = AdminColors.muted, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                    TextButton(onClick = { link = "" }) { Text("Remover") }
                }
            }
            Spacer(Modifier.height(16.dp))
            Button(
                onClick = {
                    scope.launch {
                        sending = true
                        try {
                            AdminApi.sendPush(title.trim(), message.trim(), topic, link)
                            snack("Push enviado para “$topic” (chega em até ~15 min)")
                            title = ""; message = ""; link = ""
                            history = runCatching { AdminApi.pushes() }.getOrDefault(history)
                        } catch (e: Exception) {
                            snack(e.message ?: "Erro ao enviar")
                        } finally {
                            sending = false
                        }
                    }
                },
                enabled = !sending && title.isNotBlank() && message.isNotBlank(),
                modifier = Modifier.fillMaxWidth().height(58.dp),
                shape = RoundedCornerShape(50),
            ) {
                if (sending) CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp, color = MaterialTheme.colorScheme.onPrimary)
                else Icon(Icons.AutoMirrored.Filled.Send, null)
                Spacer(Modifier.width(10.dp))
                Text("Enviar Push", fontSize = 18.sp)
            }
        }

        if (history.isNotEmpty()) {
            Panel {
                Text("Enviados recentemente", style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(8.dp))
                history.take(8).forEach { p ->
                    Row(Modifier.padding(vertical = 6.dp)) {
                        Column(Modifier.weight(1f)) {
                            Text(p.title, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text("${p.topic} · ${ago(p.createdAt)}", color = AdminColors.muted, fontSize = 12.sp)
                        }
                    }
                }
            }
        }
        Spacer(Modifier.height(24.dp))
    }

    if (picker) {
        PinPicker(onDismiss = { picker = false; load() }, snack = snack)
    }
}

@Composable
private fun PinRow(a: AdminArticle, onPin: () -> Unit, onUse: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f).clickable(onClick = onUse)) {
            Text(a.title, fontSize = 15.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text("${a.source} · ${ago(a.published)}", color = AdminColors.muted, fontSize = 12.sp, maxLines = 1)
        }
        Spacer(Modifier.width(8.dp))
        Surface(
            onClick = onPin,
            shape = RoundedCornerShape(14.dp),
            color = if (a.pinned) AdminColors.pinActive else Color.Transparent,
            modifier = Modifier.size(52.dp),
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    if (a.pinned) Icons.Filled.PushPin else Icons.Outlined.PushPin,
                    if (a.pinned) "Desafixar" else "Fixar",
                    tint = if (a.pinned) AdminColors.accent else AdminColors.muted,
                )
            }
        }
    }
}

@Composable
private fun PinPicker(onDismiss: () -> Unit, snack: (String) -> Unit) {
    val scope = rememberCoroutineScope()
    var q by remember { mutableStateOf("") }
    var results by remember { mutableStateOf<List<AdminArticle>>(emptyList()) }
    var loading by remember { mutableStateOf(false) }

    fun search() = scope.launch {
        loading = true
        results = try {
            AdminApi.articles(q.trim(), limit = 40)
        } catch (e: Exception) {
            snack(e.message ?: "Erro"); emptyList()
        }
        loading = false
    }
    LaunchedEffect(Unit) { search() }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Fixar no topo") },
        text = {
            Column {
                OutlinedTextField(
                    q, { q = it },
                    placeholder = { Text("Buscar notícia") },
                    leadingIcon = { Icon(Icons.Outlined.Search, null) },
                    trailingIcon = { IconButton(onClick = { search() }) { Icon(Icons.Outlined.Search, "Buscar") } },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = { search() }),
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(8.dp))
                if (loading) Box(Modifier.fillMaxWidth().padding(16.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
                LazyColumn(Modifier.heightIn(max = 420.dp)) {
                    items(results, key = { it.id }) { a ->
                        PinRow(a, onPin = {
                            results = results.map { if (it.id == a.id) it.copy(pinned = !a.pinned) else it }
                            scope.launch {
                                try {
                                    AdminApi.setPinned(a.id, !a.pinned)
                                } catch (e: Exception) {
                                    snack(e.message ?: "Erro")
                                }
                            }
                        }, onUse = {})
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Concluir") } },
    )
}
