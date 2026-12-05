package com.harpia.noticias.admin

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Article
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.WorkspacePremium
import androidx.compose.material.icons.outlined.Article
import androidx.compose.material.icons.outlined.Dashboard
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material.icons.outlined.WorkspacePremium
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.Switch
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch

class AdminActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        AdminPrefs.init(this)
        enableEdgeToEdge()
        setContent { AdminTheme { AdminApp() } }
    }
}

private data class NavTab(val label: String, val icon: ImageVector, val selectedIcon: ImageVector)

private val NAV_TABS = listOf(
    NavTab("Painel", Icons.Outlined.Dashboard, Icons.Filled.Dashboard),
    NavTab("Conteúdo", Icons.Outlined.Article, Icons.Filled.Article),
    NavTab("Clientes", Icons.Outlined.WorkspacePremium, Icons.Filled.WorkspacePremium),
    NavTab("Sistema", Icons.Outlined.Settings, Icons.Filled.Settings),
)

@Composable
private fun AdminApp() {
    val scope = rememberCoroutineScope()
    val snackHost = remember { SnackbarHostState() }
    var current by rememberSaveable { mutableIntStateOf(if (AdminPrefs.configured) 0 else 3) }
    var contentSubTab by rememberSaveable { mutableIntStateOf(0) } // 0=Notícias/Push, 1=Fontes
    var clientsSubTab by rememberSaveable { mutableIntStateOf(0) } // 0=Clientes, 1=Ranking, 2=Assinaturas
    var sysSubTab by rememberSaveable { mutableIntStateOf(if (AdminPrefs.configured) 0 else 1) } // 0=Releases, 1=Conexão
    var workerOnline by remember { mutableStateOf(false) }
    var updateInfo by remember { mutableStateOf<AdminUpdateInfo?>(null) }
    var configVersion by remember { mutableIntStateOf(0) }

    LaunchedEffect(configVersion) {
        if (AdminPrefs.configured) {
            workerOnline = runCatching { AdminApi.status(); true }.getOrDefault(false)
            val upd = runCatching { AdminApi.checkUpdate() }.getOrNull()
            if (upd != null && upd.versionCode > BuildConfig.VERSION_CODE) updateInfo = upd
        }
    }
    updateInfo?.let { AdminUpdateDialog(info = it, onDismiss = { updateInfo = null }) }

    val snack: (String) -> Unit = { msg -> scope.launch { snackHost.currentSnackbarData?.dismiss(); snackHost.showSnackbar(msg) } }

    BackHandler(enabled = current != 0) { current = 0 }

    Scaffold(
        snackbarHost = { SnackbarHost(snackHost) },
        containerColor = AdminColors.bg,
        topBar = {
            Row(
                Modifier.fillMaxWidth()
                    .statusBarsPadding()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Avatar("H") { current = 0 }
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Text("Harpia Admin", fontSize = 19.sp, fontWeight = FontWeight.Bold, color = Color(0xFFF8FAFC))
                    Text(NAV_TABS[current].label, fontSize = 12.sp, color = AdminColors.muted)
                }
                Surface(
                    onClick = { current = 3; sysSubTab = 1 },
                    shape = RoundedCornerShape(50),
                    color = if (workerOnline) AdminColors.okBg else AdminColors.tile,
                    border = BorderStroke(1.dp, if (workerOnline) AdminColors.ok.copy(alpha = 0.5f) else AdminColors.border),
                ) {
                    Row(Modifier.padding(horizontal = 10.dp, vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(7.dp).background(if (workerOnline) AdminColors.ok else AdminColors.muted, CircleShape))
                        Spacer(Modifier.width(6.dp))
                        Text(
                            if (workerOnline) "Worker Online" else "Offline",
                            color = if (workerOnline) AdminColors.ok else AdminColors.muted,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                }
            }
        },
        bottomBar = {
            NavigationBar(containerColor = AdminColors.panel, tonalElevation = 0.dp) {
                NAV_TABS.forEachIndexed { i, t ->
                    val sel = current == i
                    NavigationBarItem(
                        selected = sel,
                        onClick = { current = i },
                        icon = { Icon(if (sel) t.selectedIcon else t.icon, t.label) },
                        label = { Text(t.label, fontSize = 11.sp, fontWeight = if (sel) FontWeight.Bold else FontWeight.Normal) },
                        colors = NavigationBarItemDefaults.colors(
                            selectedIconColor = AdminColors.gold,
                            selectedTextColor = AdminColors.gold,
                            indicatorColor = AdminColors.goldBg,
                            unselectedIconColor = AdminColors.muted,
                            unselectedTextColor = AdminColors.muted,
                        ),
                    )
                }
            }
        },
    ) { pad ->
        Box(Modifier.fillMaxSize().padding(pad)) {
            key(configVersion) {
                when (current) {
                    0 -> DashboardScreen(
                        snack = snack,
                        onOpenCuration = { current = 1; contentSubTab = 0 },
                        onOpenSources = { current = 1; contentSubTab = 1 },
                        onOpenPro = { current = 2 },
                        onOpenReleases = { current = 3; sysSubTab = 0 },
                    )
                    1 -> Column(Modifier.fillMaxSize()) {
                        SegmentedBar(
                            options = listOf("Curadoria & Push", "Fontes RSS"),
                            selected = contentSubTab,
                            onSelect = { contentSubTab = it },
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
                        )
                        Box(Modifier.weight(1f)) {
                            if (contentSubTab == 0) CurationScreen(snack) else SourcesScreen(snack)
                        }
                    }
                    2 -> Column(Modifier.fillMaxSize()) {
                        SegmentedBar(
                            options = listOf("Clientes", "Ranking", "Assinaturas"),
                            selected = clientsSubTab,
                            onSelect = { clientsSubTab = it },
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
                        )
                        Box(Modifier.weight(1f)) {
                            when (clientsSubTab) {
                                0 -> ClientsListScreen(snack)
                                1 -> RankingAdminScreen(snack)
                                else -> ProAdminScreen(snack)
                            }
                        }
                    }
                    else -> Column(Modifier.fillMaxSize()) {
                        SegmentedBar(
                            options = listOf("Canais de Release", "Conexão & Update"),
                            selected = sysSubTab,
                            onSelect = { sysSubTab = it },
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
                        )
                        Box(Modifier.weight(1f)) {
                            if (sysSubTab == 0) ReleasesScreen(snack)
                            else SettingsScreen(snack) { configVersion++; current = 0 }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ReleasesScreen(snack: (String) -> Unit) {
    val scope = rememberCoroutineScope()
    var channels by remember { mutableStateOf<ReleaseChannels?>(null) }
    var devices by remember { mutableStateOf<List<DeviceItem>>(emptyList()) }
    var renaming by remember { mutableStateOf<DeviceItem?>(null) }
    var loading by remember { mutableStateOf(true) }
    var busy by remember { mutableStateOf(false) }
    var selectedTarget by rememberSaveable { mutableIntStateOf(0) } // 0=app, 1=admin
    var confirmServe by remember { mutableStateOf<Triple<String, String, ChannelRelease>?>(null) }

    fun load() = scope.launch {
        loading = true
        channels = runCatching { AdminApi.releaseChannels() }.getOrNull()
        devices = runCatching { AdminApi.devices() }.getOrDefault(emptyList())
        loading = false
    }
    LaunchedEffect(Unit) { load() }

    confirmServe?.let { (target, toCh, rel) ->
        val chName = when (toCh) {
            "alpha" -> "Alpha"
            "beta" -> "Beta"
            else -> "Lançamento"
        }
        val appName = if (target == "admin") "App Admin" else "App Cliente"
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { confirmServe = null },
            title = { Text("Liberar versão") },
            text = {
                Text(
                    "Liberar $appName v${rel.versionName} (${rel.versionCode}) no canal $chName?",
                    color = Color(0xFFE2E8F0),
                )
            },
            confirmButton = {
                Button(
                    enabled = !busy,
                    onClick = {
                        confirmServe = null
                        scope.launch {
                            busy = true
                            runCatching {
                                AdminApi.serveRelease(target, toCh, rel.versionCode)
                                snack("$appName v${rel.versionName} liberada em $chName!")
                                load()
                            }.onFailure { snack("Erro: ${it.message}") }
                            busy = false
                        }
                    },
                ) { Text("Confirmar") }
            },
            dismissButton = {
                TextButton(onClick = { confirmServe = null }) { Text("Cancelar") }
            },
        )
    }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (loading && channels == null) {
            Box(Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
        } else {
            val ch = channels
            val isAdm = selectedTarget == 1
            val targetKey = if (isAdm) "admin" else "app"
            val alpha = if (isAdm) ch?.adminAlpha else ch?.appAlpha
            val beta = if (isAdm) ch?.adminBeta else ch?.appBeta
            val stable = if (isAdm) ch?.adminStable else ch?.appStable
            val rawHist = if (isAdm) ch?.adminHistory.orEmpty() else ch?.appHistory.orEmpty()
            val allVersions = remember(alpha, beta, stable, rawHist) {
                (rawHist + listOfNotNull(stable, beta, alpha))
                    .distinctBy { it.versionCode }
                    .sortedByDescending { it.versionCode }
            }

            // v0.53 — Chave para forçar atualização obrigatória no App Cliente
            if (selectedTarget == 0 && ch != null) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = AdminColors.panel,
                    border = BorderStroke(1.dp, if (ch.forceUpdateApp) AdminColors.accent else AdminColors.border),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text("Forçar atualização no Cliente", fontWeight = FontWeight.Bold, fontSize = 14.sp, color = Color(0xFFF8FAFC))
                            Text(
                                if (ch.forceUpdateApp) "Ativo: oculta o botão Depois até instalar a versão nova"
                                else "Desligado: usuário pode tocar em Depois",
                                fontSize = 11.sp,
                                color = AdminColors.muted,
                            )
                        }
                        Switch(
                            checked = ch.forceUpdateApp,
                            enabled = !busy,
                            onCheckedChange = { next ->
                                scope.launch {
                                    busy = true
                                    runCatching {
                                        AdminApi.setForceUpdate(next)
                                        snack(if (next) "Atualização obrigatória ATIVADA no Cliente!" else "Atualização obrigatória desativada.")
                                        load()
                                    }.onFailure { snack("Erro: ${it.message}") }
                                    busy = false
                                }
                            },
                        )
                    }
                }
            }

            // Seletor compacto App Cliente | App Admin
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                listOf("App Cliente", "App Admin").forEachIndexed { idx, lbl ->
                    val sel = selectedTarget == idx
                    Surface(
                        onClick = { selectedTarget = idx },
                        shape = RoundedCornerShape(50),
                        color = if (sel) AdminColors.gold else AdminColors.tile,
                        border = BorderStroke(1.dp, if (sel) AdminColors.gold else AdminColors.border),
                        modifier = Modifier.weight(1f),
                    ) {
                        Box(Modifier.padding(vertical = 10.dp), contentAlignment = Alignment.Center) {
                            Text(
                                lbl,
                                color = if (sel) Color(0xFF161207) else Color(0xFFE2E8F0),
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold,
                            )
                        }
                    }
                }
            }

            // Resumo "Ativo agora" em uma única linha
            Panel {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text("Ativo agora", style = MaterialTheme.typography.titleSmall, color = AdminColors.gold, modifier = Modifier.weight(1f))
                    TextButton(onClick = { load() }) { Text("Atualizar", fontSize = 11.sp) }
                }
                Spacer(Modifier.height(6.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(
                        Triple("Alpha", alpha, Color(0xFF14B8A6)),
                        Triple("Beta", beta, AdminColors.gold),
                        Triple("Lanç.", stable, AdminColors.accent),
                    ).forEach { (name, rel, col) ->
                        Surface(
                            shape = RoundedCornerShape(50),
                            color = col.copy(alpha = 0.16f),
                            border = BorderStroke(1.dp, col.copy(alpha = 0.45f)),
                            modifier = Modifier.weight(1f),
                        ) {
                            Text(
                                "$name · ${rel?.let { "v${it.versionName}" } ?: "—"}",
                                color = col,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                            )
                        }
                    }
                }
            }

            // Lista "Versões publicadas"
            Text(
                "Versões publicadas",
                style = MaterialTheme.typography.titleSmall,
                color = AdminColors.gold,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.padding(top = 4.dp, start = 2.dp),
            )
            if (allVersions.isEmpty()) {
                Panel {
                    Text("Nenhuma versão publicada ainda.", color = AdminColors.muted, fontSize = 13.sp)
                }
            } else {
                allVersions.forEachIndexed { idx, rel ->
                    val onAlpha = alpha?.versionCode == rel.versionCode
                    val onBeta = beta?.versionCode == rel.versionCode
                    val onStable = stable?.versionCode == rel.versionCode
                    Panel {
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                "v${rel.versionName} (${rel.versionCode})",
                                color = Color(0xFFF8FAFC),
                                fontSize = 17.sp,
                                fontWeight = FontWeight.Bold,
                            )
                            if (idx == 0) {
                                Spacer(Modifier.width(8.dp))
                                Surface(shape = RoundedCornerShape(50), color = AdminColors.okBg) {
                                    Text(
                                        "Mais recente",
                                        color = AdminColors.ok,
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                                    )
                                }
                            }
                            Spacer(Modifier.weight(1f))
                            if (rel.updatedAt > 0L) {
                                val fmt = remember(rel.updatedAt) {
                                    java.text.SimpleDateFormat("dd/MM · HH:mm", java.util.Locale("pt", "BR"))
                                        .format(java.util.Date(rel.updatedAt))
                                }
                                Text(fmt, color = AdminColors.muted, fontSize = 11.sp)
                            }
                        }
                        if (onAlpha || onBeta || onStable) {
                            Spacer(Modifier.height(6.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                if (onAlpha) {
                                    Surface(shape = RoundedCornerShape(50), color = Color(0xFF14B8A6).copy(alpha = 0.2f)) {
                                        Text("Alpha ✓", color = Color(0xFF14B8A6), fontSize = 10.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp))
                                    }
                                }
                                if (onBeta) {
                                    Surface(shape = RoundedCornerShape(50), color = AdminColors.goldBg) {
                                        Text("Beta ✓", color = AdminColors.gold, fontSize = 10.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp))
                                    }
                                }
                                if (onStable) {
                                    Surface(shape = RoundedCornerShape(50), color = AdminColors.accent.copy(alpha = 0.2f)) {
                                        Text("Lançamento ✓", color = AdminColors.accent, fontSize = 10.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp))
                                    }
                                }
                            }
                        }
                        Spacer(Modifier.height(10.dp))
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            listOf(
                                Triple("alpha", if (onAlpha) "Alpha ✓" else "→ Alpha", onAlpha),
                                Triple("beta", if (onBeta) "Beta ✓" else "→ Beta", onBeta),
                                Triple("stable", if (onStable) "Lançado ✓" else "→ Lançar", onStable),
                            ).forEach { (chKey, btnLbl, isActive) ->
                                Surface(
                                    onClick = { if (!isActive && !busy) confirmServe = Triple(targetKey, chKey, rel) },
                                    shape = RoundedCornerShape(12.dp),
                                    color = if (isActive) AdminColors.gold.copy(alpha = 0.2f) else AdminColors.tile,
                                    border = BorderStroke(1.dp, if (isActive) AdminColors.gold else AdminColors.border),
                                    modifier = Modifier.weight(1f),
                                ) {
                                    Box(Modifier.padding(vertical = 9.dp), contentAlignment = Alignment.Center) {
                                        Text(
                                            btnLbl,
                                            color = if (isActive) AdminColors.gold else Color(0xFFE2E8F0),
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.Bold,
                                            maxLines = 1,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            Panel {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text("Aparelhos / Clientes (${devices.size})", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                    TextButton(onClick = { load() }) { Text("Atualizar", fontSize = 12.sp) }
                }
                if (devices.isEmpty()) {
                    Text(
                        "Assim que um celular abrir o Harpia Notícias, ele aparece aqui (como Lançamento por padrão) para você marcar quem é Alpha ou Beta.",
                        color = AdminColors.muted,
                        fontSize = 12.sp,
                    )
                } else {
                    Spacer(Modifier.height(6.dp))
                    renaming?.let { rd ->
                        var note by remember(rd.deviceId) { mutableStateOf(rd.adminNote.ifBlank { rd.name }) }
                        androidx.compose.material3.AlertDialog(
                            onDismissRequest = { renaming = null },
                            title = { Text("Nome do cliente") },
                            text = {
                                Column {
                                    Text("Só aparece aqui no Admin. ${rd.model.ifBlank { "" }}".trim(), color = AdminColors.muted, fontSize = 12.sp)
                                    Spacer(Modifier.height(8.dp))
                                    androidx.compose.material3.OutlinedTextField(
                                        value = note,
                                        onValueChange = { note = it.take(40) },
                                        singleLine = true,
                                        label = { Text("Ex.: João (S23)") },
                                    )
                                }
                            },
                            confirmButton = {
                                TextButton(onClick = {
                                    val id = rd.deviceId
                                    renaming = null
                                    scope.launch {
                                        runCatching { AdminApi.setDeviceNote(id, note); snack("Nome salvo"); load() }
                                            .onFailure { snack("Erro: ${it.message}") }
                                    }
                                }) { Text("Salvar") }
                            },
                            dismissButton = { TextButton(onClick = { renaming = null }) { Text("Cancelar") } },
                        )
                    }
                    devices.forEach { d ->
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = AdminColors.tile,
                            modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                        ) {
                            Column(Modifier.padding(12.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(d.displayName, fontWeight = FontWeight.SemiBold, color = Color(0xFFF1F5F9), modifier = Modifier.weight(1f))
                                    Text("v${d.appVersion.ifBlank { "?" }}", color = AdminColors.muted, fontSize = 11.sp)
                                    TextButton(onClick = { renaming = d }) { Text("Renomear", fontSize = 11.sp) }
                                }
                                val subLine = listOfNotNull(
                                    d.email.takeIf { it.isNotBlank() },
                                    d.model.takeIf { it.isNotBlank() && it != d.displayName },
                                ).joinToString(" · ")
                                if (subLine.isNotBlank()) {
                                    Text(subLine, color = AdminColors.muted, fontSize = 11.sp)
                                }
                                Text("ID ${d.deviceId.take(8)}", color = AdminColors.muted, fontSize = 11.sp)
                                Spacer(Modifier.height(8.dp))
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    listOf("stable" to "Lançamento", "beta" to "Beta", "alpha" to "Alpha").forEach { (key, lbl) ->
                                        FilterChip(
                                            selected = d.channel == key,
                                            onClick = {
                                                scope.launch {
                                                    runCatching { AdminApi.setDeviceChannel(d.deviceId, key); snack("${d.displayName} movido para $lbl"); load() }
                                                        .onFailure { snack("Erro: ${it.message}") }
                                                }
                                            },
                                            label = { Text(lbl, fontSize = 11.sp) },
                                            shape = RoundedCornerShape(50),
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
private fun SettingsScreen(snack: (String) -> Unit, onSaved: () -> Unit) {
    val scope = rememberCoroutineScope()
    var url by remember { mutableStateOf(AdminPrefs.workerUrl.takeUnless { it.contains("SEU-SUBDOMINIO") } ?: "") }
    var key by remember { mutableStateOf(AdminPrefs.adminKey) }
    var show by remember { mutableStateOf(false) }
    var testing by remember { mutableStateOf(false) }
    var channel by remember { mutableStateOf(AdminPrefs.updateChannel) }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Panel {
            Text("Conexão com o Worker", style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(12.dp))
            OutlinedTextField(
                url, { url = it.trim() },
                label = { Text("URL do Worker") },
                placeholder = { Text("https://harpia-noticias.xxx.workers.dev") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(10.dp))
            OutlinedTextField(
                key, { key = it.trim() },
                label = { Text("Chave de admin (ADMIN_KEY)") },
                singleLine = true,
                visualTransformation = if (show) VisualTransformation.None else PasswordVisualTransformation(),
                trailingIcon = {
                    IconButton(onClick = { show = !show }) {
                        Icon(if (show) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility, "Mostrar")
                    }
                },
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(14.dp))
            Button(
                onClick = {
                    val oldUrl = AdminPrefs.workerUrl
                    val oldKey = AdminPrefs.adminKey
                    AdminPrefs.workerUrl = url
                    AdminPrefs.adminKey = key
                    scope.launch {
                        testing = true
                        try {
                            val s = AdminApi.status()
                            snack("Conectado! Worker v${s.version}")
                            onSaved()
                        } catch (e: Exception) {
                            AdminPrefs.workerUrl = oldUrl
                            AdminPrefs.adminKey = oldKey
                            snack("Falhou: ${e.message}")
                        } finally {
                            testing = false
                        }
                    }
                },
                enabled = !testing && url.startsWith("http") && key.isNotBlank(),
                modifier = Modifier.fillMaxWidth().height(50.dp),
            ) {
                if (testing) CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
                else Text("Salvar e testar", fontWeight = FontWeight.Bold)
            }
        }
        Panel {
            var checking by remember { mutableStateOf(false) }
            var foundUpd by remember { mutableStateOf<AdminUpdateInfo?>(null) }
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.weight(1f)) {
                    Text("Atualização do Admin", style = MaterialTheme.typography.titleMedium)
                    Text("Versão atual: v${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})", color = AdminColors.muted, fontSize = 12.sp)
                }
                TextButton(enabled = !checking, onClick = {
                    checking = true
                    scope.launch {
                        val upd = runCatching { AdminApi.checkUpdate() }.getOrNull()
                        checking = false
                        if (upd != null && upd.versionCode > BuildConfig.VERSION_CODE) {
                            foundUpd = upd
                        } else {
                            snack("Admin já está na versão mais nova (todos os canais).")
                        }
                    }
                }) { Text(if (checking) "Buscando..." else "Verificar") }
            }
            Spacer(Modifier.height(8.dp))
            Text(
                "O Admin sempre recebe a versão mais nova publicada, de qualquer canal (Alpha, Beta ou Lançamento). " +
                    "Os canais valem só para o app cliente.",
                color = AdminColors.muted,
                fontSize = 12.sp,
            )
            foundUpd?.let { AdminUpdateDialog(info = it, onDismiss = { foundUpd = null }) }
        }
        // v0.26 — troca automática de servidor (migração e fallback)
        ServerRoutingPanel(snack)
        // v0.17 — guia da voz natural
        VoiceSetupPanel(snack)
    }
}

@Composable
private fun ServerRoutingPanel(snack: (String) -> Unit) {
    val scope = rememberCoroutineScope()
    var redirectUrl by remember { mutableStateOf("") }
    var bootstrapUrl by remember { mutableStateOf("") }
    var activeRedirect by remember { mutableStateOf("") }
    var loading by remember { mutableStateOf(false) }
    var saving by remember { mutableStateOf(false) }
    var testingJson by remember { mutableStateOf(false) }

    LaunchedEffect(AdminPrefs.workerUrl, AdminPrefs.adminKey) {
        if (!AdminPrefs.configured) return@LaunchedEffect
        loading = true
        runCatching { AdminApi.getServerRouting() }.onSuccess {
            redirectUrl = it.redirectUrl
            bootstrapUrl = it.bootstrapUrl
            activeRedirect = it.redirectUrl
        }
        loading = false
    }

    Panel {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.weight(1f)) {
                Text("Troca automática de servidor", style = MaterialTheme.typography.titleMedium)
                Text(
                    if (activeRedirect.isNotBlank()) "Migração ativa para os clientes"
                    else "Proteção contra troca de conta ou domínio",
                    color = if (activeRedirect.isNotBlank()) AdminColors.ok else AdminColors.muted,
                    fontSize = 12.sp,
                )
            }
            if (loading) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
        }
        Spacer(Modifier.height(10.dp))
        Text(
            "Quando você preencher a URL de migração abaixo, os apps clientes validam o novo servidor e trocam automaticamente sem perder nenhum usuário. O JSON de emergência serve como plano B se este Worker sair do ar.",
            color = AdminColors.muted,
            fontSize = 12.sp,
            lineHeight = 17.sp,
        )
        Spacer(Modifier.height(12.dp))
        OutlinedTextField(
            value = redirectUrl,
            onValueChange = { redirectUrl = it.trim() },
            label = { Text("Nova URL para migrar clientes (opcional)") },
            placeholder = { Text("https://noticias.harpiastudios.com.br") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(10.dp))
        OutlinedTextField(
            value = bootstrapUrl,
            onValueChange = { bootstrapUrl = it.trim() },
            label = { Text("JSON de emergência / Bootstrap (público)") },
            placeholder = { Text("https://gist.githubusercontent.com/.../endpoints.json") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(6.dp))
        Text(
            "Modelo do JSON público: {\"worker_url\": \"https://seu-worker.workers.dev\"}",
            color = AdminColors.muted,
            fontSize = 11.sp,
        )
        Spacer(Modifier.height(12.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            Button(
                onClick = {
                    scope.launch {
                        saving = true
                        try {
                            val res = AdminApi.saveServerRouting(redirectUrl, bootstrapUrl)
                            redirectUrl = res.redirectUrl
                            bootstrapUrl = res.bootstrapUrl
                            activeRedirect = res.redirectUrl
                            snack(
                                if (res.redirectUrl.isNotBlank()) "Migração automática ativada!"
                                else "Configuração de roteamento salva."
                            )
                        } catch (e: Exception) {
                            snack("Erro ao salvar: ${e.message}")
                        } finally {
                            saving = false
                        }
                    }
                },
                enabled = !saving && AdminPrefs.configured,
                modifier = Modifier.weight(1f).height(46.dp),
            ) {
                if (saving) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                else Text("Salvar roteamento", fontWeight = FontWeight.Bold)
            }
            if (bootstrapUrl.startsWith("http")) {
                OutlinedButton(
                    onClick = {
                        scope.launch {
                            testingJson = true
                            try {
                                val found = AdminApi.testBootstrapJson(bootstrapUrl)
                                snack("JSON OK → $found")
                            } catch (e: Exception) {
                                snack("Falha no JSON: ${e.message}")
                            } finally {
                                testingJson = false
                            }
                        }
                    },
                    enabled = !testingJson,
                    modifier = Modifier.height(46.dp),
                ) {
                    Text(if (testingJson) "..." else "Testar JSON")
                }
            }
        }
        if (activeRedirect.isNotBlank()) {
            Spacer(Modifier.height(6.dp))
            TextButton(
                enabled = !saving,
                onClick = {
                    scope.launch {
                        saving = true
                        try {
                            val res = AdminApi.saveServerRouting("", bootstrapUrl)
                            redirectUrl = ""
                            activeRedirect = ""
                            snack("Redirecionamento desativado.")
                        } catch (e: Exception) {
                            snack("Erro: ${e.message}")
                        } finally {
                            saving = false
                        }
                    }
                },
            ) {
                Text("Desativar migração ativa", color = AdminColors.error)
            }
        }
    }
}
