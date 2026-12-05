package com.harpia.noticias.admin

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.outlined.BarChart
import androidx.compose.material.icons.outlined.Devices
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.TouchApp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private fun formatRelativeLastSeen(ts: Long): Pair<String, Boolean> {
    if (ts <= 0L) return "Nunca entrou" to false
    val diff = (System.currentTimeMillis() - ts).coerceAtLeast(0L)
    val mins = diff / 60_000L
    val hours = diff / 3_600_000L
    val days = diff / 86_400_000L
    val label = when {
        mins < 2L -> "Online agora"
        mins < 60L -> "Ativo há ${mins} min"
        hours < 24L -> "Ativo há ${hours}h"
        days == 1L -> "Ontem"
        days < 30L -> "Há ${days} dias"
        else -> SimpleDateFormat("dd/MM/yyyy", Locale("pt", "BR")).format(Date(ts))
    }
    return label to (hours < 24L)
}

private fun formatFullDateTime(ts: Long): String {
    if (ts <= 0L) return "—"
    return SimpleDateFormat("dd/MM/yyyy 'às' HH:mm", Locale("pt", "BR")).format(Date(ts))
}

/**
 * v0.46 — Tela unificada de Clientes (com dispositivo, último acesso e ficha individual ao tocar)
 * separada da tela isolada de Ranking de Temas e Recursos.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ClientsListScreen(snack: (String) -> Unit) {
    val scope = rememberCoroutineScope()
    val clipboard = LocalClipboardManager.current
    var devices by remember { mutableStateOf<List<DeviceItem>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var query by rememberSaveable { mutableStateOf("") }
    var filter by rememberSaveable { mutableIntStateOf(0) } // 0=Todos, 1=Online hoje, 2=VIP/Pro, 3=Gratuitos
    var selectedClient by remember { mutableStateOf<DeviceItem?>(null) }

    fun reload() {
        scope.launch {
            loading = true
            runCatching { devices = AdminApi.devices() }
                .onFailure { snack("Erro ao carregar clientes: ${it.message}") }
            loading = false
        }
    }

    LaunchedEffect(Unit) { reload() }

    val nowMs = System.currentTimeMillis()
    val onlineToday = devices.count { it.lastSeen > 0L && nowMs - it.lastSeen <= 86_400_000L }
    val active7d = devices.count { it.lastSeen > 0L && nowMs - it.lastSeen <= 7 * 86_400_000L }
    val paidCount = devices.count { it.isPaidActive }

    val shown = remember(devices, query, filter) {
        val q = query.trim().lowercase()
        devices.filter { d ->
            val okFilter = when (filter) {
                1 -> d.lastSeen > 0L && nowMs - d.lastSeen <= 86_400_000L
                2 -> d.isPaidActive
                3 -> !d.isPaidActive
                else -> true
            }
            val okQuery = q.isBlank() ||
                d.displayName.lowercase().contains(q) ||
                d.email.lowercase().contains(q) ||
                d.label.lowercase().contains(q) ||
                d.interests.any { it.lowercase().contains(q) } ||
                d.teams.any { it.lowercase().contains(q) }
            okFilter && okQuery
        }
    }

    selectedClient?.let { client ->
        ClientDetailDialog(
            client = client,
            onDismiss = { selectedClient = null },
            onCopyCode = { code ->
                clipboard.setText(AnnotatedString(code))
                snack("Código copiado!")
            },
            onSaveNote = { newNote ->
                scope.launch {
                    runCatching {
                        AdminApi.setDeviceNote(client.deviceId, newNote)
                        snack("Apelido salvo")
                        reload()
                        selectedClient = null
                    }.onFailure { snack("Erro: ${it.message}") }
                }
            },
            onSetChannel = { ch ->
                scope.launch {
                    runCatching {
                        AdminApi.setDeviceChannel(client.deviceId, ch)
                        snack("Canal atualizado para $ch")
                        reload()
                        selectedClient = null
                    }.onFailure { snack("Erro: ${it.message}") }
                }
            },
            onGrantPlan = { plan, days ->
                scope.launch {
                    runCatching {
                        AdminApi.grantDevicePlan(client.deviceId, plan, days)
                        val lbl = when (plan) { "vip" -> "VIP ★"; "pro" -> "Pro ★"; else -> "Gratuito" }
                        snack("Plano $lbl aplicado remotamente! Ativa ao abrir o app.")
                        reload()
                        selectedClient = null
                    }.onFailure { snack("Erro: ${it.message}") }
                }
            },
        )
    }

    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                KpiMiniCard("Online hoje", "$onlineToday", AdminColors.ok, Modifier.weight(1f))
                KpiMiniCard("Ativos 7d", "$active7d", AdminColors.accent, Modifier.weight(1f))
                KpiMiniCard("VIP / Pro", "$paidCount", AdminColors.gold, Modifier.weight(1f))
            }
        }

        item {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    placeholder = { Text("Buscar nome, e-mail, aparelho ou tema...", fontSize = 13.sp) },
                    leadingIcon = { Icon(Icons.Filled.Search, null, Modifier.size(18.dp)) },
                    trailingIcon = {
                        if (query.isNotBlank()) {
                            IconButton(onClick = { query = "" }) { Icon(Icons.Filled.Close, "Limpar", Modifier.size(16.dp)) }
                        }
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.weight(1f),
                )
                IconButton(onClick = { reload() }) {
                    Icon(Icons.Outlined.Refresh, "Atualizar", tint = AdminColors.accent)
                }
            }
        }

        item {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                listOf("Todos (${devices.size})", "Online hoje", "VIP / Pro", "Gratuitos").forEachIndexed { idx, lbl ->
                    FilterChip(
                        selected = filter == idx,
                        onClick = { filter = idx },
                        label = { Text(lbl, fontSize = 11.sp) },
                        shape = RoundedCornerShape(50),
                    )
                }
            }
        }

        if (loading && devices.isEmpty()) {
            item {
                Box(Modifier.fillMaxWidth().padding(vertical = 32.dp), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
            }
        } else if (shown.isEmpty()) {
            item {
                Panel {
                    Text("Nenhum cliente encontrado para esse filtro.", color = AdminColors.muted, fontSize = 13.sp)
                }
            }
        } else {
            items(shown, key = { it.deviceId }) { d ->
                val (seenText, isRecent) = formatRelativeLastSeen(d.lastSeen)
                val isVip = d.plan.equals("vip", ignoreCase = true) && d.isPaidActive
                val isPro = d.isPaidActive && !isVip
                val topFeature = d.featureClicks.maxByOrNull { it.value }
                Surface(
                    onClick = { selectedClient = d },
                    shape = RoundedCornerShape(18.dp),
                    color = AdminColors.panel,
                    border = BorderStroke(1.dp, if (isVip) AdminColors.gold.copy(alpha = 0.45f) else AdminColors.border),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                d.displayName,
                                fontWeight = FontWeight.Bold,
                                fontSize = 15.sp,
                                color = Color(0xFFF8FAFC),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
                            Spacer(Modifier.width(6.dp))
                            Surface(
                                shape = RoundedCornerShape(50),
                                color = when {
                                    isVip -> AdminColors.goldBg
                                    isPro -> AdminColors.accent.copy(alpha = 0.18f)
                                    else -> AdminColors.tile
                                },
                            ) {
                                Text(
                                    when {
                                        isVip -> "VIP ★"
                                        isPro -> "PRO ★"
                                        else -> "GRATUITO"
                                    },
                                    color = when {
                                        isVip -> AdminColors.gold
                                        isPro -> AdminColors.accent
                                        else -> AdminColors.muted
                                    },
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                                )
                            }
                        }

                        if (d.email.isNotBlank() && !d.displayName.equals(d.email, ignoreCase = true)) {
                            Text(
                                d.email,
                                fontSize = 12.sp,
                                color = AdminColors.accent,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        } else if (d.email.isBlank() && d.adminNote.isBlank() && d.name.isBlank()) {
                            Text(
                                if (d.nickname.isNotBlank()) "Bolão: ${d.nickname} · Sem e-mail" else "Sem nome/e-mail · toque para apelidar",
                                fontSize = 11.sp,
                                color = AdminColors.muted,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Box(Modifier.size(7.dp).clip(CircleShape).background(if (isRecent) AdminColors.ok else AdminColors.muted))
                            Text(seenText, fontSize = 12.sp, color = if (isRecent) AdminColors.ok else AdminColors.muted, fontWeight = FontWeight.Medium)
                            Text("·", color = AdminColors.muted, fontSize = 12.sp)
                            Text(
                                "${d.label}${if (d.appVersion.isNotBlank()) " · v${d.appVersion}" else ""}",
                                fontSize = 12.sp,
                                color = AdminColors.muted,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
                        }

                        if (d.interests.isNotEmpty() || d.teams.isNotEmpty()) {
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(5.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                (d.interests.take(3) + d.teams.take(1)).forEach { tag ->
                                    Surface(shape = RoundedCornerShape(50), color = AdminColors.tile) {
                                        Text(tag, fontSize = 10.sp, color = Color(0xFFCBD5E1), modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp))
                                    }
                                }
                            }
                        }

                        if (topFeature != null) {
                            Text(
                                "Mais usa: ${topFeature.key} (${topFeature.value}x) · Toque para detalhes",
                                fontSize = 11.sp,
                                color = AdminColors.accent,
                            )
                        } else {
                            Text("Toque para ver aparelho, temas e detalhes", fontSize = 11.sp, color = AdminColors.muted)
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ClientDetailDialog(
    client: DeviceItem,
    onDismiss: () -> Unit,
    onCopyCode: (String) -> Unit,
    onSaveNote: (String) -> Unit,
    onSetChannel: (String) -> Unit,
    onGrantPlan: (plan: String, days: Int) -> Unit,
) {
    var grantDays by remember(client.deviceId) { mutableIntStateOf(0) } // 0 = sem vencimento
    var noteDraft by remember(client.deviceId) { mutableStateOf(client.adminNote) }
    val (seenRel, isRecent) = formatRelativeLastSeen(client.lastSeen)
    val sortedClicks = remember(client.featureClicks) { client.featureClicks.entries.sortedByDescending { it.value } }
    val maxClick = (sortedClicks.firstOrNull()?.value ?: 1).coerceAtLeast(1)

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = AdminColors.panel,
        title = {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(client.displayName, fontWeight = FontWeight.Bold, fontSize = 18.sp, color = Color(0xFFF8FAFC))
                Text(
                    if (client.email.isNotBlank()) client.email else "Cliente sem e-mail vinculado",
                    fontSize = 12.sp,
                    color = AdminColors.muted,
                )
            }
        },
        text = {
            Column(
                Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                // Dispositivo & Último acesso
                Surface(shape = RoundedCornerShape(14.dp), color = AdminColors.tile, modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Icon(Icons.Outlined.Devices, null, tint = AdminColors.accent, modifier = Modifier.size(16.dp))
                            Text("Dispositivo e acesso", fontWeight = FontWeight.SemiBold, fontSize = 13.sp, color = Color(0xFFF8FAFC))
                        }
                        Text("Aparelho: ${client.label}", fontSize = 12.sp, color = Color(0xFFCBD5E1))
                        Text("Versão: v${client.appVersion.ifBlank { "?" }} · Canal: ${client.channel}", fontSize = 12.sp, color = Color(0xFFCBD5E1))
                        Text(
                            "Último acesso: $seenRel (${formatFullDateTime(client.lastSeen)})",
                            fontSize = 12.sp,
                            color = if (isRecent) AdminColors.ok else AdminColors.muted,
                        )
                        if (client.accessCode.isNotBlank()) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text("Código: ${client.accessCode}", fontSize = 12.sp, color = AdminColors.gold, modifier = Modifier.weight(1f))
                                IconButton(onClick = { onCopyCode(client.accessCode) }, modifier = Modifier.size(28.dp)) {
                                    Icon(Icons.Filled.ContentCopy, "Copiar", tint = AdminColors.gold, modifier = Modifier.size(15.dp))
                                }
                            }
                        }
                    }
                }

                // Temas e times favoritos deste cliente
                if (client.interests.isNotEmpty() || client.teams.isNotEmpty()) {
                    Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                        Text("Temas e times deste cliente", fontWeight = FontWeight.SemiBold, fontSize = 13.sp, color = Color(0xFFF8FAFC))
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                            client.interests.forEach { t ->
                                Surface(shape = RoundedCornerShape(50), color = AdminColors.accent.copy(alpha = 0.16f)) {
                                    Text(t, fontSize = 11.sp, color = AdminColors.accent, modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp))
                                }
                            }
                            client.teams.forEach { tm ->
                                Surface(shape = RoundedCornerShape(50), color = AdminColors.okBg) {
                                    Text("⚽ $tm", fontSize = 11.sp, color = AdminColors.ok, modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp))
                                }
                            }
                        }
                    }
                }

                // Recursos que ESTE cliente mais clicou
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Recursos que este cliente mais usa", fontWeight = FontWeight.SemiBold, fontSize = 13.sp, color = Color(0xFFF8FAFC))
                    if (sortedClicks.isEmpty()) {
                        Text("Ainda sem cliques registrados na v0.46.", fontSize = 12.sp, color = AdminColors.muted)
                    } else {
                        sortedClicks.take(6).forEach { (feat, cnt) ->
                            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Text(feat, fontSize = 12.sp, color = Color(0xFFE2E8F0))
                                    Text("${cnt}x", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = AdminColors.accent)
                                }
                                LinearProgressIndicator(
                                    progress = { (cnt.toFloat() / maxClick.toFloat()).coerceIn(0.05f, 1f) },
                                    color = AdminColors.accent,
                                    trackColor = AdminColors.tile,
                                    modifier = Modifier.fillMaxWidth().height(5.dp).clip(RoundedCornerShape(50)),
                                )
                            }
                        }
                    }
                }

                HorizontalDivider(color = AdminColors.border)

                // v0.52 — Ativação remota de plano VIP / Pro / Gratuito sem código
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Plano remoto (ativa sem código)", fontWeight = FontWeight.SemiBold, fontSize = 13.sp, color = Color(0xFFF8FAFC))
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf(0 to "Sem venc. ∞", 30 to "30 dias", 7 to "7 dias").forEach { (dVal, dLbl) ->
                            FilterChip(
                                selected = grantDays == dVal,
                                onClick = { grantDays = dVal },
                                label = { Text(dLbl, fontSize = 11.sp) },
                                shape = RoundedCornerShape(50),
                            )
                        }
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Button(
                            onClick = { onGrantPlan("vip", grantDays) },
                            shape = RoundedCornerShape(50),
                            modifier = Modifier.weight(1f),
                        ) { Text("VIP ★", fontSize = 12.sp, fontWeight = FontWeight.Bold) }
                        OutlinedButton(
                            onClick = { onGrantPlan("pro", grantDays) },
                            shape = RoundedCornerShape(50),
                            modifier = Modifier.weight(1f),
                        ) { Text("Pro ★", fontSize = 12.sp, fontWeight = FontWeight.SemiBold) }
                        TextButton(
                            onClick = { onGrantPlan("free", 0) },
                        ) { Text("Grátis", fontSize = 12.sp, color = AdminColors.muted) }
                    }
                }

                HorizontalDivider(color = AdminColors.border)

                // Apelido admin + canal de atualização
                OutlinedTextField(
                    value = noteDraft,
                    onValueChange = { noteDraft = it.take(40) },
                    label = { Text("Apelido interno (opcional)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("Canal:", fontSize = 12.sp, color = AdminColors.muted)
                    listOf("stable" to "Lançamento", "beta" to "Beta", "alpha" to "Alpha").forEach { (ch, lbl) ->
                        FilterChip(
                            selected = client.channel == ch,
                            onClick = { onSetChannel(ch) },
                            label = { Text(lbl, fontSize = 11.sp) },
                            shape = RoundedCornerShape(50),
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { onSaveNote(noteDraft.trim()) }) { Text("Salvar apelido") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Fechar") }
        },
    )
}

/**
 * v0.46 — Tela 100% isolada de Ranking de Preferências (Temas mais escolhidos + Recursos mais clicados + Times).
 */
@Composable
fun RankingAdminScreen(snack: (String) -> Unit) {
    val scope = rememberCoroutineScope()
    var ranking by remember { mutableStateOf<AdminRanking?>(null) }
    var loading by remember { mutableStateOf(true) }

    fun reload() {
        scope.launch {
            loading = true
            runCatching { ranking = AdminApi.ranking() }
                .onFailure { snack("Erro ao carregar ranking: ${it.message}") }
            loading = false
        }
    }

    LaunchedEffect(Unit) { reload() }

    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Ranking de Preferências", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = Color(0xFFF8FAFC))
                    Text("Baseado nos temas e cliques reais dos clientes", fontSize = 12.sp, color = AdminColors.muted)
                }
                IconButton(onClick = { reload() }) {
                    Icon(Icons.Outlined.Refresh, "Atualizar", tint = AdminColors.accent)
                }
            }
        }

        if (loading && ranking == null) {
            item {
                Box(Modifier.fillMaxWidth().padding(vertical = 32.dp), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
            }
        } else {
            val rk = ranking ?: AdminRanking()
            item {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    KpiMiniCard("Online hoje", "${rk.onlineToday}", AdminColors.ok, Modifier.weight(1f))
                    KpiMiniCard("Ativos 7d", "${rk.active7d}", AdminColors.accent, Modifier.weight(1f))
                    KpiMiniCard("Total aparelhos", "${rk.totalDevices}", AdminColors.gold, Modifier.weight(1f))
                }
            }

            // 1. Temas mais escolhidos
            item {
                Panel {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Outlined.BarChart, null, tint = AdminColors.accent, modifier = Modifier.size(18.dp))
                        Text("Temas mais escolhidos", style = MaterialTheme.typography.titleMedium)
                    }
                    Spacer(Modifier.height(10.dp))
                    if (rk.themes.isEmpty()) {
                        Text("Aguardando clientes abrirem a v0.46 para registrar os temas.", color = AdminColors.muted, fontSize = 13.sp)
                    } else {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            rk.themes.forEachIndexed { idx, t ->
                                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                        Text("${idx + 1}. ${t.name}", fontSize = 13.sp, fontWeight = FontWeight.Medium, color = Color(0xFFF8FAFC))
                                        Text("${t.pct}% (${t.count})", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = AdminColors.accent)
                                    }
                                    LinearProgressIndicator(
                                        progress = { (t.pct / 100f).coerceIn(0.04f, 1f) },
                                        color = AdminColors.accent,
                                        trackColor = AdminColors.tile,
                                        modifier = Modifier.fillMaxWidth().height(7.dp).clip(RoundedCornerShape(50)),
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // 2. Recursos mais clicados
            item {
                Panel {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Outlined.TouchApp, null, tint = AdminColors.gold, modifier = Modifier.size(18.dp))
                        Text("Recursos mais clicados", style = MaterialTheme.typography.titleMedium)
                    }
                    Spacer(Modifier.height(10.dp))
                    if (rk.features.isEmpty()) {
                        Text("Aguardando cliques registrados na v0.46.", color = AdminColors.muted, fontSize = 13.sp)
                    } else {
                        val maxClicks = (rk.features.firstOrNull()?.clicks ?: 1).coerceAtLeast(1)
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            rk.features.forEachIndexed { idx, f ->
                                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                        Text("${idx + 1}. ${f.name}", fontSize = 13.sp, fontWeight = FontWeight.Medium, color = Color(0xFFF8FAFC))
                                        Text("${f.clicks} cliques · ${f.users}p", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = AdminColors.gold)
                                    }
                                    LinearProgressIndicator(
                                        progress = { (f.clicks.toFloat() / maxClicks.toFloat()).coerceIn(0.04f, 1f) },
                                        color = AdminColors.gold,
                                        trackColor = AdminColors.tile,
                                        modifier = Modifier.fillMaxWidth().height(7.dp).clip(RoundedCornerShape(50)),
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // 3. Times mais acompanhados
            if (rk.teams.isNotEmpty()) {
                item {
                    Panel {
                        Text("Times mais acompanhados", style = MaterialTheme.typography.titleMedium)
                        Spacer(Modifier.height(8.dp))
                        val maxT = (rk.teams.firstOrNull()?.count ?: 1).coerceAtLeast(1)
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            rk.teams.forEachIndexed { idx, tm ->
                                Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                        Text("${idx + 1}. ${tm.name}", fontSize = 13.sp, color = Color(0xFFF8FAFC))
                                        Text("${tm.count} torcedores", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = AdminColors.ok)
                                    }
                                    LinearProgressIndicator(
                                        progress = { (tm.count.toFloat() / maxT.toFloat()).coerceIn(0.05f, 1f) },
                                        color = AdminColors.ok,
                                        trackColor = AdminColors.tile,
                                        modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(50)),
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

@Composable
private fun KpiMiniCard(label: String, value: String, accent: Color, modifier: Modifier = Modifier) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = AdminColors.panel,
        border = BorderStroke(1.dp, AdminColors.border),
        modifier = modifier,
    ) {
        Column(Modifier.padding(vertical = 10.dp, horizontal = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(label, fontSize = 11.sp, color = AdminColors.muted, maxLines = 1)
            Spacer(Modifier.height(2.dp))
            Text(value, fontSize = 20.sp, fontWeight = FontWeight.Bold, color = accent)
        }
    }
}
