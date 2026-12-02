package com.harpia.noticias.ui

import android.os.Build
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.harpia.noticias.data.Api
import com.harpia.noticias.data.ProPost
import com.harpia.noticias.data.Store
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProScreen(onBack: () -> Unit) {
    val scope = rememberCoroutineScope()
    val isPro = Store.isPro.value
    val proEmail = Store.proEmail.value
    val proExpires = Store.proExpiresAt.value

    var posts by remember { mutableStateOf<List<ProPost>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var statusNotice by remember { mutableStateOf("") }
    var showActivateDialog by remember { mutableStateOf(false) }

    fun loadPosts() {
        scope.launch {
            loading = true
            val res = runCatching { Api.proPosts(Store.proToken()) }.getOrNull()
            if (res != null) {
                posts = res.posts
                if (Store.isPro.value && !res.isPro && (res.reason == "SESSION_REVOKED" || res.reason == "EXPIRED" || res.reason == "SUSPENDED")) {
                    Store.clearProSession()
                    statusNotice = when (res.reason) {
                        "SESSION_REVOKED" -> "Sua assinatura foi ativada em outro aparelho."
                        "EXPIRED" -> "Sua assinatura venceu."
                        else -> "Sua assinatura foi suspensa."
                    }
                }
            }
            loading = false
        }
    }

    LaunchedEffect(Unit) { loadPosts() }

    if (showActivateDialog) {
        var identifier by remember { mutableStateOf(proEmail) }
        var activating by remember { mutableStateOf(false) }
        var errMsg by remember { mutableStateOf("") }

        AlertDialog(
            onDismissRequest = { if (!activating) showActivateDialog = false },
            title = { Text("Ativar ou restaurar Harpia Pro") },
            text = {
                Column {
                    Text(
                        "Informe o e-mail cadastrado ou o código de acesso (HRPA-XXXX-XXXX-XXXX). Se trocou de celular, o acesso é transferido automaticamente para este aparelho.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(12.dp))
                    OutlinedTextField(
                        value = identifier,
                        onValueChange = { identifier = it },
                        label = { Text("E-mail ou código de acesso") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    if (errMsg.isNotBlank()) {
                        Spacer(Modifier.height(8.dp))
                        Text(errMsg, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                    }
                }
            },
            confirmButton = {
                Button(
                    enabled = !activating && identifier.isNotBlank(),
                    onClick = {
                        activating = true
                        errMsg = ""
                        scope.launch {
                            val label = "${Build.MANUFACTURER} ${Build.MODEL}".trim()
                            val res = runCatching { Api.activatePro(identifier, Store.deviceId(), label) }.getOrNull()
                            activating = false
                            if (res != null && res.ok) {
                                Store.saveProSession(res.token, res.email, res.expiresAt, res.plan)
                                statusNotice = if (res.replacedPrevious) {
                                    "Assinatura transferida com sucesso para este aparelho!"
                                } else {
                                    "Harpia Pro ativado com sucesso!"
                                }
                                showActivateDialog = false
                                loadPosts()
                            } else {
                                errMsg = res?.error?.ifBlank { "Não foi possível ativar." } ?: "Erro de conexão."
                            }
                        }
                    },
                ) { Text(if (activating) "Validando..." else "Ativar") }
            },
            dismissButton = {
                if (!activating) TextButton(onClick = { showActivateDialog = false }) { Text("Cancelar") }
            },
        )
    }

    Scaffold(
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(containerColor = LocalNewsColors.current.card),
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.Filled.ArrowBack, "Voltar") } },
                title = { Text("Harpia Pro", fontWeight = FontWeight.Bold) },
            )
        },
    ) { pad ->
        LazyColumn(
            Modifier.fillMaxSize().padding(pad),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                Surface(
                    shape = RoundedCornerShape(24.dp),
                    color = if (isPro) LocalNewsColors.current.highlight else LocalNewsColors.current.card,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(Modifier.padding(18.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                if (isPro) Icons.Filled.Verified else Icons.Filled.Lock,
                                null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(24.dp),
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                if (isPro) "Plano ${Store.planBadgeLabel()} Ativo" else "Área Exclusiva para Assinantes",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                            )
                        }
                        Spacer(Modifier.height(6.dp))
                        if (isPro) {
                            val expStr = if (proExpires > 0L) SimpleDateFormat("dd/MM/yyyy", Locale("pt", "BR")).format(Date(proExpires)) else "—"
                            Text("Conta: $proEmail · Válido até $expStr", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Spacer(Modifier.height(10.dp))
                            OutlinedButton(onClick = { Store.clearProSession(); loadPosts() }) { Text("Sair da conta Pro") }
                        } else {
                            Text(
                                "Acesse boletins matinais, radar de mercado e recursos sem limites. Comprou em outro celular? Restaure em 1 toque.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Spacer(Modifier.height(12.dp))
                            Button(onClick = { showActivateDialog = true }) { Text("Ativar / Restaurar assinatura") }
                        }
                        if (statusNotice.isNotBlank()) {
                            Spacer(Modifier.height(8.dp))
                            Text(statusNotice, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
                        }
                    }
                }
            }

            item {
                val cfg = Store.proConfig.value
                val benefits = listOf(
                    "Resumo automático diário e boletins exclusivos",
                    "Envio de resumo diário por e-mail",
                    "Alertas ilimitados de compra e venda (grátis: ${cfg.freeMaxAlerts})",
                    "Múltiplos times favoritos em Esportes (grátis: ${cfg.freeMaxTeams})",
                    "Leitura offline ilimitada nos Salvos (grátis: ${cfg.freeMaxOffline})",
                )
                Surface(shape = RoundedCornerShape(22.dp), color = LocalNewsColors.current.card, modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("O que o Harpia Pro libera", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                        benefits.forEach { b ->
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Icon(
                                    if (isPro) Icons.Filled.CheckCircle else Icons.Filled.Lock,
                                    null,
                                    Modifier.size(17.dp),
                                    tint = if (isPro) LocalNewsColors.current.up else MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                Text(b, style = MaterialTheme.typography.bodySmall)
                            }
                        }
                        if (isPro) {
                            Spacer(Modifier.height(4.dp))
                            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                Text("Receber resumo diário por e-mail", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                                Switch(
                                    checked = Store.emailDigestOn.value,
                                    onCheckedChange = { on ->
                                        Store.setEmailDigestOn(on)
                                        scope.launch { runCatching { Api.setEmailDigest(Store.proToken(), on) } }
                                    },
                                )
                            }
                        }
                    }
                }
            }

            item {
                Text("Boletins e Radar Pro", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
            }

            if (loading) {
                item {
                    Box(Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator()
                    }
                }
            } else if (posts.isEmpty()) {
                item {
                    Text(
                        "Nenhum boletim exclusivo publicado ainda.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            } else {
                items(posts, key = { it.id }) { p ->
                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = LocalNewsColors.current.card,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(Modifier.padding(16.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Surface(shape = RoundedCornerShape(50), color = MaterialTheme.colorScheme.secondaryContainer) {
                                    Text(p.tag, style = MaterialTheme.typography.labelSmall, modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp))
                                }
                                Spacer(Modifier.weight(1f))
                                Text(timeAgo(p.createdAt), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Spacer(Modifier.height(8.dp))
                            Text(p.title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                            Spacer(Modifier.height(6.dp))
                            if (p.locked) {
                                Text(
                                    "${p.preview}...",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                Spacer(Modifier.height(8.dp))
                                TextButton(onClick = { showActivateDialog = true }) {
                                    Icon(Icons.Filled.Lock, null, Modifier.size(16.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Desbloquear conteúdo completo")
                                }
                            } else {
                                Text(p.body, style = MaterialTheme.typography.bodyMedium, lineHeight = 23.sp)
                            }
                        }
                    }
                }
            }
        }
    }
}
