package com.harpia.noticias.ui

import android.app.Activity
import android.media.MediaPlayer
import android.view.WindowManager
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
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
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.VolumeOff
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material3.AlertDialog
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
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import java.util.Locale
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.harpia.noticias.R
import com.harpia.noticias.data.Api
import com.harpia.noticias.data.SportMatch
import com.harpia.noticias.data.StandingRow
import com.harpia.noticias.data.StandingsData
import com.harpia.noticias.data.Store
import com.harpia.noticias.push.LiveMatchService
import kotlinx.coroutines.delay

private data class GoalFlash(val atMs: Long, val badge: String, val isSad: Boolean)

/**
 * v0.21 — Painel da Rodada (tela limpa / segunda tela):
 * Jogos ao vivo à esquerda (5s) + Elevador da Tabela à direita + Modo Secador + Som de torcida.
 */
@OptIn(ExperimentalFoundationApi::class, ExperimentalLayoutApi::class)
@Composable
fun RoundPanelScreen(
    initialLeague: String? = null,
    onBack: () -> Unit,
    onOpenMatch: (SportMatch) -> Unit = {},
) {
    val context = LocalContext.current
    var soundOn by remember { mutableStateOf(true) }
    var tableExpanded by remember { mutableStateOf(false) }
    var showFinished by remember { mutableStateOf(false) }
    var showJinxDialog by remember { mutableStateOf(false) }
    var matches by remember { mutableStateOf<List<SportMatch>>(emptyList()) }
    var activeLeague by remember { mutableStateOf(initialLeague?.ifBlank { null } ?: "") }
    var standings by remember { mutableStateOf<StandingsData?>(null) }
    var loading by remember { mutableStateOf(true) }

    val prevScores = remember { mutableStateMapOf<String, Pair<Int, Int>>() }
    val goalFlashes = remember { mutableStateMapOf<String, GoalFlash>() }
    var nowMs by remember { mutableStateOf(System.currentTimeMillis()) }
    var resumeTick by remember { mutableStateOf(0) }
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val obs = LifecycleEventObserver { _, ev ->
            if (ev == Lifecycle.Event.ON_RESUME) resumeTick++
        }
        lifecycleOwner.lifecycle.addObserver(obs)
        onDispose { lifecycleOwner.lifecycle.removeObserver(obs) }
    }

    fun playRawSound(resId: Int) {
        if (!soundOn || resId == 0) return
        runCatching {
            MediaPlayer.create(context, resId)?.apply {
                setOnCompletionListener { release() }
                start()
            }
        }
    }

    DisposableEffect(Unit) {
        val window = (context as? Activity)?.window
        window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        onDispose {
            window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
    }

    // Atualiza placares imediatamente ao voltar do segundo plano e a cada 5 s
    LaunchedEffect(resumeTick) {
        while (true) {
            val fresh = runCatching { Api.sportsFeed(force = true).items }.getOrNull()
            if (fresh != null) {
                val ts = System.currentTimeMillis()
                nowMs = ts
                fresh.forEach { m ->
                    val h = m.homeScore.toIntOrNull()
                    val a = m.awayScore.toIntOrNull()
                    if (m.state == "in" && h != null && a != null) {
                        val old = prevScores[m.id]
                        if (old != null && (h > old.first || a > old.second)) {
                            val homeScored = h > old.first
                            val scoringTeam = if (homeScored) m.home else m.away
                            val concedingTeam = if (homeScored) m.away else m.home
                            val jinxSuccess = Store.isJinxing(concedingTeam)
                            val jinxFail = Store.isJinxing(scoringTeam)
                            val cheerSuccess = Store.isCheering(scoringTeam)
                            val cheerFail = Store.isCheering(concedingTeam)
                            val favScored = Store.isFavoriteTeam(scoringTeam)
                            val mode = Store.goalSoundMode.value
                            when {
                                cheerSuccess -> {
                                    goalFlashes[m.id] = GoalFlash(ts, "🎉⚽ GOL DO SEU TIME NA RODADA!", isSad = false)
                                    playRawSound(if (mode == "whistle") R.raw.goal_whistle else R.raw.goal_cheer)
                                }
                                cheerFail -> {
                                    goalFlashes[m.id] = GoalFlash(ts, "😢 LEVOU GOL!", isSad = true)
                                    playRawSound(R.raw.goal_sad)
                                }
                                jinxSuccess -> {
                                    goalFlashes[m.id] = GoalFlash(ts, "🧂🎉 SECADA DEU CERTO!", isSad = false)
                                    playRawSound(if (mode == "whistle") R.raw.goal_whistle else R.raw.goal_cheer)
                                }
                                jinxFail -> {
                                    goalFlashes[m.id] = GoalFlash(ts, "😢 DEU RUIM NA SECADA", isSad = true)
                                    playRawSound(R.raw.goal_sad)
                                }
                                favScored -> {
                                    goalFlashes[m.id] = GoalFlash(ts, "⚽🎉 GOOOL!", isSad = false)
                                    playRawSound(if (mode == "whistle") R.raw.goal_whistle else R.raw.goal_cheer)
                                }
                                else -> {
                                    goalFlashes[m.id] = GoalFlash(ts, "⚽ GOL!", isSad = false)
                                    playRawSound(if (mode == "whistle") R.raw.goal_whistle else R.raw.goal_cheer)
                                }
                            }
                        }
                        prevScores[m.id] = h to a
                    }
                }
                matches = fresh
                if (activeLeague.isBlank()) {
                    val liveFirst = fresh.firstOrNull { it.state == "in" && it.leagueSlug.isNotBlank() }
                    activeLeague = liveFirst?.leagueSlug
                        ?: fresh.firstOrNull { it.leagueSlug.isNotBlank() }?.leagueSlug
                        ?: "bra.1"
                }
            }
            loading = false
            delay(5_000L)
        }
    }

    // Relógio suave para apagar o selo "⚽ GOL!" após 15 s
    LaunchedEffect(Unit) {
        while (true) {
            delay(2_000L)
            nowMs = System.currentTimeMillis()
        }
    }

    // Atualiza tabela ao vivo imediatamente ao voltar do segundo plano e a cada 10 s
    LaunchedEffect(activeLeague, resumeTick) {
        if (activeLeague.isBlank()) return@LaunchedEffect
        while (true) {
            val freshTable = runCatching { Api.standings(activeLeague) }.getOrNull()
            if (freshTable != null) standings = freshTable
            delay(10_000L)
        }
    }

    val liveLeagues = remember(matches) {
        matches.filter { it.state == "in" && it.leagueSlug.isNotBlank() }
            .distinctBy { it.leagueSlug }
            .map { it.leagueSlug to it.league }
            .ifEmpty {
                matches.filter { it.leagueSlug.isNotBlank() }
                    .distinctBy { it.leagueSlug }
                    .map { it.leagueSlug to it.league }
            }
    }
    val leagueMatches = remember(matches, activeLeague) {
        val inLeague = matches.filter { it.leagueSlug == activeLeague }
        inLeague.ifEmpty { matches.filter { it.state == "in" }.ifEmpty { matches.take(10) } }
    }
    val activeMatches = remember(leagueMatches) { leagueMatches.filter { it.state != "post" } }
    val finishedMatches = remember(leagueMatches) { leagueMatches.filter { it.state == "post" } }
    val leagueTitle = standings?.label?.ifBlank { null }
        ?: liveLeagues.firstOrNull { it.first == activeLeague }?.second
        ?: tl("Painel da Rodada")
    val anyLive = leagueMatches.any { it.state == "in" }
    val favs = Store.favoriteTeams.value
    val jinxed = Store.jinxTeams.value
    val cheered = Store.cheerTeams.value

    // Modal "🎉 Torcida & 🧂 Secador" com escudos e ordem alfabética A-Z (apenas times da rodada)
    if (showJinxDialog) {
        var modalMode by remember { mutableIntStateOf(0) } // 0 = Torcendo 🎉, 1 = Secando 🧂
        val roundTeams = remember(leagueMatches, standings) {
            val map = linkedMapOf<String, String>()
            leagueMatches.forEach { m ->
                if (m.home.isNotBlank()) map.putIfAbsent(m.home, m.homeLogo)
                if (m.away.isNotBlank()) map.putIfAbsent(m.away, m.awayLogo)
            }
            standings?.rows?.forEach { r ->
                if (r.team.isNotBlank()) {
                    val curLogo = map[r.team]
                    if (curLogo.isNullOrBlank()) map[r.team] = r.logo
                }
            }
            map.entries
                .map { it.key to it.value }
                .sortedBy { it.first.lowercase(Locale("pt", "BR")) }
        }
        AlertDialog(
            onDismissRequest = { showJinxDialog = false },
            title = { Text(if (modalMode == 0) "🎉 Modo Torcida" else "🧂 Modo Secador", fontWeight = FontWeight.Bold) },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        FilterChip(
                            selected = modalMode == 0,
                            onClick = { modalMode = 0 },
                            label = { Text("🎉 Torcendo (${cheered.size})", fontSize = 12.sp) },
                            shape = RoundedCornerShape(50),
                            modifier = Modifier.weight(1f),
                        )
                        FilterChip(
                            selected = modalMode == 1,
                            onClick = { modalMode = 1 },
                            label = { Text("🧂 Secando (${jinxed.size})", fontSize = 12.sp) },
                            shape = RoundedCornerShape(50),
                            modifier = Modifier.weight(1f),
                        )
                    }
                    Text(
                        if (modalMode == 0)
                            "Marque para quem você está torcendo nesta rodada. Se fizer gol, toca comemoração; se levar gol, toca corneta triste!"
                        else
                            "Escolha quem você está secando hoje. Quando o time secado levar gol, toca comemoração especial; se ele marcar, toca corneta triste!",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        roundTeams.forEach { (tm, logoUrl) ->
                            val isCheer = Store.isCheering(tm)
                            val isJinx = Store.isJinxing(tm)
                            val sel = if (modalMode == 0) isCheer else isJinx
                            FilterChip(
                                selected = sel,
                                onClick = {
                                    if (modalMode == 0) {
                                        val wasCheer = Store.isCheering(tm)
                                        Store.toggleCheerTeam(tm)
                                        if (!wasCheer) {
                                            val liveMatch = leagueMatches.firstOrNull {
                                                it.state == "in" && (it.home.equals(tm, ignoreCase = true) || it.away.equals(tm, ignoreCase = true))
                                            }
                                            if (liveMatch != null) LiveMatchService.follow(context, liveMatch)
                                        }
                                    } else {
                                        val wasJinx = Store.isJinxing(tm)
                                        Store.toggleJinxTeam(tm)
                                        if (!wasJinx) {
                                            val liveMatch = leagueMatches.firstOrNull {
                                                it.state == "in" && (it.home.equals(tm, ignoreCase = true) || it.away.equals(tm, ignoreCase = true))
                                            }
                                            if (liveMatch != null) LiveMatchService.follow(context, liveMatch)
                                        }
                                    }
                                },
                                leadingIcon = if (logoUrl.isNotBlank()) {
                                    {
                                        AsyncImage(
                                            model = logoUrl,
                                            contentDescription = tm,
                                            modifier = Modifier.size(18.dp),
                                        )
                                    }
                                } else null,
                                label = {
                                    val prefix = when {
                                        isCheer -> "🎉 "
                                        isJinx -> "🧂 "
                                        else -> ""
                                    }
                                    Text("$prefix$tm", fontSize = 12.sp)
                                },
                                shape = RoundedCornerShape(50),
                            )
                        }
                    }
                }
            },
            dismissButton = {
                if (jinxed.isNotEmpty() || cheered.isNotEmpty()) {
                    TextButton(onClick = {
                        if (modalMode == 0) Store.clearCheerTeams() else Store.clearJinxTeams()
                    }) { Text("Limpar") }
                }
            },
            confirmButton = {
                TextButton(onClick = { showJinxDialog = false }) { Text("Pronto") }
            },
        )
    }

    val tr = rememberInfiniteTransition(label = "panelLive")
    val pulse by tr.animateFloat(
        initialValue = 0.35f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(900), RepeatMode.Reverse),
        label = "pulse",
    )

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background,
        contentColor = MaterialTheme.colorScheme.onBackground,
    ) {
    Column(
        Modifier
            .fillMaxSize()
            .statusBarsPadding(),
    ) {
        // Topo limpo com Voltar, título, Secar, som e manter tela acesa
        Row(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 6.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onBack) {
                Icon(Icons.Filled.ArrowBack, tl("Voltar"))
            }
            Column(Modifier.weight(1f)) {
                Text(
                    leagueTitle,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (anyLive) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(6.dp).alpha(pulse).background(Color(0xFFE53935), CircleShape))
                        Spacer(Modifier.width(4.dp))
                        Text(tl("AO VIVO"), fontSize = 10.sp, fontWeight = FontWeight.Bold, color = Color(0xFFE53935))
                    }
                }
            }
            Surface(
                onClick = { showJinxDialog = true },
                shape = RoundedCornerShape(50),
                color = if (jinxed.isNotEmpty()) Color(0x33F59E0B) else LocalNewsColors.current.card,
                border = BorderStroke(1.dp, if (jinxed.isNotEmpty()) Color(0xFFF59E0B) else MaterialTheme.colorScheme.outlineVariant),
            ) {
                Text(
                    when { cheered.isNotEmpty() && jinxed.isNotEmpty() -> "🎉${cheered.size} 🧂${jinxed.size}"; cheered.isNotEmpty() -> "🎉 ${cheered.size}"; jinxed.isNotEmpty() -> "🧂 ${jinxed.size}"; else -> "🎉 Torcer" },
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    color = if (jinxed.isNotEmpty()) Color(0xFFFBBF24) else MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                )
            }
            IconButton(onClick = { soundOn = !soundOn }, modifier = Modifier.size(38.dp)) {
                Icon(
                    if (soundOn) Icons.Filled.VolumeUp else Icons.Filled.VolumeOff,
                    "Som de torcida",
                    tint = if (soundOn) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(20.dp),
                )
            }

        }

        // Chips se houver mais de um campeonato rolando ao mesmo tempo
        if (liveLeagues.size > 1) {
            LazyRow(
                contentPadding = PaddingValues(horizontal = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.padding(bottom = 6.dp),
            ) {
                items(liveLeagues, key = { it.first }) { (slug, label) ->
                    FilterChip(
                        selected = slug == activeLeague,
                        onClick = { activeLeague = slug },
                        label = { Text(label, fontSize = 12.sp) },
                        shape = RoundedCornerShape(50),
                    )
                }
            }
        }

        if (loading && matches.isEmpty()) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
        } else {
            val tableRows = standings?.rows.orEmpty()
            val leftWeight by animateFloatAsState(
                targetValue = if (tableRows.isEmpty()) 1f else if (tableExpanded) 0.34f else 0.58f,
                animationSpec = tween(260),
                label = "leftW",
            )
            val rightWeight by animateFloatAsState(
                targetValue = if (tableExpanded) 0.66f else 0.42f,
                animationSpec = tween(260),
                label = "rightW",
            )
            Row(
                Modifier
                    .fillMaxSize()
                    .padding(horizontal = 8.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                // COLUNA ESQUERDA: Jogos ao vivo (normal ou compacto só escudos + placar)
                LazyColumn(
                    Modifier
                        .weight(leftWeight)
                        .fillMaxHeight(),
                    contentPadding = PaddingValues(bottom = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    if (leagueMatches.isEmpty()) {
                        item {
                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = LocalNewsColors.current.card,
                                contentColor = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Text(
                                    tl("Nenhum jogo ao vivo no momento."),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(16.dp),
                                )
                            }
                        }
                    } else {
                        items(activeMatches, key = { it.id }) { m ->
                            val fl = goalFlashes[m.id]?.takeIf { (nowMs - it.atMs) in 0..15_000L }
                            RoundPanelMatchCard(
                                m = m,
                                flash = fl,
                                compact = tableExpanded,
                                homeJinxed = Store.isJinxing(m.home),
                                awayJinxed = Store.isJinxing(m.away),
                                onClick = { onOpenMatch(m) },
                                modifier = Modifier.animateItem(),
                            )
                        }
                        if (finishedMatches.isNotEmpty()) {
                            val expandedFin = showFinished || activeMatches.isEmpty()
                            item(key = "finished_header") {
                                Surface(
                                    onClick = { showFinished = !expandedFin },
                                    shape = RoundedCornerShape(14.dp),
                                    color = LocalNewsColors.current.card.copy(alpha = 0.75f),
                                    contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)),
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Row(
                                        Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Text(
                                            "Encerrados (${finishedMatches.size})",
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.Bold,
                                            modifier = Modifier.weight(1f),
                                        )
                                        Text(if (expandedFin) "▴" else "▾", fontSize = 13.sp, fontWeight = FontWeight.Bold)
                                    }
                                }
                            }
                            if (expandedFin) {
                                items(finishedMatches, key = { "fin_" + it.id }) { m ->
                                    RoundPanelMatchCard(
                                        m = m,
                                        flash = null,
                                        compact = tableExpanded,
                                        homeJinxed = Store.isJinxing(m.home),
                                        awayJinxed = Store.isJinxing(m.away),
                                        onClick = { onOpenMatch(m) },
                                        modifier = Modifier.alpha(0.82f).animateItem(),
                                    )
                                }
                            }
                        }
                    }
                }

                // BOTÃO DIVISOR CENTRAL ENTRE JOGOS E TABELA (‹ expande tabela / › volta aos jogos)
                if (tableRows.isNotEmpty()) {
                    Box(
                        Modifier
                            .width(20.dp)
                            .fillMaxHeight()
                            .padding(bottom = 12.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Box(
                            Modifier
                                .width(1.dp)
                                .fillMaxHeight(0.88f)
                                .background(MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f)),
                        )
                        Surface(
                            onClick = { tableExpanded = !tableExpanded },
                            shape = RoundedCornerShape(50),
                            color = if (tableExpanded) MaterialTheme.colorScheme.primaryContainer else LocalNewsColors.current.card,
                            contentColor = if (tableExpanded) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f)),
                            modifier = Modifier.width(18.dp).height(44.dp),
                        ) {
                            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                Text(
                                    if (tableExpanded) "›" else "‹",
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                )
                            }
                        }
                    }

                    // COLUNA DIREITA: Elevador da Tabela em tempo real (compacto ou detalhado)
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = LocalNewsColors.current.card,
                        contentColor = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier
                            .weight(rightWeight)
                            .fillMaxHeight()
                            .padding(bottom = 12.dp),
                    ) {
                        Column(Modifier.fillMaxSize().padding(vertical = 8.dp, horizontal = 6.dp)) {
                            Text(
                                "TABELA",
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.fillMaxWidth().padding(bottom = if (tableExpanded) 4.dp else 6.dp),
                            )
                            if (tableExpanded) {
                                Row(
                                    Modifier.fillMaxWidth().padding(horizontal = 3.dp, vertical = 2.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Spacer(Modifier.width(5.dp))
                                    Text("#", fontSize = 9.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.width(17.dp), textAlign = TextAlign.Center)
                                    Text("Clube", fontSize = 9.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f).padding(start = 18.dp))
                                    Text("P", fontSize = 9.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.width(22.dp), textAlign = TextAlign.Center)
                                    Text("J", fontSize = 9.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.width(19.dp), textAlign = TextAlign.Center)
                                    Text("V", fontSize = 9.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.width(19.dp), textAlign = TextAlign.Center)
                                    Text("SG", fontSize = 9.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.width(24.dp), textAlign = TextAlign.Center)
                                    Spacer(Modifier.width(10.dp))
                                }
                            }
                            LazyColumn(
                                Modifier.fillMaxSize(),
                                verticalArrangement = Arrangement.spacedBy(3.dp),
                            ) {
                                items(tableRows, key = { it.teamId.ifBlank { it.team } }) { row ->
                                    val isFav = favs.any { f ->
                                        row.team.contains(f, ignoreCase = true) || f.contains(row.team, ignoreCase = true)
                                    }
                                    val isJinx = Store.isJinxing(row.team)
                                    ElevatorRow(
                                        row = row,
                                        isFav = isFav,
                                        isJinx = isJinx,
                                        expanded = tableExpanded,
                                        modifier = Modifier.animateItem(),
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
}

@Composable
private fun RoundPanelMatchCard(
    m: SportMatch,
    flash: GoalFlash?,
    compact: Boolean,
    homeJinxed: Boolean,
    awayJinxed: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val live = m.state == "in"
    val accent = when {
        flash == null -> Color.Transparent
        flash.isSad -> Color(0xFFEF4444)
        else -> Color(0xFF22C55E)
    }
    val borderColor by animateColorAsState(accent, label = "goalBorder")
    val bgColor by animateColorAsState(
        when {
            flash == null -> LocalNewsColors.current.card
            flash.isSad -> Color(0x26EF4444)
            else -> Color(0x2622C55E)
        },
        label = "goalBg",
    )
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(16.dp),
        color = bgColor,
        contentColor = MaterialTheme.colorScheme.onSurface,
        border = if (flash != null) BorderStroke(1.5.dp, borderColor) else null,
        modifier = modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(horizontal = if (compact) 7.dp else 10.dp, vertical = 9.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End, verticalAlignment = Alignment.CenterVertically) {
                if (homeJinxed || awayJinxed) {
                    Text(if (compact) "🧂" else "🧂 secando", fontSize = 9.sp, color = Color(0xFFFBBF24), fontWeight = FontWeight.Bold)
                    Spacer(Modifier.weight(1f))
                }
                if (live) {
                    Box(Modifier.size(6.dp).background(Color(0xFFE53935), CircleShape))
                    Spacer(Modifier.width(4.dp))
                }
                Text(
                    localizeStatus(m.statusText),
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    color = if (live) Color(0xFFE53935) else MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                )
            }
            Spacer(Modifier.height(5.dp))
            if (compact) {
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (m.homeLogo.isNotBlank()) {
                        AsyncImage(model = m.homeLogo, contentDescription = m.home, modifier = Modifier.size(24.dp), contentScale = ContentScale.Fit)
                    } else {
                        Text(teamAbbr3(m.home), fontSize = 10.sp, fontWeight = FontWeight.Bold)
                    }
                    Text(
                        if (m.state == "pre") "x" else "${m.homeScore.ifBlank { "0" }} - ${m.awayScore.ifBlank { "0" }}",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.ExtraBold,
                        maxLines = 1,
                    )
                    if (m.awayLogo.isNotBlank()) {
                        AsyncImage(model = m.awayLogo, contentDescription = m.away, modifier = Modifier.size(24.dp), contentScale = ContentScale.Fit)
                    } else {
                        Text(teamAbbr3(m.away), fontSize = 10.sp, fontWeight = FontWeight.Bold)
                    }
                }
            } else {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    if (m.homeLogo.isNotBlank()) {
                        AsyncImage(model = m.homeLogo, contentDescription = m.home, modifier = Modifier.size(22.dp), contentScale = ContentScale.Fit)
                        Spacer(Modifier.width(5.dp))
                    }
                    Text(
                        (if (homeJinxed) "🧂" else "") + m.home,
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    Text(
                        if (m.state == "pre") "x" else "${m.homeScore.ifBlank { "0" }} - ${m.awayScore.ifBlank { "0" }}",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.ExtraBold,
                        modifier = Modifier.padding(horizontal = 6.dp),
                    )
                    Text(
                        m.away + (if (awayJinxed) "🧂" else ""),
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        textAlign = TextAlign.End,
                        modifier = Modifier.weight(1f),
                    )
                    if (m.awayLogo.isNotBlank()) {
                        Spacer(Modifier.width(5.dp))
                        AsyncImage(model = m.awayLogo, contentDescription = m.away, modifier = Modifier.size(22.dp), contentScale = ContentScale.Fit)
                    }
                }
            }
            if (flash != null) {
                Spacer(Modifier.height(6.dp))
                Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                    Surface(shape = RoundedCornerShape(50), color = if (flash.isSad) Color(0xFFEF4444) else Color(0xFF22C55E)) {
                        Text(
                            flash.badge,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = Color.White,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 2.dp),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ElevatorRow(row: StandingRow, isFav: Boolean, isJinx: Boolean, expanded: Boolean = false, modifier: Modifier = Modifier) {
    val zoneColor = if (row.zoneColor.isBlank()) Color.Transparent
    else runCatching { Color(android.graphics.Color.parseColor(row.zoneColor)) }.getOrDefault(Color.Transparent)

    val rowBg by animateColorAsState(
        when {
            isFav -> Color(0xFF22C55E).copy(alpha = 0.28f)
            isJinx -> Color(0x28F59E0B)
            row.delta > 0 -> Color(0x1822C55E)
            row.delta < 0 -> Color(0x18EF4444)
            else -> Color.Transparent
        },
        label = "elevBg",
    )

    val tr = rememberInfiniteTransition(label = "elevArrow")
    val bob by tr.animateFloat(
        initialValue = -1.2f,
        targetValue = 1.2f,
        animationSpec = infiniteRepeatable(tween(800), RepeatMode.Reverse),
        label = "elevBob",
    )

    Row(
        modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .background(rowBg)
            .padding(vertical = 4.dp, horizontal = 3.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.width(2.5.dp).height(16.dp).background(zoneColor, RoundedCornerShape(2.dp)))
        Spacer(Modifier.width(3.dp))
        Text(
            "${row.rank}",
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.width(17.dp),
            textAlign = TextAlign.Center,
        )
        if (row.logo.isNotBlank()) {
            AsyncImage(model = row.logo, contentDescription = null, modifier = Modifier.size(15.dp), contentScale = ContentScale.Fit)
            Spacer(Modifier.width(3.dp))
        }
        Text(
            teamAbbr3(row.team) + (if (isJinx) "🧂" else ""),
            fontSize = 11.sp,
            color = MaterialTheme.colorScheme.onSurface,
            fontWeight = if (isFav || isJinx) FontWeight.ExtraBold else FontWeight.SemiBold,
            maxLines = 1,
            modifier = Modifier.weight(1f),
        )
        if (expanded) {
            Text(
                "${row.points}",
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                color = if (row.live) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.width(22.dp),
                textAlign = TextAlign.Center,
            )
            Text(
                "${row.played}",
                fontSize = 10.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.width(19.dp),
                textAlign = TextAlign.Center,
            )
            Text(
                "${row.wins}",
                fontSize = 10.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.width(19.dp),
                textAlign = TextAlign.Center,
            )
            Text(
                if (row.gd > 0) "+${row.gd}" else "${row.gd}",
                fontSize = 10.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.width(24.dp),
                textAlign = TextAlign.Center,
            )
        } else {
            Text(
                "${row.points}",
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                color = if (row.live) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.padding(end = 3.dp),
            )
        }
        Box(Modifier.width(10.dp), contentAlignment = Alignment.Center) {
            when {
                row.delta > 0 -> Text("▲", fontSize = 8.sp, color = Color(0xFF22C55E), modifier = Modifier.offset(y = bob.dp))
                row.delta < 0 -> Text("▼", fontSize = 8.sp, color = Color(0xFFEF4444), modifier = Modifier.offset(y = (-bob).dp))
                row.live -> Box(Modifier.size(4.5.dp).background(Color(0xFF38BDF8), CircleShape))
                else -> Spacer(Modifier.width(4.dp))
            }
        }
    }
}

private fun teamAbbr3(name: String): String {
    val clean = name.trim()
    val known = mapOf(
        "flamengo" to "FLA", "palmeiras" to "PAL", "botafogo" to "BOT", "vasco" to "VAS",
        "vasco da gama" to "VAS", "fluminense" to "FLU", "corinthians" to "COR", "são paulo" to "SAO",
        "sao paulo" to "SAO", "santos" to "SAN", "grêmio" to "GRE", "gremio" to "GRE",
        "internacional" to "INT", "cruzeiro" to "CRU", "atlético-mg" to "CAM", "atletico-mg" to "CAM",
        "athletico-pr" to "CAP", "bahia" to "BAH", "fortaleza" to "FOR", "vitória" to "VIT",
        "vitoria" to "VIT", "bragantino" to "RBB", "red bull bragantino" to "RBB", "mirassol" to "MIR",
        "coritiba" to "CFC", "sport" to "SPT", "ceará" to "CEA", "ceara" to "CEA",
        "juventude" to "JUV", "cuiabá" to "CUI", "cuiaba" to "CUI", "goiás" to "GOI",
        "real madrid" to "RMA", "barcelona" to "BAR", "manchester city" to "MCI", "arsenal" to "ARS",
        "liverpool" to "LIV", "chelsea" to "CHE", "manchester united" to "MUN",
    )
    known[clean.lowercase()]?.let { return it }
    val letters = clean.replace(Regex("[^A-Za-zÀ-ÿ]"), "").uppercase()
    return letters.take(3).ifBlank { "---" }
}
