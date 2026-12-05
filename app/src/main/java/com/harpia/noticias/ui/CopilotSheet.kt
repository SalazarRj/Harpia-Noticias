package com.harpia.noticias.ui

import android.speech.tts.TextToSpeech
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.VolumeOff
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.outlined.Archive
import androidx.compose.material.icons.outlined.Article
import androidx.compose.material.icons.outlined.Cloud
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Headphones
import androidx.compose.material.icons.outlined.HelpOutline
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.Restore
import androidx.compose.material.icons.outlined.SportsSoccer
import androidx.compose.material.icons.outlined.Widgets
import androidx.compose.material.icons.outlined.TrendingUp
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.harpia.noticias.R
import com.harpia.noticias.data.Api
import com.harpia.noticias.data.Article
import com.harpia.noticias.data.CurrencyHistory
import com.harpia.noticias.data.FinanceData
import com.harpia.noticias.data.HomeData
import com.harpia.noticias.data.Store
import kotlinx.coroutines.launch
import java.util.Locale

/*
 * v0.42 — Harpia Copiloto Proativo (Exclusivo VIP ★):
 *  - Botão flutuante discreto fosco no canto inferior direito com contador de avisos;
 *  - Gatilhos determinísticos custo zero (meta de moeda/ação + mínima/máxima na janela configurável
 *    de 7d / 15d / 30d [padrão] / 90d, notícias ligadas aos ativos monitorados, clima/radar e time);
 *  - Modo híbrido com perguntas rápidas respondidas pelo Cloudflare Workers AI (/api/copilot/ask).
 */

private data class CopilotInsight(
    val id: String,
    val icon: ImageVector,
    val accent: Color,
    val message: String,
    val link: String = "",
    val primaryLabel: String,
    val onPrimary: () -> Unit,
    val secondaryLabel: String? = null,
    val onSecondary: (() -> Unit)? = null,
)

private data class CopilotTutorialStep(
    val shortLabel: String,
    val title: String,
    val icon: ImageVector,
    val body: String,
    val actionLabel: String,
    val onAction: () -> Unit,
)

@Composable
fun CopilotFab(
    badgeCount: Int,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val rimColor = Color(0xFF38BDF8).copy(alpha = 0.65f)
    Box(modifier) {
        Surface(
            onClick = onClick,
            shape = CircleShape,
            color = Color(0xFF0F172A),
            border = BorderStroke(1.5.dp, rimColor),
            shadowElevation = 8.dp,
            modifier = Modifier.size(56.dp),
        ) {
            Image(
                painter = painterResource(R.drawable.ic_copilot_harpia),
                contentDescription = "Harpia Copiloto",
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxWidth().clip(CircleShape),
            )
        }
        if (badgeCount > 0) {
            Box(
                Modifier
                    .align(Alignment.TopEnd)
                    .size(21.dp)
                    .clip(CircleShape)
                    .background(Color(0xFF38BDF8)),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    if (badgeCount > 9) "9+" else "$badgeCount",
                    color = Color(0xFF081426),
                    fontSize = 11.sp,
                    fontWeight = FontWeight.ExtraBold,
                )
            }
        }
    }
}

fun countProactiveInsights(home: HomeData?, finance: FinanceData?): Int {
    if (!Store.isVip()) return 0
    val dismissed = Store.copilotDismissedIds.value
    val readLinks = Store.readLinks.value
    var cnt = 0
    val prices = mutableMapOf<String, Double>()
    finance?.quotes?.forEach { prices[it.symbol.uppercase()] = it.value }
    finance?.movers?.forEach { prices[it.symbol.uppercase()] = it.value }
    val hitAlert = Store.priceAlerts.firstOrNull { al ->
        val p = prices[al.symbol.uppercase()] ?: return@firstOrNull false
        al.enabled && (if (al.isBuyBelow) p <= al.targetPrice * 1.015 else p >= al.targetPrice * 0.985)
    }
    if (hitAlert != null && "fin_alert_${hitAlert.id}" !in dismissed) cnt++
    val watchedTerms = buildList {
        Store.priceAlerts.forEach { add(it.symbol); add(it.name) }
        add("Dólar"); add("Petrobras"); add("PETR4"); add("Vale"); add("VALE3"); add("Bitcoin")
    }.map { it.trim() }.filter { it.length >= 3 }.distinct()
    val allArticles = (finance?.news.orEmpty() + home?.featured.orEmpty() + home?.latest.orEmpty()).distinctBy { it.link }
    val matchedArticle = allArticles.firstOrNull { art ->
        art.link !in readLinks && "fin_news_${art.link.hashCode()}" !in dismissed &&
            watchedTerms.any { term -> art.title.contains(term, ignoreCase = true) }
    }
    if (matchedArticle != null) cnt++
    val w = home?.weather
    val rainSoon = w?.hourly?.take(3)?.maxOfOrNull { it.rain } ?: 0
    val wKey = "weather_${w?.city.orEmpty()}_${w?.alert?.title ?: rainSoon}"
    if ((w?.alert != null || rainSoon >= 70) && wKey !in dismissed) cnt++
    val favTeam = Store.favoriteTeams.value.firstOrNull()
    if (!favTeam.isNullOrBlank() && "team_$favTeam" !in dismissed) cnt++
    return cnt
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CopilotSheetDialog(
    home: HomeData?,
    finance: FinanceData?,
    lat: Double?,
    lon: Double?,
    speakOnOpen: Boolean = false,
    triggeredAlertMessage: String = "",
    initialTutorial: Boolean = false,
    onDismiss: () -> Unit,
    onOpenPro: () -> Unit,
    onOpenFinance: () -> Unit,
    onOpenWeather: () -> Unit,
    onOpenMyTeam: () -> Unit,
    onOpenAudio: () -> Unit = {},
    onOpenProfile: () -> Unit = {},
    onOpenArticle: (Article) -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val colors = LocalNewsColors.current
    val subtleBorder = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)
    val isVip = Store.isVip()
    val windowDays = Store.copilotWindowDays.value
    val voiceOn = Store.copilotVoiceAlerts.value
    val userName = Store.userName.value.trim().ifBlank { "você" }

    var usdHist by remember { mutableStateOf<CurrencyHistory?>(null) }
    var question by remember { mutableStateOf("") }
    var asking by remember { mutableStateOf(false) }
    var aiAnswer by remember { mutableStateOf("") }
    var isSpeakingAnswer by remember { mutableStateOf(false) }
    var aiError by remember { mutableStateOf("") }
    var showArchived by remember { mutableStateOf(false) }
    var showTutorial by remember(initialTutorial) { mutableStateOf(initialTutorial) }
    var tutorialStep by remember { mutableIntStateOf(0) }

    val apiRange = when (windowDays) {
        7 -> "7d"
        15 -> "30d"
        90 -> "90d"
        else -> "30d"
    }

    LaunchedEffect(isVip, apiRange) {
        run {
            usdHist = runCatching { Api.currencyHistory("USD", apiRange) }.getOrNull()
        }
    }

    // TTS opcional para falar a saudação/meta quando aberto via notificação do Copiloto
    val mainHandler = remember { android.os.Handler(android.os.Looper.getMainLooper()) }
    var ttsEngine by remember { mutableStateOf<TextToSpeech?>(null) }
    var ttsReady by remember { mutableStateOf(false) }
    var ttsDisposed by remember { mutableStateOf(false) }
    var didSpeakOnOpen by remember { mutableStateOf(false) }
    DisposableEffect(Unit) {
        onDispose {
            ttsDisposed = true
            ttsReady = false
            runCatching { ttsEngine?.stop(); ttsEngine?.shutdown() }
            ttsEngine = null
        }
    }

    fun speakText(msg: String) {
        val spoken = formatTextForSpeech(msg)
        if (spoken.isBlank() || ttsDisposed) return
        runCatching {
            val existing = ttsEngine
            if (existing != null && ttsReady) {
                applySavedOrBestVoice(existing)
                existing.setSpeechRate(Store.audioSpeed.value)
                existing.speak(spoken, TextToSpeech.QUEUE_FLUSH, null, "copilot_msg")
            } else if (existing == null) {
                var eng: TextToSpeech? = null
                val listener = TextToSpeech.OnInitListener { st ->
                    if (ttsDisposed) {
                        runCatching { eng?.stop(); eng?.shutdown() }
                        return@OnInitListener
                    }
                    if (st == TextToSpeech.SUCCESS) {
                        eng?.language = I18n.ttsLocale()
                        applySavedOrBestVoice(eng)
                        eng?.setSpeechRate(Store.audioSpeed.value)
                        mainHandler.post { if (!ttsDisposed) ttsReady = true }
                        eng?.speak(spoken, TextToSpeech.QUEUE_FLUSH, null, "copilot_msg")
                    } else {
                        runCatching { eng?.shutdown() }
                        mainHandler.post {
                            if (ttsEngine === eng) {
                                ttsEngine = null
                                ttsReady = false
                            }
                        }
                    }
                }
                eng = runCatching { TextToSpeech(context.applicationContext, listener, "com.google.android.tts") }
                    .getOrElse { TextToSpeech(context.applicationContext, listener) }
                ttsEngine = eng
            }
        }
    }

    fun askCopilot(prompt: String) {
        val clean = prompt.trim()
        if (clean.isBlank() || asking) return
        asking = true
        aiError = ""
        scope.launch {
            val res = runCatching {
                Api.copilotAsk(
                    prompt = clean,
                    lat = lat,
                    lon = lon,
                    windowDays = windowDays,
                    teams = Store.favoriteTeams.value.toList(),
                )
            }
            asking = false
            res.onSuccess { reply ->
                aiAnswer = reply.answer
                question = ""
                if (voiceOn && reply.answer.isNotBlank()) {
                    isSpeakingAnswer = true
                    speakText(reply.answer)
                }
            }.onFailure { err ->
                aiError = err.message ?: "Não foi possível consultar o Copiloto agora."
            }
        }
    }

    // Monta os insights proativos determinísticos (custo R$ 0)
    val insights = mutableListOf<CopilotInsight>()
    if (isVip) {
        val prices = mutableMapOf<String, Double>()
        finance?.quotes?.forEach { prices[it.symbol.uppercase()] = it.value }
        finance?.movers?.forEach { prices[it.symbol.uppercase()] = it.value }

        // 0) Alerta disparado em segundo plano que acabou de abrir o Copiloto
        if (triggeredAlertMessage.isNotBlank()) {
            insights += CopilotInsight(
                id = "triggered_alert",
                icon = Icons.Outlined.TrendingUp,
                accent = colors.up,
                message = triggeredAlertMessage,
                primaryLabel = "Abrir Finanças",
                onPrimary = { onDismiss(); onOpenFinance() },
                secondaryLabel = "Simular no conversor",
                onSecondary = { onDismiss(); onOpenFinance() },
            )
        }

        // 1) Finanças — Meta atingida ou mínima histórica na janela configurada (7/15/30/90d)
        val hitAlert = Store.priceAlerts.firstOrNull { al ->
            val p = prices[al.symbol.uppercase()] ?: return@firstOrNull false
            al.enabled && (if (al.isBuyBelow) p <= al.targetPrice * 1.015 else p >= al.targetPrice * 0.985)
        }
        val usdVal = usdHist?.value ?: prices["USD"] ?: 0.0
        val usdMin = when {
            windowDays == 15 && (usdHist?.points?.size ?: 0) >= 4 -> {
                val pts = usdHist!!.points
                pts.takeLast((pts.size / 2).coerceAtLeast(2)).minOrNull() ?: usdHist!!.min
            }
            else -> usdHist?.min ?: 0.0
        }
        val usdNearLow = usdVal > 0 && usdMin > 0 && usdVal <= usdMin * 1.015

        if (hitAlert != null) {
            val p = prices[hitAlert.symbol.uppercase()] ?: hitAlert.targetPrice
            val fmt = String.format(Locale("pt", "BR"), "%,.2f", p)
            val kind = if (hitAlert.isBuyBelow) "meta de compra" else "meta de venda"
            val lowExtra = if (hitAlert.symbol.equals("USD", true) && usdNearLow) " e perto da mínima dos últimos $windowDays dias" else ""
            insights += CopilotInsight(
                id = "fin_alert_${hitAlert.id}",
                icon = Icons.Outlined.TrendingUp,
                accent = colors.up,
                message = "${hitAlert.name} (${hitAlert.symbol}) a R$ $fmt — atingiu sua $kind$lowExtra.",
                primaryLabel = "Simular no conversor",
                onPrimary = { onDismiss(); onOpenFinance() },
                secondaryLabel = "Ver gráfico",
                onSecondary = { onDismiss(); onOpenFinance() },
            )
        } else if (usdNearLow) {
            val fmt = String.format(Locale("pt", "BR"), "%,.2f", usdVal)
            insights += CopilotInsight(
                id = "usd_low",
                icon = Icons.Outlined.TrendingUp,
                accent = colors.up,
                message = "Dólar a R$ $fmt — próximo da mínima dos últimos $windowDays dias.",
                primaryLabel = "Simular no conversor",
                onPrimary = { onDismiss(); onOpenFinance() },
                secondaryLabel = "Ver gráfico",
                onSecondary = { onDismiss(); onOpenFinance() },
            )
        }

        // 2) Notícia conectada aos ativos monitorados
        val watchedTerms = buildList {
            Store.priceAlerts.forEach { add(it.symbol); add(it.name) }
            add("Dólar"); add("Petrobras"); add("PETR4"); add("Vale"); add("VALE3"); add("Bitcoin")
        }.map { it.trim() }.filter { it.length >= 3 }.distinct()
        val dismissedNow = Store.copilotDismissedIds.value
        val readLinksNow = Store.readLinks.value
        val allArticles = (finance?.news.orEmpty() + home?.featured.orEmpty() + home?.latest.orEmpty()).distinctBy { it.link }
        val matchedArticle = allArticles.firstOrNull { art ->
            art.link !in readLinksNow &&
                "fin_news_${art.link.hashCode()}" !in dismissedNow &&
                watchedTerms.any { term -> art.title.contains(term, ignoreCase = true) }
        }
        if (matchedArticle != null) {
            insights += CopilotInsight(
                id = "fin_news_${matchedArticle.link.hashCode()}",
                icon = Icons.Outlined.Article,
                accent = MaterialTheme.colorScheme.primary,
                message = "Notícia relevante para o seu radar: \"${matchedArticle.title}\"",
                link = matchedArticle.link,
                primaryLabel = "Ler agora",
                onPrimary = {
                    Store.markArticleOpened(matchedArticle)
                    onDismiss()
                    onOpenArticle(matchedArticle)
                },
                secondaryLabel = "Resumir em 15s",
                onSecondary = { askCopilot("Resuma em 2 frases diretas a notícia: ${matchedArticle.title}") },
            )
        }

        // 3) Clima & Radar
        val w = home?.weather
        val rainSoon = w?.hourly?.take(3)?.maxOfOrNull { it.rain } ?: 0
        val wKey = "weather_${w?.city.orEmpty()}_${w?.alert?.title ?: rainSoon}"
        if (w != null && (w.alert != null || rainSoon >= 70)) {
            val city = w.city.ifBlank { Store.manualCity.value.ifBlank { "sua região" } }
            val msg = if (w.alert != null) "${w.alert.title} em $city: ${w.alert.message}"
            else "Chance de $rainSoon% de chuva em $city nas próximas horas."
            insights += CopilotInsight(
                id = wKey,
                icon = Icons.Outlined.Cloud,
                accent = Color(0xFFF59E0B),
                message = msg,
                primaryLabel = "Abrir Radar",
                onPrimary = { onDismiss(); onOpenWeather() },
            )
        }

        // 4) Esportes / Meu Time
        val favTeam = Store.favoriteTeams.value.firstOrNull()
        if (!favTeam.isNullOrBlank()) {
            insights += CopilotInsight(
                id = "team_$favTeam",
                icon = Icons.Outlined.SportsSoccer,
                accent = colors.up,
                message = "Acompanhe próximos jogos, transmissão e placar ao vivo do $favTeam.",
                primaryLabel = "Abrir Meu Time",
                onPrimary = { onDismiss(); onOpenMyTeam() },
            )
        }

        val dismissedIds = Store.copilotDismissedIds.value
        insights.removeAll { it.id in dismissedIds }
    }

    LaunchedEffect(speakOnOpen, isVip, voiceOn) {
        if (isVip && speakOnOpen && voiceOn && !didSpeakOnOpen && insights.isNotEmpty()) {
            didSpeakOnOpen = true
            val greet = if (Store.userName.value.isNotBlank()) "Oi, ${Store.userName.value}! " else "Oi! "
            speakText(greet + insights.first().message)
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Box(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 16.dp)
                .navigationBarsPadding(),
            contentAlignment = Alignment.BottomCenter,
        ) {
            val textPri = MaterialTheme.colorScheme.onSurface
            val textSec = MaterialTheme.colorScheme.onSurfaceVariant
            val accentBlue = MaterialTheme.colorScheme.primary
            Surface(
                shape = RoundedCornerShape(26.dp),
                color = colors.card,
                contentColor = textPri,
                border = BorderStroke(1.dp, accentBlue.copy(alpha = 0.30f)),
                shadowElevation = 12.dp,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    Modifier
                        .fillMaxWidth()
                        .padding(18.dp),
                ) {
                    // Header com emblema oficial do Harpia Copiloto
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Surface(
                            shape = CircleShape,
                            color = Color(0xFF0F172A),
                            border = BorderStroke(1.2.dp, Color(0xFF38BDF8).copy(alpha = 0.6f)),
                            modifier = Modifier.size(42.dp),
                        ) {
                            Image(
                                painter = painterResource(R.drawable.ic_copilot_harpia),
                                contentDescription = null,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxWidth().clip(CircleShape),
                            )
                        }
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                                Text("Harpia Copiloto", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = textPri)
                                val tierBadge = when {
                                    isVip -> "VIP ★"
                                    Store.isPro.value -> "Pro ★"
                                    else -> "Gratuito"
                                }
                                val dailyLim = Store.copilotDailyLimit()
                                val remToday = (dailyLim - Store.copilotUsedToday.value).coerceAtLeast(0)
                                Surface(
                                    shape = RoundedCornerShape(50),
                                    color = accentBlue.copy(alpha = 0.16f),
                                    border = BorderStroke(1.dp, accentBlue.copy(alpha = 0.55f)),
                                ) {
                                    Text(
                                        tierBadge,
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = accentBlue,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                                    )
                                }
                            }
                            val dailyLimSub = Store.copilotDailyLimit()
                            val remTodaySub = (dailyLimSub - Store.copilotUsedToday.value).coerceAtLeast(0)
                            Text(
                                "Oi, $userName · $remTodaySub/$dailyLimSub perguntas hoje",
                                fontSize = 12.sp,
                                color = textSec,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        if (isVip) {
                            IconButton(
                                onClick = {
                                    val next = !voiceOn
                                    Store.setCopilotVoiceAlerts(next)
                                    if (!next) {
                                        runCatching { ttsEngine?.stop() }
                                    } else if (insights.isNotEmpty()) {
                                        speakText("Oi, $userName! ${insights.first().message}")
                                    }
                                },
                                modifier = Modifier.size(34.dp),
                            ) {
                                Icon(
                                    if (voiceOn) Icons.Filled.VolumeUp else Icons.Filled.VolumeOff,
                                    "Falar avisos em voz alta",
                                    tint = if (voiceOn) accentBlue else textSec,
                                    modifier = Modifier.size(20.dp),
                                )
                            }
                        }
                        IconButton(onClick = onDismiss, modifier = Modifier.size(34.dp)) {
                            Icon(Icons.Filled.Close, "Fechar", tint = textSec, modifier = Modifier.size(20.dp))
                        }
                    }

                    Spacer(Modifier.height(10.dp))

                    // Botão rápido "Como usar o app (Tutorial)" liberado para todos (custo R$ 0)
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Surface(
                            onClick = {
                                showTutorial = !showTutorial
                                if (!showTutorial) runCatching { ttsEngine?.stop() }
                            },
                            shape = RoundedCornerShape(50),
                            color = if (showTutorial) accentBlue.copy(alpha = 0.22f) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
                            border = BorderStroke(1.dp, if (showTutorial) accentBlue else subtleBorder),
                        ) {
                            Row(
                                Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Icon(Icons.Outlined.HelpOutline, null, tint = if (showTutorial) accentBlue else textPri, modifier = Modifier.size(15.dp))
                                Text(
                                    if (showTutorial) "Voltar ao Copiloto" else "Como usar o app (Tutorial)",
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = if (showTutorial) accentBlue else textPri,
                                )
                            }
                        }
                    }

                    Spacer(Modifier.height(12.dp))

                    if (showTutorial) {
                        val steps = listOf(
                            CopilotTutorialStep(
                                shortLabel = "Clima",
                                title = "1. Início e Radar de chuva",
                                icon = Icons.Outlined.Cloud,
                                body = "No topo da tela Início você acompanha a temperatura atual e pode salvar várias cidades. Toque no card do tempo para abrir o Radar de chuva ao vivo com projeção de até 60 minutos guiada pelo vento.",
                                actionLabel = "Abrir Radar",
                                onAction = { onDismiss(); onOpenWeather() },
                            ),
                            CopilotTutorialStep(
                                shortLabel = "Áudio",
                                title = "2. Harpia em 5 minutos e Voz única",
                                icon = Icons.Outlined.Headphones,
                                body = "Ouça o resumo diário personalizado só com os seus assuntos e seu time. Escolha sua voz favorita uma única vez — ela fica salva para o app inteiro (áudio diário, matérias e Copiloto), com velocidade até 2x e destaque sincronizado.",
                                actionLabel = "Abrir Áudio",
                                onAction = { onDismiss(); onOpenAudio() },
                            ),
                            CopilotTutorialStep(
                                shortLabel = "Leitura",
                                title = "3. Leitor inteligente e Offline",
                                icon = Icons.Outlined.Article,
                                body = "Ao abrir uma matéria você vê o tempo estimado de leitura, a barra de progresso no topo e o botão Resumo rápido (3 pontos) para entender tudo em 10 segundos. Salve para ler offline, compartilhe como link ou card visual e, ao voltar, você cai exatamente na mesma altura da tela.",
                                actionLabel = "Ver notícias",
                                onAction = { onDismiss() },
                            ),
                            CopilotTutorialStep(
                                shortLabel = "Finanças",
                                title = "4. Moedas, Bolsas e Alertas",
                                icon = Icons.Outlined.TrendingUp,
                                body = "O Termômetro de Moedas mostra Dólar, Euro, Bitcoin e mais 17 moedas com comercial, turismo, compra e venda e gráficos de até 1 ano. Abaixo, arraste para o lado para ver B3, Nasdaq, S&P 500 e outras bolsas com paginação. Toque no sininho de qualquer ativo para criar alerta de compra ou venda.",
                                actionLabel = "Ir para Finanças",
                                onAction = { onDismiss(); onOpenFinance() },
                            ),
                            CopilotTutorialStep(
                                shortLabel = "Esportes",
                                title = "5. Meu Time, Secador e Bolão",
                                icon = Icons.Outlined.SportsSoccer,
                                body = "Escolha seus times favoritos para receber alerta de gol com som de torcida até na tela bloqueada, acompanhe o Painel da Rodada, ative o Modo Secador contra rivais e crie bolões gratuitos de pontos com amigos.",
                                actionLabel = "Abrir Meu Time",
                                onAction = { onDismiss(); onOpenMyTeam() },
                            ),
                            CopilotTutorialStep(
                                shortLabel = "Widgets",
                                title = "6. Widgets na tela inicial",
                                icon = Icons.Outlined.Widgets,
                                body = "O Harpia tem 4 widgets para colocar direto na tela do celular: Harpia Notícias (clima + cotações + destaque), Harpia · Meu time (placar + notícia recente do time), Harpia · Finanças (Dólar, Euro, Bitcoin e Ibovespa) e Harpia · Manchetes (seus temas). Para adicionar, segure o dedo na tela inicial do celular > Widgets > Harpia.",
                                actionLabel = "Abrir Perfil",
                                onAction = { onDismiss(); onOpenProfile() },
                            ),
                            CopilotTutorialStep(
                                shortLabel = "Perfil",
                                title = "7. Ordem, Fim do Dia e Foto local",
                                icon = Icons.Outlined.Person,
                                body = "Em Perfil você define a ordem exata das seções do Início (1, 2, 3...), fixa uma categoria na barra inferior, ajusta o horário da notificação automática de Resumo de fim do dia (18h às 21h) e coloca sua foto de perfil — salva 100% no seu celular, sem subir para o servidor.",
                                actionLabel = "Abrir Perfil",
                                onAction = { onDismiss(); onOpenProfile() },
                            ),
                            CopilotTutorialStep(
                                shortLabel = "Carteira",
                                title = "8. Finanças em 3 Modos & Carteira",
                                icon = Icons.Outlined.TrendingUp,
                                body = "Na aba Finanças você alterna entre Clássico, Cripto 24h e Híbrido (padrão), acompanha Selic/CDI/IPCA, compara Dólar Comercial × USDT Binance e monta sua Minha Carteira (100% salva no aparelho) com troca rápida entre R$ e US$ e botão + Aportar em cada ativo.",
                                actionLabel = "Abrir Finanças",
                                onAction = { onDismiss(); onOpenFinance() },
                            ),
                            CopilotTutorialStep(
                                shortLabel = "Widgets",
                                title = "9. Estúdio de Widgets no Perfil",
                                icon = Icons.Outlined.Tune,
                                body = "Em Perfil > Galeria de Widgets você encontra 8 modelos oficiais (Notícias, Clima, Meu Time, Finanças, Conversor, Player e Radar Copiloto), pode escolher estilo visual (Escuro, Vidro ou Claro), tamanho do texto e fixar na tela inicial em 1 toque.",
                                actionLabel = "Abrir Perfil",
                                onAction = { onDismiss(); onOpenProfile() },
                            ),
                            CopilotTutorialStep(
                                shortLabel = "Copiloto",
                                title = "10. Copiloto em Todos os Planos",
                                icon = Icons.Filled.AutoAwesome,
                                body = "O Harpia Copiloto funciona em todos os planos: no Gratuito você tem cota diária para testar perguntas com IA e usar este tutorial sem limite; no Pro ★ ganha mais perguntas, bolsas e carteira ilimitadas; no VIP ★ leva 100% do Pro + cota máxima do Copiloto e avisos proativos completos.",
                                actionLabel = if (isVip) "Voltar ao Copiloto" else "Ver planos Pro / VIP",
                                onAction = {
                                    if (isVip) showTutorial = false
                                    else { onDismiss(); onOpenPro() }
                                },
                            ),
                        )
                        val safeStep = tutorialStep.coerceIn(0, steps.lastIndex)
                        val cur = steps[safeStep]

                        FlowRow(
                            Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            steps.forEachIndexed { idx, st ->
                                val sel = idx == safeStep
                                Surface(
                                    onClick = { tutorialStep = idx },
                                    shape = RoundedCornerShape(50),
                                    color = if (sel) accentBlue.copy(alpha = 0.22f) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
                                    border = BorderStroke(1.dp, if (sel) accentBlue else subtleBorder),
                                ) {
                                    Text(
                                        "${idx + 1}. ${st.shortLabel}",
                                        fontSize = 11.sp,
                                        fontWeight = if (sel) FontWeight.Bold else FontWeight.Medium,
                                        color = if (sel) accentBlue else textSec,
                                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
                                    )
                                }
                            }
                        }

                        Spacer(Modifier.height(10.dp))

                        Surface(
                            shape = RoundedCornerShape(18.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                            border = BorderStroke(1.dp, accentBlue.copy(alpha = 0.35f)),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(Modifier.padding(15.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Icon(cur.icon, null, tint = accentBlue, modifier = Modifier.size(20.dp))
                                    Text(cur.title, fontSize = 15.sp, fontWeight = FontWeight.Bold, color = textPri, modifier = Modifier.weight(1f))
                                    Surface(
                                        onClick = { speakText("${cur.title}. ${cur.body}") },
                                        shape = RoundedCornerShape(50),
                                        color = MaterialTheme.colorScheme.surfaceVariant,
                                        border = BorderStroke(1.dp, subtleBorder),
                                    ) {
                                        Row(Modifier.padding(horizontal = 9.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                            Icon(Icons.Filled.VolumeUp, "Ouvir tutorial", tint = accentBlue, modifier = Modifier.size(14.dp))
                                            Text("Ouvir", fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = textPri)
                                        }
                                    }
                                }
                                Text(cur.body, fontSize = 13.sp, lineHeight = 19.sp, color = textPri)
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                    Surface(
                                        onClick = cur.onAction,
                                        shape = RoundedCornerShape(50),
                                        color = accentBlue.copy(alpha = 0.18f),
                                        border = BorderStroke(1.dp, accentBlue.copy(alpha = 0.55f)),
                                    ) {
                                        Text(
                                            cur.actionLabel,
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = accentBlue,
                                            modifier = Modifier.padding(horizontal = 13.dp, vertical = 7.dp),
                                        )
                                    }
                                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        if (safeStep > 0) {
                                            Surface(
                                                onClick = { tutorialStep = safeStep - 1 },
                                                shape = RoundedCornerShape(50),
                                                color = Color.Transparent,
                                                border = BorderStroke(1.dp, subtleBorder),
                                            ) {
                                                Text("Anterior", fontSize = 12.sp, color = textSec, modifier = Modifier.padding(horizontal = 11.dp, vertical = 6.dp))
                                            }
                                        }
                                        if (safeStep < steps.lastIndex) {
                                            Surface(
                                                onClick = { tutorialStep = safeStep + 1 },
                                                shape = RoundedCornerShape(50),
                                                color = MaterialTheme.colorScheme.surfaceVariant,
                                                border = BorderStroke(1.dp, subtleBorder),
                                            ) {
                                                Text("Próximo", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = textPri, modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp))
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    } else {
                        if (!isVip) {
                            val dLim = Store.copilotDailyLimit()
                            val rem = (dLim - Store.copilotUsedToday.value).coerceAtLeast(0)
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = accentBlue.copy(alpha = 0.10f),
                                border = BorderStroke(1.dp, accentBlue.copy(alpha = 0.35f)),
                                modifier = Modifier.fillMaxWidth().padding(bottom = 10.dp),
                            ) {
                                Row(
                                    Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    Column(Modifier.weight(1f)) {
                                        Text(
                                            if (Store.isPro.value) "Plano Pro ★ · $rem de $dLim perguntas hoje"
                                            else "Modo Gratuito · $rem de $dLim perguntas hoje",
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = textPri,
                                        )
                                        Text(
                                            if (Store.isPro.value) "VIP ★ libera ${Store.proConfig.value.vipCopilotDaily} perguntas/dia e alertas proativos completos."
                                            else "Faça upgrade para Pro ★ (${Store.proConfig.value.proCopilotDaily}/dia) ou VIP ★ (${Store.proConfig.value.vipCopilotDaily}/dia).",
                                            fontSize = 11.sp,
                                            color = textSec,
                                        )
                                    }
                                    Surface(
                                        onClick = { onDismiss(); onOpenPro() },
                                        shape = RoundedCornerShape(50),
                                        color = MaterialTheme.colorScheme.primary,
                                    ) {
                                        Text(
                                            "Planos",
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = MaterialTheme.colorScheme.onPrimary,
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                        )
                                    }
                                }
                            }
                        }
                        // Seletor de janela histórica configurável (7d · 15d · 30d padrão · 90d) + Arquivados
                        FlowRow(
                            Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Text(
                                "Mínima/máxima:",
                                fontSize = 11.sp,
                                color = textSec,
                                modifier = Modifier.align(Alignment.CenterVertically),
                            )
                            listOf(7, 15, 30, 90).forEach { days ->
                                val sel = windowDays == days
                                Surface(
                                    onClick = { Store.setCopilotWindowDays(days) },
                                    shape = RoundedCornerShape(50),
                                    color = if (sel) accentBlue.copy(alpha = 0.22f) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
                                    border = BorderStroke(1.dp, if (sel) accentBlue else subtleBorder),
                                ) {
                                    Text(
                                        "${days}d",
                                        fontSize = 11.sp,
                                        fontWeight = if (sel) FontWeight.Bold else FontWeight.Medium,
                                        color = if (sel) accentBlue else textSec,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                    )
                                }
                            }
                            if (Store.copilotArchivedItems.isNotEmpty()) {
                                Surface(
                                    onClick = { showArchived = !showArchived },
                                    shape = RoundedCornerShape(50),
                                    color = if (showArchived) accentBlue.copy(alpha = 0.22f) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
                                    border = BorderStroke(1.dp, if (showArchived) accentBlue else subtleBorder),
                                ) {
                                    Text(
                                        if (showArchived) "Ativos" else "Arquivados (${Store.copilotArchivedItems.size})",
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = if (showArchived) accentBlue else textPri,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                    )
                                }
                            }
                        }

                        Spacer(Modifier.height(10.dp))

                        // Lista rolável de insights + resposta da IA
                        Column(
                            Modifier
                                .fillMaxWidth()
                                .heightIn(max = 360.dp)
                                .verticalScroll(rememberScrollState()),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            if (aiAnswer.isNotBlank() || asking || aiError.isNotBlank()) {
                                Surface(
                                    shape = RoundedCornerShape(16.dp),
                                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.55f)),
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Column(Modifier.padding(13.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                            Icon(Icons.Filled.AutoAwesome, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(15.dp))
                                            Text("Resposta do Harpia", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary, modifier = Modifier.weight(1f))
                                            if (!asking && aiAnswer.isNotBlank()) {
                                                Surface(
                                                    onClick = {
                                                        if (isSpeakingAnswer) {
                                                            runCatching { ttsEngine?.stop() }
                                                            isSpeakingAnswer = false
                                                        } else {
                                                            isSpeakingAnswer = true
                                                            speakText(aiAnswer)
                                                        }
                                                    },
                                                    shape = RoundedCornerShape(50),
                                                    color = MaterialTheme.colorScheme.primary.copy(alpha = 0.16f),
                                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)),
                                                ) {
                                                    Row(
                                                        Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
                                                        verticalAlignment = Alignment.CenterVertically,
                                                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                                                    ) {
                                                        Icon(
                                                            if (isSpeakingAnswer) Icons.Filled.Stop else Icons.Filled.VolumeUp,
                                                            contentDescription = if (isSpeakingAnswer) "Parar áudio" else "Ouvir resposta",
                                                            tint = MaterialTheme.colorScheme.primary,
                                                            modifier = Modifier.size(14.dp),
                                                        )
                                                        Text(
                                                            if (isSpeakingAnswer) "Parar" else "Ouvir",
                                                            fontSize = 11.sp,
                                                            fontWeight = FontWeight.SemiBold,
                                                            color = MaterialTheme.colorScheme.primary,
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                        when {
                                            asking -> Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                                CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp)
                                                Text("Analisando dados de hoje...", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                            }
                                            aiError.isNotBlank() -> Text(aiError, fontSize = 13.sp, color = MaterialTheme.colorScheme.error)
                                            else -> Text(aiAnswer, fontSize = 13.sp, lineHeight = 19.sp, color = MaterialTheme.colorScheme.onSurface)
                                        }
                                    }
                                }
                            }

                            if (showArchived) {
                                val archived = Store.copilotArchivedItems.toList()
                                if (archived.isEmpty()) {
                                    Text("Nenhum aviso arquivado.", fontSize = 13.sp, color = textSec, modifier = Modifier.padding(14.dp))
                                } else {
                                    archived.forEach { item ->
                                        Surface(
                                            shape = RoundedCornerShape(16.dp),
                                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
                                            border = BorderStroke(1.dp, subtleBorder),
                                            modifier = Modifier.fillMaxWidth(),
                                        ) {
                                            Column(Modifier.padding(13.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                                Text(item.message, fontSize = 13.sp, lineHeight = 18.sp, color = textPri)
                                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                                    Surface(
                                                        onClick = {
                                                            Store.restoreArchivedCopilot(item.id)
                                                            if (Store.copilotArchivedItems.isEmpty()) showArchived = false
                                                        },
                                                        shape = RoundedCornerShape(50),
                                                        color = accentBlue.copy(alpha = 0.18f),
                                                        border = BorderStroke(1.dp, accentBlue.copy(alpha = 0.55f)),
                                                    ) {
                                                        Row(Modifier.padding(horizontal = 11.dp, vertical = 5.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                                            Icon(Icons.Outlined.Restore, null, tint = accentBlue, modifier = Modifier.size(14.dp))
                                                            Text("Restaurar", fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = accentBlue)
                                                        }
                                                    }
                                                    Surface(
                                                        onClick = {
                                                            Store.removeArchivedCopilot(item.id)
                                                            if (Store.copilotArchivedItems.isEmpty()) showArchived = false
                                                        },
                                                        shape = RoundedCornerShape(50),
                                                        color = Color.Transparent,
                                                        border = BorderStroke(1.dp, subtleBorder),
                                                    ) {
                                                        Row(Modifier.padding(horizontal = 11.dp, vertical = 5.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                                            Icon(Icons.Outlined.DeleteOutline, null, tint = textSec, modifier = Modifier.size(14.dp))
                                                            Text("Apagar", fontSize = 11.sp, color = textSec)
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            } else if (insights.isEmpty()) {
                                Surface(
                                    shape = RoundedCornerShape(16.dp),
                                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
                                    border = BorderStroke(1.dp, subtleBorder),
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Text(
                                        "Tudo tranquilo por aqui, $userName. Sem avisos pendentes agora — crie alertas em Finanças ou pergunte algo abaixo.",
                                        fontSize = 13.sp,
                                        color = textSec,
                                        modifier = Modifier.padding(14.dp),
                                    )
                                }
                            } else {
                                insights.forEach { ins ->
                                    Surface(
                                        shape = RoundedCornerShape(16.dp),
                                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.42f),
                                        border = BorderStroke(1.dp, subtleBorder),
                                        modifier = Modifier.fillMaxWidth(),
                                    ) {
                                        Column(Modifier.padding(13.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                            Row(verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                                Icon(ins.icon, null, tint = ins.accent, modifier = Modifier.size(18.dp).padding(top = 2.dp))
                                                Text(
                                                    ins.message,
                                                    fontSize = 13.sp,
                                                    lineHeight = 18.sp,
                                                    color = textPri,
                                                    modifier = Modifier.weight(1f),
                                                )
                                                IconButton(
                                                    onClick = { Store.archiveCopilotInsight(ins.id, ins.message, ins.link) },
                                                    modifier = Modifier.size(26.dp),
                                                ) {
                                                    Icon(Icons.Outlined.Archive, "Arquivar aviso", tint = textSec, modifier = Modifier.size(16.dp))
                                                }
                                                IconButton(
                                                    onClick = { Store.dismissCopilotInsight(ins.id) },
                                                    modifier = Modifier.size(26.dp),
                                                ) {
                                                    Icon(Icons.Filled.Close, "Apagar aviso", tint = textSec, modifier = Modifier.size(16.dp))
                                                }
                                            }
                                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                                Surface(
                                                    onClick = ins.onPrimary,
                                                    shape = RoundedCornerShape(50),
                                                    color = accentBlue.copy(alpha = 0.18f),
                                                    border = BorderStroke(1.dp, accentBlue.copy(alpha = 0.55f)),
                                                ) {
                                                    Text(
                                                        ins.primaryLabel,
                                                        fontSize = 12.sp,
                                                        fontWeight = FontWeight.SemiBold,
                                                        color = accentBlue,
                                                        modifier = Modifier.padding(horizontal = 13.dp, vertical = 7.dp),
                                                    )
                                                }
                                                if (ins.secondaryLabel != null && ins.onSecondary != null) {
                                                    Surface(
                                                        onClick = ins.onSecondary,
                                                        shape = RoundedCornerShape(50),
                                                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                                                        border = BorderStroke(1.dp, subtleBorder),
                                                    ) {
                                                        Text(
                                                            ins.secondaryLabel,
                                                            fontSize = 12.sp,
                                                            fontWeight = FontWeight.Medium,
                                                            color = textPri,
                                                            modifier = Modifier.padding(horizontal = 13.dp, vertical = 7.dp),
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        Spacer(Modifier.height(10.dp))

                        // Atalhos de perguntas rápidas com alto contraste
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            listOf("Resumo do dia", "Cenário da economia", "Por que o dólar mexeu?", "Vai chover hoje?").forEach { q ->
                                Surface(
                                    onClick = { askCopilot(q) },
                                    shape = RoundedCornerShape(50),
                                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.85f),
                                    border = BorderStroke(1.dp, accentBlue.copy(alpha = 0.35f)),
                                ) {
                                    Text(
                                        q,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Medium,
                                        color = textPri,
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                    )
                                }
                            }
                        }

                        Spacer(Modifier.height(8.dp))

                        // Campo de pergunta livre
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(
                                value = question,
                                onValueChange = { question = it.take(180) },
                                singleLine = true,
                                placeholder = { Text("Pergunte algo ao Harpia...", fontSize = 13.sp) },
                                shape = RoundedCornerShape(16.dp),
                                modifier = Modifier.weight(1f),
                            )
                            Surface(
                                onClick = { askCopilot(question) },
                                enabled = question.isNotBlank() && !asking,
                                shape = CircleShape,
                                color = if (question.isNotBlank()) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant,
                                modifier = Modifier.size(44.dp),
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        Icons.AutoMirrored.Filled.Send,
                                        "Enviar",
                                        tint = if (question.isNotBlank()) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(19.dp),
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
