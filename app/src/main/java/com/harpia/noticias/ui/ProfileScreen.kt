package com.harpia.noticias.ui

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.os.Build
import androidx.compose.material.icons.outlined.Widgets
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import com.harpia.noticias.BuildConfig
import com.harpia.noticias.widget.HarpiaWidgetProvider
import com.harpia.noticias.data.Api
import com.harpia.noticias.data.Article
import com.harpia.noticias.data.Store
import com.harpia.noticias.data.UpdateDialog
import com.harpia.noticias.data.UpdateInfo
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ProfileScreen(
    onBack: () -> Unit,
    onPro: () -> Unit,
    onOpen: (Article) -> Unit,
    onEnableNotifications: () -> Unit,
    onServerChanged: () -> Unit,
    onJumpTab: (Int) -> Unit = {},
    onOpenSaved: () -> Unit = {},
    onResetApp: () -> Unit = {},
) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    var widgetMsg by remember { mutableStateOf("") }
    val scope = rememberCoroutineScope()
    var updateInfo by remember { mutableStateOf<UpdateInfo?>(null) }
    var updateMsg by remember { mutableStateOf("") }
    var showDeleteConfirm by remember { mutableStateOf(false) }
    var showResetConfirm by remember { mutableStateOf(false) }

    val topics = Store.topics.value
    val notifOn = Store.notificationsOn.value
    val isPro = Store.isPro.value
    val themeMode = Store.themeMode.value
    val fontScale = Store.fontScale.value
    val hideRead = Store.hideRead.value
    val activeAlertsCount = Store.priceAlerts.count { it.enabled }
    val favTeamsCount = Store.favoriteTeams.value.size

    if (showDeleteConfirm) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            title = { Text(tl("Excluir dados da conta")) },
            text = {
                Text(tl("Isso remove sua assinatura salva no aparelho, matérias salvas, alertas e preferências locais") +
                    if (isPro) " e apaga seu e-mail do servidor." else ".")
            },
            confirmButton = {
                TextButton(onClick = {
                    scope.launch {
                        if (isPro) runCatching { Api.deleteProAccount(Store.proToken()) }
                        Store.clearProSession()
                        Store.clearContinueReading()
                        Store.clearAllSaved()
                        Store.clearFavoriteTeams()
                        showDeleteConfirm = false
                        updateMsg = "Dados da conta removidos."
                    }
                }) { Text(tl("Excluir"), color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirm = false }) { Text(tl("Cancelar")) }
            },
        )
    }

    if (showResetConfirm) {
        AlertDialog(
            onDismissRequest = { showResetConfirm = false },
            title = { Text(tl("Redefinir app (voltar ao zero)")) },
            text = {
                Text(tl("Isso apaga todas as preferências locais, sessões, cache e reabre a tela inicial de boas-vindas para configurar tudo de novo."))
            },
            confirmButton = {
                TextButton(onClick = {
                    showResetConfirm = false
                    Store.resetAll(context)
                    onResetApp()
                }) { Text(tl("Redefinir agora"), color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = {
                TextButton(onClick = { showResetConfirm = false }) { Text(tl("Cancelar")) }
            },
        )
    }

    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 36.dp)) {
        item {
            Row(Modifier.fillMaxWidth().padding(start = 8.dp, end = 16.dp, top = 12.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onBack) { Icon(Icons.Filled.ArrowBack, "Voltar") }
                Text(tr("profile"), style = MaterialTheme.typography.headlineMedium)
            }
        }

        // v0.16 — Seu nome (aparece para o administrador e na saudação do áudio)
        item {
            var nameDraft by remember { mutableStateOf(Store.userName.value) }
            Surface(
                shape = RoundedCornerShape(22.dp),
                color = LocalNewsColors.current.card,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp).fillMaxWidth(),
            ) {
                Column(Modifier.padding(16.dp)) {
                    Text(tl("Como podemos te chamar?"), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                    Spacer(Modifier.height(8.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        androidx.compose.material3.OutlinedTextField(
                            value = nameDraft,
                            onValueChange = { nameDraft = it.take(40) },
                            singleLine = true,
                            placeholder = { Text(tl("Seu nome")) },
                            modifier = Modifier.weight(1f),
                        )
                        Spacer(Modifier.width(8.dp))
                        TextButton(
                            enabled = nameDraft.trim() != Store.userName.value,
                            onClick = {
                                Store.setUserName(nameDraft)
                                scope.launch { runCatching { Api.checkUpdate("app") } }
                            },
                        ) { Text(tl("Salvar")) }
                    }
                }
            }
        }

        // 1. Cartão de Plano (Destaque)
        item {
            Surface(
                onClick = onPro,
                shape = RoundedCornerShape(22.dp),
                color = if (isPro) LocalNewsColors.current.highlight else LocalNewsColors.current.card,
                border = if (isPro) BorderStroke(1.2.dp, MaterialTheme.colorScheme.primary) else null,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp).fillMaxWidth(),
            ) {
                Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                    Surface(shape = CircleShape, color = MaterialTheme.colorScheme.primaryContainer, modifier = Modifier.size(48.dp)) {
                        Icon(Icons.Outlined.Person, null, tint = MaterialTheme.colorScheme.onPrimaryContainer, modifier = Modifier.padding(10.dp))
                    }
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Surface(shape = RoundedCornerShape(50), color = MaterialTheme.colorScheme.primary) {
                            Text(
                                "Plano ${Store.planBadgeLabel()}",
                                color = MaterialTheme.colorScheme.onPrimary,
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp),
                            )
                        }
                        Spacer(Modifier.height(4.dp))
                        if (isPro) {
                            val expStr = if (Store.proExpiresAt.value > 0L) SimpleDateFormat("dd/MM/yyyy", Locale("pt", "BR")).format(Date(Store.proExpiresAt.value)) else "—"
                            Text(Store.proEmail.value, style = MaterialTheme.typography.bodyMedium, maxLines = 1)
                            Text(
                                if (Store.proExpiresAt.value >= 4102444800000L - 86_400_000L) "Sem vencimento ∞" else "Válido até $expStr",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        } else {
                            Text(tl("Ative com convite ou conheça o Pro"), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                    OutlinedButton(onClick = onPro, contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp)) {
                        Text(if (isPro) tl("Gerenciar") else tl("Ativar"), fontSize = 12.sp)
                    }
                }
            }
        }

        // 2. 3 Blocos de Estatísticas (Salvos, Alertas, Times)
        item {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                StatTile(Icons.Filled.Bookmark, "${Store.saved.size} " + tl("Salvas"), Modifier.weight(1f)) { onOpenSaved() }
                StatTile(Icons.Filled.Notifications, "$activeAlertsCount Alertas", Modifier.weight(1f)) { onBack(); onJumpTab(3) }
                StatTile(Icons.Filled.Groups, "$favTeamsCount Times", Modifier.weight(1f)) { onBack(); onJumpTab(2) }
            }
        }

        // 3. Aparência e leitura
        item {
            Surface(
                shape = RoundedCornerShape(22.dp),
                color = LocalNewsColors.current.card,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp).fillMaxWidth(),
            ) {
                Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(tr("appearance"), style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    val curLang = Store.appLang.value
                    Text(tr("language"), style = MaterialTheme.typography.bodyMedium)
                    androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("auto" to tl("Idioma do celular"), "pt" to "Português", "en" to "English", "es" to "Español", "ja" to "日本語").forEach { (code, lbl) ->
                            FilterChip(
                                selected = curLang == code,
                                onClick = {
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                    Store.setAppLang(code)
                                    onServerChanged()
                                },
                                label = { Text(lbl, fontSize = 11.sp) },
                                shape = RoundedCornerShape(50),
                            )
                        }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(tr("theme"), style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                        listOf("system" to "Sistema", "light" to "Claro", "dark" to "Escuro").forEach { (key, label) ->
                            FilterChip(
                                selected = themeMode == key,
                                onClick = { Store.setThemeMode(key) },
                                label = { Text(tl(label), fontSize = 12.sp) },
                                shape = RoundedCornerShape(50),
                            )
                        }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(tr("font_size"), style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                        listOf(-1 to "A-", 0 to "Padrão", 1 to "A+").forEach { (sc, label) ->
                            FilterChip(
                                selected = fontScale == sc,
                                onClick = { Store.setFontScale(sc) },
                                label = { Text(tl(label), fontSize = 12.sp) },
                                shape = RoundedCornerShape(50),
                            )
                        }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(tl("Ocultar notícias já lidas"), style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                        Switch(checked = hideRead, onCheckedChange = { Store.setHideRead(it) })
                    }
                }
            }
        }

        // 3a. Definição de Campeonatos
        item {
            val selLeagues = Store.selectedLeagues.value
            Surface(
                shape = RoundedCornerShape(22.dp),
                color = LocalNewsColors.current.card,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp).fillMaxWidth(),
            ) {
                Column(Modifier.padding(18.dp)) {
                    Text(tr("championships"), style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(Modifier.height(4.dp))
                    Text(tl("Escolha quais ligas aparecem nos cards de jogos"), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(Modifier.height(10.dp))
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Store.ALL_LEAGUES.forEach { (slug, label) ->
                            val sel = slug in selLeagues
                            FilterChip(
                                selected = sel,
                                onClick = {
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                    Store.toggleLeague(slug)
                                },
                                label = { Text(tl(label)) },
                                leadingIcon = checkIcon(sel),
                                shape = RoundedCornerShape(50),
                            )
                        }
                    }
                }
            }
        }

        // 3b. Widget na tela inicial
        item {
            Surface(
                onClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                        val mgr = AppWidgetManager.getInstance(context)
                        val provider = ComponentName(context, HarpiaWidgetProvider::class.java)
                        if (mgr.isRequestPinAppWidgetSupported) {
                            mgr.requestPinAppWidget(provider, null, null)
                            widgetMsg = "Confirme para fixar o widget na tela inicial."
                        } else {
                            widgetMsg = "Toque e segure na tela inicial > Widgets > Harpia Notícias."
                        }
                    } else {
                        widgetMsg = "Toque e segure na tela inicial > Widgets > Harpia Notícias."
                    }
                },
                shape = RoundedCornerShape(22.dp),
                color = LocalNewsColors.current.card,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp).fillMaxWidth(),
            ) {
                Column(Modifier.padding(16.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Outlined.Widgets, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(24.dp))
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(tr("widget_home"), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                            Text(tl("Clima, Dólar, IBOV e manchete direto na sua tela"), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Icon(Icons.Filled.ChevronRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    if (widgetMsg.isNotBlank()) {
                        Spacer(Modifier.height(6.dp))
                        Text(widgetMsg, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
                    }
                }
            }
        }

        // 4. Notificações e E-mail
        item {
            Surface(
                shape = RoundedCornerShape(22.dp),
                color = LocalNewsColors.current.card,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp).fillMaxWidth(),
            ) {
                Column(Modifier.padding(18.dp)) {
                    Text(tl("Notificações e E-mail"), style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(Modifier.height(10.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(tl("Alertas da redação"), style = MaterialTheme.typography.titleMedium)
                            Text(tl("Receba as notícias mais importantes"), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Switch(checked = notifOn, onCheckedChange = {
                            Store.setNotificationsOn(it)
                            if (it) onEnableNotifications()
                        })
                    }
                    if (notifOn) {
                        Spacer(Modifier.height(10.dp))
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            dynamicInterestOptions().forEach { opt ->
                                val sel = opt.id in Store.userInterests.value
                                FilterChip(
                                    selected = sel,
                                    onClick = { Store.toggleUserInterest(opt.id) },
                                    label = { Text("${opt.emoji} ${opt.label}") },
                                    leadingIcon = checkIcon(sel),
                                    shape = RoundedCornerShape(50),
                                )
                            }
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    Spacer(Modifier.height(10.dp))
                    val goalSound = Store.goalSoundMode.value
                    Text(tl("Som de gol (notificações e secador)"), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                    Text(
                        tl("Toca mesmo com a tela bloqueada quando sai gol ou a secada dá certo"),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(8.dp))
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf("cheer" to "🏟️ Torcida", "whistle" to "📣 Apito", "default" to "🔔 Padrão").forEach { (key, label) ->
                            val sel = goalSound == key
                            FilterChip(
                                selected = sel,
                                onClick = {
                                    Store.setGoalSoundMode(key)
                                    val rawId = when (key) {
                                        "cheer" -> com.harpia.noticias.R.raw.goal_cheer
                                        "whistle" -> com.harpia.noticias.R.raw.goal_whistle
                                        else -> 0
                                    }
                                    if (rawId != 0) {
                                        runCatching {
                                            android.media.MediaPlayer.create(context, rawId)?.apply {
                                                setOnCompletionListener { release() }
                                                start()
                                            }
                                        }
                                    }
                                },
                                label = { Text(label) },
                                leadingIcon = checkIcon(sel),
                                shape = RoundedCornerShape(50),
                            )
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    Spacer(Modifier.height(10.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(tl("Resumo diário por e-mail (Pro)"), style = MaterialTheme.typography.bodyMedium)
                            Text(
                                if (isPro) "Enviado para ${Store.proEmail.value}" else "Disponível para assinantes Pro/VIP",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Switch(
                            checked = isPro && Store.emailDigestOn.value,
                            onCheckedChange = { on ->
                                if (!isPro) {
                                    onPro()
                                } else {
                                    Store.setEmailDigestOn(on)
                                    scope.launch { runCatching { Api.setEmailDigest(Store.proToken(), on) } }
                                }
                            },
                        )
                    }
                }
            }
        }

        // 5. Salvos (Offline)
        // v0.17 — as salvas agora têm aba própria; aqui fica só o atalho.
        item {
            val pending = Store.saved.count { !Store.isRead(it.link) }
            Surface(
                onClick = onOpenSaved,
                shape = RoundedCornerShape(22.dp),
                color = LocalNewsColors.current.card,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp).fillMaxWidth(),
            ) {
                Row(Modifier.padding(18.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Filled.Bookmark, null, tint = MaterialTheme.colorScheme.primary)
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(tl("Notícias salvas"), style = MaterialTheme.typography.titleMedium)
                        Text(
                            if (Store.saved.isEmpty()) tl("Toque no marcador de uma notícia para guardá-la para leitura offline.")
                            else tf("%d para ler · %d no total", pending, Store.saved.size),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Icon(Icons.Filled.ChevronRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }

        // 6. Sobre e Privacidade
        item {
            Surface(
                shape = RoundedCornerShape(22.dp),
                color = LocalNewsColors.current.card,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp).fillMaxWidth(),
            ) {
                Column(Modifier.padding(18.dp)) {
                    Text(tr("about"), style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(Modifier.height(8.dp))
                    Surface(
                        onClick = { openLink(context, "${Store.workerUrl()}/privacy") },
                        color = LocalNewsColors.current.card,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(Modifier.padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text(tl("Política de privacidade"), style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                            Icon(Icons.Filled.ChevronRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    Surface(
                        onClick = { showDeleteConfirm = true },
                        color = LocalNewsColors.current.card,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(Modifier.padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text(tl("Excluir dados da conta"), style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                            Icon(Icons.Filled.ChevronRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    Surface(
                        onClick = { showResetConfirm = true },
                        color = LocalNewsColors.current.card,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(Modifier.padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(tl("Redefinir app (voltar ao zero)"), style = MaterialTheme.typography.bodyMedium)
                                Text(
                                    tl("Apaga preferências, sessões e reabre a tela inicial"),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            Icon(Icons.Filled.ChevronRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    Spacer(Modifier.height(8.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            "Harpia Notícias v${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.weight(1f),
                        )
                        if (BuildConfig.ENABLE_SELF_UPDATE) {
                            TextButton(
                                enabled = updateMsg != "Verificando...",
                                onClick = {
                                    updateMsg = "Verificando..."
                                    scope.launch {
                                        runCatching { Api.syncEndpointConfig() }
                                        val res = runCatching { Api.checkUpdate("app") }
                                        val upd = res.getOrNull()
                                        val err = res.exceptionOrNull()
                                        updateMsg = when {
                                            err != null -> "Falha ao consultar servidor: ${err.message ?: "sem conexão"}"
                                            upd != null && upd.versionCode > BuildConfig.VERSION_CODE -> {
                                                updateInfo = upd
                                                ""
                                            }
                                            upd != null -> "Você já está na última versão (servidor: v${upd.versionName} · canal ${upd.channel})."
                                            else -> "Nenhuma versão publicada encontrada neste servidor."
                                        }
                                    }
                                },
                            ) { Text(tl("Verificar")) }
                        }
                    }

                    if (updateMsg.isNotBlank()) {
                        Text(updateMsg, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
                    }
                    updateInfo?.let { UpdateDialog(info = it, onDismiss = { updateInfo = null }) }
                }
            }
        }
    }
}

@Composable
private fun StatTile(icon: ImageVector, label: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(18.dp),
        color = LocalNewsColors.current.card,
        modifier = modifier,
    ) {
        Column(Modifier.padding(vertical = 14.dp, horizontal = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(icon, null, Modifier.size(20.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(6.dp))
            Text(label, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Medium, maxLines = 1)
        }
    }
}

private fun checkIcon(selected: Boolean): (@Composable () -> Unit)? =
    if (selected) {
        { Icon(Icons.Filled.Check, null) }
    } else {
        null
    }
