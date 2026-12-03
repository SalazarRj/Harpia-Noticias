package com.harpia.noticias.ui

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.offset
import androidx.compose.ui.draw.alpha
import kotlinx.coroutines.delay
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.harpia.noticias.data.Api
import com.harpia.noticias.data.StandingRow
import com.harpia.noticias.data.StandingsCountry
import com.harpia.noticias.data.StandingsData

/*
 * v0.14 — Tabelas do futebol.
 * StandingsCard: tabela completa + legenda das zonas (cores vindas do ESPN) + regras da competição.
 * StandingsScreen: escolhe o país, depois o campeonato, e mostra a tabela.
 */

/** Usado se o Worker ainda for antigo (sem /api/sports/catalog). */
private val FALLBACK_CATALOG = listOf(
    StandingsCountry("Brasil", "🇧🇷", listOf("bra.1" to "Brasileirão Série A", "bra.2" to "Brasileirão Série B")),
    StandingsCountry("Inglaterra", "🏴", listOf("eng.1" to "Premier League")),
    StandingsCountry("Espanha", "🇪🇸", listOf("esp.1" to "La Liga")),
    StandingsCountry("Europa", "🇪🇺", listOf("uefa.champions" to "Champions League")),
    StandingsCountry("América do Sul", "🌎", listOf("conmebol.libertadores" to "Libertadores")),
)

private fun hexColor(s: String): Color? =
    if (s.isBlank()) null else runCatching { Color(android.graphics.Color.parseColor(s)) }.getOrNull()

private fun sameTeam(a: String, b: String): Boolean {
    val x = a.trim().lowercase()
    val y = b.trim().lowercase()
    if (x.isEmpty() || y.isEmpty()) return false
    return x == y || (x.length >= 5 && y.contains(x)) || (y.length >= 5 && x.contains(y))
}

@Composable
fun StandingsCard(
    data: StandingsData,
    highlight: Set<String> = emptySet(),
    title: String? = null,
    modifier: Modifier = Modifier,
) {
    Surface(shape = RoundedCornerShape(22.dp), color = LocalNewsColors.current.card, modifier = modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp)) {
            val isLiveTable = data.live || data.rows.any { it.live }
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                Text(title ?: tl("Classificação"), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                if (isLiveTable) LiveTablePill()
            }
            val sub = listOf(listOf(data.flag, data.label).filter { it.isNotBlank() }.joinToString(" "), data.season)
                .filter { it.isNotBlank() }.joinToString(" · ")
            if (sub.isNotBlank()) {
                Text(sub, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Spacer(Modifier.height(12.dp))
            StandingsTable(data.rows, highlight)
            StandingsLegend(data)
            StandingsRulesBlock(data)
        }
    }
}

@Composable
fun StandingsTable(rows: List<StandingRow>, highlight: Set<String> = emptySet()) {
    val muted = MaterialTheme.colorScheme.onSurfaceVariant

    var lastGroup: String? = null
    rows.forEachIndexed { idx, row ->
        if (row.group != lastGroup) {
            if (row.group.isNotBlank()) {
                if (idx > 0) Spacer(Modifier.height(10.dp))
                Text(row.group, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                Spacer(Modifier.height(4.dp))
            }
            StandingsHeader(muted)
            lastGroup = row.group
        }
        val isHi = highlight.any { sameTeam(it, row.team) }
        val zone = hexColor(row.zoneColor) ?: Color.Transparent
        Row(
            Modifier
                .fillMaxWidth()
                .background(
                    if (isHi) MaterialTheme.colorScheme.primary.copy(alpha = 0.14f) else Color.Transparent,
                    RoundedCornerShape(8.dp),
                )
                .padding(vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.width(3.dp).height(20.dp).background(zone, RoundedCornerShape(2.dp)))
            Spacer(Modifier.width(4.dp))
            Row(Modifier.width(34.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("${row.rank}", Modifier.width(19.dp), style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold)
                RankTrendIndicator(delta = row.delta, live = row.live)
            }
            Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
                if (row.logo.isNotBlank()) {
                    AsyncImage(model = row.logo, contentDescription = null, modifier = Modifier.size(18.dp), contentScale = ContentScale.Fit)
                    Spacer(Modifier.width(6.dp))
                }
                Text(
                    row.team,
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = if (isHi) FontWeight.Bold else FontWeight.Normal,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Cell("${row.points}", 28.dp, bold = true, color = if (row.live) MaterialTheme.colorScheme.primary else Color.Unspecified)
            Cell("${row.played}", 24.dp, color = muted)
            Cell("${row.wins}", 22.dp, color = muted)
            Cell("${row.draws}", 22.dp, color = muted)
            Cell("${row.losses}", 22.dp, color = muted)
            Cell(if (row.gd > 0) "+${row.gd}" else "${row.gd}", 32.dp, color = muted)
        }
    }
    Spacer(Modifier.height(8.dp))
    Text(
        tl("P pontos · J jogos · V vitórias · E empates · D derrotas · SG saldo de gols"),
        style = MaterialTheme.typography.labelSmall,
        color = muted,
    )
}

@Composable
private fun StandingsHeader(muted: Color) {
    Row(Modifier.fillMaxWidth().padding(bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Spacer(Modifier.width(7.dp))
        Text("#", Modifier.width(34.dp), style = MaterialTheme.typography.labelSmall, color = muted)
        Text(tl("Clube"), Modifier.weight(1f), style = MaterialTheme.typography.labelSmall, color = muted)
        Cell("P", 28.dp, bold = true)
        Cell("J", 24.dp, color = muted)
        Cell("V", 22.dp, color = muted)
        Cell("E", 22.dp, color = muted)
        Cell("D", 22.dp, color = muted)
        Cell("SG", 32.dp, color = muted)
    }
}

@Composable
private fun LiveTablePill() {
    val tr = rememberInfiniteTransition(label = "liveTablePill")
    val pulse by tr.animateFloat(
        initialValue = 0.35f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(900), RepeatMode.Reverse),
        label = "pulse",
    )
    Surface(shape = RoundedCornerShape(50), color = Color(0x22E53935)) {
        Row(Modifier.padding(horizontal = 8.dp, vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(6.dp).alpha(pulse).background(Color(0xFFE53935), CircleShape))
            Spacer(Modifier.width(5.dp))
            Text(tl("AO VIVO"), fontSize = 10.sp, fontWeight = FontWeight.Bold, color = Color(0xFFE53935))
        }
    }
}

@Composable
private fun RankTrendIndicator(delta: Int, live: Boolean) {
    if (delta == 0 && !live) {
        Spacer(Modifier.width(12.dp))
        return
    }
    val tr = rememberInfiniteTransition(label = "rankTrend")
    val bob by tr.animateFloat(
        initialValue = -1.2f,
        targetValue = 1.2f,
        animationSpec = infiniteRepeatable(tween(850), RepeatMode.Reverse),
        label = "bob",
    )
    val pulse by tr.animateFloat(
        initialValue = 0.45f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(1100), RepeatMode.Reverse),
        label = "dotPulse",
    )
    Box(Modifier.width(12.dp), contentAlignment = Alignment.Center) {
        when {
            delta > 0 -> Text(
                "▲",
                fontSize = 8.sp,
                lineHeight = 8.sp,
                color = Color(0xFF22C55E),
                modifier = Modifier.offset(y = bob.dp),
            )
            delta < 0 -> Text(
                "▼",
                fontSize = 8.sp,
                lineHeight = 8.sp,
                color = Color(0xFFEF4444),
                modifier = Modifier.offset(y = (-bob).dp),
            )
            else -> Box(
                Modifier.size(5.dp).alpha(pulse).background(Color(0xFF94A3B8), CircleShape),
            )
        }
    }
}

@Composable
private fun Cell(text: String, w: Dp, bold: Boolean = false, color: Color = Color.Unspecified) {
    Text(
        text,
        Modifier.width(w),
        style = MaterialTheme.typography.bodySmall,
        fontWeight = if (bold) FontWeight.Bold else FontWeight.Normal,
        color = color,
        textAlign = TextAlign.Center,
        maxLines = 1,
    )
}

@Composable
private fun StandingsLegend(data: StandingsData) {
    val zones = data.zones.ifEmpty {
        data.rows.filter { it.zoneLabel.isNotBlank() }
            .distinctBy { it.zoneLabel }
            .map { com.harpia.noticias.data.StandingZone(it.zoneLabel, it.zoneColor) }
    }
    if (zones.isEmpty()) return
    Spacer(Modifier.height(14.dp))
    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
    Spacer(Modifier.height(12.dp))
    Text(tl("Zonas de classificação"), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
    Spacer(Modifier.height(8.dp))
    zones.forEach { z ->
        val positions = data.rows.filter { it.zoneLabel == z.label }.map { it.rank }.sorted()
        val range = when {
            positions.isEmpty() -> ""
            positions.size == 1 -> "${positions.first()}º"
            positions.zipWithNext().all { (a, b) -> b == a + 1 } -> "${positions.first()}º ao ${positions.last()}º"
            else -> positions.joinToString(", ") { "${it}º" }
        }
        Row(Modifier.padding(vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(10.dp).background(hexColor(z.color) ?: Color(0xFF64748B), CircleShape))
            Spacer(Modifier.width(8.dp))
            Text(tl(z.label), style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f))
            if (range.isNotBlank() && data.rows.none { it.group.isNotBlank() }) {
                Text(range, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun StandingsRulesBlock(data: StandingsData) {
    val r = data.rules ?: return
    Spacer(Modifier.height(14.dp))
    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
    Spacer(Modifier.height(12.dp))
    Text(tl("Regras da competição"), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
    Spacer(Modifier.height(6.dp))
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    if (r.format.isNotBlank()) Text("• ${r.format}", style = MaterialTheme.typography.bodySmall, color = muted)
    if (r.points.isNotBlank()) Text("• ${r.points}", style = MaterialTheme.typography.bodySmall, color = muted)
    if (r.tiebreak.isNotEmpty()) {
        Spacer(Modifier.height(8.dp))
        Text(tl("Critérios de desempate"), style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.height(4.dp))
        r.tiebreak.forEachIndexed { i, c ->
            Text("${i + 1}. $c", style = MaterialTheme.typography.bodySmall, color = muted)
        }
    }
    if (r.note.isNotBlank()) {
        Spacer(Modifier.height(6.dp))
        Text(r.note, style = MaterialTheme.typography.labelSmall, color = muted)
    }
}

/** Tela cheia: escolhe o país → campeonato → tabela completa. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StandingsScreen(initialLeague: String? = null, highlight: Set<String> = emptySet(), onBack: () -> Unit) {
    var catalog by remember { mutableStateOf<List<StandingsCountry>>(emptyList()) }
    var country by rememberSaveable { mutableStateOf("") }
    var league by rememberSaveable { mutableStateOf(initialLeague ?: "bra.1") }
    var data by remember { mutableStateOf<StandingsData?>(null) }
    var loading by remember { mutableStateOf(true) }

    LaunchedEffect(Unit) {
        catalog = runCatching { Api.standingsCatalog() }.getOrNull()?.takeIf { it.isNotEmpty() } ?: FALLBACK_CATALOG
        if (country.isBlank()) {
            country = catalog.firstOrNull { c -> c.leagues.any { it.first == league } }?.country
                ?: catalog.firstOrNull()?.country.orEmpty()
        }
    }
    LaunchedEffect(league) {
        loading = true
        while (true) {
            val fresh = runCatching { Api.standings(league) }.getOrNull()
            if (fresh != null) data = fresh
            loading = false
            if (fresh?.live != true) break
            delay(15_000L)
        }
    }

    val current = catalog.firstOrNull { it.country == country }
    val favs = com.harpia.noticias.data.Store.favoriteTeams.value

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(containerColor = LocalNewsColors.current.card),
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.Filled.ArrowBack, "Voltar") } },
                title = { Text(tl("Tabelas do futebol"), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold) },
            )
        },
    ) { pad ->
        LazyColumn(
            Modifier.fillMaxSize().padding(pad),
            contentPadding = PaddingValues(vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            item(key = "countries") {
                Column {
                    Text(tl("País"), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(horizontal = 16.dp))
                    Spacer(Modifier.height(6.dp))
                    LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(catalog, key = { it.country }) { c ->
                            FilterChip(
                                selected = c.country == country,
                                onClick = {
                                    country = c.country
                                    if (c.leagues.none { it.first == league }) c.leagues.firstOrNull()?.let { league = it.first }
                                },
                                label = { Text("${c.flag} ${c.country}".trim(), fontSize = 13.sp) },
                                shape = RoundedCornerShape(50),
                            )
                        }
                    }
                }
            }
            if (current != null) {
                item(key = "leagues") {
                    Column {
                        Text(tl("Campeonato"), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(horizontal = 16.dp))
                        Spacer(Modifier.height(6.dp))
                        LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            items(current.leagues, key = { it.first }) { (slug, label) ->
                                FilterChip(
                                    selected = slug == league,
                                    onClick = { league = slug },
                                    label = { Text(label, fontSize = 13.sp) },
                                    shape = RoundedCornerShape(50),
                                )
                            }
                        }
                    }
                }
            }
            item(key = "table") {
                Box(Modifier.padding(horizontal = 16.dp)) {
                    val d = data
                    when {
                        loading -> Box(Modifier.fillMaxWidth().padding(40.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
                        d == null || d.rows.isEmpty() -> Surface(shape = RoundedCornerShape(20.dp), color = LocalNewsColors.current.card, modifier = Modifier.fillMaxWidth()) {
                            Text(
                                tl("Tabela indisponível no momento para este campeonato (pode estar entre temporadas ou ser só mata-mata)."),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(16.dp),
                            )
                        }
                        else -> StandingsCard(d, highlight = highlight + favs)
                    }
                }
            }
        }
    }
}
