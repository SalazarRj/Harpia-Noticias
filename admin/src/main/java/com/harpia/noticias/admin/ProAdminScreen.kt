package com.harpia.noticias.admin

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.material3.Surface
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

@Composable
fun ProAdminScreen(snack: (String) -> Unit) {
    val scope = rememberCoroutineScope()
    val clipboard = LocalClipboardManager.current
    val context = androidx.compose.ui.platform.LocalContext.current
    var unlimited by remember { mutableStateOf(false) }
    var tab by rememberSaveable { mutableIntStateOf(0) } // 0=Assinantes, 1=Boletins, 2=Planos
    var subs by remember { mutableStateOf<List<Subscriber>>(emptyList()) }
    var posts by remember { mutableStateOf<List<AdminProPost>>(emptyList()) }
    var cfg by remember { mutableStateOf(AdminProConfig()) }
    var loading by remember { mutableStateOf(true) }

    var email by remember { mutableStateOf("") }
    var daysText by remember { mutableStateOf("30") }
    var planChoice by remember { mutableStateOf("vip") }
    var channelChoice by remember { mutableStateOf("stable") }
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
            SegmentedBar(
                options = listOf("Assinantes (${subs.size})", "Boletins (${posts.size})", "Planos"),
                selected = tab,
                onSelect = { tab = it },
            )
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
                    Spacer(Modifier.height(4.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text("Canal:", color = AdminColors.muted, fontSize = 12.sp)
                        listOf("stable" to "Lançamento", "beta" to "Beta", "alpha" to "Alpha").forEach { (ch, lbl) ->
                            FilterChip(selected = channelChoice == ch, onClick = { channelChoice = ch }, label = { Text(lbl, fontSize = 11.sp) }, shape = RoundedCornerShape(50))
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        FilterChip(selected = !unlimited, onClick = { unlimited = false }, label = { Text("Com prazo", fontSize = 12.sp) }, shape = RoundedCornerShape(50))
                        FilterChip(selected = unlimited, onClick = { unlimited = true }, label = { Text("Sem vencimento ∞", fontSize = 12.sp) }, shape = RoundedCornerShape(50))
                    }
                    Spacer(Modifier.height(6.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        if (!unlimited) OutlinedTextField(
                            value = daysText,
                            onValueChange = { daysText = it.filter { c -> c.isDigit() } },
                            label = { Text("Dias") },
                            singleLine = true,
                            modifier = Modifier.width(96.dp),
                        )
                        Button(
                            enabled = !savingSub && email.contains("@"),
                            onClick = {
                                savingSub = true
                                scope.launch {
                                    runCatching {
                                        val days = if (unlimited) 0 else (daysText.toIntOrNull()?.coerceAtLeast(1) ?: 30)
                                        val created = AdminApi.createOrRenewSubscriber(email.trim(), days, planChoice, channelChoice)
                                        clipboard.setText(AnnotatedString(created.accessCode))
                                        email = ""
                                        snack("Acesso liberado! Agora é só enviar o convite.")
                                        reload()
                                        shareInvite(context, created.accessCode, created.plan, created.expiresAt)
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
                val exp = if (isUnlimited(s.expiresAt)) "sem vencimento ∞" else SimpleDateFormat("dd/MM/yyyy", Locale("pt", "BR")).format(Date(s.expiresAt))
                val isVip = s.plan.equals("vip", ignoreCase = true)
                Panel(borderColor = if (isVip) AdminColors.gold.copy(alpha = 0.4f) else AdminColors.border) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text(
                                    s.email,
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 14.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f, fill = false),
                                )
                                Surface(shape = RoundedCornerShape(50), color = if (isVip) AdminColors.goldBg else AdminColors.accent.copy(alpha = 0.2f)) {
                                    Text(
                                        s.plan.uppercase(),
                                        color = if (isVip) AdminColors.gold else AdminColors.accent,
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        softWrap = false,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                                    )
                                }
                            }
                            Text("Código: ${s.accessCode}", color = AdminColors.muted, fontSize = 12.sp)
                            Text(
                                "${s.effectiveStatus.uppercase()} · ${if (isUnlimited(s.expiresAt)) exp.replaceFirstChar { it.uppercase() } else "Vence: $exp"}" + if (s.deviceLabel.isNotBlank()) " · ${s.deviceLabel}" else "",
                                color = AdminColors.muted,
                                fontSize = 11.sp,
                            )
                        }
                        IconButton(onClick = {
                            clipboard.setText(AnnotatedString(s.accessCode))
                            snack("Código copiado!")
                        }) { Icon(Icons.Filled.ContentCopy, "Copiar código", Modifier.size(18.dp)) }
                    }
                    Spacer(Modifier.height(6.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text("Canal:", color = AdminColors.muted, fontSize = 11.sp)
                        listOf("stable" to "Lançamento", "beta" to "Beta", "alpha" to "Alpha").forEach { (ch, lbl) ->
                            FilterChip(
                                selected = s.channel == ch,
                                onClick = {
                                    subs = subs.map { if (it.id == s.id) it.copy(channel = ch) else it }
                                    scope.launch {
                                        runCatching { AdminApi.setSubscriberChannel(s.id, ch); snack("Canal de ${s.email} alterado para $lbl") }
                                            .onFailure { snack("Erro: ${it.message}"); reload() }
                                    }
                                },
                                label = { Text(lbl, fontSize = 11.sp) },
                                shape = RoundedCornerShape(50),
                            )
                        }
                    }
                    Spacer(Modifier.height(4.dp))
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
                    Spacer(Modifier.height(4.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = { shareInvite(context, s.accessCode, s.plan, s.expiresAt) }) {
                            Text("Enviar convite", fontSize = 12.sp)
                        }
                        if (!isUnlimited(s.expiresAt)) {
                            OutlinedButton(onClick = {
                                scope.launch {
                                    runCatching { AdminApi.updateSubscriber(s.id, "unlimited"); snack("Agora sem vencimento"); reload() }
                                        .onFailure { snack("Erro: ${it.message}") }
                                }
                            }) { Text("Sem vencimento", fontSize = 12.sp) }
                        }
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
                    OutlinedTextField(postTag, { postTag = it }, label = { Text("Etiqueta (ex: Resumo Matinal)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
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
                            Text(p.tag, color = AdminColors.gold, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                            Text(p.title, fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
                            Spacer(Modifier.height(4.dp))
                            Text(p.body, color = AdminColors.muted, fontSize = 13.sp, maxLines = 3)
                        }
                        IconButton(onClick = {
                            scope.launch {
                                runCatching { AdminApi.deleteProPost(p.id); snack("Boletim removido"); reload() }
                                    .onFailure { snack("Erro: ${it.message}") }
                            }
                        }) { Icon(Icons.Filled.Delete, "Excluir", tint = AdminColors.error) }
                    }
                }
            }
        } else {
            // Aba Planos & Benefícios (Padrão Google Play Billing)
            item {
                val activePlans = cfg.storeMode == "active_plans"
                Panel(borderColor = if (activePlans) AdminColors.gold.copy(alpha = 0.55f) else AdminColors.border) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("Modo da Vitrine (Google Play)", style = MaterialTheme.typography.titleMedium)
                            Text(
                                if (activePlans) "Planos Ativos · Exibe Mensal/Anual no Cliente" else "Somente Convite VIP · Esconde preços no Cliente",
                                color = AdminColors.muted,
                                fontSize = 12.sp,
                            )
                        }
                        Switch(
                            checked = activePlans,
                            onCheckedChange = { cfg = cfg.copy(storeMode = if (it) "active_plans" else "invite_only") },
                        )
                    }
                }
            }
            item {
                Panel {
                    Text("Plano Mensal (Play Console)", style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = cfg.monthlyProductId,
                            onValueChange = { cfg = cfg.copy(monthlyProductId = it) },
                            label = { Text("Product ID") },
                            singleLine = true,
                            modifier = Modifier.weight(1.4f),
                        )
                        OutlinedTextField(
                            value = cfg.monthlyPriceLabel,
                            onValueChange = { cfg = cfg.copy(monthlyPriceLabel = it) },
                            label = { Text("Valor ref.") },
                            singleLine = true,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }
            item {
                Panel(borderColor = if (cfg.highlightAnnual) AdminColors.gold.copy(alpha = 0.6f) else AdminColors.border) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text("Plano Anual · Mais Popular", style = MaterialTheme.typography.titleMedium, color = AdminColors.gold, modifier = Modifier.weight(1f))
                        Switch(checked = cfg.highlightAnnual, onCheckedChange = { cfg = cfg.copy(highlightAnnual = it) })
                    }
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(
                        value = cfg.annualProductId,
                        onValueChange = { cfg = cfg.copy(annualProductId = it) },
                        label = { Text("Product ID Anual") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = cfg.annualPriceLabel,
                            onValueChange = { cfg = cfg.copy(annualPriceLabel = it) },
                            label = { Text("Total anual") },
                            singleLine = true,
                            modifier = Modifier.weight(1f),
                        )
                        OutlinedTextField(
                            value = cfg.annualMonthlyEquiv,
                            onValueChange = { cfg = cfg.copy(annualMonthlyEquiv = it) },
                            label = { Text("Equiv. mês") },
                            singleLine = true,
                            modifier = Modifier.weight(1f),
                        )
                        OutlinedTextField(
                            value = cfg.annualSavingsPct.toString(),
                            onValueChange = { v -> cfg = cfg.copy(annualSavingsPct = v.filter { it.isDigit() }.toIntOrNull() ?: 0) },
                            label = { Text("% Off") },
                            singleLine = true,
                            modifier = Modifier.width(74.dp),
                        )
                    }
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = cfg.trialDays.toString(),
                            onValueChange = { v -> cfg = cfg.copy(trialDays = v.filter { it.isDigit() }.toIntOrNull() ?: 0) },
                            label = { Text("Dias grátis") },
                            singleLine = true,
                            modifier = Modifier.width(105.dp),
                        )
                        OutlinedTextField(
                            value = cfg.promoBanner,
                            onValueChange = { cfg = cfg.copy(promoBanner = it) },
                            label = { Text("Faixa promo (opcional)") },
                            placeholder = { Text("Oferta de lançamento") },
                            singleLine = true,
                            modifier = Modifier.weight(1f),
                        )
                    }
                    Spacer(Modifier.height(10.dp))
                    // Mini prévia ao vivo
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = AdminColors.tile,
                        border = BorderStroke(1.dp, AdminColors.gold.copy(alpha = 0.4f)),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text("Prévia no Cliente", color = AdminColors.gold, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                Text(
                                    "Anual: ${cfg.annualMonthlyEquiv}/mês (${cfg.annualSavingsPct}% OFF) · Mensal: ${cfg.monthlyPriceLabel}",
                                    fontSize = 12.sp,
                                    color = Color(0xFFE2E8F0),
                                )
                            }
                        }
                    }
                }
            }
            item {
                Panel {
                    Text("Limites do Plano Gratuito", style = MaterialTheme.typography.titleMedium)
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
                            label = { Text("Alertas") },
                            singleLine = true,
                            modifier = Modifier.weight(1f),
                        )
                        OutlinedTextField(
                            value = cfg.freeMaxTeams.toString(),
                            onValueChange = { v -> cfg = cfg.copy(freeMaxTeams = v.filter { it.isDigit() }.toIntOrNull() ?: 0) },
                            label = { Text("Times") },
                            singleLine = true,
                            modifier = Modifier.weight(1f),
                        )
                        OutlinedTextField(
                            value = cfg.freeMaxOffline.toString(),
                            onValueChange = { v -> cfg = cfg.copy(freeMaxOffline = v.filter { it.isDigit() }.toIntOrNull() ?: 0) },
                            label = { Text("Offline") },
                            singleLine = true,
                            modifier = Modifier.weight(1f),
                        )
                    }
                    Spacer(Modifier.height(8.dp))
                    Text("Limites do plano grátis (v0.15)", fontSize = 12.sp, color = AdminColors.muted)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = cfg.freeMaxLiveFollow.toString(),
                            onValueChange = { v -> cfg = cfg.copy(freeMaxLiveFollow = v.filter { it.isDigit() }.toIntOrNull() ?: 0) },
                            label = { Text("Ao vivo") },
                            singleLine = true,
                            modifier = Modifier.weight(1f),
                        )
                        OutlinedTextField(
                            value = cfg.freeMaxPools.toString(),
                            onValueChange = { v -> cfg = cfg.copy(freeMaxPools = v.filter { it.isDigit() }.toIntOrNull() ?: 0) },
                            label = { Text("Bolões") },
                            singleLine = true,
                            modifier = Modifier.weight(1f),
                        )
                        OutlinedTextField(
                            value = cfg.freeAudioParagraphs.toString(),
                            onValueChange = { v -> cfg = cfg.copy(freeAudioParagraphs = v.filter { it.isDigit() }.toIntOrNull() ?: 0) },
                            label = { Text("Áudio") },
                            singleLine = true,
                            modifier = Modifier.weight(1f),
                        )
                    }
                    Spacer(Modifier.height(10.dp))
                    Text("Finanças, Carteira e Copiloto (v0.50)", fontSize = 12.sp, color = AdminColors.muted, fontWeight = FontWeight.SemiBold)
                    Spacer(Modifier.height(6.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = cfg.freeMaxExchanges.toString(),
                            onValueChange = { v -> cfg = cfg.copy(freeMaxExchanges = v.filter { it.isDigit() }.toIntOrNull() ?: 2) },
                            label = { Text("Bolsas grátis") },
                            singleLine = true,
                            modifier = Modifier.weight(1f),
                        )
                        OutlinedTextField(
                            value = cfg.freeMaxWalletAssets.toString(),
                            onValueChange = { v -> cfg = cfg.copy(freeMaxWalletAssets = v.filter { it.isDigit() }.toIntOrNull() ?: 2) },
                            label = { Text("Carteira grátis") },
                            singleLine = true,
                            modifier = Modifier.weight(1f),
                        )
                    }
                    Spacer(Modifier.height(8.dp))
                    Text("Cota diária do Copiloto Harpia (perguntas/dia)", fontSize = 12.sp, color = AdminColors.muted)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = cfg.freeCopilotDaily.toString(),
                            onValueChange = { v -> cfg = cfg.copy(freeCopilotDaily = v.filter { it.isDigit() }.toIntOrNull() ?: 0) },
                            label = { Text("Grátis") },
                            singleLine = true,
                            modifier = Modifier.weight(1f),
                        )
                        OutlinedTextField(
                            value = cfg.proCopilotDaily.toString(),
                            onValueChange = { v -> cfg = cfg.copy(proCopilotDaily = v.filter { it.isDigit() }.toIntOrNull() ?: 0) },
                            label = { Text("Pro ★") },
                            singleLine = true,
                            modifier = Modifier.weight(1f),
                        )
                        OutlinedTextField(
                            value = cfg.vipCopilotDaily.toString(),
                            onValueChange = { v -> cfg = cfg.copy(vipCopilotDaily = v.filter { it.isDigit() }.toIntOrNull() ?: 1) },
                            label = { Text("VIP ★") },
                            singleLine = true,
                            modifier = Modifier.weight(1f),
                        )
                    }
                    Spacer(Modifier.height(10.dp))
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text("Comparador Dólar × USDT só Pro/VIP", Modifier.weight(1f), fontSize = 13.sp)
                        Switch(checked = cfg.proUsdtComparator, onCheckedChange = { cfg = cfg.copy(proUsdtComparator = it) })
                    }
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text("Temas de Widgets só Pro/VIP", Modifier.weight(1f), fontSize = 13.sp)
                        Switch(checked = cfg.proWidgetThemes, onCheckedChange = { cfg = cfg.copy(proWidgetThemes = it) })
                    }
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text("Voz Natural Premium ativa no VIP ★", Modifier.weight(1f), fontSize = 13.sp)
                        Switch(checked = cfg.vipNaturalVoice, onCheckedChange = { cfg = cfg.copy(vipNaturalVoice = it) })
                    }
                }
            }
            item {
                Panel(borderColor = AdminColors.gold.copy(alpha = 0.55f)) {
                    Text("Plano VIP ★ (Inclui 100% do Pro) & Benefícios Extras", style = MaterialTheme.typography.titleMedium, color = AdminColors.gold)
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = cfg.vipMonthlyPriceLabel,
                            onValueChange = { cfg = cfg.copy(vipMonthlyPriceLabel = it) },
                            label = { Text("VIP Mensal") },
                            singleLine = true,
                            modifier = Modifier.weight(1f),
                        )
                        OutlinedTextField(
                            value = cfg.vipAnnualPriceLabel,
                            onValueChange = { cfg = cfg.copy(vipAnnualPriceLabel = it) },
                            label = { Text("VIP Anual") },
                            singleLine = true,
                            modifier = Modifier.weight(1f),
                        )
                        OutlinedTextField(
                            value = cfg.vipAnnualMonthlyEquiv,
                            onValueChange = { cfg = cfg.copy(vipAnnualMonthlyEquiv = it) },
                            label = { Text("VIP /mês") },
                            singleLine = true,
                            modifier = Modifier.weight(1f),
                        )
                    }
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = cfg.vipMonthlyProductId,
                            onValueChange = { cfg = cfg.copy(vipMonthlyProductId = it) },
                            label = { Text("SKU VIP Mensal") },
                            singleLine = true,
                            modifier = Modifier.weight(1f),
                        )
                        OutlinedTextField(
                            value = cfg.vipAnnualProductId,
                            onValueChange = { cfg = cfg.copy(vipAnnualProductId = it) },
                            label = { Text("SKU VIP Anual") },
                            singleLine = true,
                            modifier = Modifier.weight(1f),
                        )
                    }
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(
                        value = cfg.proExtraBenefits,
                        onValueChange = { cfg = cfg.copy(proExtraBenefits = it) },
                        label = { Text("Benefícios extras do Pro (1 por linha)") },
                        placeholder = { Text("Ex.: Relatórios semanais de mercado") },
                        minLines = 2,
                        maxLines = 4,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(
                        value = cfg.vipExtraBenefits,
                        onValueChange = { cfg = cfg.copy(vipExtraBenefits = it) },
                        label = { Text("Benefícios extras do VIP (1 por linha)") },
                        placeholder = { Text("Ex.: Voz natural no resumo diário") },
                        minLines = 2,
                        maxLines = 4,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Spacer(Modifier.height(14.dp))
                    Button(
                        onClick = {
                            scope.launch {
                                runCatching { AdminApi.saveProConfig(cfg); snack("Tabela de planos e limites salva no Worker!") }
                                    .onFailure { snack("Erro: ${it.message}") }
                            }
                        },
                        modifier = Modifier.fillMaxWidth().height(50.dp),
                    ) { Text("Salvar Tabela de Planos no Worker", fontWeight = FontWeight.Bold) }
                }
            }
        }
    }
}


// ---------------------------------------------------------------- v0.17 — convite VIP por link

/** 01/01/2100 menos um dia: tudo acima disso é "sem vencimento". */
fun isUnlimited(expiresAt: Long): Boolean = expiresAt >= 4102444800000L - 86_400_000L

/**
 * Envia (WhatsApp, Telegram…) um link do Worker que baixa o APK e ativa o acesso sozinho:
 * a página copia o código e o botão "Já instalei — ativar" abre o app com o código.
 */
fun shareInvite(context: android.content.Context, code: String, plan: String, expiresAt: Long) {
    val link = AdminPrefs.workerUrl.trimEnd('/') + "/convite/" + code
    val tipo = if (plan.equals("vip", ignoreCase = true)) "VIP" else "Pro"
    val prazo = if (isUnlimited(expiresAt)) "sem data para acabar" else "até " + SimpleDateFormat("dd/MM/yyyy", Locale("pt", "BR")).format(Date(expiresAt))
    val text = "Te liberei o Harpia Notícias $tipo ⭐ ($prazo).\n\n" +
        "1) Abra este link: $link\n" +
        "2) Toque em Baixar e instale o app.\n" +
        "3) Volte no link e toque em \"Já instalei — ativar\".\n\n" +
        "Seu código, se precisar: $code"
    val send = android.content.Intent(android.content.Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(android.content.Intent.EXTRA_TEXT, text)
    }
    runCatching {
        context.startActivity(android.content.Intent.createChooser(send, "Enviar convite").addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK))
    }
}
