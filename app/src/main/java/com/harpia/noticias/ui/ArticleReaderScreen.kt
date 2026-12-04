package com.harpia.noticias.ui

import android.annotation.SuppressLint
import android.media.MediaPlayer
import android.speech.tts.TextToSpeech
import android.speech.tts.Voice
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.launch
import java.io.File
import android.speech.tts.UtteranceProgressListener
import android.webkit.WebChromeClient
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.Language
import androidx.compose.material.icons.outlined.OpenInBrowser
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.VolumeUp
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
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import coil.compose.AsyncImage
import com.harpia.noticias.data.Api
import com.harpia.noticias.data.Article
import com.harpia.noticias.data.ArticleBody
import com.harpia.noticias.data.Store
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ArticleReaderScreen(
    article: Article,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    var webMode by remember { mutableStateOf(false) }
    var loading by remember { mutableStateOf(true) }
    var body by remember { mutableStateOf<ArticleBody?>(null) }
    var saved by remember(article.link) { mutableStateOf(Store.isSaved(article)) }
    var isOffline by remember(article.link) { mutableStateOf(false) }
    val fontScale = Store.fontScale.value
    val bodySize = (17 + fontScale * 2).sp
    val bodyLine = (26 + fontScale * 3).sp

    // Text-to-Speech Híbrido: tenta voz Neural no Worker (se online e configurada) -> fallback automático para Google TTS Alta Qualidade!
    val scope = rememberCoroutineScope()
    var ttsReady by remember { mutableStateOf(false) }
    var showAudioBar by remember { mutableStateOf(false) }
    var speaking by remember { mutableStateOf(false) }
    var usingNeural by remember { mutableStateOf(false) }
    var currentChunk by remember { mutableIntStateOf(0) }
    var speechRate by remember { mutableFloatStateOf(1.0f) }
    val voiceGender = Store.ttsVoiceGender.value
    val speeds = listOf(1.0f, 1.25f, 1.5f, 2.0f)

    var ttsRef by remember { mutableStateOf<TextToSpeech?>(null) }
    var showVoicePicker by remember { mutableStateOf(false) }
    var mediaPlayerRef by remember { mutableStateOf<MediaPlayer?>(null) }
    // v0.17 — voz natural trecho a trecho (com cache e pré-carregamento)
    val narrator = remember { NarrationPlayer(context, scope) }

    val speechChunks = remember(body, article) {
        val b = body
        val t = b?.title?.takeIf { it.isNotBlank() } ?: article.title
        val ps = b?.paragraphs?.takeIf { it.isNotEmpty() } ?: listOfNotNull(article.summary.takeIf { it.isNotBlank() })
        listOf(t) + ps
    }

    fun selectBestGoogleVoice(engine: TextToSpeech, gender: String) {
        applySavedOrBestVoice(engine, gender)
    }

    fun stopSpeech(hideBar: Boolean = false) {
        narrator.stop()
        ttsRef?.stop()
        runCatching { mediaPlayerRef?.stop(); mediaPlayerRef?.release() }
        mediaPlayerRef = null
        speaking = false
        usingNeural = false
        if (hideBar) {
            showAudioBar = false
            currentChunk = 0
        }
    }

    fun speakLocalFrom(idx: Int, rate: Float, gender: String) {
        val engine = ttsRef ?: return
        if (!ttsReady || speechChunks.isEmpty()) return
        val start = idx.coerceIn(0, speechChunks.lastIndex)
        engine.stop()
        selectBestGoogleVoice(engine, gender)
        engine.setPitch(1.0f)
        engine.setSpeechRate(rate)
        usingNeural = false
        speaking = true
        showAudioBar = true
        currentChunk = start
        for (i in start until speechChunks.size) {
            val mode = if (i == start) TextToSpeech.QUEUE_FLUSH else TextToSpeech.QUEUE_ADD
            engine.speak(formatTextForSpeech(speechChunks[i]), mode, null, "chunk_$i")
            if (i < speechChunks.lastIndex) {
                engine.playSilentUtterance(320L, TextToSpeech.QUEUE_ADD, "pause_$i")
            }
        }
    }

    fun speakFrom(idx: Int, rate: Float = speechRate, gender: String = Store.ttsVoiceGender.value) {
        if (speechChunks.isEmpty()) return
        val start = idx.coerceIn(0, speechChunks.lastIndex)
        stopSpeech(false)
        if (Store.preferredVoiceName.value.isNotBlank()) {
            speakLocalFrom(start, rate, gender)
            return
        }
        showAudioBar = true
        speaking = true
        currentChunk = start
        usingNeural = true
        narrator.speed = rate
        narrator.play(
            texts = speechChunks,
            start = start,
            voice = gender,
            onIndex = { currentChunk = it },
            onFallback = { i ->
                // Voz natural indisponível (sem chave no Worker, sem internet ou cota do mês): usa a voz do aparelho
                usingNeural = false
                speakLocalFrom(i, rate, gender)
            },
            onFinished = {
                speaking = false
                usingNeural = false
            },
        )
    }

    DisposableEffect(context) {
        var engine: TextToSpeech? = null
        val listener = TextToSpeech.OnInitListener { status ->
            if (status == TextToSpeech.SUCCESS) {
                engine?.language = I18n.ttsLocale()
                engine?.let { selectBestGoogleVoice(it, Store.ttsVoiceGender.value) }
                engine?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                    override fun onStart(utteranceId: String?) {
                        val idx = utteranceId?.removePrefix("chunk_")?.toIntOrNull()
                        if (idx != null) currentChunk = idx
                    }
                    override fun onDone(utteranceId: String?) {
                        val idx = utteranceId?.removePrefix("chunk_")?.toIntOrNull()
                        if (idx != null && idx >= speechChunks.lastIndex) {
                            speaking = false
                        }
                    }
                    @Deprecated("Deprecated in Java")
                    override fun onError(utteranceId: String?) {
                        speaking = false
                    }
                })
                ttsReady = true
            }
        }
        // Força motor Google TTS (muito mais natural que o motor padrão da Samsung) com fallback automático
        engine = runCatching { TextToSpeech(context.applicationContext, listener, "com.google.android.tts") }
            .getOrElse { TextToSpeech(context.applicationContext, listener) }
        ttsRef = engine
        onDispose {
            narrator.stop()
            runCatching { mediaPlayerRef?.stop(); mediaPlayerRef?.release() }
            mediaPlayerRef = null
            engine.stop()
            engine.shutdown()
            ttsRef = null
        }
    }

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

    if (showVoicePicker) {
        VoicePickerDialog(
            tts = ttsRef,
            onDismiss = { showVoicePicker = false },
            onSelected = {
                if (speaking && !usingNeural) speakLocalFrom(currentChunk, speechRate, Store.ttsVoiceGender.value)
            },
        )
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(containerColor = LocalNewsColors.current.card),
                navigationIcon = {
                    IconButton(onClick = { stopSpeech(true); onBack() }) { Icon(Icons.Filled.ArrowBack, "Voltar") }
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
                    if (!webMode && !loading) {
                        IconButton(onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            if (speaking) stopSpeech(false) else speakFrom(currentChunk)
                        }) {
                            Icon(
                                if (speaking) Icons.Filled.VolumeUp else Icons.Outlined.VolumeUp,
                                "Ouvir matéria",
                                tint = if (speaking) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                            )
                        }
                        IconButton(onClick = { Store.setFontScale(fontScale - 1) }) {
                            Text("A-", fontSize = 13.sp, fontWeight = FontWeight.Bold)
                        }
                        IconButton(onClick = { Store.setFontScale(fontScale + 1) }) {
                            Text("A+", fontSize = 14.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                    FilterChip(
                        selected = webMode,
                        onClick = {
                            if (!webMode) stopSpeech(true)
                            webMode = !webMode
                        },
                        label = { Text(if (webMode) tl("Leitor") else tl("Web"), fontSize = 12.sp) },
                        leadingIcon = { Icon(Icons.Outlined.Language, null, Modifier.size(16.dp)) },
                        shape = RoundedCornerShape(50),
                    )
                    IconButton(onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        Store.toggleSaved(article)
                        saved = Store.isSaved(article)
                        if (saved) body?.let { Store.saveOfflineBody(article.link, it) }
                        toastSaved(context, saved)
                    }) {
                        Icon(if (saved) Icons.Filled.Bookmark else Icons.Outlined.BookmarkBorder, "Salvar")
                    }
                    var shareMenu by remember { mutableStateOf(false) }
                    androidx.compose.foundation.layout.Box {
                        IconButton(onClick = { shareMenu = true }) {
                            Icon(Icons.Outlined.Share, "Compartilhar")
                        }
                        androidx.compose.material3.DropdownMenu(expanded = shareMenu, onDismissRequest = { shareMenu = false }) {
                            androidx.compose.material3.DropdownMenuItem(
                                text = { Text(tl("Compartilhar link")) },
                                onClick = { shareMenu = false; shareLink(context, article) },
                            )
                            androidx.compose.material3.DropdownMenuItem(
                                text = { Text(tl("Compartilhar como imagem")) },
                                onClick = {
                                    shareMenu = false
                                    scope.launch { runCatching { ShareCards.shareArticle(context, article) } }
                                },
                            )
                        }
                    }
                },
            )
        },
        bottomBar = {
            AnimatedVisibility(visible = showAudioBar && !webMode) {
                Surface(
                    color = LocalNewsColors.current.card,
                    tonalElevation = 6.dp,
                    shadowElevation = 8.dp,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(Modifier.fillMaxWidth()) {
                        val prog = if (speechChunks.isNotEmpty()) ((currentChunk + 1).toFloat() / speechChunks.size).coerceIn(0f, 1f) else 0f
                        LinearProgressIndicator(progress = { prog }, modifier = Modifier.fillMaxWidth().height(3.dp))
                        Row(
                            Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            IconButton(onClick = {
                                if (speaking) stopSpeech(false) else speakFrom(currentChunk)
                            }) {
                                Icon(
                                    if (speaking) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                                    if (speaking) "Pausar" else "Reproduzir",
                                    tint = MaterialTheme.colorScheme.primary,
                                )
                            }
                            Column(Modifier.weight(1f)) {
                                Text(
                                    if (speaking) (if (usingNeural) tr("neural_hd") else tr("listening")) else tr("paused"),
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.SemiBold,
                                )
                                Text(
                                    "Trecho ${currentChunk + 1} de ${speechChunks.size.coerceAtLeast(1)}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            FilterChip(
                                selected = Store.preferredVoiceName.value.isNotBlank(),
                                onClick = { showVoicePicker = true },
                                label = { Text("🎙️ " + tl("Voz"), fontSize = 11.sp, fontWeight = FontWeight.SemiBold) },
                                shape = RoundedCornerShape(50),
                            )
                            Spacer(Modifier.width(4.dp))
                            FilterChip(
                                selected = speechRate > 1.0f,
                                onClick = {
                                    val nextIdx = (speeds.indexOf(speechRate) + 1) % speeds.size
                                    speechRate = speeds[nextIdx]
                                    if (speaking) {
                                        // voz natural muda a velocidade na hora, sem reiniciar o trecho
                                        if (usingNeural && narrator.playing) narrator.speed = speechRate else speakFrom(currentChunk, speechRate)
                                    }
                                },
                                label = {
                                    val lbl = if (speechRate == 1.0f) "1x" else if (speechRate == 2.0f) "2x" else "${speechRate}x".replace(".", ",")
                                    Text(lbl, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                },
                                shape = RoundedCornerShape(50),
                            )
                            IconButton(onClick = { stopSpeech(true) }) {
                                Icon(Icons.Filled.Close, "Fechar áudio")
                            }
                        }
                    }
                }
            }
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
                    Text(tl("Carregando matéria..."), color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            } else {
                val b = body
                val paragraphs = b?.paragraphs.orEmpty()
                val title = b?.title?.takeIf { it.isNotBlank() } ?: article.title
                val image = article.image.ifBlank { b?.image.orEmpty() }
                val readerListState = rememberLazyListState()
                var showTldr by remember { mutableStateOf(false) }
                val readMinutes = remember(paragraphs, article.summary) {
                    val words = (paragraphs.joinToString(" ") + " " + article.summary).trim().split(Regex("""\s+""")).count { it.isNotBlank() }
                    (words / 200).coerceAtLeast(1)
                }
                val tldrPoints = remember(paragraphs) {
                    paragraphs.filter { it.length >= 45 }.take(3).map { p ->
                        val cut = p.indexOf(". ").let { idx -> if (idx in 40..170) p.substring(0, idx + 1) else p.take(160).trimEnd() + if (p.length > 160) "..." else "" }
                        cut
                    }
                }
                val scrollProgress = run {
                    val total = (paragraphs.size + 4).coerceAtLeast(1)
                    val lastVis = readerListState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0
                    ((lastVis + 1).toFloat() / total.toFloat()).coerceIn(0f, 1f)
                }

                Column(Modifier.fillMaxSize()) {
                    LinearProgressIndicator(
                        progress = { scrollProgress },
                        modifier = Modifier.fillMaxWidth().height(2.5.dp),
                    )
                    LazyColumn(
                        Modifier.fillMaxWidth().weight(1f),
                        state = readerListState,
                        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 16.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                    item {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                            Surface(shape = RoundedCornerShape(50), color = MaterialTheme.colorScheme.secondaryContainer) {
                                Text(
                                    article.category,
                                    style = MaterialTheme.typography.labelMedium,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp),
                                )
                            }
                            Surface(shape = RoundedCornerShape(50), color = MaterialTheme.colorScheme.surfaceVariant) {
                                Text(
                                    "~${readMinutes} min de leitura",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                )
                            }
                            if (isOffline) {
                                Surface(shape = RoundedCornerShape(50), color = MaterialTheme.colorScheme.tertiaryContainer) {
                                    Text(
                                        tl("Leitura offline"),
                                        style = MaterialTheme.typography.labelMedium,
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp),
                                    )
                                }
                            }
                        }
                    }
                    if (tldrPoints.size >= 2) {
                        item {
                            Surface(
                                onClick = { showTldr = !showTldr },
                                shape = RoundedCornerShape(16.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                        Text(
                                            "⚡ Resumo rápido (${tldrPoints.size} pontos)",
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 13.sp,
                                            color = MaterialTheme.colorScheme.primary,
                                        )
                                        Text(
                                            if (showTldr) "Ocultar" else "Ler em 10s",
                                            fontSize = 11.sp,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                    if (showTldr) {
                                        tldrPoints.forEach { pt ->
                                            Text("• $pt", fontSize = 13.sp, lineHeight = 19.sp, color = MaterialTheme.colorScheme.onSurface)
                                        }
                                    }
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
                        itemsIndexed(paragraphs) { idx, p ->
                            val isActive = speaking && currentChunk == idx + 1
                            Text(
                                p,
                                style = MaterialTheme.typography.bodyLarge.copy(
                                    fontSize = bodySize,
                                    fontWeight = if (isActive) FontWeight.Medium else FontWeight.Normal,
                                ),
                                color = if (isActive) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                                lineHeight = bodyLine,
                            )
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
                                        tl("Conteúdo resumido ou restrito pelo portal de origem."),
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                    Spacer(Modifier.height(10.dp))
                                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                        Button(onClick = { webMode = true }) {
                                            Text(tl("Abrir no modo Web"))
                                        }
                                        OutlinedButton(onClick = { openLink(context, article.link) }) {
                                            Icon(Icons.Outlined.OpenInBrowser, null)
                                            Spacer(Modifier.width(6.dp))
                                            Text(tl("Navegador"))
                                        }
                                    }
                                }
                            }
                        }
                    }
                    // v0.17 — chegou ao fim de uma notícia salva: oferece tirar da lista.
                    if (saved) {
                        item {
                            Surface(
                                shape = RoundedCornerShape(18.dp),
                                color = LocalNewsColors.current.card,
                                modifier = Modifier.fillMaxWidth().padding(top = 16.dp),
                            ) {
                                Column(Modifier.padding(16.dp)) {
                                    Text(tl("Terminou de ler?"), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                                    Spacer(Modifier.height(4.dp))
                                    Text(
                                        tl("Esta notícia está nas suas salvas. Já marcamos como lida."),
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                    Spacer(Modifier.height(10.dp))
                                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                        Button(onClick = {
                                            Store.removeSaved(article)
                                            saved = false
                                            toastSaved(context, false)
                                        }) { Text(tl("Remover das salvas")) }
                                        OutlinedButton(onClick = onBack) { Text(tl("Manter e voltar")) }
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
