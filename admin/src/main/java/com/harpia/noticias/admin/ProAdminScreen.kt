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
    var tab by rememberSaveable { mutableIntStateOf(0) } // 0=Assinantes, 1=Boletins
    var subs by remember { mutableStateOf<List<Subscriber>>(emptyList()) }
    var posts by remember { mutableStateOf<List<AdminProPost>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }

    var email by remember { mutableStateOf("") }
    var daysText by remember { mutableStateOf("30") }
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
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(selected = tab == 0, onClick = { tab = 0 }, label = { Text("Assinantes (${subs.size})") }, shape = RoundedCornerShape(50))
                FilterChip(selected = tab == 1, onClick = { tab = 1 }, label = { Text("Boletins Pro (${posts.size})") }, shape = RoundedCornerShape(50))
            }
        }

        if (tab == 0) {
            item {
                Panel {
                    Text("Novo assinante ou renovar", style = MaterialTheme.typography.titleMedium)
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
                                        val created = AdminApi.createOrRenewSubscriber(email.trim(), daysText.toIntOrNull() ?: 30)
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
                            Text(s.email, fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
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
        } else {
            item {
                Panel {
                    Text("Publicar Boletim Harpia Pro", style = MaterialTheme.typography.titleMedium)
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
        }
    }
}
