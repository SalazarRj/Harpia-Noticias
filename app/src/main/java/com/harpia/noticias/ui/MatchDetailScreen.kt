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
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Forum
import androidx.compose.material.icons.outlined.BarChart
import androidx.compose.material.icons.outlined.Groups
import com.harpia.noticias.data.TeamLineup
import androidx.compose.animation.animateColorAsState

@OptIn(ExperimentalMaterial3Api::class, androidx.compose.foundation.ExperimentalFoundationApi::class)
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
                    st == "in" -> (fresh?.refreshS ?: 0).takeIf { it > 0 } ?: 5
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
    LaunchedEffect(match.leagueSlug, match.state) {
        val slug = match.leagueSlug.ifBlank { "bra.1" }
        while (true) {
            val fresh = runCatching { Api.standings(slug) }.getOrNull()?.takeIf { it.rows.isNotEmpty() }
            if (fresh != null) table = fresh
            val keepLive = fresh?.live == true || detail?.state == "in" || match.state == "in"
            if (!keepLive) break
            delay(15_000L)
        }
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
    val hl = detail?.highlights
    val comm = detail?.commentary.orEmpty()
    // Aba inicial: ao vivo → Lance a lance; antes/depois → Resumo
    var tab by androidx.compose.runtime.saveable.rememberSaveable(match.id) { mutableStateOf(if (match.state == "in") "lances" else "resumo") }
    var onlyGoals by remember(match.id) { mutableStateOf(false) }
    val listState = androidx.compose.foundation.lazy.rememberLazyListState()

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
            state = listState,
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

            // v0.18 — Abas: Resumo · Lance a lance · Estatísticas · Tabela (barra fixa no topo ao rolar)
            stickyHeader(key = "tabs") {
                Box(Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.background).padding(vertical = 4.dp)) {
                    MatchTabBar(
                        selected = tab,
                        live = live,
                        onSelect = { t ->
                            tab = t
                            scope.launch { if (listState.firstVisibleItemIndex > 1) listState.animateScrollToItem(1) }
                        },
                    )
                }
            }

            when (tab) {
                // ---------------------------------------------------------------- RESUMO
                "resumo" -> {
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
                    if (loading) {
                        item(key = "loading") { LoadingBox() }
                    } else {
                        val d = detail
                        if (d != null && d.events.isNotEmpty()) {
                            item(key = "events") {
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
                                                Text(ev.player, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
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
                        if (state == "pre") {
                            item(key = "pre_msg") {
                                EmptyTabCard("⏳", tl("A partida ainda não começou. Assim que a bola rolar, gols, cartões e estatísticas ao vivo aparecem aqui."))
                            }
                        } else if (d == null || d.events.isEmpty()) {
                            item(key = "no_events") { EmptyTabCard("🙌", tl("Sem gols ou cartões até agora.")) }
                        }
                        // Prévia: últimos 3 lances, com atalho para a aba completa
                        if (comm.isNotEmpty()) {
                            item(key = "comm_preview") {
                                Surface(shape = RoundedCornerShape(22.dp), color = LocalNewsColors.current.card, modifier = Modifier.fillMaxWidth()) {
                                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                        Text(tl("Últimos lances"), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                                        comm.take(3).forEach { c -> CommentaryRow(c) }
                                        androidx.compose.material3.TextButton(onClick = {
                                            tab = "lances"
                                            scope.launch { if (listState.firstVisibleItemIndex > 1) listState.animateScrollToItem(1) }
                                        }) { Text(tl("Ver lance a lance completo") + " (${comm.size}) →") }
                                    }
                                }
                            }
                        }
                    }
                }

                // ---------------------------------------------------------------- ESCALAÇÕES
                "escalacao" -> {
                    val lu = detail?.lineups
                    val hasHome = lu != null && lu.home.starters.isNotEmpty()
                    val hasAway = lu != null && lu.away.starters.isNotEmpty()
                    if (loading) {
                        item(key = "lu_loading") { LoadingBox() }
                    } else if (!hasHome && !hasAway) {
                        item(key = "lu_empty") {
                            EmptyTabCard("📋", tl("Escalações ainda não divulgadas. Costumam ficar disponíveis cerca de 45 minutos antes do jogo."))
                        }
                    } else {
                        item(key = "lu_content") {
                            LineupsPanel(match.home, match.away, lu!!.home, lu.away)
                        }
                    }
                }

                // ---------------------------------------------------------------- LANCE A LANCE
                "lances" -> {
                    if (loading) {
                        item(key = "loading") { LoadingBox() }
                    } else if (comm.isEmpty()) {
                        item(key = "comm_empty") {
                            EmptyTabCard(
                                "🎙️",
                                if (state == "pre") tl("O lance a lance começa quando a bola rolar.")
                                else tl("Lance a lance indisponível para este jogo."),
                            )
                        }
                    } else {
                        item(key = "comm_filter") {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                                androidx.compose.material3.FilterChip(
                                    selected = !onlyGoals,
                                    onClick = { onlyGoals = false },
                                    label = { Text(tl("Tudo") + " (${comm.size})") },
                                    shape = RoundedCornerShape(50),
                                )
                                androidx.compose.material3.FilterChip(
                                    selected = onlyGoals,
                                    onClick = { onlyGoals = true },
                                    label = { Text("⚽ " + tl("Gols") + " (${comm.count { it.goal }})") },
                                    shape = RoundedCornerShape(50),
                                )
                                Spacer(Modifier.weight(1f))
                                if (live) {
                                    Box(Modifier.size(8.dp).clip(RoundedCornerShape(50)).background(Color(0xFFE53935)))
                                    Spacer(Modifier.width(6.dp))
                                    Text(tl("ao vivo"), style = MaterialTheme.typography.labelMedium, color = Color(0xFFE53935), fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                        val list = if (onlyGoals) comm.filter { it.goal } else comm
                        if (list.isEmpty()) {
                            item(key = "no_goals") { EmptyTabCard("🥅", tl("Nenhum gol até agora.")) }
                        }
                        item(key = "comm_list") {
                            Surface(shape = RoundedCornerShape(22.dp), color = LocalNewsColors.current.card, modifier = Modifier.fillMaxWidth()) {
                                Column(Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
                                    list.forEachIndexed { i, c ->
                                        CommentaryRow(c, Modifier.padding(vertical = 6.dp))
                                        if (i < list.lastIndex) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                                    }
                                }
                            }
                        }
                    }
                }

                // ---------------------------------------------------------------- ESTATÍSTICAS
                "stats" -> {
                    val d = detail
                    if (loading) {
                        item(key = "loading") { LoadingBox() }
                    } else if (d != null && d.stats.any { it.home != "0" || it.away != "0" }) {
                        item(key = "stats") {
                            Surface(shape = RoundedCornerShape(22.dp), color = LocalNewsColors.current.card, modifier = Modifier.fillMaxWidth()) {
                                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                        AsyncImage(match.homeLogo, null, Modifier.size(26.dp), contentScale = ContentScale.Fit)
                                        Text(match.home, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold, modifier = Modifier.padding(start = 6.dp).weight(1f), maxLines = 1)
                                        Text(match.away, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold, modifier = Modifier.padding(end = 6.dp).weight(1f), maxLines = 1, textAlign = TextAlign.End)
                                        AsyncImage(match.awayLogo, null, Modifier.size(26.dp), contentScale = ContentScale.Fit)
                                    }
                                    d.stats.forEach { st ->
                                        val hv = st.home.replace("%", "").toFloatOrNull() ?: 0f
                                        val av = st.away.replace("%", "").toFloatOrNull() ?: 0f
                                        val tot = (hv + av).coerceAtLeast(1f)
                                        val hFrac = (hv / tot).coerceIn(0.05f, 0.95f)
                                        Column {
                                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                                Text(st.home, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold, color = if (hv > av) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface)
                                                Text(tl(st.label), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                                Text(st.away, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold, color = if (av > hv) Color(0xFF94A3B8) else MaterialTheme.colorScheme.onSurface)
                                            }
                                            Spacer(Modifier.height(5.dp))
                                            Row(Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(4.dp)).background(MaterialTheme.colorScheme.surfaceVariant)) {
                                                Box(Modifier.weight(hFrac).fillMaxSize().background(MaterialTheme.colorScheme.primary))
                                                Spacer(Modifier.width(2.dp))
                                                Box(Modifier.weight(1f - hFrac).fillMaxSize().background(Color(0xFF64748B)))
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    } else {
                        item(key = "stats_empty") {
                            EmptyTabCard(
                                "📊",
                                if (state == "pre") tl("As estatísticas aparecem quando a bola rolar.")
                                else tl("Estatísticas indisponíveis para este jogo."),
                            )
                        }
                    }
                }

                // ---------------------------------------------------------------- TABELA
                else -> {
                    val t = table
                    if (t != null) {
                        item(key = "standings") {
                            StandingsCard(t, highlight = setOf(match.home, match.away), title = tl("Classificação"))
                        }
                    } else {
                        item(key = "table_empty") { EmptyTabCard("🏆", tl("Tabela indisponível para este campeonato.")) }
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
    }
}

/** Barra de abas em pílula, com ícone e destaque animado. */
@Composable
private fun MatchTabBar(selected: String, live: Boolean, onSelect: (String) -> Unit) {
    val tabs = listOf(
        Triple("resumo", tl("Resumo"), Icons.Outlined.AutoAwesome),
        Triple("escalacao", tl("Escalação"), Icons.Outlined.Groups),
        Triple("lances", tl("Lances"), Icons.Outlined.Forum),
        Triple("stats", tl("Stats"), Icons.Outlined.BarChart),
        Triple("tabela", tl("Tabela"), Icons.Outlined.Leaderboard),
    )
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = LocalNewsColors.current.card,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(Modifier.padding(5.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            tabs.forEach { (key, label, icon) ->
                val sel = key == selected
                val bg by animateColorAsState(
                    if (sel) MaterialTheme.colorScheme.primary else Color.Transparent,
                    label = "tabBg",
                )
                val fg by animateColorAsState(
                    if (sel) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                    label = "tabFg",
                )
                Surface(
                    onClick = { onSelect(key) },
                    shape = RoundedCornerShape(16.dp),
                    color = bg,
                    modifier = Modifier.weight(1f).height(58.dp),
                ) {
                    Column(
                        Modifier.fillMaxSize().padding(horizontal = 2.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                    ) {
                        Box {
                            Icon(icon, null, Modifier.size(22.dp), tint = fg)
                            if (key == "lances" && live) {
                                Box(
                                    Modifier.align(Alignment.TopEnd).size(8.dp).clip(RoundedCornerShape(50)).background(Color(0xFFE53935)),
                                )
                            }
                        }
                        Spacer(Modifier.height(3.dp))
                        Text(
                            label,
                            color = fg,
                            fontSize = 11.sp,
                            fontWeight = if (sel) FontWeight.Bold else FontWeight.Medium,
                            maxLines = 1,
                            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CommentaryRow(c: com.harpia.noticias.data.CommentaryItem, modifier: Modifier = Modifier) {
    Row(
        modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(if (c.goal) Color(0x2622C55E) else Color.Transparent)
            .padding(horizontal = if (c.goal) 8.dp else 0.dp, vertical = if (c.goal) 6.dp else 0.dp),
        verticalAlignment = Alignment.Top,
    ) {
        Surface(
            shape = RoundedCornerShape(8.dp),
            color = if (c.goal) Color(0xFF22C55E) else MaterialTheme.colorScheme.secondaryContainer,
            modifier = Modifier.width(50.dp),
        ) {
            Text(
                c.clock.ifBlank { "•" },
                style = MaterialTheme.typography.labelMedium,
                color = if (c.goal) Color.White else MaterialTheme.colorScheme.onSecondaryContainer,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center,
                maxLines = 1,
                modifier = Modifier.padding(vertical = 3.dp),
            )
        }
        Spacer(Modifier.width(10.dp))
        Text(
            (if (c.goal) "⚽ " else "") + c.text,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = if (c.goal) FontWeight.Bold else FontWeight.Normal,
            modifier = Modifier.weight(1f),
        )
    }
}

@Composable
private fun EmptyTabCard(emoji: String, text: String) {
    Surface(shape = RoundedCornerShape(22.dp), color = LocalNewsColors.current.card, modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(emoji, fontSize = 34.sp)
            Spacer(Modifier.height(8.dp))
            Text(text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
        }
    }
}

@Composable
private fun LoadingBox() {
    Box(Modifier.fillMaxWidth().padding(28.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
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


@Composable
private fun LineupsPanel(homeName: String, awayName: String, home: TeamLineup, away: TeamLineup) {
    var side by remember { mutableIntStateOf(0) } // 0=home, 1=away
    val team = if (side == 0) home else away
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(0 to homeName, 1 to awayName).forEach { (idx, name) ->
                val sel = side == idx
                Surface(
                    onClick = { side = idx },
                    shape = RoundedCornerShape(50),
                    color = if (sel) MaterialTheme.colorScheme.primary else LocalNewsColors.current.card,
                    modifier = Modifier.weight(1f),
                ) {
                    Text(
                        name,
                        color = if (sel) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        textAlign = TextAlign.Center,
                        maxLines = 1,
                        modifier = Modifier.padding(vertical = 10.dp, horizontal = 12.dp),
                    )
                }
            }
        }
        Surface(shape = RoundedCornerShape(22.dp), color = LocalNewsColors.current.card, modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text(tl("Titulares"), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                    if (team.formation.isNotBlank()) {
                        Surface(shape = RoundedCornerShape(50), color = MaterialTheme.colorScheme.secondaryContainer) {
                            Text(
                                team.formation,
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                            )
                        }
                    }
                }
                if (team.starters.isEmpty()) {
                    Text(tl("Escalação deste time ainda não divulgada."), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                } else {
                    team.starters.forEach { p ->
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Surface(shape = RoundedCornerShape(8.dp), color = MaterialTheme.colorScheme.primaryContainer, modifier = Modifier.width(34.dp)) {
                                Text(
                                    p.jersey.ifBlank { "•" },
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                    textAlign = TextAlign.Center,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                    modifier = Modifier.padding(vertical = 4.dp),
                                )
                            }
                            Spacer(Modifier.width(10.dp))
                            Text(p.name, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f))
                            if (p.position.isNotBlank()) {
                                Text(p.position, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
            }
        }
        if (team.bench.isNotEmpty()) {
            Surface(shape = RoundedCornerShape(22.dp), color = LocalNewsColors.current.card, modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(tl("Banco de reservas"), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    team.bench.forEach { p ->
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Text(p.jersey.ifBlank { "-" }, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.width(28.dp))
                            Text(p.name, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                            if (p.position.isNotBlank()) {
                                Text(p.position, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
            }
        }
    }
}
