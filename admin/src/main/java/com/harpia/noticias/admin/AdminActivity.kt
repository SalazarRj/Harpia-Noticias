package com.harpia.noticias.admin

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Campaign
import androidx.compose.material.icons.outlined.Dashboard
import androidx.compose.material.icons.outlined.Menu
import androidx.compose.material.icons.outlined.RssFeed
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.WorkspacePremium
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.NavigationDrawerItem
import androidx.compose.material3.NavigationDrawerItemDefaults
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDrawerState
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
import androidx.compose.ui.graphics.vector.ImageVector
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

private data class Dest(val title: String, val icon: ImageVector)

private val DESTS = listOf(
    Dest("Painel Geral", Icons.Outlined.Dashboard),
    Dest("Fontes RSS", Icons.Outlined.RssFeed),
    Dest("Curadoria e Push", Icons.Outlined.Campaign),
    Dest("Harpia Pro", Icons.Outlined.WorkspacePremium),
    Dest("Configurações", Icons.Outlined.Settings),
)

@Composable
private fun AdminApp() {
    val drawer = rememberDrawerState(DrawerValue.Closed)
    val scope = rememberCoroutineScope()
    val snackHost = remember { SnackbarHostState() }
    var current by rememberSaveable { mutableIntStateOf(if (AdminPrefs.configured) 0 else 4) }
    var updateInfo by remember { mutableStateOf<AdminUpdateInfo?>(null) }
    LaunchedEffect(Unit) {
        if (AdminPrefs.configured) {
            val upd = runCatching { AdminApi.checkUpdate() }.getOrNull()
            if (upd != null && upd.versionCode > BuildConfig.VERSION_CODE) updateInfo = upd
        }
    }
    updateInfo?.let { AdminUpdateDialog(info = it, onDismiss = { updateInfo = null }) }
    var configVersion by remember { mutableIntStateOf(0) }
    val snack: (String) -> Unit = { msg -> scope.launch { snackHost.currentSnackbarData?.dismiss(); snackHost.showSnackbar(msg) } }

    BackHandler(enabled = drawer.isOpen || current != 0) {
        if (drawer.isOpen) scope.launch { drawer.close() } else current = 0
    }

    ModalNavigationDrawer(
        drawerState = drawer,
        drawerContent = {
            ModalDrawerSheet(drawerContainerColor = AdminColors.panel) {
                Text(
                    "Harpia Notícias · Admin",
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.padding(start = 28.dp, top = 28.dp, bottom = 16.dp),
                )
                DESTS.forEachIndexed { i, d ->
                    NavigationDrawerItem(
                        label = { Text(d.title, fontSize = 16.sp) },
                        icon = { Icon(d.icon, null) },
                        selected = current == i,
                        onClick = {
                            current = i
                            scope.launch { drawer.close() }
                        },
                        colors = NavigationDrawerItemDefaults.colors(selectedContainerColor = AdminColors.tile),
                        modifier = Modifier.padding(horizontal = 12.dp),
                    )
                }
                Spacer(Modifier.weight(1f))
                Text(
                    "v${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})",
                    color = AdminColors.muted,
                    fontSize = 12.sp,
                    modifier = Modifier.padding(28.dp),
                )
            }
        },
    ) {
        Scaffold(
            snackbarHost = { SnackbarHost(snackHost) },
            containerColor = AdminColors.bg,
            topBar = {
                Row(
                    Modifier.fillMaxWidth()
                        .statusBarsPadding()
                        .padding(start = 8.dp, end = 16.dp, top = 8.dp, bottom = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IconButton(onClick = { scope.launch { drawer.open() } }) { Icon(Icons.Outlined.Menu, "Menu") }
                    Spacer(Modifier.width(8.dp))
                    Text(DESTS[current].title, fontSize = 26.sp, modifier = Modifier.weight(1f))
                    if (current == 0) Avatar("A") { current = 4 }
                }
            },
        ) { pad ->
            Box(Modifier.fillMaxSize().padding(pad)) {
                key(configVersion) {
                    when (current) {
                        0 -> DashboardScreen(snack)
                        1 -> SourcesScreen(snack)
                        2 -> CurationScreen(snack)
                        3 -> ProAdminScreen(snack)
                        else -> SettingsScreen(snack) { configVersion++; current = 0 }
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

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Panel {
            Text("Conexão com o Worker", style = MaterialTheme.typography.titleLarge)
            Spacer(Modifier.height(12.dp))
            OutlinedTextField(
                url, { url = it.trim() },
                label = { Text("URL do Worker") },
                placeholder = { Text("https://harpia-noticias.xxx.workers.dev") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(12.dp))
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
            Spacer(Modifier.height(16.dp))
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
                modifier = Modifier.fillMaxWidth().height(54.dp),
            ) {
                if (testing) CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
                else Text("Salvar e testar", fontSize = 16.sp)
            }
        }
        Panel {
            var checking by remember { mutableStateOf(false) }
            var foundUpd by remember { mutableStateOf<AdminUpdateInfo?>(null) }
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.weight(1f)) {
                    Text("Atualização do Admin", style = MaterialTheme.typography.titleMedium)
                    Text("Versão atual: v${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})", color = AdminColors.muted, fontSize = 13.sp)
                }
                TextButton(enabled = !checking, onClick = {
                    checking = true
                    scope.launch {
                        val upd = runCatching { AdminApi.checkUpdate() }.getOrNull()
                        checking = false
                        if (upd != null && upd.versionCode > BuildConfig.VERSION_CODE) {
                            foundUpd = upd
                        } else {
                            snack("Admin já está na última versão.")
                        }
                    }
                }) { Text(if (checking) "Buscando..." else "Verificar") }
            }
            foundUpd?.let { AdminUpdateDialog(info = it, onDismiss = { foundUpd = null }) }
        }
        Panel {
            Text("Como funciona", style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(6.dp))
            Text(
                "O Worker roda a cada 10 minutos: lê as fontes RSS, atualiza cotações (AwesomeAPI/brapi) e clima (Open-Meteo). " +
                    "Os pushes ficam guardados no Worker e o app dos leitores busca a cada ~15 minutos, mostrando só os tópicos que cada um escolheu.",
                color = AdminColors.muted,
                fontSize = 14.sp,
            )
        }
    }
}
