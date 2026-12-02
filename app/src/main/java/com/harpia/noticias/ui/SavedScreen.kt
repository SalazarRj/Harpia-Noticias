package com.harpia.noticias.ui

/*
 * v0.17 — Tela "Notícias salvas" (Ler depois).
 * - Aba "Salvas" na barra de baixo, com contador das que faltam ler, e faixa "Para ler depois" no Início.
 * - Abas: Para ler / Lidas / Todas. Abrir uma notícia já marca como lida.
 * - Em cada card: marcar como lida (ou não lida) e remover, com "Desfazer".
 * - Arrastar para a esquerda remove; para a direita marca como lida.
 * - "Limpar lidas" apaga de uma vez as que a pessoa já terminou.
 */

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.CloudDone
import androidx.compose.material.icons.outlined.DeleteSweep
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.automirrored.outlined.Undo
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.harpia.noticias.data.Article
import com.harpia.noticias.data.Store
import kotlinx.coroutines.launch

/** Aviso rápido ao salvar uma notícia, dizendo onde ela fica. */
fun toastSaved(context: android.content.Context, nowSaved: Boolean) {
    android.widget.Toast.makeText(
        context,
        if (nowSaved) tl("Salva! Veja na aba Salvas") else tl("Removida das salvas"),
        android.widget.Toast.LENGTH_SHORT,
    ).show()
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SavedScreen(onBack: () -> Unit, onOpen: (Article) -> Unit, showBack: Boolean = true) {
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }
    val haptic = LocalHapticFeedback.current
    var filter by rememberSaveable { mutableStateOf("unread") } // unread | read | all
    var query by rememberSaveable { mutableStateOf("") }
    var confirmClear by remember { mutableStateOf(false) }

    val all = Store.saved.toList()
    val readSet = Store.readLinks.value
    val unreadCount = all.count { it.link !in readSet }
    val readCount = all.size - unreadCount
    val offline = remember(all.size) { Store.offlineLinks() }
    val savedAt = Store.savedAt.value

    val q = query.trim().lowercase()
    val visible = all.filter { a ->
        val okFilter = when (filter) {
            "unread" -> a.link !in readSet
            "read" -> a.link in readSet
            else -> true
        }
        okFilter && (q.isEmpty() || a.title.lowercase().contains(q) || a.brand.lowercase().contains(q) || a.source.lowercase().contains(q))
    }

    fun remove(a: Article) {
        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        val idx = Store.removeSaved(a)
        if (idx < 0) return
        scope.launch {
            snackbar.currentSnackbarData?.dismiss()
            val r = snackbar.showSnackbar(tl("Notícia removida"), actionLabel = tl("Desfazer"), duration = SnackbarDuration.Short)
            if (r == SnackbarResult.ActionPerformed) Store.restoreSaved(a, idx)
        }
    }

    fun toggleRead(a: Article) {
        val nowRead = !Store.isRead(a.link)
        Store.setRead(a.link, nowRead)
        scope.launch {
            snackbar.currentSnackbarData?.dismiss()
            val r = snackbar.showSnackbar(
                if (nowRead) tl("Marcada como lida") else tl("Marcada como não lida"),
                actionLabel = tl("Desfazer"),
                duration = SnackbarDuration.Short,
            )
            if (r == SnackbarResult.ActionPerformed) Store.setRead(a.link, !nowRead)
        }
    }

    if (confirmClear) {
        AlertDialog(
            onDismissRequest = { confirmClear = false },
            title = { Text(tl("Limpar notícias lidas?")) },
            text = { Text(tf("%d notícias já lidas saem da lista. As que você ainda não leu continuam salvas.", readCount)) },
            confirmButton = {
                TextButton(onClick = {
                    confirmClear = false
                    val gone = Store.clearSavedRead()
                    if (gone.isNotEmpty()) scope.launch {
                        val r = snackbar.showSnackbar(tf("%d removidas", gone.size), actionLabel = tl("Desfazer"), duration = SnackbarDuration.Long)
                        if (r == SnackbarResult.ActionPerformed) gone.asReversed().forEach { Store.restoreSaved(it, 0) }
                    }
                }) { Text(tl("Limpar"), color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = { TextButton(onClick = { confirmClear = false }) { Text(tl("Cancelar")) } },
        )
    }

    // Fica dentro do Scaffold principal (aba), que já cuida da barra de status e da barra de baixo.
    Scaffold(
        snackbarHost = { SnackbarHost(snackbar) },
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            TopAppBar(
                windowInsets = WindowInsets(0, 0, 0, 0),
                colors = TopAppBarDefaults.topAppBarColors(containerColor = LocalNewsColors.current.card),
                navigationIcon = {
                    if (showBack) IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, tl("Voltar")) }
                },
                title = {
                    Column {
                        Text(tl("Notícias salvas"), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        if (all.isNotEmpty()) {
                            Text(
                                tf("%d para ler · %d lidas", unreadCount, readCount),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                },
                actions = {
                    if (readCount > 0) {
                        IconButton(onClick = { confirmClear = true }) { Icon(Icons.Outlined.DeleteSweep, tl("Limpar lidas")) }
                    }
                },
            )
        },
    ) { pad ->
        if (all.isEmpty()) {
            SavedEmpty(Modifier.padding(pad))
        } else LazyColumn(
            Modifier.fillMaxSize().padding(pad),
            contentPadding = PaddingValues(bottom = 32.dp),
        ) {
            // Progresso de leitura
            item(key = "progress") {
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = LocalNewsColors.current.card,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
                ) {
                    Column(Modifier.padding(16.dp)) {
                        Text(
                            if (unreadCount == 0) tl("Tudo lido! 🎉") else tf("Faltam %d para ler", unreadCount),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Spacer(Modifier.height(10.dp))
                        LinearProgressIndicator(
                            progress = { if (all.isEmpty()) 0f else readCount.toFloat() / all.size },
                            modifier = Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(50)),
                        )
                        Spacer(Modifier.height(8.dp))
                        Text(
                            tl("Abrir uma notícia já marca como lida. Arraste o card para a esquerda para remover ou para a direita para marcar como lida."),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
            // Abas
            item(key = "filters") {
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    val opts = listOf(
                        "unread" to tl("Para ler") + " ($unreadCount)",
                        "read" to tl("Lidas") + " ($readCount)",
                        "all" to tl("Todas") + " (${all.size})",
                    )
                    items(opts, key = { it.first }) { (k, label) ->
                        FilterChip(
                            selected = filter == k,
                            onClick = { filter = k },
                            label = { Text(label, style = MaterialTheme.typography.titleSmall) },
                            shape = RoundedCornerShape(50),
                        )
                    }
                }
            }
            if (all.size >= 6) {
                item(key = "search") {
                    OutlinedTextField(
                        value = query,
                        onValueChange = { query = it },
                        singleLine = true,
                        placeholder = { Text(tl("Buscar nas salvas")) },
                        leadingIcon = { Icon(Icons.Outlined.Search, null) },
                        shape = RoundedCornerShape(50),
                        colors = OutlinedTextFieldDefaults.colors(
                            unfocusedContainerColor = LocalNewsColors.current.card,
                            focusedContainerColor = LocalNewsColors.current.card,
                        ),
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                    )
                }
            }
            if (visible.isEmpty()) {
                item(key = "none") {
                    Text(
                        when {
                            q.isNotEmpty() -> tl("Nenhuma salva com esse termo.")
                            filter == "unread" -> tl("Nada pendente. Você já leu todas as salvas! 🎉")
                            filter == "read" -> tl("Nenhuma notícia lida ainda.")
                            else -> ""
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 24.dp, vertical = 24.dp),
                    )
                }
            }
            items(visible, key = { "sv_" + it.link }) { a ->
                SwipeableSavedCard(
                    a = a,
                    isRead = a.link in readSet,
                    isOffline = a.link in offline,
                    savedAtMs = savedAt[a.link] ?: 0L,
                    onOpen = onOpen,
                    onRemove = { remove(a) },
                    onToggleRead = { toggleRead(a) },
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SwipeableSavedCard(
    a: Article,
    isRead: Boolean,
    isOffline: Boolean,
    savedAtMs: Long,
    onOpen: (Article) -> Unit,
    onRemove: () -> Unit,
    onToggleRead: () -> Unit,
) {
    val state = rememberSwipeToDismissBoxState()
    LaunchedEffect(state.currentValue) {
        when (state.currentValue) {
            SwipeToDismissBoxValue.EndToStart -> onRemove()
            SwipeToDismissBoxValue.StartToEnd -> { onToggleRead(); state.reset() }
            SwipeToDismissBoxValue.Settled -> Unit
        }
    }
    SwipeToDismissBox(
        state = state,
        modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
        backgroundContent = {
            val dir = state.dismissDirection
            val (bg, icon, label, align) = when (dir) {
                SwipeToDismissBoxValue.EndToStart -> Quad(Color(0xFFDC2626), Icons.Filled.Delete, tl("Remover"), Alignment.CenterEnd)
                SwipeToDismissBoxValue.StartToEnd -> Quad(
                    Color(0xFF16A34A),
                    if (isRead) Icons.AutoMirrored.Outlined.Undo else Icons.Filled.CheckCircle,
                    if (isRead) tl("Não lida") else tl("Lida"),
                    Alignment.CenterStart,
                )
                else -> Quad(Color.Transparent, Icons.Filled.Delete, "", Alignment.Center)
            }
            Box(
                Modifier.fillMaxSize().clip(RoundedCornerShape(22.dp)).background(bg).padding(horizontal = 24.dp),
                contentAlignment = align,
            ) {
                if (label.isNotEmpty()) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(icon, null, tint = Color.White)
                        Spacer(Modifier.width(8.dp))
                        Text(label, color = Color.White, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        },
    ) {
        SavedCard(a, isRead, isOffline, savedAtMs, onOpen, onRemove, onToggleRead)
    }
}

private data class Quad(
    val bg: Color,
    val icon: androidx.compose.ui.graphics.vector.ImageVector,
    val label: String,
    val align: Alignment,
)

@Composable
private fun SavedCard(
    a: Article,
    isRead: Boolean,
    isOffline: Boolean,
    savedAtMs: Long,
    onOpen: (Article) -> Unit,
    onRemove: () -> Unit,
    onToggleRead: () -> Unit,
) {
    Surface(
        onClick = { onOpen(a) },
        shape = RoundedCornerShape(22.dp),
        color = LocalNewsColors.current.card,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(start = 16.dp, top = 14.dp, end = 8.dp, bottom = 4.dp)) {
            Row(verticalAlignment = Alignment.Top) {
                Column(Modifier.weight(1f).padding(end = 8.dp)) {
                    BrandLabel(a, size = 15)
                    Spacer(Modifier.height(4.dp))
                    Text(
                        a.title,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = if (isRead) 0.6f else 1f),
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                if (a.image.isNotBlank()) {
                    AsyncImage(
                        model = a.image,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.padding(end = 8.dp).size(84.dp).clip(RoundedCornerShape(14.dp))
                            .background(MaterialTheme.colorScheme.surfaceVariant),
                    )
                }
            }
            Spacer(Modifier.height(6.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    val whenSaved = if (savedAtMs > 0) tl("Salva") + " " + timeAgo(savedAtMs) else timeAgo(a.published)
                    Text(whenSaved, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                    if (isOffline) {
                        Surface(shape = RoundedCornerShape(50), color = MaterialTheme.colorScheme.surfaceVariant) {
                            Row(Modifier.padding(horizontal = 7.dp, vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Outlined.CloudDone, null, Modifier.size(12.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                                Spacer(Modifier.width(3.dp))
                                Text(tl("Offline"), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
                TextButton(onClick = onToggleRead) {
                    Icon(
                        if (isRead) Icons.Filled.CheckCircle else Icons.Outlined.CheckCircle,
                        null,
                        Modifier.size(18.dp),
                        tint = if (isRead) Color(0xFF16A34A) else MaterialTheme.colorScheme.primary,
                    )
                    Spacer(Modifier.width(4.dp))
                    Text(if (isRead) tl("Lida") else tl("Marcar lida"), fontSize = 13.sp)
                }
                IconButton(onClick = onRemove) {
                    Icon(Icons.Filled.Delete, tl("Remover"), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}

@Composable
private fun SavedEmpty(modifier: Modifier = Modifier) {
    Column(
        modifier.fillMaxSize().padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Box(
            Modifier.size(84.dp).clip(CircleShape).background(MaterialTheme.colorScheme.secondaryContainer),
            contentAlignment = Alignment.Center,
        ) {
            Icon(Icons.Outlined.BookmarkBorder, null, Modifier.size(40.dp), tint = MaterialTheme.colorScheme.onSecondaryContainer)
        }
        Spacer(Modifier.height(18.dp))
        Text(tl("Nenhuma notícia salva"), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.height(8.dp))
        Text(
            tl("Toque no marcador 🔖 de qualquer notícia para guardar aqui. O texto fica disponível até sem internet."),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
        )
    }
}

/** Faixa "Para ler depois" na tela Início (só aparece se houver salvas não lidas). */
@Composable
fun SavedHomeStrip(onOpenSaved: () -> Unit, onOpen: (Article) -> Unit) {
    val readSet = Store.readLinks.value
    val pending = Store.saved.filter { it.link !in readSet }
    if (pending.isEmpty()) return
    Column(Modifier.padding(top = 4.dp, bottom = 6.dp)) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Filled.Bookmark, null, Modifier.size(18.dp), tint = MaterialTheme.colorScheme.primary)
            Spacer(Modifier.width(6.dp))
            Text(
                tl("Para ler depois") + " (${pending.size})",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.weight(1f),
            )
            TextButton(onClick = onOpenSaved) { Text(tl("Ver todas")) }
        }
        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            items(pending.take(8), key = { "shs_" + it.link }) { art ->
                Surface(
                    onClick = { onOpen(art) },
                    shape = RoundedCornerShape(18.dp),
                    color = LocalNewsColors.current.card,
                    modifier = Modifier.width(224.dp).height(94.dp),
                ) {
                    Column(Modifier.padding(14.dp)) {
                        Text(art.brand.ifBlank { art.source }, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary, maxLines = 1)
                        Spacer(Modifier.height(4.dp))
                        Text(art.title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }
    }
}
