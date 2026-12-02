package com.harpia.noticias.ui

import android.annotation.SuppressLint
import android.webkit.WebChromeClient
import android.webkit.WebView
import android.webkit.WebViewClient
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.Language
import androidx.compose.material.icons.outlined.OpenInBrowser
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import coil.compose.AsyncImage
import com.harpia.noticias.data.Api
import com.harpia.noticias.data.Article
import com.harpia.noticias.data.ArticleBody
import com.harpia.noticias.data.Store

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ArticleReaderScreen(
    article: Article,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    var webMode by remember { mutableStateOf(false) }
    var loading by remember { mutableStateOf(true) }
    var body by remember { mutableStateOf<ArticleBody?>(null) }
    var saved by remember(article.link) { mutableStateOf(Store.isSaved(article)) }
    var isOffline by remember(article.link) { mutableStateOf(false) }
    val fontScale = Store.fontScale.value
    val bodySize = (17 + fontScale * 2).sp
    val bodyLine = (26 + fontScale * 3).sp

    LaunchedEffect(article.link) {
        loading = true
        val remote = runCatching { Api.readArticle(article.link) }.getOrNull()
        if (remote != null && remote.paragraphs.isNotEmpty()) {
            body = remote
            isOffline = false
            if (Store.isSaved(article)) Store.saveOfflineBody(article.link, remote)
        } else {
            val cached = Store.offlineBody(article.link)
            body = cached ?: remote
            isOffline = cached != null
        }
        loading = false
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(containerColor = LocalNewsColors.current.card),
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(Icons.Filled.ArrowBack, "Voltar") }
                },
                title = {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            article.brand.ifBlank { article.source },
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                        )
                    }
                },
                actions = {
                    if (!webMode) {
                        IconButton(onClick = { Store.setFontScale(fontScale - 1) }) {
                            Text("A-", fontSize = 13.sp, fontWeight = FontWeight.Bold)
                        }
                        IconButton(onClick = { Store.setFontScale(fontScale + 1) }) {
                            Text("A+", fontSize = 14.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                    FilterChip(
                        selected = webMode,
                        onClick = { webMode = !webMode },
                        label = { Text(if (webMode) "Modo Leitor" else "Web", fontSize = 12.sp) },
                        leadingIcon = { Icon(Icons.Outlined.Language, null) },
                        shape = RoundedCornerShape(50),
                    )
                    IconButton(onClick = {
                        Store.toggleSaved(article)
                        saved = Store.isSaved(article)
                        if (saved) body?.let { Store.saveOfflineBody(article.link, it) }
                    }) {
                        Icon(if (saved) Icons.Filled.Bookmark else Icons.Outlined.BookmarkBorder, "Salvar")
                    }
                    IconButton(onClick = { shareLink(context, article) }) {
                        Icon(Icons.Outlined.Share, "Compartilhar")
                    }
                },
            )
        },
    ) { pad ->
        Box(Modifier.fillMaxSize().padding(pad)) {
            if (webMode) {
                InAppWebView(article.link)
            } else if (loading) {
                Column(
                    Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    CircularProgressIndicator()
                    Spacer(Modifier.height(12.dp))
                    Text("Carregando matéria...", color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            } else {
                val b = body
                val paragraphs = b?.paragraphs.orEmpty()
                val title = b?.title?.takeIf { it.isNotBlank() } ?: article.title
                val image = article.image.ifBlank { b?.image.orEmpty() }

                LazyColumn(
                    Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(horizontal = 20.dp, vertical = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    item {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Surface(shape = RoundedCornerShape(50), color = MaterialTheme.colorScheme.secondaryContainer) {
                                Text(
                                    article.category,
                                    style = MaterialTheme.typography.labelMedium,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp),
                                )
                            }
                            if (isOffline) {
                                Surface(shape = RoundedCornerShape(50), color = MaterialTheme.colorScheme.tertiaryContainer) {
                                    Text(
                                        "Leitura offline",
                                        style = MaterialTheme.typography.labelMedium,
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp),
                                    )
                                }
                            }
                        }
                    }
                    item {
                        Text(title, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold, lineHeight = 30.sp)
                    }
                    item {
                        val meta = listOfNotNull(
                            article.source.takeIf { it.isNotBlank() },
                            b?.author?.takeIf { it.isNotBlank() },
                            timeAgo(article.published).takeIf { it.isNotBlank() },
                        ).joinToString(" · ")
                        if (meta.isNotBlank()) {
                            Text(meta, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                    if (image.isNotBlank()) {
                        item {
                            AsyncImage(
                                model = image,
                                contentDescription = null,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxWidth().height(210.dp).clip(RoundedCornerShape(18.dp)),
                            )
                        }
                    }
                    if (paragraphs.isNotEmpty()) {
                        items(paragraphs) { p ->
                            Text(p, style = MaterialTheme.typography.bodyLarge.copy(fontSize = bodySize), lineHeight = bodyLine)
                        }
                    } else if (article.summary.isNotBlank()) {
                        item {
                            Text(article.summary, style = MaterialTheme.typography.bodyLarge.copy(fontSize = bodySize), lineHeight = bodyLine)
                        }
                    }
                    if (b == null || b.paywall || paragraphs.size < 2) {
                        item {
                            Surface(
                                shape = RoundedCornerShape(18.dp),
                                color = LocalNewsColors.current.card,
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Column(Modifier.padding(16.dp)) {
                                    Text(
                                        "Conteúdo resumido ou restrito pelo portal de origem.",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                    Spacer(Modifier.height(10.dp))
                                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                        Button(onClick = { webMode = true }) {
                                            Text("Abrir no modo Web")
                                        }
                                        OutlinedButton(onClick = { openLink(context, article.link) }) {
                                            Icon(Icons.Outlined.OpenInBrowser, null)
                                            Spacer(Modifier.width(6.dp))
                                            Text("Navegador")
                                        }
                                    }
                                }
                            }
                        }
                    }
                    item { Spacer(Modifier.height(24.dp)) }
                }
            }
        }
    }
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
private fun InAppWebView(url: String) {
    var progress by remember { mutableIntStateOf(0) }
    Column(Modifier.fillMaxSize()) {
        if (progress in 1..99) {
            LinearProgressIndicator(progress = { progress / 100f }, modifier = Modifier.fillMaxWidth())
        }
        AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { ctx ->
                WebView(ctx).apply {
                    settings.javaScriptEnabled = true
                    settings.domStorageEnabled = true
                    webViewClient = WebViewClient()
                    webChromeClient = object : WebChromeClient() {
                        override fun onProgressChanged(view: WebView?, newProgress: Int) {
                            progress = newProgress
                        }
                    }
                    loadUrl(url)
                }
            },
            update = { view ->
                if (view.url != url) view.loadUrl(url)
            },
        )
    }
}
