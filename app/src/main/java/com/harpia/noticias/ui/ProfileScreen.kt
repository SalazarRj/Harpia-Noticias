package com.harpia.noticias.ui

import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.harpia.noticias.BuildConfig
import com.harpia.noticias.data.Article
import com.harpia.noticias.data.Api
import com.harpia.noticias.data.Store
import com.harpia.noticias.data.UpdateDialog
import com.harpia.noticias.data.UpdateInfo
import kotlinx.coroutines.launch

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ProfileScreen(
    onBack: () -> Unit,
    onPro: () -> Unit,
    onOpen: (Article) -> Unit,
    onEnableNotifications: () -> Unit,
    onServerChanged: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    var updateInfo by remember { mutableStateOf<UpdateInfo?>(null) }
    var updateMsg by remember { mutableStateOf("") }
    val topics = Store.topics.value
    val notifOn = Store.notificationsOn.value

    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 32.dp)) {
        item {
            Row(Modifier.fillMaxWidth().padding(start = 8.dp, end = 16.dp, top = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onBack) { Icon(Icons.Filled.ArrowBack, "Voltar") }
                Text("Perfil", style = MaterialTheme.typography.headlineMedium)
            }
        }

        item {
            Surface(
                onClick = onPro,
                shape = RoundedCornerShape(22.dp),
                color = if (Store.isPro.value) LocalNewsColors.current.highlight else LocalNewsColors.current.card,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp).fillMaxWidth(),
            ) {
                Row(Modifier.padding(18.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            if (Store.isPro.value) "Harpia Pro · Ativo" else "Harpia Pro",
                            style = MaterialTheme.typography.titleMedium,
                        )
                        Text(
                            if (Store.isPro.value) Store.proEmail.value else "Boletins exclusivos ou restaurar assinatura",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    TextButton(onClick = onPro) { Text(if (Store.isPro.value) "Abrir" else "Ativar") }
                }
            }
        }
        item { SectionTitle("Notificações", Modifier.padding(top = 8.dp)) }
        item {
            Surface(shape = RoundedCornerShape(22.dp), color = LocalNewsColors.current.card, modifier = Modifier.padding(horizontal = 16.dp).fillMaxWidth()) {
                Column(Modifier.padding(18.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("Alertas da redação", style = MaterialTheme.typography.titleMedium)
                            Text(
                                "Receba as notícias mais importantes",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Switch(checked = notifOn, onCheckedChange = {
                            Store.setNotificationsOn(it)
                            if (it) onEnableNotifications()
                        })
                    }
                    if (notifOn) {
                        Spacer(Modifier.height(12.dp))
                        Text("Tópicos", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Spacer(Modifier.height(6.dp))
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Store.ALL_TOPICS.forEach { t ->
                                val sel = t in topics
                                FilterChip(
                                    selected = sel,
                                    onClick = { Store.toggleTopic(t) },
                                    label = { Text(t) },
                                    leadingIcon = checkIcon(sel),
                                    shape = RoundedCornerShape(50),
                                )
                            }
                        }
                    }
                }
            }
        }

        item { SectionTitle("Salvos (${Store.saved.size})", Modifier.padding(top = 16.dp)) }
        if (Store.saved.isEmpty()) {
            item {
                Text(
                    "Toque no marcador de uma notícia para guardá-la aqui.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 20.dp),
                )
            }
        }
        items(Store.saved.toList(), key = { "s" + it.link }) { a ->
            ArticleCard(a, onOpen, Modifier.padding(horizontal = 16.dp, vertical = 6.dp))
        }

        item { SectionTitle("Sobre o app", Modifier.padding(top = 16.dp)) }
        item {
            Column(Modifier.padding(horizontal = 16.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        "Harpia Notícias v${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f),
                    )
                    TextButton(onClick = {
                        updateMsg = "Verificando..."
                        scope.launch {
                            val upd = runCatching { Api.checkUpdate("app") }.getOrNull()
                            if (upd != null && upd.versionCode > BuildConfig.VERSION_CODE) {
                                updateMsg = ""
                                updateInfo = upd
                            } else {
                                updateMsg = "Você já está na última versão."
                            }
                        }
                    }) { Text("Verificar atualizações") }
                }
                if (updateMsg.isNotBlank()) {
                    Text(updateMsg, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
                }
                updateInfo?.let { UpdateDialog(info = it, onDismiss = { updateInfo = null }) }
            }
        }
    }
}

private fun checkIcon(selected: Boolean): (@Composable () -> Unit)? =
    if (selected) {
        { Icon(Icons.Filled.Check, null) }
    } else {
        null
    }
