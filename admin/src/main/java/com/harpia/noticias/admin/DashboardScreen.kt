package com.harpia.noticias.admin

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
import androidx.compose.material.icons.outlined.Cloud
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.Sync
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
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
fun DashboardScreen(snack: (String) -> Unit) {
    val scope = rememberCoroutineScope()
    var status by remember { mutableStateOf<Status?>(null) }
    var loading by remember { mutableStateOf(false) }
    var forcing by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }

    fun load() = scope.launch {
        loading = true
        try {
            status = AdminApi.status(); error = null
        } catch (e: Exception) {
            error = e.message
        } finally {
            loading = false
        }
    }
    LaunchedEffect(Unit) { load() }

    Column(Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Spacer(Modifier.height(4.dp))
            if (error != null && status == null) {
                Panel {
                    Text("Sem conexão com o Worker", style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.height(4.dp))
                    Text(error ?: "", color = AdminColors.muted)
                    TextButton(onClick = { load() }) { Text("Tentar de novo") }
                }
            }
            val s = status
            Panel {
                Text("Integridade do Sistema", style = MaterialTheme.typography.titleLarge)
                Spacer(Modifier.height(14.dp))
                if (s == null && loading) {
                    Box(Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
                }
                if (s != null) {
                    JobTile(Icons.Outlined.Schedule, "Cron RSS", s.rss, s.serverTime)
                    Spacer(Modifier.height(10.dp))
                    JobTile(Icons.Outlined.AttachMoney, "Finanças", s.finance, s.serverTime)
                    Spacer(Modifier.height(10.dp))
                    JobTile(Icons.Outlined.Cloud, "Clima", s.weather, s.serverTime)
                    if (s.rssErrors.isNotEmpty()) {
                        Spacer(Modifier.height(12.dp))
                        Text("Fontes com problema", color = AdminColors.warn, fontWeight = FontWeight.Medium)
                        s.rssErrors.take(6).forEach {
                            Text("• $it", color = AdminColors.muted, fontSize = 13.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }
            Panel {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Memória e Cache", style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
                    IconButton(onClick = { load() }) {
                        if (loading) CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
                        else Icon(Icons.Outlined.Refresh, "Recarregar")
                    }
                }
                val nf = NumberFormat.getIntegerInstance(Locale("pt", "BR"))
                Text("Itens em cache: ${s?.let { nf.format(it.cacheItems) } ?: "—"}", fontSize = 24.sp)
                if (s != null) {
                    Spacer(Modifier.height(8.dp))
                    Text(
                        "${nf.format(s.articles)} notícias · ${s.pinned} fixadas · ${s.enabledSources}/${s.sources} fontes ativas · ${s.pushes} pushes",
                        color = AdminColors.muted,
                        fontSize = 14.sp,
                    )
                    TextButton(onClick = {
                        scope.launch {
                            try {
                                status = AdminApi.clearCache()
                                snack("Cache de notícias limpo (fixadas mantidas)")
                            } catch (e: Exception) {
                                snack(e.message ?: "Erro")
                            }
                        }
                    }, contentPadding = ButtonDefaults.TextButtonContentPadding) { Text("Limpar notícias antigas") }
                    Text("Worker v${s.version}", color = AdminColors.muted, fontSize = 12.sp)
                }
            }
            Spacer(Modifier.height(8.dp))
        }
        Button(
            onClick = {
                scope.launch {
                    forcing = true
                    try {
                        status = AdminApi.refresh()
                        error = null
                        snack("Atualização concluída")
                    } catch (e: Exception) {
                        snack(e.message ?: "Erro ao atualizar")
                    } finally {
                        forcing = false
                    }
                }
            },
            enabled = !forcing,
            modifier = Modifier.fillMaxWidth().padding(vertical = 16.dp).height(60.dp),
            shape = RoundedCornerShape(50),
        ) {
            if (forcing) {
                CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp, color = MaterialTheme.colorScheme.onPrimary)
                Spacer(Modifier.width(10.dp))
                Text("Atualizando…", fontSize = 18.sp)
            } else {
                Icon(Icons.Outlined.Sync, null)
                Spacer(Modifier.width(10.dp))
                Text("Forçar Atualização", fontSize = 18.sp)
            }
        }
    }
}

@Composable
private fun JobTile(icon: ImageVector, title: String, job: JobStatus, now: Long) {
    val neverRan = job.lastRun == 0L
    val stale = !neverRan && now - job.lastRun > 30 * 60_000
    val color: Color = when {
        neverRan -> AdminColors.muted
        !job.ok -> AdminColors.error
        stale || job.message.startsWith("Parcial") || job.message.contains("/") -> AdminColors.warn
        else -> AdminColors.ok
    }
    val subtitle = when {
        neverRan -> "Aguardando primeira execução"
        !job.ok -> "Erro (${ago(job.lastRun, now)}): ${job.message}"
        job.message == "OK" -> "OK (${ago(job.lastRun, now)})"
        else -> "${job.message} (${ago(job.lastRun, now)})"
    }
    Surface(shape = RoundedCornerShape(18.dp), color = AdminColors.tile, modifier = Modifier.fillMaxWidth()) {
        Row(Modifier.padding(horizontal = 18.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, null, tint = color, modifier = Modifier.size(28.dp))
            Spacer(Modifier.width(16.dp))
            Column(Modifier.weight(1f)) {
                Text(title, fontSize = 18.sp)
                Text(subtitle, color = AdminColors.muted, fontSize = 15.sp, maxLines = 3, overflow = TextOverflow.Ellipsis)
            }
            if (!neverRan) {
                Icon(
                    if (job.ok) Icons.Filled.CheckCircle else Icons.Filled.Error,
                    if (job.ok) "OK" else "Erro",
                    tint = color,
                    modifier = Modifier.size(32.dp),
                )
            }
        }
    }
}
