package com.harpia.noticias.admin

import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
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
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun ProAdminScreen(snack: (String) -> Unit) {
    val scope = rememberCoroutineScope()
    val clipboard = LocalClipboardManager.current
    var tab by rememberSaveable { mutableIntStateOf(0) } // 0=Assinantes, 1=Boletins, 2=Benefícios
    var subs by remember { mutableStateOf<List<Subscriber>>(emptyList()) }
    var posts by remember { mutableStateOf<List<AdminProPost>>(emptyList()) }
    var cfg by remember { mutableStateOf(AdminProConfig(2, 1, 5, false, false, true)) }
    var loading by remember { mutableStateOf(true) }

    var email by remember { mutableStateOf("") }
    var daysText by remember { mutableStateOf("30") }
    var planChoice by remember { mutableStateOf("vip") }
    var savingSub by remember { mutableStateOf(false) }

    var postTitle by remember { mutableStateOf("") }
    var postTag by remember { mutableStateOf("Resumo Matinal") }
    var postBody by remember { mutableStateOf("") }
    var savingPost by remember { mutableStateOf(false) }

    fun reload() {
        scope.launch {
            loading = true
            runCatching {
                subs = AdminApi.subscribers()
                posts = AdminApi.proPosts()
                cfg = AdminApi.proConfig()
            }.onFailure { snack("Erro: ${it.message}") }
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
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                FilterChip(selected = tab == 0, onClick = { tab = 0 }, label = { Text("Assinantes (${subs.size})", fontSize = 12.sp) }, shape = RoundedCornerShape(50))
                FilterChip(selected = tab == 1, onClick = { tab = 1 }, label = { Text("Boletins (${posts.size})", fontSize = 12.sp) }, shape = RoundedCornerShape(50))
                FilterChip(selected = tab == 2, onClick = { tab = 2 }, label = { Text("Benefícios", fontSize = 12.sp) }, shape = RoundedCornerShape(50))
            }
        }

        if (tab == 0) {
            item {
                Panel {
                    Text("Novo convite VIP / Assinante", style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.height(10.dp))
                    OutlinedTextField(
                        value = email,
                        onValueChange = { email = it },
                        label = { Text("E-mail do assinante") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        FilterChip(selected = planChoice == "vip", onClick = { planChoice = "vip" }, label = { Text("Convite VIP ★") }, shape = RoundedCornerShape(50))
                        FilterChip(selected = planChoice == "pro", onClick = { planChoice = "pro" }, label = { Text("Plano Pro ★") }, shape = RoundedCornerShape(50))
                    }
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        OutlinedTextField(
                            value = daysText,
                            onValueChange = { daysText = it.filter { c -> c.isDigit() } },
                            label = { Text("Dias") },
                            singleLine = true,
                            modifier = Modifier.width(100.dp),
                        )
                        Button(
                            enabled = !savingSub && email.contains("@"),
                            onClick = {
                                savingSub = true
                                scope.launch {
                                    runCatching {
                                        val created = AdminApi.createOrRenewSubscriber(email.trim(), daysText.toIntOrNull() ?: 30, planChoice)
                                        clipboard.setText(AnnotatedString(created.accessCode))
                                        email = ""
                                        snack("Código copiado: ${created.accessCode}")
                                        reload()
                                    }.onFailure { snack("Erro: ${it.message}") }
                                    savingSub = false
                                }
                            },
                            modifier = Modifier.weight(1f).height(52.dp),
                        ) { Text(if (savingSub) "Salvando..." else "Liberar acesso") }
                    }
                }
            }
            if (loading && subs.isEmpty()) {
                item { CircularProgressIndicator() }
            }
            items(subs, key = { it.id }) { s ->
                val exp = SimpleDateFormat("dd/MM/yyyy", Locale("pt", "BR")).format(Date(s.expiresAt))
                Panel {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("${s.email} · ${s.plan.uppercase()}", fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
                            Text("Código: ${s.accessCode}", color = AdminColors.muted, fontSize = 13.sp)
                            Text(
                                "Status: ${s.effectiveStatus.uppercase()} · Vence: $exp" +
                                    if (s.deviceLabel.isNotBlank()) " · ${s.deviceLabel}" else "",
                                color = AdminColors.muted,
                                fontSize = 12.sp,
                            )
                        }
                        IconButton(onClick = {
                            clipboard.setText(AnnotatedString(s.accessCode))
                            snack("Código copiado!")
                        }) { Icon(Icons.Filled.ContentCopy, "Copiar código", Modifier.size(18.dp)) }
                    }
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = {
                            scope.launch {
                                runCatching { AdminApi.updateSubscriber(s.id, "renew", 30); snack("+30 dias adicionados"); reload() }
                                    .onFailure { snack("Erro: ${it.message}") }
                            }
                        }) { Text("+30d", fontSize = 12.sp) }
                        OutlinedButton(onClick = {
                            scope.launch {
                                runCatching { AdminApi.updateSubscriber(s.id, "reset_device"); snack("Aparelho resetado"); reload() }
                                    .onFailure { snack("Erro: ${it.message}") }
                            }
                        }) { Text("Trocar cel.", fontSize = 12.sp) }
                        TextButton(onClick = {
                            val act = if (s.status == "suspended") "activate" else "suspend"
                            scope.launch {
                                runCatching { AdminApi.updateSubscriber(s.id, act); snack("Status atualizado"); reload() }
                                    .onFailure { snack("Erro: ${it.message}") }
                            }
                        }) { Text(if (s.status == "suspended") "Reativar" else "Suspender", fontSize = 12.sp) }
                    }
                }
            }
        } else if (tab == 1) {
            item {
                Panel {
                    Text("Ações rápidas do Boletim", style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = {
                                scope.launch {
                                    runCatching { AdminApi.generateAutoBriefing(); snack("Resumo automático gerado!"); reload() }
                                        .onFailure { snack("Erro: ${it.message}") }
                                }
                            },
                            modifier = Modifier.weight(1f),
                        ) { Text("Gerar Resumo", fontSize = 12.sp) }
                        OutlinedButton(
                            onClick = {
                                scope.launch {
                                    runCatching { val msg = AdminApi.sendDigestEmail(); snack(msg) }
                                        .onFailure { snack("Erro: ${it.message}") }
                                }
                            },
                            modifier = Modifier.weight(1f),
                        ) { Text("Enviar E-mail", fontSize = 12.sp) }
                    }
                }
            }
            item {
                Panel {
                    Text("Publicar Boletim Manual", style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.height(10.dp))
                    OutlinedTextField(postTag, { postTag = it }, label = { Text("Etiqueta (ex: Resumo Matinal, Radar)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(postTitle, { postTitle = it }, label = { Text("Título do boletim") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(postBody, { postBody = it }, label = { Text("Conteúdo exclusivo") }, minLines = 4, modifier = Modifier.fillMaxWidth())
                    Spacer(Modifier.height(10.dp))
                    Button(
                        enabled = !savingPost && postTitle.isNotBlank() && postBody.isNotBlank(),
                        onClick = {
                            savingPost = true
                            scope.launch {
                                runCatching {
                                    AdminApi.createProPost(postTitle.trim(), postBody.trim(), postTag.trim())
                                    postTitle = ""; postBody = ""
                                    snack("Boletim Pro publicado!")
                                    reload()
                                }.onFailure { snack("Erro: ${it.message}") }
                                savingPost = false
                            }
                        },
                        modifier = Modifier.fillMaxWidth().height(50.dp),
                    ) { Text(if (savingPost) "Publicando..." else "Publicar para assinantes") }
                }
            }
            items(posts, key = { it.id }) { p ->
                Panel {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(p.tag, color = MaterialTheme.colorScheme.primary, fontSize = 12.sp)
                            Text(p.title, fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
                            Spacer(Modifier.height(4.dp))
                            Text(p.body, color = AdminColors.muted, fontSize = 13.sp, maxLines = 3)
                        }
                        IconButton(onClick = {
                            scope.launch {
                                runCatching { AdminApi.deleteProPost(p.id); snack("Boletim removido"); reload() }
                                    .onFailure { snack("Erro: ${it.message}") }
                            }
                        }) { Icon(Icons.Filled.Delete, "Excluir", tint = MaterialTheme.colorScheme.error) }
                    }
                }
            }
        } else {
            item {
                Panel {
                    Text("Benefícios e Travas (Feature Flags)", style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.height(10.dp))
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text("Resumo automático diário", Modifier.weight(1f), fontSize = 14.sp)
                        Switch(checked = cfg.autoBriefingEnabled, onCheckedChange = { cfg = cfg.copy(autoBriefingEnabled = it) })
                    }
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text("Travar períodos longos (30d/90d/1A)", Modifier.weight(1f), fontSize = 14.sp)
                        Switch(checked = cfg.proLongPeriods, onCheckedChange = { cfg = cfg.copy(proLongPeriods = it) })
                    }
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text("Travar busca de bolsas extras", Modifier.weight(1f), fontSize = 14.sp)
                        Switch(checked = cfg.proExtraIndices, onCheckedChange = { cfg = cfg.copy(proExtraIndices = it) })
                    }
                    Spacer(Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = cfg.freeMaxAlerts.toString(),
                            onValueChange = { v -> cfg = cfg.copy(freeMaxAlerts = v.filter { it.isDigit() }.toIntOrNull() ?: 0) },
                            label = { Text("Alertas Free") },
                            singleLine = true,
                            modifier = Modifier.weight(1f),
                        )
                        OutlinedTextField(
                            value = cfg.freeMaxTeams.toString(),
                            onValueChange = { v -> cfg = cfg.copy(freeMaxTeams = v.filter { it.isDigit() }.toIntOrNull() ?: 0) },
                            label = { Text("Times Free") },
                            singleLine = true,
                            modifier = Modifier.weight(1f),
                        )
                        OutlinedTextField(
                            value = cfg.freeMaxOffline.toString(),
                            onValueChange = { v -> cfg = cfg.copy(freeMaxOffline = v.filter { it.isDigit() }.toIntOrNull() ?: 0) },
                            label = { Text("Offline Free") },
                            singleLine = true,
                            modifier = Modifier.weight(1f),
                        )
                    }
                    Spacer(Modifier.height(14.dp))
                    Button(
                        onClick = {
                            scope.launch {
                                runCatching { AdminApi.saveProConfig(cfg); snack("Benefícios Pro atualizados!") }
                                    .onFailure { snack("Erro: ${it.message}") }
                            }
                        },
                        modifier = Modifier.fillMaxWidth().height(50.dp),
                    ) { Text("Salvar regras no Worker") }
                }
            }
        }
    }
}
