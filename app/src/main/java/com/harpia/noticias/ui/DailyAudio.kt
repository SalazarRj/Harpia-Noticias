package com.harpia.noticias.ui

import android.media.MediaPlayer
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.outlined.Headphones
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.harpia.noticias.data.Api
import com.harpia.noticias.data.ApiX
import com.harpia.noticias.data.DailyAudio
import com.harpia.noticias.data.Store
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import java.io.File
import java.util.concurrent.ConcurrentHashMap
import kotlin.coroutines.resume

/*
 * v0.15 — "Harpia em 5 minutos": manchetes, clima, mercado e seus times, narrados.
 * Grátis: versão curta com a voz do aparelho. Pro: versão completa e voz neural (quando configurada no Worker).
 */

@Composable
fun DailyAudioCard(onOpen: () -> Unit, modifier: Modifier = Modifier) {
    Surface(onClick = onOpen, shape = RoundedCornerShape(20.dp), color = LocalNewsColors.current.card, modifier = modifier.fillMaxWidth()) {
        Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier.size(44.dp).background(MaterialTheme.colorScheme.primary, CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.Filled.PlayArrow, "Ouvir", tint = MaterialTheme.colorScheme.onPrimary)
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(tl("Harpia em 5 minutos"), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                Text(tl("Ouça as manchetes, o clima, o mercado e o seu time"), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Icon(Icons.Outlined.Headphones, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

private const val DAILY_PREFS = "daily_audio"

private fun saveDailyCache(context: android.content.Context, a: DailyAudio) {
    val arr = org.json.JSONArray()
    a.paragraphs.forEach { p -> arr.put(org.json.JSONObject().put("kind", p.kind).put("title", p.title).put("text", p.text).put("link", p.link)) }
    val o = org.json.JSONObject().put("title", a.title).put("paragraphs", arr).put("saved_at", System.currentTimeMillis())
    context.getSharedPreferences(DAILY_PREFS, android.content.Context.MODE_PRIVATE).edit().putString("last", o.toString()).apply()
}

private fun loadDailyCache(context: android.content.Context): DailyAudio? {
    val raw = context.getSharedPreferences(DAILY_PREFS, android.content.Context.MODE_PRIVATE).getString("last", null) ?: return null
    val o = runCatching { org.json.JSONObject(raw) }.getOrNull() ?: return null
    // só reaproveita o resumo do mesmo dia
    if (System.currentTimeMillis() - o.optLong("saved_at") > 18 * 3600_000L) return null
    val arr = o.optJSONArray("paragraphs") ?: return null
    return DailyAudio(
        title = o.optString("title"),
        paragraphs = (0 until arr.length()).mapNotNull { i ->
            arr.optJSONObject(i)?.let { com.harpia.noticias.data.AudioParagraph(it.optString("kind"), it.optString("title"), it.optString("text"), it.optString("link")) }
        },
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DailyAudioScreen(lat: Double?, lon: Double?, onBack: () -> Unit, onPro: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var audio by remember { mutableStateOf<DailyAudio?>(null) }
    var loading by remember { mutableStateOf(true) }
    var offlineCopy by remember { mutableStateOf(false) }
    var current by remember { mutableIntStateOf(-1) }
    var localPlaying by remember { mutableStateOf(false) }
    var localJob by remember { mutableStateOf<Job?>(null) }
    var tts by remember { mutableStateOf<TextToSpeech?>(null) }
    var ttsReady by remember { mutableStateOf(false) }
    var usingDeviceVoice by remember { mutableStateOf(false) }
    var downloading by remember { mutableStateOf(false) }
    var downloaded by remember { mutableIntStateOf(0) }
    val waits = remember { ConcurrentHashMap<String, CompletableDeferred<Unit>>() }
    val narrator = remember { NarrationPlayer(context, scope) }

    val isPro = Store.isPro.value
    val freeCount = Store.proConfig.value.freeAudioParagraphs.coerceAtLeast(2)
    val voice = Store.ttsVoiceGender.value

    LaunchedEffect(Unit) {
        val fresh = runCatching { ApiX.dailyAudio(Store.favoriteTeams.value.toList(), lat, lon) }.getOrNull()
        if (fresh != null && fresh.paragraphs.isNotEmpty()) {
            audio = fresh
            saveDailyCache(context, fresh)
        } else {
            audio = loadDailyCache(context)
            offlineCopy = audio != null
        }
        loading = false
    }

    DisposableEffect(Unit) {
        var engine: TextToSpeech? = null
        val listener = TextToSpeech.OnInitListener { st ->
            if (st == TextToSpeech.SUCCESS) {
                engine?.language = I18n.ttsLocale()
                engine?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                    override fun onStart(utteranceId: String?) {}
                    override fun onDone(utteranceId: String?) { utteranceId?.let { waits.remove(it)?.complete(Unit) } }
                    @Deprecated("Deprecated in Java")
                    override fun onError(utteranceId: String?) { utteranceId?.let { waits.remove(it)?.complete(Unit) } }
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
    val texts = allowed.map { it.text }
    val playing = narrator.playing || localPlaying
    val shownIndex = if (narrator.index >= 0) narrator.index else current

    // Quantos blocos já estão no aparelho (para ouvir sem internet)
    LaunchedEffect(texts, voice, downloading) {
        downloaded = texts.count { NarrationPlayer.cached(context, it, voice) != null }
    }

    suspend fun speakLocal(text: String, id: String) {
        val engine = tts ?: return
        if (!ttsReady) return
        val d = CompletableDeferred<Unit>()
        waits[id] = d
        engine.setSpeechRate(1.0f)
        engine.speak(text, TextToSpeech.QUEUE_FLUSH, null, id)
        d.await()
    }

    fun stop() {
        narrator.stop()
        localJob?.cancel()
        localJob = null
        tts?.stop()
        waits.values.forEach { it.complete(Unit) }
        waits.clear()
        localPlaying = false
    }

    fun playLocalFrom(start: Int) {
        usingDeviceVoice = true
        localPlaying = true
        localJob = scope.launch {
            for (i in start.coerceAtLeast(0) until texts.size) {
                current = i
                speakLocal(texts[i], "daily_$i")
            }
            localPlaying = false
            current = -1
        }
    }

    fun playFrom(start: Int) {
        stop()
        if (texts.isEmpty()) return
        usingDeviceVoice = false
        narrator.play(
            texts = texts,
            start = start,
            voice = voice,
            onIndex = { current = it },
            onFallback = { i -> playLocalFrom(i) },
            onFinished = { current = -1 },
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

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(containerColor = LocalNewsColors.current.card),
                navigationIcon = { IconButton(onClick = { stop(); onBack() }) { Icon(Icons.Filled.ArrowBack, "Voltar") } },
                title = { Text(tl("Harpia em 5 minutos"), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold) },
            )
        },
    ) { pad ->
        LazyColumn(
            Modifier.fillMaxSize().padding(pad),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item(key = "player") {
                Surface(shape = RoundedCornerShape(24.dp), color = MaterialTheme.colorScheme.secondaryContainer, modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(18.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(audio?.title ?: tl("Preparando o seu resumo…"), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                        if (loading) {
                            CircularProgressIndicator()
                        } else {
                            FilledIconButton(
                                onClick = { if (playing) stop() else playFrom(if (shownIndex in texts.indices) shownIndex else 0) },
                                enabled = texts.isNotEmpty(),
                                modifier = Modifier.size(68.dp),
                            ) {
                                Icon(if (playing) Icons.Filled.Pause else Icons.Filled.PlayArrow, if (playing) "Pausar" else "Ouvir", Modifier.size(36.dp))
                            }
                            Text(
                                (if (usingDeviceVoice) "Voz do aparelho (voz natural indisponível agora)" else "Voz natural") +
                                    (if (isPro) " · versão completa" else " · versão curta, ${allowed.size} de ${all.size} blocos"),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            if (offlineCopy) {
                                Text(tl("Sem internet: mostrando o último resumo baixado."), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                            }
                            androidx.compose.material3.OutlinedButton(
                                onClick = { downloadAll() },
                                enabled = !downloading && texts.isNotEmpty() && downloaded < texts.size,
                            ) {
                                Text(
                                    when {
                                        downloading -> "Baixando… $downloaded de ${texts.size}"
                                        texts.isNotEmpty() && downloaded >= texts.size -> "✓ Pronto para ouvir offline"
                                        else -> "Baixar para ouvir offline"
                                    },
                                )
                            }
                        }
                    }
                }
            }
            if (!loading && audio == null) {
                item(key = "err") { MessageState(tl("Não deu para montar o resumo"), tl("Verifique a conexão e tente de novo.")) }
            }
            itemsIndexed(all, key = { i, _ -> "p_$i" }) { i, p ->
                val locked = i >= allowed.size
                val active = i == shownIndex
                Surface(
                    onClick = { if (!locked) playFrom(i) },
                    shape = RoundedCornerShape(18.dp),
                    color = if (active) MaterialTheme.colorScheme.primary.copy(alpha = 0.12f) else LocalNewsColors.current.card,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(Modifier.padding(14.dp), verticalAlignment = Alignment.Top) {
                        Icon(
                            if (locked) Icons.Outlined.Lock else if (active && playing) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                            null,
                            Modifier.size(18.dp),
                            tint = if (locked) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.primary,
                        )
                        Spacer(Modifier.width(10.dp))
                        Column(Modifier.weight(1f)) {
                            if (p.title.isNotBlank()) Text(p.title, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                            Text(
                                p.text,
                                style = MaterialTheme.typography.bodyMedium,
                                color = if (locked) Color.Gray else MaterialTheme.colorScheme.onSurface,
                                maxLines = if (locked) 2 else Int.MAX_VALUE,
                            )
                        }
                    }
                }
            }
            if (!isPro && all.size > allowed.size) {
                item(key = "upsell") {
                    Surface(shape = RoundedCornerShape(20.dp), color = LocalNewsColors.current.highlight, modifier = Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(tl("Ouça a versão completa"), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                            Text(tl("Com o Pro você ouve todas as manchetes, o mercado e os seus times."), style = MaterialTheme.typography.bodySmall)
                            Button(onClick = { stop(); onPro() }) { Text(tl("Conhecer o Harpia Pro")) }
                        }
                    }
                }
            }
            item(key = "space") { Spacer(Modifier.height(16.dp)) }
        }
    }
}
