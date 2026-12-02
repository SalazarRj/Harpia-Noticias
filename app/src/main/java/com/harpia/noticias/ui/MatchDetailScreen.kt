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
import coil.compose.AsyncImage
import com.harpia.noticias.data.Api
import com.harpia.noticias.data.MatchDetail
import com.harpia.noticias.data.SportMatch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MatchDetailScreen(
    match: SportMatch,
    onBack: () -> Unit,
) {
    var detail by remember { mutableStateOf<MatchDetail?>(null) }
    var loading by remember { mutableStateOf(true) }

    LaunchedEffect(match.id) {
        loading = true
        detail = runCatching { Api.matchDetail(match.leagueSlug.ifBlank { "bra.1" }, match.id) }.getOrNull()
        loading = false
    }

    val live = match.state == "in"
    val headerTitle = if (match.stage.isNotBlank()) "${match.league} · ${match.stage}" else match.league

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(containerColor = LocalNewsColors.current.card),
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.Filled.ArrowBack, "Voltar") } },
                title = { Text(headerTitle, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, maxLines = 1) },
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
                                if (live) "AO VIVO · ${match.statusText}" else match.statusText,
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
                                if (match.state == "pre") "x" else "${match.homeScore}  -  ${match.awayScore}",
                                style = MaterialTheme.typography.headlineMedium,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 10.dp),
                            )
                            TeamBigCol(match.away, match.awayLogo, match.awayRank, Modifier.weight(1f))
                        }
                        Spacer(Modifier.height(14.dp))
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        Spacer(Modifier.height(10.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Outlined.Tv, null, Modifier.size(16.dp), tint = MaterialTheme.colorScheme.primary)
                            Spacer(Modifier.width(6.dp))
                            Text("Onde assistir: ${match.broadcast.ifBlank { "A confirmar" }}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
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
                                Text("Lances da partida", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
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
                                Text("Estatísticas", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                                d.stats.forEach { st ->
                                    val hv = st.home.replace("%", "").toFloatOrNull() ?: 0f
                                    val av = st.away.replace("%", "").toFloatOrNull() ?: 0f
                                    val tot = (hv + av).coerceAtLeast(1f)
                                    val hFrac = (hv / tot).coerceIn(0.05f, 0.95f)
                                    Column {
                                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                            Text(st.home, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Bold)
                                            Text(st.label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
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
                } else if (match.state == "pre") {
                    item {
                        Surface(shape = RoundedCornerShape(20.dp), color = LocalNewsColors.current.card, modifier = Modifier.fillMaxWidth()) {
                            Text(
                                "A partida ainda não começou. Assim que a bola rolar, gols, cartões e estatísticas ao vivo aparecem aqui.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(16.dp),
                            )
                        }
                    }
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
            Text("${rank}º na tabela", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
