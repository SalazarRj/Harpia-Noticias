package com.harpia.noticias.ui

import android.os.Handler
import android.os.Looper
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.outlined.Headphones
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.harpia.noticias.data.ApiX
import com.harpia.noticias.data.DailyAudio
import com.harpia.noticias.data.Store
import com.harpia.noticias.push.AudioPlayerService
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicReference

/*
 * v0.39 — "Harpia em 5 minutos" em Glassmorphism:
 *  - Troca de velocidade ao vivo SEM voltar o áudio do zero (onRangeStart + offset real no TTS local);
 *  - Acompanhamento da leitura ao vivo na tela (auto-scroll + destaque do trecho/palavra atual);
 *  - Player flutuante em vidro fosco no rodapé e "Seus assuntos" em modal compacto no topo.
 */

@Composable
fun DailyAudioCard(onOpen: () -> Unit, modifier: Modifier = Modifier) {
    val g = glassPalette()
    GlassCard(
        onClick = onOpen,
        shape = RoundedCornerShape(20.dp),
        modifier = modifier.fillMaxWidth(),
    ) {
        Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier
                    .size(44.dp)
                    .clip(CircleShape)
                    .background(Brush.radialGradient(listOf(g.accent.copy(alpha = 0.38f), g.accentSoft))),
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.Filled.PlayArrow, "Ouvir", tint = g.accent, modifier = Modifier.size(26.dp))
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(tl("Harpia em 5 minutos"), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, color = g.textPrimary)
                Text(tl("Ouça as manchetes, o clima, o mercado e o seu time"), style = MaterialTheme.typography.bodySmall, color = g.textMuted)
            }
            Icon(Icons.Outlined.Headphones, null, tint = g.accent.copy(alpha = 0.8f))
        }
    }
}

private const val DAILY_PREFS = "daily_audio"
private val AUDIO_SPEEDS = listOf(1.0f, 1.25f, 1.5f, 1.75f, 2.0f)

private fun formatSpeed(v: Float): String = when {
    v <= 1.05f -> "1,0x"
    v <= 1.30f -> "1,25x"
    v <= 1.55f -> "1,5x"
    v <= 1.80f -> "1,75x"
    else -> "2,0x"
}

/** Remove emojis, notas musicais (ex.: 🎵 "colcheia") e símbolos decorativos para o TTS e cards. */
private fun sanitizeForTts(raw: String): String {
    if (raw.isBlank()) return ""
    val sb = StringBuilder(raw.length)
    var i = 0
    while (i < raw.length) {
        val cp = raw.codePointAt(i)
        val step = Character.charCount(cp)
        val isAllowedSymbol = cp == 0x00B0 || cp == 0x2103 || cp == 0x2109
        val isEmojiOrSymbol = !isAllowedSymbol && (
            cp in 0x1F000..0x1FAFF ||
                cp in 0x2600..0x27BF ||
                cp in 0x2300..0x23FF ||
                cp in 0x2B00..0x2BFF ||
                cp == 0xFE0E || cp == 0xFE0F || cp == 0x200D ||
                Character.getType(cp) == Character.OTHER_SYMBOL.toInt()
            )
        if (isEmojiOrSymbol) {
            sb.append(' ')
        } else {
            sb.appendCodePoint(cp)
        }
        i += step
    }
    return sb.toString()
        .replace(Regex("""[•▪▸►▶★☆✦✧◆◇○●■□▲△▼▽|¦~^_]+"""), " ")
        .replace(Regex("""(?<!\d)\s*[—–]\s*(?!\d)"""), ", ")
        .replace(Regex("""^[,;:\s]+"""), "")
        .replace(Regex("""\s+([.,!?;:])"""), "$1")
        .replace(Regex("""\.{4,}"""), "...")
        .replace(Regex("""([,!?;:])\1+"""), "$1")
        .replace(Regex("""\s+"""), " ")
        .trim()
}

private fun saveDailyCache(context: android.content.Context, a: DailyAudio) {
    val arr = org.json.JSONArray()
    a.paragraphs.forEach { p -> arr.put(org.json.JSONObject().put("kind", p.kind).put("title", p.title).put("text", p.text).put("link", p.link).put("headline", p.headline)) }
    val o = org.json.JSONObject().put("title", a.title).put("paragraphs", arr).put("saved_at", System.currentTimeMillis())
        .put("topics", com.harpia.noticias.data.dailyTopicsKey())
    context.getSharedPreferences(DAILY_PREFS, android.content.Context.MODE_PRIVATE).edit().putString("last", o.toString()).apply()
}

private fun loadDailyCache(context: android.content.Context): DailyAudio? {
    val raw = context.getSharedPreferences(DAILY_PREFS, android.content.Context.MODE_PRIVATE).getString("last", null) ?: return null
    val o = runCatching { org.json.JSONObject(raw) }.getOrNull() ?: return null
    if (System.currentTimeMillis() - o.optLong("saved_at") > 18 * 3600_000L) return null
    if (o.has("topics") && o.optString("topics") != com.harpia.noticias.data.dailyTopicsKey()) return null
    val arr = o.optJSONArray("paragraphs") ?: return null
    return DailyAudio(
        title = o.optString("title"),
        paragraphs = (0 until arr.length()).mapNotNull { i ->
            arr.optJSONObject(i)?.let { com.harpia.noticias.data.AudioParagraph(it.optString("kind"), it.optString("title"), it.optString("text"), it.optString("link"), it.optString("headline")) }
        },
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DailyAudioScreen(lat: Double?, lon: Double?, onBack: () -> Unit, onPro: () -> Unit) {
    val g = glassPalette()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val mainHandler = remember { Handler(Looper.getMainLooper()) }
    val listState = rememberLazyListState()

    var audio by remember { mutableStateOf<DailyAudio?>(null) }
    var loading by remember { mutableStateOf(true) }
    var offlineCopy by remember { mutableStateOf(false) }
    var current by remember { mutableIntStateOf(-1) }
    var localPlaying by remember { mutableStateOf(false) }
    var localJob by remember { mutableStateOf<Job?>(null) }
    var tts by remember { mutableStateOf<TextToSpeech?>(null) }
    var ttsReady by remember { mutableStateOf(false) }
    var usingDeviceVoice by remember { mutableStateOf(false) }
    var showVoicePicker by remember { mutableStateOf(false) }
    var showTopicsDialog by remember { mutableStateOf(false) }
    var downloading by remember { mutableStateOf(false) }
    var downloaded by remember { mutableIntStateOf(0) }

    // v0.39 — rastreamento da posição exata da leitura no bloco atual (sem voltar do zero ao acelerar)
    var spokenStart by remember { mutableIntStateOf(0) }
    var spokenEnd by remember { mutableIntStateOf(0) }
    val activeUtteranceId = remember { AtomicReference("") }
    val utteranceBaseOffsets = remember { ConcurrentHashMap<String, Int>() }
    val waits = remember { ConcurrentHashMap<String, CompletableDeferred<Unit>>() }
    val narrator = remember { NarrationPlayer(context, scope) }

    val isPro = Store.isPro.value
    val freeCount = Store.proConfig.value.freeAudioParagraphs.coerceAtLeast(2)
    val voice = Store.ttsVoiceGender.value
    val speed = Store.audioSpeed.value
    LaunchedEffect(speed) { narrator.speed = speed }

    var reloadTick by remember { mutableIntStateOf(0) }
    var loadedTopics by remember { mutableStateOf(com.harpia.noticias.data.dailyTopicsKey()) }
    LaunchedEffect(reloadTick) {
        loading = true
        loadedTopics = com.harpia.noticias.data.dailyTopicsKey()
        val fresh = runCatching { ApiX.dailyAudio(Store.favoriteTeams.value.toList(), lat, lon) }.getOrNull()
        if (fresh != null && fresh.paragraphs.isNotEmpty()) {
            audio = fresh
            offlineCopy = false
            saveDailyCache(context, fresh)
        } else {
            audio = loadDailyCache(context) ?: audio
            offlineCopy = audio != null
        }
        loading = false
    }

    DisposableEffect(Unit) {
        var engine: TextToSpeech? = null
        val listener = TextToSpeech.OnInitListener { st ->
            if (st == TextToSpeech.SUCCESS) {
                engine?.language = I18n.ttsLocale()
                applySavedOrBestVoice(engine)
                engine?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                    override fun onStart(utteranceId: String?) {}
                    override fun onRangeStart(utteranceId: String?, start: Int, end: Int, frame: Int) {
                        if (utteranceId == null || utteranceId != activeUtteranceId.get()) return
                        val base = utteranceBaseOffsets[utteranceId] ?: 0
                        mainHandler.post {
                            if (utteranceId == activeUtteranceId.get()) {
                                spokenStart = base + start
                                spokenEnd = base + end
                            }
                        }
                    }
                    override fun onDone(utteranceId: String?) {
                        utteranceId?.let {
                            utteranceBaseOffsets.remove(it)
                            waits.remove(it)?.complete(Unit)
                        }
                    }
                    @Deprecated("Deprecated in Java")
                    override fun onError(utteranceId: String?) {
                        utteranceId?.let {
                            utteranceBaseOffsets.remove(it)
                            waits.remove(it)?.complete(Unit)
                        }
                    }
                })
                ttsReady = true
            }
        }
        engine = runCatching { TextToSpeech(context.applicationContext, listener, "com.google.android.tts") }
            .getOrElse { TextToSpeech(context.applicationContext, listener) }
        tts = engine
        onDispose {
            narrator.stop()
            engine.stop()
            engine.shutdown()
        }
    }

    val all = audio?.paragraphs.orEmpty()
    val allowed = if (isPro) all else all.take(freeCount)
    val texts = remember(allowed) { allowed.map { sanitizeForTts(it.text) } }
    val playing = narrator.playing || localPlaying
    val shownIndex = if (narrator.index >= 0) narrator.index else current

    // Auto-scroll suave acompanhando o bloco que está sendo lido
    LaunchedEffect(shownIndex) {
        if (shownIndex in all.indices) {
            runCatching { listState.animateScrollToItem(shownIndex) }
        }
    }

    // v0.53 — Sincroniza controles de mídia na barra de notificações e tela bloqueada
    LaunchedEffect(playing, shownIndex, allowed.size) {
        if (playing && allowed.isNotEmpty()) {
            val curTitle = allowed.getOrNull(shownIndex)?.title?.ifBlank { "Resumo do dia" } ?: "Resumo do dia"
            AudioPlayerService.sync(
                context = context,
                title = "Harpia em 5 minutos",
                subtitle = "$curTitle · ${shownIndex + 1}/${allowed.size}",
                playing = true,
            )
        }
    }

    LaunchedEffect(texts, voice, downloading) {
        downloaded = texts.count { NarrationPlayer.cached(context, it, voice) != null }
    }

    fun splitSentencesWithRanges(text: String): List<IntRange> {
        val out = mutableListOf<IntRange>()
        var start = 0
        var i = 0
        while (i < text.length) {
            val ch = text[i]
            val isEnd = (ch == '.' || ch == '!' || ch == '?') && (i + 1 >= text.length || text[i + 1].isWhitespace())
            if (isEnd) {
                var end = i + 1
                while (end < text.length && (text[end] == '.' || text[end] == '!' || text[end] == '?')) end++
                while (start < end && text[start].isWhitespace()) start++
                if (end > start) out += start until end
                start = end
                i = end
            } else {
                i++
            }
        }
        while (start < text.length && text[start].isWhitespace()) start++
        if (start < text.length) out += start until text.length
        return out
    }

    suspend fun speakLocal(fullText: String, id: String, startOffset: Int = 0) {
        var waited = 0
        while ((!ttsReady || tts == null) && waited < 2000) {
            kotlinx.coroutines.delay(100)
            waited += 100
        }
        val engine = tts ?: return
        if (!ttsReady) return
        val clean = sanitizeForTts(fullText)
        if (clean.isBlank()) return
        val sentences = splitSentencesWithRanges(clean)
        if (sentences.isEmpty()) return
        val startSentIdx = sentences.indexOfFirst { it.last >= startOffset }.coerceAtLeast(0)
        val chosenVoice = applySavedOrBestVoice(engine)
        val isOnlineVoice = chosenVoice?.isNetworkConnectionRequired == true

        for (sIdx in startSentIdx until sentences.size) {
            val range = sentences[sIdx]
            val rawSentence = clean.substring(range.first, range.last + 1)
            val speechSentence = formatTextForSpeech(rawSentence)
            if (speechSentence.isBlank()) continue

            val subId = "${id}_s$sIdx"
            val d = CompletableDeferred<Unit>()
            waits[subId] = d
            val spd = Store.audioSpeed.value.coerceIn(0.75f, 2.0f)
            engine.setSpeechRate(spd)

            // Em vozes online do Google (ou quando data expandiu o texto falado), sincronizamos
            // palavra a palavra dentro dos limites exatos da frase ativa para nunca desalinhar!
            val usePacedTicker = isOnlineVoice || speechSentence.length != rawSentence.length
            if (usePacedTicker) {
                activeUtteranceId.set("")
                spokenStart = range.first
                spokenEnd = (range.first + 1).coerceAtMost(range.last + 1)
            } else {
                utteranceBaseOffsets[subId] = range.first
                activeUtteranceId.set(subId)
                spokenStart = range.first
                spokenEnd = range.first
            }

            val status = engine.speak(speechSentence, TextToSpeech.QUEUE_FLUSH, null, subId)
            if (status != TextToSpeech.SUCCESS) {
                utteranceBaseOffsets.remove(subId)
                waits.remove(subId)
                continue
            }

            if (usePacedTicker) {
                val words = Regex("""\S+""").findAll(rawSentence).map { (range.first + it.range.first)..(range.first + it.range.last + 1) }.toList()
                val estDurationMs = ((speechSentence.length / (13.8f * spd)) * 1000f).toLong().coerceAtLeast(600L)
                val ticker = scope.launch {
                    if (words.isEmpty()) return@launch
                    val perWordMs = (estDurationMs / words.size).coerceIn(110L, 650L)
                    for (wr in words) {
                        if (d.isCompleted) break
                        spokenStart = wr.first
                        spokenEnd = wr.last
                        kotlinx.coroutines.delay(perWordMs)
                    }
                }
                try {
                    d.await()
                } finally {
                    ticker.cancel()
                }
                spokenStart = range.first
                spokenEnd = range.last + 1
            } else {
                d.await()
            }
        }
    }

    fun stop(resetPosition: Boolean = false) {
        narrator.stop()
        localJob?.cancel()
        localJob = null
        activeUtteranceId.set("")
        tts?.stop()
        utteranceBaseOffsets.clear()
        waits.values.forEach { it.complete(Unit) }
        waits.clear()
        localPlaying = false
        if (resetPosition) {
            current = -1
            spokenStart = 0
            spokenEnd = 0
        }
    }

    fun playLocalFrom(start: Int, initialOffset: Int = 0) {
        localJob?.cancel()
        activeUtteranceId.set("")
        tts?.stop()
        utteranceBaseOffsets.clear()
        waits.values.forEach { it.complete(Unit) }
        waits.clear()
        usingDeviceVoice = true
        localPlaying = true
        localJob = scope.launch {
            for (i in start.coerceAtLeast(0) until texts.size) {
                current = i
                val offsetForBlock = if (i == start) initialOffset else 0
                speakLocal(texts[i], "daily_${i}_${System.nanoTime()}", offsetForBlock)
            }
            localPlaying = false
            activeUtteranceId.set("")
            current = -1
            spokenStart = 0
            spokenEnd = 0
        }
    }

    fun playFrom(start: Int, initialOffset: Int = 0) {
        stop(resetPosition = false)
        if (texts.isEmpty()) return
        if (initialOffset > 0 || Store.preferredVoiceName.value.isNotBlank()) {
            // Usa diretamente a voz salva do celular (sem delay de fallback)
            playLocalFrom(start, initialOffset)
            return
        }
        usingDeviceVoice = false
        spokenStart = 0
        spokenEnd = 0
        narrator.speed = Store.audioSpeed.value
        narrator.play(
            texts = texts,
            start = start,
            voice = voice,
            onIndex = {
                current = it
                spokenStart = 0
                spokenEnd = 0
            },
            onFallback = { i -> playLocalFrom(i, 0) },
            onFinished = {
                current = -1
                spokenStart = 0
                spokenEnd = 0
            },
        )
    }

    fun downloadAll() {
        if (downloading || texts.isEmpty()) return
        downloading = true
        scope.launch {
            var ok = 0
            for (t in texts) {
                if (NarrationPlayer.fetch(context, t, voice) != null) ok++
                downloaded = ok
            }
            downloading = false
        }
    }

    if (showVoicePicker) {
        VoicePickerDialog(
            tts = tts,
            onDismiss = { showVoicePicker = false },
            onSelected = {
                if (localPlaying) playLocalFrom(current.coerceAtLeast(0), spokenStart)
            },
        )
    }

    if (showTopicsDialog) {
        val currentKey = com.harpia.noticias.data.dailyTopicsKey()
        Dialog(
            onDismissRequest = { showTopicsDialog = false },
            properties = DialogProperties(usePlatformDefaultWidth = false),
        ) {
            Surface(
                shape = RoundedCornerShape(24.dp),
                color = g.bgMid.copy(alpha = 0.96f),
                border = BorderStroke(1.dp, g.borderActive.copy(alpha = 0.55f)),
                modifier = Modifier.fillMaxWidth().padding(horizontal = 18.dp),
            ) {
                Column(
                    Modifier
                        .padding(20.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text(tl("Seus assuntos"), color = g.textPrimary, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                    Text(
                        tl("O resumo fala só do que você marcar aqui. Vale também para os alertas da redação."),
                        color = g.textMuted,
                        fontSize = 12.sp,
                    )
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        dynamicInterestOptions().forEach { opt ->
                            val sel = opt.id in Store.userInterests.value
                            FilterChip(
                                selected = sel,
                                onClick = { Store.toggleUserInterest(opt.id) },
                                label = { Text(opt.label, fontSize = 12.sp) },
                                shape = RoundedCornerShape(50),
                            )
                        }
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                        TextButton(onClick = { showTopicsDialog = false }) { Text(tl("Fechar"), color = g.textMuted) }
                        if (currentKey != loadedTopics && !loading) {
                            Spacer(Modifier.width(8.dp))
                            Button(onClick = {
                                showTopicsDialog = false
                                stop(resetPosition = true)
                                reloadTick++
                            }) {
                                Text(tl("Atualizar resumo"))
                            }
                        }
                    }
                }
            }
        }
    }

    val subtitleDate = remember(audio?.title) {
        audio?.title?.substringAfter("·", "")?.trim().orEmpty().replaceFirstChar { it.uppercase() }
    }
    val progressFrac = if (texts.isNotEmpty() && shownIndex >= 0) {
        ((shownIndex + 1).toFloat() / texts.size.toFloat()).coerceIn(0.05f, 1f)
    } else 0f

    DisposableEffect(allowed, shownIndex, playing, speed) {
        AudioPlayerService.callbacks = object : AudioPlayerService.Callbacks {
            override fun onToggle() {
                if (playing) {
                    stop(resetPosition = false)
                    val curTitle = allowed.getOrNull(shownIndex)?.title?.ifBlank { "Resumo do dia" } ?: "Resumo do dia"
                    AudioPlayerService.sync(context, "Harpia em 5 minutos", "$curTitle · ${shownIndex + 1}/${allowed.size.coerceAtLeast(1)}", false)
                } else {
                    playFrom(if (current in texts.indices) current else 0)
                }
            }
            override fun onNext() {
                val nxt = (shownIndex + 1).coerceAtMost((texts.size - 1).coerceAtLeast(0))
                playFrom(nxt)
            }
            override fun onPrev() {
                val prv = (shownIndex - 1).coerceAtLeast(0)
                playFrom(prv)
            }
            override fun onClose() {
                stop(resetPosition = true)
            }
        }
        onDispose {
            AudioPlayerService.callbacks = null
        }
    }

    GlassBackground {
        Box(Modifier.fillMaxSize()) {
            Column(Modifier.fillMaxSize().statusBarsPadding()) {
                // Header Glassmorphism compacto
                Row(
                    Modifier
                        .fillMaxWidth()
                        .padding(start = 8.dp, end = 16.dp, top = 8.dp, bottom = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IconButton(onClick = {
                        if (playing && texts.isNotEmpty()) {
                            val idxToContinue = shownIndex.coerceIn(0, texts.lastIndex)
                            val titlesList = allowed.map { it.title.ifBlank { "Resumo do dia" } }
                            stop(resetPosition = false)
                            AudioPlayerService.continueInBackground(context, titlesList, texts, idxToContinue, speed)
                        } else {
                            AudioPlayerService.stop(context)
                            stop(resetPosition = true)
                        }
                        onBack()
                    }) {
                        Icon(Icons.Filled.ArrowBack, "Voltar", tint = g.textPrimary)
                    }
                    Column(Modifier.weight(1f)) {
                        Text(
                            tl("Harpia em 5 minutos"),
                            color = g.textPrimary,
                            fontSize = 19.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        if (subtitleDate.isNotBlank()) {
                            Text(
                                subtitleDate,
                                color = g.textMuted,
                                fontSize = 12.sp,
                                maxLines = 1,
                            )
                        }
                    }
                    Spacer(Modifier.width(8.dp))
                    Surface(
                        onClick = { showTopicsDialog = true },
                        shape = RoundedCornerShape(50),
                        color = g.surface,
                        border = BorderStroke(1.dp, g.border),
                    ) {
                        Text(
                            tl("Seus assuntos"),
                            color = g.textPrimary,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                        )
                    }
                }

                if (loading) {
                    Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            CircularProgressIndicator(color = g.accent)
                            Text(tl("Preparando o seu resumo…"), color = g.textMuted, fontSize = 13.sp)
                        }
                    }
                } else {
                    LazyColumn(
                        state = listState,
                        modifier = Modifier.weight(1f).fillMaxWidth(),
                        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 168.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        if (audio == null) {
                            item(key = "err") {
                                MessageState(tl("Não deu para montar o resumo"), tl("Verifique a conexão e tente de novo."))
                            }
                        }
                        itemsIndexed(all, key = { i, _ -> "p_$i" }) { i, p ->
                            val locked = i >= allowed.size
                            val active = i == shownIndex
                            val cleanText = remember(p.text) { sanitizeForTts(p.text) }

                            GlassCard(
                                onClick = { if (!locked) playFrom(i, 0) },
                                active = active,
                                shape = RoundedCornerShape(22.dp),
                                borderWidth = if (active) 1.5.dp else 1.dp,
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Icon(
                                            if (locked) Icons.Outlined.Lock else if (active && playing) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                                            null,
                                            Modifier.size(16.dp),
                                            tint = if (locked) g.textMuted else if (active) g.accent else g.textSecondary,
                                        )
                                        Spacer(Modifier.width(8.dp))
                                        Text(
                                            p.title.ifBlank { if (i == 0) tl("Abertura") else tl("Notícia") },
                                            color = if (active) g.accent else g.textMuted,
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.Bold,
                                        )
                                        if (active && playing) {
                                            Spacer(Modifier.weight(1f))
                                            Text(
                                                tl("Lendo agora"),
                                                color = g.accent,
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.SemiBold,
                                            )
                                        }
                                    }

                                    // Acompanhamento visual da leitura ao vivo
                                    if (active && playing && usingDeviceVoice && spokenEnd > 0 && cleanText.isNotEmpty()) {
                                        val sStart = spokenStart.coerceIn(0, cleanText.length)
                                        val sEnd = spokenEnd.coerceIn(sStart, cleanText.length)
                                        val annotated = buildAnnotatedString {
                                            if (sStart > 0) {
                                                withStyle(SpanStyle(color = g.textPrimary, fontWeight = FontWeight.SemiBold)) {
                                                    append(cleanText.substring(0, sStart))
                                                }
                                            }
                                            if (sEnd > sStart) {
                                                withStyle(
                                                    SpanStyle(
                                                        color = g.accent,
                                                        fontWeight = FontWeight.ExtraBold,
                                                        background = g.accentSoft,
                                                    ),
                                                ) {
                                                    append(cleanText.substring(sStart, sEnd))
                                                }
                                            }
                                            if (sEnd < cleanText.length) {
                                                withStyle(SpanStyle(color = g.textMuted)) {
                                                    append(cleanText.substring(sEnd))
                                                }
                                            }
                                        }
                                        Text(
                                            text = annotated,
                                            fontSize = 16.sp,
                                            lineHeight = 23.sp,
                                        )
                                    } else {
                                        Text(
                                            text = cleanText,
                                            fontSize = if (active) 16.sp else 14.sp,
                                            lineHeight = if (active) 23.sp else 20.sp,
                                            fontWeight = if (active) FontWeight.Medium else FontWeight.Normal,
                                            color = when {
                                                locked -> g.textMuted.copy(alpha = 0.65f)
                                                active -> g.textPrimary
                                                else -> g.textSecondary.copy(alpha = 0.85f)
                                            },
                                            maxLines = if (locked) 2 else Int.MAX_VALUE,
                                        )
                                    }
                                }
                            }
                        }
                        if (!isPro && all.size > allowed.size) {
                            item(key = "upsell") {
                                GlassCard(active = true, shape = RoundedCornerShape(20.dp), modifier = Modifier.fillMaxWidth()) {
                                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Text(tl("Ouça a versão completa"), color = g.textPrimary, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                        Text(tl("Com o Pro você ouve todas as manchetes, o mercado e os seus times."), color = g.textSecondary, style = MaterialTheme.typography.bodySmall)
                                        Button(onClick = { stop(resetPosition = true); onPro() }) { Text(tl("Conhecer o Harpia Pro")) }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Player flutuante em vidro fosco (dock inferior)
            Surface(
                shape = RoundedCornerShape(28.dp),
                color = g.surfaceElevated.copy(alpha = 0.94f),
                border = BorderStroke(1.dp, g.borderActive.copy(alpha = 0.55f)),
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .padding(horizontal = 14.dp, vertical = 12.dp)
                    .fillMaxWidth(),
            ) {
                Column(Modifier.padding(horizontal = 16.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    // Barra fina de progresso em ciano
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .height(4.dp)
                            .clip(CircleShape)
                            .background(g.border),
                    ) {
                        Box(
                            Modifier
                                .fillMaxWidth(progressFrac)
                                .fillMaxHeight()
                                .clip(CircleShape)
                                .background(Brush.horizontalGradient(listOf(g.accent, Color(0xFF60A5FA)))),
                        )
                    }

                    // Controles principais: Voz · Velocidade · Play/Pause · Offline · WhatsApp
                    Row(
                        Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        // Voz
                        Surface(
                            onClick = { showVoicePicker = true },
                            shape = RoundedCornerShape(50),
                            color = if (Store.preferredVoiceName.value.isNotBlank()) g.surfaceActive else g.surface,
                            border = BorderStroke(1.dp, if (Store.preferredVoiceName.value.isNotBlank()) g.borderActive else g.border),
                        ) {
                            Row(
                                Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                Icon(Icons.Outlined.Mic, tl("Voz"), tint = g.textPrimary, modifier = Modifier.size(16.dp))
                                Text(tl("Voz"), color = g.textPrimary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                            }
                        }

                        // Velocidade (retoma do ponto exato sem reiniciar!)
                        Surface(
                            onClick = {
                                val curIdx = AUDIO_SPEEDS.indexOfFirst { kotlin.math.abs(it - speed) < 0.05f }
                                val next = AUDIO_SPEEDS[(curIdx + 1) % AUDIO_SPEEDS.size]
                                Store.setAudioSpeed(next)
                                narrator.speed = next
                                if (localPlaying) {
                                    playLocalFrom(current.coerceAtLeast(0), initialOffset = spokenStart)
                                }
                            },
                            shape = RoundedCornerShape(50),
                            color = if (speed > 1.05f) g.surfaceActive else g.surface,
                            border = BorderStroke(1.2.dp, if (speed > 1.05f) g.borderActive else g.border),
                        ) {
                            Text(
                                "⚡ ${formatSpeed(speed)}",
                                color = if (speed > 1.05f) g.accent else g.textPrimary,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 11.dp, vertical = 8.dp),
                            )
                        }

                        // Botão central Play / Pause
                        Surface(
                            onClick = {
                                if (playing) {
                                    stop(resetPosition = false)
                                } else {
                                    val idx = if (shownIndex in texts.indices) shownIndex else 0
                                    val resumeOffset = if (usingDeviceVoice && idx == current && spokenStart > 0) spokenStart else 0
                                    playFrom(idx, resumeOffset)
                                }
                            },
                            enabled = texts.isNotEmpty() && !loading,
                            shape = CircleShape,
                            color = g.surfaceActive,
                            border = BorderStroke(1.6.dp, g.borderActive),
                            modifier = Modifier.size(56.dp),
                        ) {
                            Box(
                                Modifier
                                    .fillMaxSize()
                                    .background(Brush.radialGradient(listOf(g.accent.copy(alpha = 0.42f), Color.Transparent))),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    if (playing) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                                    if (playing) "Pausar" else "Ouvir",
                                    tint = g.textPrimary,
                                    modifier = Modifier.size(30.dp),
                                )
                            }
                        }

                        // Offline download
                        val allOffline = texts.isNotEmpty() && downloaded >= texts.size
                        Surface(
                            onClick = { downloadAll() },
                            enabled = !downloading && texts.isNotEmpty() && !allOffline,
                            shape = CircleShape,
                            color = if (allOffline) g.surfaceActive else g.surface,
                            border = BorderStroke(1.dp, if (allOffline) g.borderActive else g.border),
                            modifier = Modifier.size(40.dp),
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                when {
                                    downloading -> CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = g.accent)
                                    allOffline -> Icon(Icons.Filled.Check, "Pronto offline", tint = g.accent, modifier = Modifier.size(18.dp))
                                    else -> Icon(Icons.Filled.Download, "Baixar offline", tint = g.textPrimary, modifier = Modifier.size(18.dp))
                                }
                            }
                        }

                        // WhatsApp share
                        Surface(
                            onClick = { audio?.let { shareDailyWhatsApp(context, it) } },
                            enabled = audio != null,
                            shape = CircleShape,
                            color = Color(0x3325D366),
                            border = BorderStroke(1.2.dp, Color(0xAA25D366)),
                            modifier = Modifier.size(40.dp),
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(Icons.AutoMirrored.Filled.Send, "Enviar no WhatsApp", tint = Color(0xFF4ADE80), modifier = Modifier.size(18.dp))
                            }
                        }
                    }

                    // Linha discreta de status (voz / versão / offline)
                    val statusText = buildString {
                        append(if (usingDeviceVoice) "Voz do aparelho" else "Voz natural")
                        append(if (isPro) " · versão completa" else " · ${allowed.size} de ${all.size} blocos")
                        if (downloading) append(" · baixando $downloaded/${texts.size}")
                        else if (offlineCopy) append(" · cópia offline")
                    }
                    Text(
                        statusText,
                        color = g.textMuted,
                        fontSize = 11.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.align(Alignment.CenterHorizontally),
                    )
                }
            }
        }
    }
}

/*
 * Texto do resumo para o WhatsApp: título, clima, manchetes com link, mercado e times,
 * e no fim o link para baixar o app.
 */
fun buildDailyWhatsAppText(a: DailyAudio): String {
    val sb = StringBuilder()
    sb.append("📰 *").append(a.title.ifBlank { "Harpia em 5 minutos" }).append("*\n")
    var newsHeaderDone = false
    var lastNewsHeader = ""
    val seenHeads = mutableSetOf<String>()
    a.paragraphs.forEach { p ->
        when (p.kind) {
            "weather" -> sb.append("\n☀️ *").append(tl("Clima")).append(":* ").append(sanitizeForTts(p.text).removePrefix("No clima: ").trim()).append("\n")
            "news" -> {
                val head = sanitizeForTts(p.headline.ifBlank { p.text.substringBefore(". ").removePrefix("Nas manchetes").trim(' ', '.') })
                if (head.isBlank() || !seenHeads.add(head.lowercase())) return@forEach
                val header = if (p.title.isNotBlank()) tl(p.title) else if (!newsHeaderDone) tl("Manchetes") else ""
                if (header.isNotBlank() && header != lastNewsHeader) {
                    sb.append("\n*").append(header).append("*\n")
                    lastNewsHeader = header
                    newsHeaderDone = true
                }
                sb.append("• ").append(head)
                if (p.link.isNotBlank()) sb.append("\n  ").append(p.link)
                sb.append("\n")
            }
            "market" -> if (Store.hasFinanceInterest()) sb.append("\n📈 *").append(tl("Mercado")).append(":* ").append(sanitizeForTts(p.text).removePrefix("No mercado: ").trim()).append("\n")
            "team" -> if (Store.hasSportsInterest()) sb.append("\n⚽ *").append(p.title).append(":* ").append(sanitizeForTts(p.text).substringAfter(": ", sanitizeForTts(p.text)).trim()).append("\n")
        }
    }
    sb.append("\n").append(tl("Ouça o resumo completo no app Harpia Notícias")).append(" 👇\n")
    sb.append(Store.workerUrl().trimEnd('/')).append("/baixar")
    return sb.toString()
}

fun shareDailyWhatsApp(context: android.content.Context, a: DailyAudio) {
    val text = buildDailyWhatsAppText(a)
    fun intentFor(pkg: String?) = android.content.Intent(android.content.Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(android.content.Intent.EXTRA_TEXT, text)
        if (pkg != null) setPackage(pkg)
        addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    for (pkg in listOf("com.whatsapp", "com.whatsapp.w4b")) {
        val ok = runCatching { context.startActivity(intentFor(pkg)); true }.getOrDefault(false)
        if (ok) return
    }
    runCatching {
        context.startActivity(
            android.content.Intent.createChooser(intentFor(null), tl("Enviar resumo")).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK),
        )
    }
}
