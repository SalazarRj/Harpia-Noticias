package com.harpia.noticias.ui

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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.outlined.Stadium
import androidx.compose.material.icons.outlined.Tv
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import coil.compose.AsyncImage
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.NotificationsActive
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import com.harpia.noticias.data.Api
import com.harpia.noticias.data.MatchDetail
import com.harpia.noticias.data.SportMatch
import com.harpia.noticias.data.StandingsData
import androidx.compose.material3.OutlinedButton
import androidx.compose.material.icons.outlined.Leaderboard

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MatchDetailScreen(
    match: SportMatch,
    onBack: () -> Unit,
) {
    var detail by remember { mutableStateOf<MatchDetail?>(null) }
    var loading by remember { mutableStateOf(true) }
    var lastUpdate by remember { mutableLongStateOf(0L) }
    var manualTick by remember { mutableIntStateOf(0) }
    val lifecycleOwner = LocalLifecycleOwner.current
    val context = androidx.compose.ui.platform.LocalContext.current
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    var followNotice by remember { mutableStateOf("") }

    // v0.12 — atualização ao vivo: enquanto a tela estiver visível, busca de novo
    // a cada ~15 s se o jogo estiver rolando (ou prestes a começar). Para sozinho
    // quando o jogo termina ou o app vai para segundo plano.
    LaunchedEffect(match.id, manualTick) {
        lifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            while (true) {
                val fresh = runCatching { Api.matchDetail(match.leagueSlug.ifBlank { "bra.1" }, match.id) }.getOrNull()
                if (fresh != null) {
                    detail = fresh
                    lastUpdate = System.currentTimeMillis()
                }
                loading = false
                val st = fresh?.state?.ifBlank { null } ?: detail?.state?.ifBlank { null } ?: match.state
                val waitS = when {
                    st == "in" -> (fresh?.refreshS ?: 0).takeIf { it > 0 } ?: 15
                    st == "pre" && startsSoon(match.dateIso) -> 30
                    fresh == null -> 20 // falhou a rede: tenta de novo logo
                    else -> break // encerrado ou longe de começar: não precisa ficar consultando
                }
                delay(waitS * 1000L)
            }
        }
    }

    // v0.14 — classificação do campeonato no fim da tela
    var table by remember { mutableStateOf<StandingsData?>(null) }
    var showAllTables by remember { mutableStateOf(false) }
    LaunchedEffect(match.leagueSlug) {
        val slug = match.leagueSlug.ifBlank { "bra.1" }
        table = runCatching { Api.standings(slug) }.getOrNull()?.takeIf { it.rows.isNotEmpty() }
    }
    if (showAllTables) {
        androidx.compose.ui.window.Dialog(
            onDismissRequest = { showAllTables = false },
            properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false),
        ) {
            StandingsScreen(
                initialLeague = match.leagueSlug.ifBlank { "bra.1" },
                highlight = setOf(match.home, match.away),
                onBack = { showAllTables = false },
            )
        }
    }

    val d0 = detail
    val state = d0?.state?.ifBlank { null } ?: match.state
    val statusText = d0?.statusText?.ifBlank { null } ?: match.statusText
    val homeScore = d0?.homeScore?.ifBlank { null } ?: match.homeScore
    val awayScore = d0?.awayScore?.ifBlank { null } ?: match.awayScore
    val live = state == "in"
    val headerTitle = if (match.stage.isNotBlank()) "${match.league} · ${match.stage}" else match.league

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(containerColor = LocalNewsColors.current.card),
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.Filled.ArrowBack, "Voltar") } },
                title = { Text(headerTitle, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, maxLines = 1) },
                actions = {
                    IconButton(onClick = {
                        scope.launch {
                            runCatching {
                                com.harpia.noticias.ui.ShareCards.shareMatch(
                                    context,
                                    league = match.league,
                                    home = match.home,
                                    homeLogo = match.homeLogo,
                                    away = match.away,
                                    awayLogo = match.awayLogo,
                                    score = if (state == "pre") "x" else "$homeScore x $awayScore",
                                    status = if (state == "in") tl("AO VIVO") + " · " + localizeStatus(statusText) else localizeStatus(statusText),
                                    events = detail?.events.orEmpty(),
                                )
                            }
                        }
                    }) { Icon(androidx.compose.material.icons.Icons.Outlined.Share, "Compartilhar placar como imagem") }
                    IconButton(onClick = { manualTick++ }) { Icon(Icons.Filled.Refresh, "Atualizar placar") }
                },
            )
        },
    ) { pad ->
        LazyColumn(
            Modifier.fillMaxSize().padding(pad),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            // Placar principal
            item {
                Surface(shape = RoundedCornerShape(24.dp), color = LocalNewsColors.current.card, modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        Surface(
                            shape = RoundedCornerShape(50),
                            color = if (live) Color(0x33E53935) else MaterialTheme.colorScheme.secondaryContainer,
                        ) {
                            Text(
                                if (live) tl("AO VIVO") + " · " + localizeStatus(statusText) else localizeStatus(statusText),
                                color = if (live) Color(0xFFFF6B6B) else MaterialTheme.colorScheme.onSecondaryContainer,
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
                            )
                        }
                        Spacer(Modifier.height(16.dp))
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            TeamBigCol(match.home, match.homeLogo, match.homeRank, Modifier.weight(1f))
                            Text(
                                if (state == "pre") "x" else "$homeScore  -  $awayScore",
                                style = MaterialTheme.typography.headlineMedium,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 10.dp),
                            )
                            TeamBigCol(match.away, match.awayLogo, match.awayRank, Modifier.weight(1f))
                        }
                        if (lastUpdate > 0 && (live || state == "pre")) {
                            Spacer(Modifier.height(8.dp))
                            Text(
                                (if (live) "Atualizando ao vivo · " else "Atualizado ") + "às " + hhmmss(lastUpdate),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Spacer(Modifier.height(14.dp))
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        Spacer(Modifier.height(10.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Outlined.Tv, null, Modifier.size(16.dp), tint = MaterialTheme.colorScheme.primary)
                            Spacer(Modifier.width(6.dp))
                            Text(tl("Onde assistir") + ": " + match.broadcast.ifBlank { tl("A confirmar") }, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        if (state == "in" || (state == "pre" && startsSoon(match.dateIso))) {
                            val followingNow = match.id in com.harpia.noticias.push.LiveMatchService.following.value
                            Spacer(Modifier.height(10.dp))
                            OutlinedButton(
                                onClick = {
                                    if (followingNow) com.harpia.noticias.push.LiveMatchService.unfollow(context, match.id)
                                    else if (!com.harpia.noticias.push.LiveMatchService.follow(context, match)) {
                                        followNotice = "No plano grátis você acompanha ${com.harpia.noticias.data.Store.proConfig.value.freeMaxLiveFollow} jogo por vez. Com o Pro, até 5."
                                    }
                                },
                            ) {
                                Icon(androidx.compose.material.icons.Icons.Outlined.NotificationsActive, null, Modifier.size(18.dp))
                                Spacer(Modifier.width(8.dp))
                                Text(if (followingNow) tl("Acompanhando · toque para parar") else tl("Acompanhar ao vivo (alerta de gol)"))
                            }
                            if (followNotice.isNotBlank()) {
                                Text(followNotice, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.error, textAlign = TextAlign.Center)
                            }
                        }
                        val venue = detail?.venue.orEmpty()
                        if (venue.isNotBlank()) {
                            Spacer(Modifier.height(6.dp))
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Outlined.Stadium, null, Modifier.size(16.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                                Spacer(Modifier.width(6.dp))
                                Text(venue, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
            }

            // v0.17 — Melhores momentos (só depois do apito final) → busca pronta no YouTube
            val hl = detail?.highlights
            if (state == "post" && hl != null) {
                item(key = "highlights") {
                    Surface(shape = RoundedCornerShape(22.dp), color = LocalNewsColors.current.card, modifier = Modifier.fillMaxWidth()) {
                        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                Modifier.size(46.dp).clip(RoundedCornerShape(12.dp)).background(Color(0xFFFF0033)),
                                contentAlignment = Alignment.Center,
                            ) { Text("▶", color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold) }
                            Spacer(Modifier.width(12.dp))
                            Column(Modifier.weight(1f)) {
                                Text(tl("Melhores momentos"), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                                Text(tl("Gols e lances no YouTube"), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            androidx.compose.material3.Button(onClick = { openHighlights(context, hl) }) { Text(tl("Assistir")) }
                        }
                    }
                }
            }

            // v0.17 — Lance a lance (texto, no idioma que o ESPN enviar)
            val comm = detail?.commentary.orEmpty()
            if (comm.isNotEmpty()) {
                item(key = "commentary") {
                    var expanded by remember { mutableStateOf(false) }
                    Surface(shape = RoundedCornerShape(22.dp), color = LocalNewsColors.current.card, modifier = Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(tl("Lance a lance"), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                                if (live) {
                                    Box(Modifier.size(8.dp).clip(RoundedCornerShape(50)).background(Color(0xFFE53935)))
                                    Spacer(Modifier.width(6.dp))
                                    Text(tl("ao vivo"), style = MaterialTheme.typography.labelMedium, color = Color(0xFFE53935), fontWeight = FontWeight.Bold)
                                }
                            }
                            val shown = if (expanded) comm else comm.take(8)
                            shown.forEach { c ->
                                Row(verticalAlignment = Alignment.Top) {
                                    Text(
                                        c.clock.ifBlank { "•" },
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.primary,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier.width(48.dp),
                                    )
                                    Text(
                                        (if (c.goal) "⚽ " else "") + c.text,
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = if (c.goal) FontWeight.Bold else FontWeight.Normal,
                                        modifier = Modifier.weight(1f),
                                    )
                                }
                            }
                            if (comm.size > 8) {
                                androidx.compose.material3.TextButton(onClick = { expanded = !expanded }) {
                                    Text(if (expanded) tl("Mostrar menos") else tl("Ver tudo") + " (${comm.size})")
                                }
                            }
                        }
                    }
                }
            }

            if (loading) {
                item {
                    Box(Modifier.fillMaxWidth().padding(28.dp), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator()
                    }
                }
            } else {
                val d = detail
                if (d != null && d.events.isNotEmpty()) {
                    item {
                        Surface(shape = RoundedCornerShape(22.dp), color = LocalNewsColors.current.card, modifier = Modifier.fillMaxWidth()) {
                            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Text(tl("Lances da partida"), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                                d.events.forEach { ev ->
                                    val icon = when (ev.kind) {
                                        "goal" -> "⚽"
                                        "red" -> "🟥"
                                        else -> "🟨"
                                    }
                                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                        Text(ev.clock, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold, modifier = Modifier.width(42.dp))
                                        Text(icon, fontSize = 15.sp)
                                        Spacer(Modifier.width(8.dp))
                                        Text(
                                            ev.player,
                                            style = MaterialTheme.typography.bodyMedium,
                                            modifier = Modifier.weight(1f),
                                        )
                                        Text(
                                            if (ev.side == "home") match.home else match.away,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                if (d != null && d.stats.any { it.home != "0" || it.away != "0" }) {
                    item {
                        Surface(shape = RoundedCornerShape(22.dp), color = LocalNewsColors.current.card, modifier = Modifier.fillMaxWidth()) {
                            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                Text(tl("Estatísticas"), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                                d.stats.forEach { st ->
                                    val hv = st.home.replace("%", "").toFloatOrNull() ?: 0f
                                    val av = st.away.replace("%", "").toFloatOrNull() ?: 0f
                                    val tot = (hv + av).coerceAtLeast(1f)
                                    val hFrac = (hv / tot).coerceIn(0.05f, 0.95f)
                                    Column {
                                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                            Text(st.home, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Bold)
                                            Text(tl(st.label), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                            Text(st.away, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Bold)
                                        }
                                        Spacer(Modifier.height(4.dp))
                                        Row(Modifier.fillMaxWidth().height(7.dp).clip(RoundedCornerShape(4.dp)).background(MaterialTheme.colorScheme.surfaceVariant)) {
                                            Box(Modifier.weight(hFrac).fillMaxSize().background(MaterialTheme.colorScheme.primary))
                                            Spacer(Modifier.width(2.dp))
                                            Box(Modifier.weight(1f - hFrac).fillMaxSize().background(Color(0xFF64748B)))
                                        }
                                    }
                                }
                            }
                        }
                    }
                } else if (state == "pre") {
                    item {
                        Surface(shape = RoundedCornerShape(20.dp), color = LocalNewsColors.current.card, modifier = Modifier.fillMaxWidth()) {
                            Text(
                                tl("A partida ainda não começou. Assim que a bola rolar, gols, cartões e estatísticas ao vivo aparecem aqui."),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(16.dp),
                            )
                        }
                    }
                }
            }
            table?.let { t ->
                item(key = "standings") {
                    StandingsCard(t, highlight = setOf(match.home, match.away), title = tl("Classificação"))
                }
            }
            item(key = "all_tables") {
                OutlinedButton(onClick = { showAllTables = true }, modifier = Modifier.fillMaxWidth()) {
                    Icon(Icons.Outlined.Leaderboard, null, Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(tl("Ver tabelas de outros países e campeonatos"))
                }
            }
        }
    }
}

@Composable
private fun TeamBigCol(name: String, logo: String, rank: Int, modifier: Modifier = Modifier) {
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        if (logo.isNotBlank()) {
            AsyncImage(model = logo, contentDescription = name, contentScale = ContentScale.Fit, modifier = Modifier.size(48.dp))
            Spacer(Modifier.height(8.dp))
        }
        Text(name, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center, maxLines = 2)
        if (rank > 0) {
            Text(tf("%dº na tabela", rank), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

/** Jogo marcado para começar nos próximos 20 min (ou que já deveria ter começado). */
private fun startsSoon(dateIso: String): Boolean {
    if (dateIso.isBlank()) return false
    val ms = runCatching { java.time.Instant.parse(dateIso).toEpochMilli() }.getOrNull()
        ?: runCatching { java.time.OffsetDateTime.parse(dateIso).toInstant().toEpochMilli() }.getOrNull()
        ?: runCatching { java.time.Instant.parse(dateIso.replace(Regex("Z$"), ":00Z")).toEpochMilli() }.getOrNull()
        ?: return false
    val diff = ms - System.currentTimeMillis()
    return diff < 20 * 60_000L && diff > -3 * 3600_000L
}

private fun hhmmss(ms: Long): String = SimpleDateFormat("HH:mm:ss", Locale("pt", "BR")).format(Date(ms))


/**
 * Abre a busca dos melhores momentos no app do YouTube (ou no navegador, se não tiver o app).
 * A busca leva placar, nomes, campeonato e ano, e o filtro de data de envio,
 * para não confundir com outro jogo entre os mesmos times (ida/volta, outro campeonato).
 */
fun openHighlights(context: android.content.Context, h: com.harpia.noticias.data.HighlightsInfo) {
    val query = listOf(h.teamsScore, tl("melhores momentos"), h.competition, h.year).filter { it.isNotBlank() }.joinToString(" ")
    val enc = java.net.URLEncoder.encode(query, "UTF-8")
    val url = "https://www.youtube.com/results?search_query=$enc" + if (h.sp.isNotBlank()) "&sp=${h.sp}" else ""
    val yt = "com.google.android.youtube"
    val viewInApp = android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse(url))
        .setPackage(yt).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
    val searchInApp = android.content.Intent(android.content.Intent.ACTION_SEARCH)
        .setPackage(yt).putExtra(android.app.SearchManager.QUERY, query).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
    val browser = android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse(url))
        .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
    for (intent in listOf(viewInApp, searchInApp, browser)) {
        if (runCatching { context.startActivity(intent) }.isSuccess) return
    }
}
