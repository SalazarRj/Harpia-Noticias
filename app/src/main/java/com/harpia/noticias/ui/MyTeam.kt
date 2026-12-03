package com.harpia.noticias.ui

import android.content.Context
import android.content.Intent
import android.provider.CalendarContract
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.Leaderboard
import androidx.compose.material.icons.outlined.NotificationsActive
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Tv
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.harpia.noticias.data.Api
import com.harpia.noticias.data.ApiX
import com.harpia.noticias.data.Article
import com.harpia.noticias.data.MatchTime
import com.harpia.noticias.data.SportMatch
import com.harpia.noticias.data.Store
import com.harpia.noticias.data.TeamGame
import com.harpia.noticias.data.TeamOverview
import com.harpia.noticias.data.TeamSearchResult
import com.harpia.noticias.push.LiveMatchService
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/*
 * v0.15 — "Meu time": contagem regressiva para o próximo jogo, onde assistir, adicionar à agenda,
 * jogo ao vivo (com "Acompanhar ao vivo"), últimos resultados, posição na tabela e notícias do clube.
 */

/** Cache em memória para a Home e a tela "Meu time" não buscarem duas vezes. */
object TeamCache {
    val data = mutableStateMapOf<String, TeamOverview>()
    val loadedAt = HashMap<String, Long>()

    suspend fun get(name: String, force: Boolean = false): TeamOverview? {
        val age = System.currentTimeMillis() - (loadedAt[name] ?: 0L)
        val cached = data[name]
        val hot = cached?.live != null
        if (!force && cached != null && age < (if (hot) 5_000L else 5 * 60_000L)) return cached
        val fresh = runCatching { ApiX.teamOverview(name) }.getOrNull() ?: return cached
        data[name] = fresh
        loadedAt[name] = System.currentTimeMillis()
        return fresh
    }
}

fun canAddFavoriteTeam(): Boolean =
    Store.isPro.value || Store.favoriteTeams.value.size < Store.proConfig.value.freeMaxTeams.coerceAtLeast(1)

fun addToCalendar(context: Context, g: TeamGame) {
    val start = MatchTime.parse(g.dateIso) ?: return
    val intent = Intent(Intent.ACTION_INSERT).apply {
        data = CalendarContract.Events.CONTENT_URI
        putExtra(CalendarContract.EXTRA_EVENT_BEGIN_TIME, start)
        putExtra(CalendarContract.EXTRA_EVENT_END_TIME, start + 2 * 3600_000L)
        putExtra(CalendarContract.Events.TITLE, "⚽ ${g.home} x ${g.away}")
        putExtra(CalendarContract.Events.DESCRIPTION, listOf(g.league, if (g.broadcast.isNotBlank()) "Onde assistir: ${g.broadcast}" else "").filter { it.isNotBlank() }.joinToString("\n") + "\n\nvia Harpia Notícias")
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    runCatching { context.startActivity(intent) }
}

@Composable
private fun CountdownRow(dateIso: String) {
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(dateIso) {
        while (true) {
            now = System.currentTimeMillis()
            delay(1000L)
        }
    }
    val parts = MatchTime.countdown(dateIso, now)
    val labels = listOf("DIAS", "HORAS", "MIN", "SEG")
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        parts.forEachIndexed { i, v ->
            Surface(shape = RoundedCornerShape(12.dp), color = MaterialTheme.colorScheme.surface, modifier = Modifier.weight(1f)) {
                Column(Modifier.padding(vertical = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(v.toString(), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                    Text(tl(labels[i]), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}

@Composable
private fun TeamsLine(g: TeamGame, showScore: Boolean) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.End) {
            Text(g.home, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.End, modifier = Modifier.weight(1f, fill = false))
            Spacer(Modifier.width(6.dp))
            if (g.homeLogo.isNotBlank()) AsyncImage(model = g.homeLogo, contentDescription = null, modifier = Modifier.size(28.dp), contentScale = ContentScale.Fit)
        }
        Text(
            if (showScore) "${g.homeScore} x ${g.awayScore}" else "x",
            style = if (showScore) MaterialTheme.typography.titleLarge else MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(horizontal = 10.dp),
        )
        Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
            if (g.awayLogo.isNotBlank()) AsyncImage(model = g.awayLogo, contentDescription = null, modifier = Modifier.size(28.dp), contentScale = ContentScale.Fit)
            Spacer(Modifier.width(6.dp))
            Text(g.away, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

/** Cartão para a Home/Esportes: ao vivo, ou contagem regressiva para o próximo jogo. */
@Composable
fun MyTeamBanner(onOpenMyTeam: () -> Unit, modifier: Modifier = Modifier) {
    val team = Store.favoriteTeams.value.firstOrNull()
    if (team == null) {
        Surface(onClick = onOpenMyTeam, shape = RoundedCornerShape(20.dp), color = LocalNewsColors.current.card, modifier = modifier.fillMaxWidth()) {
            Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("⚽", fontSize = 26.sp)
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(tl("Escolha seu time do coração"), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                    Text(tl("Contagem para o próximo jogo, onde assistir, tabela e alertas de gol."), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
        return
    }
    LaunchedEffect(team) { TeamCache.get(team) }
    val ov = TeamCache.data[team]
    val t = ov?.team
    val live = ov?.live
    val next = ov?.next?.firstOrNull()
    if (ov == null || !ov.found || (live == null && next == null)) return
    Surface(onClick = onOpenMyTeam, shape = RoundedCornerShape(20.dp), color = MaterialTheme.colorScheme.secondaryContainer, modifier = modifier.fillMaxWidth()) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (!t?.logo.isNullOrBlank()) {
                    AsyncImage(model = t?.logo, contentDescription = null, modifier = Modifier.size(20.dp), contentScale = ContentScale.Fit)
                    Spacer(Modifier.width(6.dp))
                }
                Text(
                    if (live != null) "${t?.name.orEmpty()} · " + tl("AO VIVO") else tf("Próximo jogo do %s", t?.name.orEmpty()),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = if (live != null) Color(0xFFE53935) else MaterialTheme.colorScheme.onSecondaryContainer,
                    modifier = Modifier.weight(1f),
                )
                val g = live ?: next
                if (g != null) Text(g.league, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (live != null) {
                TeamsLine(live, showScore = true)
                Text(localizeStatus(live.statusText), style = MaterialTheme.typography.labelMedium, color = Color(0xFFE53935), modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center)
            } else if (next != null) {
                TeamsLine(next, showScore = false)
                CountdownRow(next.dateIso)
                Text(
                    MatchTime.kickoffLabel(next.dateIso) + if (next.broadcast.isNotBlank()) " · 📺 ${next.broadcast}" else "",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.fillMaxWidth(),
                    textAlign = TextAlign.Center,
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MyTeamScreen(
    onBack: () -> Unit,
    onOpenMatch: (SportMatch) -> Unit,
    onOpen: (Article) -> Unit,
    onPro: () -> Unit = {},
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val favs = Store.favoriteTeams.value.toList()
    var chosen by rememberSaveable { mutableStateOf(favs.firstOrNull().orEmpty()) }
    val selected = if (chosen in favs) chosen else favs.firstOrNull().orEmpty()
    var showPicker by remember { mutableStateOf(false) }
    var loading by remember { mutableStateOf(false) }
    var news by remember { mutableStateOf<List<Article>>(emptyList()) }
    var showTable by remember { mutableStateOf(false) }
    var notice by remember { mutableStateOf("") }

    LaunchedEffect(selected) {
        if (selected.isBlank()) return@LaunchedEffect
        loading = TeamCache.data[selected] == null
        TeamCache.get(selected, force = TeamCache.data[selected]?.live != null)
        loading = false
        news = runCatching { Api.news(null, "sports", selected, null) }.getOrDefault(emptyList()).take(8)
    }
    // Atualiza sozinho a cada 5 s enquanto o time está em campo
    LaunchedEffect(selected, TeamCache.data[selected]?.live?.id) {
        if (selected.isBlank()) return@LaunchedEffect
        while (TeamCache.data[selected]?.live != null) {
            delay(5_000L)
            TeamCache.get(selected, force = true)
        }
    }

    if (showPicker || favs.isEmpty()) {
        TeamPickerDialog(
            onDismiss = { showPicker = false; if (Store.favoriteTeams.value.isEmpty()) onBack() },
            onPicked = { name -> chosen = name; showPicker = false },
            onPro = onPro,
        )
    }

    val ov = TeamCache.data[selected]
    val tableTeam = ov?.team
    if (showTable && tableTeam != null) {
        androidx.compose.ui.window.Dialog(
            onDismissRequest = { showTable = false },
            properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false),
        ) {
            StandingsScreen(initialLeague = tableTeam.leagueSlug, highlight = setOf(tableTeam.name), onBack = { showTable = false })
        }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(containerColor = LocalNewsColors.current.card),
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.Filled.ArrowBack, "Voltar") } },
                title = { Text(tl("Meu time"), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold) },
                actions = { TextButton(onClick = { showPicker = true }) { Text(tl("Trocar / adicionar")) } },
            )
        },
    ) { pad ->
        LazyColumn(
            Modifier.fillMaxSize().padding(pad),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            if (favs.size > 1) {
                item(key = "chips") {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(favs, key = { it }) { name ->
                            FilterChip(selected = name == selected, onClick = { chosen = name }, label = { Text(name) }, shape = RoundedCornerShape(50))
                        }
                    }
                }
            }
            if (notice.isNotBlank()) {
                item(key = "notice") {
                    Text(notice, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                }
            }
            when {
                loading -> item(key = "loading") {
                    Box(Modifier.fillMaxWidth().padding(40.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
                }
                ov == null || !ov.found || ov.team == null -> item(key = "nf") {
                    MessageState(
                        "Não encontramos \"$selected\"",
                        "Tente escolher o time de novo pela busca (os dados vêm das ligas principais).",
                        onRetry = { scope.launch { TeamCache.get(selected, force = true) } },
                    )
                }
                else -> {
                    val t = tableTeam ?: return@LazyColumn
                    item(key = "head") {
                        Surface(shape = RoundedCornerShape(22.dp), color = LocalNewsColors.current.card, modifier = Modifier.fillMaxWidth()) {
                            Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                                if (t.logo.isNotBlank()) AsyncImage(model = t.logo, contentDescription = t.name, modifier = Modifier.size(56.dp), contentScale = ContentScale.Fit)
                                Spacer(Modifier.width(14.dp))
                                Column(Modifier.weight(1f)) {
                                    Text(t.fullName.ifBlank { t.name }, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                                    Text(t.league, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    ov.standing?.let { s ->
                                        Spacer(Modifier.height(4.dp))
                                        Text(
                                            "${s.rank}º lugar · ${s.points} pts em ${s.played} jogos" + if (s.zoneLabel.isNotBlank()) " · ${s.zoneLabel}" else "",
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = FontWeight.SemiBold,
                                            color = MaterialTheme.colorScheme.primary,
                                        )
                                    }
                                }
                            }
                        }
                    }
                    ov.live?.let { g ->
                        item(key = "live") {
                            val following = g.id in LiveMatchService.following.value
                            Surface(onClick = { onOpenMatch(g.toSportMatch()) }, shape = RoundedCornerShape(22.dp), color = Color(0x1FE53935), modifier = Modifier.fillMaxWidth()) {
                                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                    Text(tl("AO VIVO") + " · " + localizeStatus(g.statusText), color = Color(0xFFE53935), style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                                    TeamsLine(g, showScore = true)
                                    Button(
                                        onClick = {
                                            if (following) LiveMatchService.unfollow(context, g.id)
                                            else if (!LiveMatchService.follow(context, g.toSportMatch())) notice = "No plano grátis você acompanha ${Store.proConfig.value.freeMaxLiveFollow} jogo por vez. Com o Pro, até 5."
                                        },
                                        modifier = Modifier.fillMaxWidth(),
                                    ) {
                                        Icon(Icons.Outlined.NotificationsActive, null, Modifier.size(18.dp))
                                        Spacer(Modifier.width(8.dp))
                                        Text(if (following) tl("Acompanhando (toque para parar)") else tl("Acompanhar ao vivo com alerta de gol"))
                                    }
                                }
                            }
                        }
                    }
                    ov.next.firstOrNull()?.let { g ->
                        item(key = "next") {
                            Surface(shape = RoundedCornerShape(22.dp), color = MaterialTheme.colorScheme.secondaryContainer, modifier = Modifier.fillMaxWidth()) {
                                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                    Text(tl("Próximo jogo") + " · " + g.league, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                                    TeamsLine(g, showScore = false)
                                    CountdownRow(g.dateIso)
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Icon(Icons.Outlined.Tv, null, Modifier.size(16.dp), tint = MaterialTheme.colorScheme.primary)
                                        Spacer(Modifier.width(6.dp))
                                        Text(
                                            MatchTime.kickoffLabel(g.dateIso) + " · " + tl("Onde assistir") + ": " + g.broadcast.ifBlank { tl("A confirmar") },
                                            style = MaterialTheme.typography.bodySmall,
                                        )
                                    }
                                    OutlinedButton(onClick = { addToCalendar(context, g) }, modifier = Modifier.fillMaxWidth()) {
                                        Icon(Icons.Outlined.CalendarMonth, null, Modifier.size(18.dp))
                                        Spacer(Modifier.width(8.dp))
                                        Text(tl("Adicionar à agenda"))
                                    }
                                }
                            }
                        }
                    }
                    if (ov.next.size > 1) {
                        item(key = "upcoming") {
                            GamesCard("Próximos jogos", ov.next.drop(1)) { g -> onOpenMatch(g.toSportMatch()) }
                        }
                    }
                    if (ov.last.isNotEmpty()) {
                        item(key = "last") {
                            GamesCard("Últimos resultados", ov.last) { g -> onOpenMatch(g.toSportMatch()) }
                        }
                    }
                    ov.standing?.let { s ->
                        item(key = "table") {
                            Surface(shape = RoundedCornerShape(22.dp), color = LocalNewsColors.current.card, modifier = Modifier.fillMaxWidth()) {
                                Column(Modifier.padding(16.dp)) {
                                    Text(tl("Na tabela") + " · " + s.league, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                                    Spacer(Modifier.height(10.dp))
                                    StandingsTable(s.around, highlight = setOf(t.name))
                                    Spacer(Modifier.height(8.dp))
                                    OutlinedButton(onClick = { showTable = true }, modifier = Modifier.fillMaxWidth()) {
                                        Icon(Icons.Outlined.Leaderboard, null, Modifier.size(18.dp))
                                        Spacer(Modifier.width(8.dp))
                                        Text(tl("Ver tabela completa"))
                                    }
                                }
                            }
                        }
                    }
                    if (news.isNotEmpty()) {
                        item(key = "news_title") { SectionTitle(tf("Notícias do %s", t.name)) }
                        items(news, key = { "n_" + it.link }) { a -> CompactNewsCard(a, onOpen) }
                    }
                }
            }
        }
    }
}

@Composable
private fun GamesCard(title: String, games: List<TeamGame>, onClick: (TeamGame) -> Unit) {
    Surface(shape = RoundedCornerShape(22.dp), color = LocalNewsColors.current.card, modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            games.forEach { g ->
                Row(
                    Modifier.fillMaxWidth().clickableNoRipple { onClick(g) },
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (g.result.isNotBlank()) {
                        val c = when (g.result) { "V" -> Color(0xFF22C55E); "D" -> Color(0xFFEF4444); else -> Color(0xFF94A3B8) }
                        Box(Modifier.size(22.dp).background(c, CircleShape), contentAlignment = Alignment.Center) {
                            Text(g.result, color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        }
                        Spacer(Modifier.width(10.dp))
                    }
                    Column(Modifier.weight(1f)) {
                        Text(
                            if (g.state == "post") "${g.home} ${g.homeScore} x ${g.awayScore} ${g.away}" else "${g.home} x ${g.away}",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            listOf(if (g.state == "post") MatchTime.kickoffLabel(g.dateIso).substringBefore(" · ") else MatchTime.kickoffLabel(g.dateIso), g.league, g.broadcast)
                                .filter { it.isNotBlank() }.joinToString(" · "),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
    }
}

/** Busca e escolhe times (respeita o limite do plano grátis). */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TeamPickerDialog(onDismiss: () -> Unit, onPicked: (String) -> Unit, onPro: () -> Unit = {}) {
    val scope = rememberCoroutineScope()
    var q by remember { mutableStateOf("") }
    var results by remember { mutableStateOf<List<TeamSearchResult>>(emptyList()) }
    var searching by remember { mutableStateOf(false) }
    var msg by remember { mutableStateOf("") }
    val quick = listOf("Flamengo", "Palmeiras", "Corinthians", "São Paulo", "Vasco", "Fluminense", "Botafogo", "Grêmio", "Internacional", "Cruzeiro", "Atlético-MG", "Santos", "Bahia", "Fortaleza")

    fun pick(name: String) {
        val already = name in Store.favoriteTeams.value
        if (!already && !canAddFavoriteTeam()) {
            msg = "No plano grátis você segue ${Store.proConfig.value.freeMaxTeams} time. Remova o atual ou assine o Pro para seguir vários."
            return
        }
        if (!already) Store.toggleFavoriteTeam(name)
        TeamCache.data.remove(name)
        onPicked(name)
    }

    fun search() {
        if (q.trim().length < 2) return
        searching = true
        scope.launch {
            results = runCatching { Api.searchTeams(q) }.getOrDefault(emptyList())
            searching = false
        }
    }

    androidx.compose.material3.AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(tl("Seu time")) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (Store.favoriteTeams.value.isNotEmpty()) {
                    Text(tl("Seguindo:"), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Store.favoriteTeams.value.forEach { name ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(name, Modifier.weight(1f), fontWeight = FontWeight.SemiBold)
                            IconButton(onClick = { Store.toggleFavoriteTeam(name); TeamCache.data.remove(name) }) { Icon(Icons.Filled.Close, "Remover") }
                        }
                    }
                }
                OutlinedTextField(
                    value = q,
                    onValueChange = { q = it },
                    singleLine = true,
                    placeholder = { Text(tl("Buscar time (ex.: Flamengo, Real Madrid)")) },
                    trailingIcon = { IconButton(onClick = { search() }) { Icon(Icons.Outlined.Search, "Buscar") } },
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = { search() }),
                    modifier = Modifier.fillMaxWidth(),
                )
                if (searching) CircularProgressIndicator(Modifier.size(22.dp))
                if (results.isNotEmpty()) {
                    Column(Modifier.height(200.dp).verticalScroll(rememberScrollState())) {
                        results.forEach { r ->
                            Row(
                                Modifier.fillMaxWidth().clickableNoRipple { pick(r.name) }.padding(vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                if (r.badge.isNotBlank()) AsyncImage(model = r.badge, contentDescription = null, modifier = Modifier.size(26.dp))
                                Spacer(Modifier.width(10.dp))
                                Column {
                                    Text(r.name, fontWeight = FontWeight.SemiBold)
                                    Text(r.league, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                        }
                    }
                } else {
                    Text(tl("Populares"), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        quick.forEach { n ->
                            FilterChip(selected = n in Store.favoriteTeams.value, onClick = { pick(n) }, label = { Text(n, fontSize = 12.sp) }, shape = RoundedCornerShape(50))
                        }
                    }
                }
                if (msg.isNotBlank()) {
                    Text(msg, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                    TextButton(onClick = onPro) { Text(tl("Conhecer o Pro")) }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(tl("Fechar")) } },
    )
}
