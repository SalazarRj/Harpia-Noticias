package com.harpia.noticias.admin

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Error
import androidx.compose.material.icons.outlined.AttachMoney
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Cloud
import androidx.compose.material.icons.outlined.DeleteSweep
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.Sync
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import java.text.NumberFormat
import java.util.Locale

@Composable
fun DashboardScreen(
    snack: (String) -> Unit,
    onOpenCuration: () -> Unit = {},
    onOpenSources: () -> Unit = {},
    onOpenPro: () -> Unit = {},
    onOpenReleases: () -> Unit = {},
) {
    val scope = rememberCoroutineScope()
    var status by remember { mutableStateOf<Status?>(null) }
    var subCount by remember { mutableIntStateOf(0) }
    var channels by remember { mutableStateOf<ReleaseChannels?>(null) }
    var loading by remember { mutableStateOf(false) }
    var busyAction by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }

    fun load() = scope.launch {
        loading = true
        try {
            status = AdminApi.status()
            error = null
            subCount = runCatching { AdminApi.subscribers().count { it.effectiveStatus == "active" } }.getOrDefault(0)
            channels = runCatching { AdminApi.releaseChannels() }.getOrNull()
        } catch (e: Exception) {
            error = e.message
        } finally {
            loading = false
        }
    }
    LaunchedEffect(Unit) { load() }

    val nf = NumberFormat.getIntegerInstance(Locale("pt", "BR"))
    val s = status

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        if (error != null && s == null) {
            Panel(borderColor = AdminColors.error.copy(alpha = 0.5f)) {
                Text("Sem conexão com o Worker", style = MaterialTheme.typography.titleMedium, color = AdminColors.error)
                Spacer(Modifier.height(4.dp))
                Text(error ?: "", color = AdminColors.muted, fontSize = 13.sp)
                TextButton(onClick = { load() }) { Text("Tentar novamente") }
            }
        }

        // 2x2 KPI Grid — cada card navega direto para a seção correspondente
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            KpiCard(
                label = "Notícias",
                value = s?.let { nf.format(it.articles) } ?: "—",
                sub = s?.let { "${it.pinned} fixadas" } ?: "",
                accent = AdminColors.gold,
                modifier = Modifier.weight(1f),
                onClick = onOpenCuration,
            )
            KpiCard(
                label = "Fontes",
                value = s?.let { "${it.enabledSources}/${it.sources}" } ?: "—",
                sub = "ativas",
                accent = AdminColors.accent,
                modifier = Modifier.weight(1f),
                onClick = onOpenSources,
            )
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            KpiCard(
                label = "VIP / Pro",
                value = "$subCount",
                sub = "ativos agora",
                accent = AdminColors.gold,
                modifier = Modifier.weight(1f),
                onClick = onOpenPro,
            )
            KpiCard(
                label = "Versão",
                value = s?.let { "v${it.version}" } ?: "v${BuildConfig.VERSION_NAME}",
                sub = channels?.appStable?.let { "App v${it.versionName}" } ?: "Worker",
                accent = AdminColors.accent,
                modifier = Modifier.weight(1f),
                onClick = onOpenReleases,
            )
        }

        // Ações rápidas
        Text("Ações rápidas", style = MaterialTheme.typography.titleMedium, color = Color(0xFFE2E8F0))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            QuickActionTile(
                icon = Icons.Outlined.Sync,
                label = "Atualizar RSS",
                accent = AdminColors.gold,
                busy = busyAction == "rss",
                modifier = Modifier.weight(1f),
            ) {
                scope.launch {
                    busyAction = "rss"
                    runCatching { status = AdminApi.refresh(); snack("RSS, Finanças e Clima atualizados!") }
                        .onFailure { snack("Erro: ${it.message}") }
                    busyAction = ""
                }
            }
            QuickActionTile(
                icon = Icons.Outlined.AutoAwesome,
                label = "Gerar Resumo",
                accent = AdminColors.gold,
                busy = busyAction == "brief",
                modifier = Modifier.weight(1f),
            ) {
                scope.launch {
                    busyAction = "brief"
                    runCatching { AdminApi.generateAutoBriefing(); snack("Resumo matinal gerado no Harpia Pro!") }
                        .onFailure { snack("Erro: ${it.message}") }
                    busyAction = ""
                }
            }
            QuickActionTile(
                icon = Icons.Outlined.DeleteSweep,
                label = "Limpar Cache",
                accent = AdminColors.accent,
                busy = busyAction == "cache",
                modifier = Modifier.weight(1f),
            ) {
                scope.launch {
                    busyAction = "cache"
                    runCatching { status = AdminApi.clearCache(); snack("Cache limpo (fixadas mantidas)") }
                        .onFailure { snack("Erro: ${it.message}") }
                    busyAction = ""
                }
            }
        }

        // Canais de Release resumo
        Panel {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text("Canais de Release", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                TextButton(onClick = onOpenReleases) { Text("Gerenciar", fontSize = 12.sp) }
            }
            Spacer(Modifier.height(6.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ChannelBadge("Alpha", channels?.appAlpha?.versionName?.let { "v$it" } ?: "—", Color(0xFF14B8A6), Modifier.weight(1f), onOpenReleases)
                ChannelBadge("Beta", channels?.appBeta?.versionName?.let { "v$it" } ?: "—", AdminColors.gold, Modifier.weight(1f), onOpenReleases)
                ChannelBadge("Lançamento", channels?.appStable?.versionName?.let { "v$it" } ?: "—", AdminColors.accent, Modifier.weight(1f), onOpenReleases)
            }
        }

        // Integridade do Sistema
        Panel {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text("Integridade do Sistema", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                IconButton(onClick = { load() }, modifier = Modifier.size(32.dp)) {
                    if (loading) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                    else Icon(Icons.Outlined.Refresh, "Recarregar", Modifier.size(20.dp))
                }
            }
            Spacer(Modifier.height(10.dp))
            if (s != null) {
                JobTile(Icons.Outlined.Schedule, "Cron RSS", s.rss, s.serverTime, onClick = onOpenSources)
                Spacer(Modifier.height(8.dp))
                JobTile(Icons.Outlined.AttachMoney, "Finanças", s.finance, s.serverTime, onClick = {
                    if (busyAction.isEmpty()) scope.launch {
                        busyAction = "rss"
                        runCatching { status = AdminApi.refresh(); snack("Finanças e RSS atualizados!") }
                            .onFailure { snack("Erro: ${it.message}") }
                        busyAction = ""
                    }
                })
                Spacer(Modifier.height(8.dp))
                JobTile(Icons.Outlined.Cloud, "Clima", s.weather, s.serverTime, onClick = {
                    if (busyAction.isEmpty()) scope.launch {
                        busyAction = "rss"
                        runCatching { status = AdminApi.refresh(); snack("Clima e RSS atualizados!") }
                            .onFailure { snack("Erro: ${it.message}") }
                        busyAction = ""
                    }
                })
                if (s.rssErrors.isNotEmpty()) {
                    Spacer(Modifier.height(10.dp))
                    Text("Fontes com alerta (${s.rssErrors.size})", color = AdminColors.warn, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                    s.rssErrors.take(4).forEach {
                        Text("• $it", color = AdminColors.muted, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            } else if (loading) {
                Box(Modifier.fillMaxWidth().padding(20.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
            }
        }
        Spacer(Modifier.height(12.dp))
    }
}

@Composable
private fun KpiCard(label: String, value: String, sub: String, accent: Color, modifier: Modifier = Modifier, onClick: () -> Unit = {}) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(18.dp),
        color = AdminColors.panel,
        border = BorderStroke(1.dp, accent.copy(alpha = 0.35f)),
        modifier = modifier,
    ) {
        Column(Modifier.padding(14.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(label, color = AdminColors.muted, fontSize = 12.sp, modifier = Modifier.weight(1f))
                Text("›", color = accent.copy(alpha = 0.8f), fontSize = 14.sp, fontWeight = FontWeight.Bold)
            }
            Spacer(Modifier.height(4.dp))
            Text(value, color = accent, fontSize = 24.sp, fontWeight = FontWeight.Bold, maxLines = 1)
            if (sub.isNotBlank()) {
                Text(sub, color = AdminColors.muted, fontSize = 11.sp, maxLines = 1)
            }
        }
    }
}

@Composable
private fun QuickActionTile(
    icon: ImageVector,
    label: String,
    accent: Color,
    busy: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    Surface(
        onClick = { if (!busy) onClick() },
        shape = RoundedCornerShape(18.dp),
        color = AdminColors.panel,
        border = BorderStroke(1.dp, accent.copy(alpha = 0.35f)),
        modifier = modifier.height(88.dp),
    ) {
        Column(
            Modifier.fillMaxSize().padding(10.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            if (busy) {
                CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.dp, color = accent)
            } else {
                Icon(icon, null, tint = accent, modifier = Modifier.size(24.dp))
            }
            Spacer(Modifier.height(6.dp))
            Text(label, fontSize = 12.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun ChannelBadge(title: String, ver: String, color: Color, modifier: Modifier = Modifier, onClick: () -> Unit = {}) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(14.dp),
        color = color.copy(alpha = 0.14f),
        border = BorderStroke(1.dp, color.copy(alpha = 0.4f)),
        modifier = modifier,
    ) {
        Column(Modifier.padding(horizontal = 10.dp, vertical = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(title, color = color, fontSize = 11.sp, fontWeight = FontWeight.Bold)
            Text(ver, color = Color(0xFFF1F5F9), fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
        }
    }
}

@Composable
private fun JobTile(icon: ImageVector, title: String, job: JobStatus, now: Long, onClick: () -> Unit = {}) {
    val neverRan = job.lastRun == 0L
    val stale = !neverRan && now - job.lastRun > 30 * 60_000
    val color: Color = when {
        neverRan -> AdminColors.muted
        !job.ok -> AdminColors.error
        stale || job.message.startsWith("Parcial") -> AdminColors.warn
        else -> AdminColors.ok
    }
    val subtitle = when {
        neverRan -> "Aguardando primeira execução"
        !job.ok -> "Erro (${ago(job.lastRun, now)}): ${job.message}"
        job.message == "OK" -> "OK (${ago(job.lastRun, now)})"
        else -> "${job.message} (${ago(job.lastRun, now)})"
    }
    Surface(onClick = onClick, shape = RoundedCornerShape(14.dp), color = AdminColors.tile, modifier = Modifier.fillMaxWidth()) {
        Row(Modifier.padding(horizontal = 14.dp, vertical = 11.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, null, tint = color, modifier = Modifier.size(22.dp))
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(title, fontSize = 15.sp, fontWeight = FontWeight.Medium)
                Text(subtitle, color = AdminColors.muted, fontSize = 12.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
            if (!neverRan) {
                Icon(if (job.ok) Icons.Filled.CheckCircle else Icons.Filled.Error, null, tint = color, modifier = Modifier.size(22.dp))
            }
        }
    }
}
