package com.harpia.noticias.ui

import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.material3.Slider
import androidx.compose.material3.Button
import androidx.compose.material.icons.filled.RotateRight
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.Image
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.ui.layout.ContentScale
import coil.compose.AsyncImage
import coil.request.ImageRequest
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.outlined.EmojiEvents
import androidx.compose.material.icons.outlined.HelpOutline
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.Translate
import androidx.compose.material.icons.outlined.Widgets
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.harpia.noticias.BuildConfig
import com.harpia.noticias.data.Api
import com.harpia.noticias.data.Article
import com.harpia.noticias.data.Store
import com.harpia.noticias.data.UpdateDialog
import com.harpia.noticias.data.UpdateInfo
import com.harpia.noticias.widget.HarpiaWidgetProvider
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/*
 * v0.39 — Tela de Perfil organizada em Hub Glassmorphism + 5 sub-telas limpas,
 * preservando 100% das funções (nome, plano, atalhos, aparência, notificações, ligas/interesses,
 * widget, privacidade, excluir dados, redefinir app e verificar atualização).
 */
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
    onOpenTutorial: () -> Unit = {},
    onOpenWidgets: () -> Unit = {},
    onResetApp: () -> Unit = {},
) {
    val g = glassPalette()
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()

    var activeSection by remember { mutableStateOf<String?>(null) } // null=hub | appearance | notifications | interests | privacy
    var widgetMsg by remember { mutableStateOf("") }
    var updateInfo by remember { mutableStateOf<UpdateInfo?>(null) }
    var updateMsg by remember { mutableStateOf("") }
    var privacyMsg by remember { mutableStateOf("") }
    var showDeleteConfirm by remember { mutableStateOf(false) }
    var showResetConfirm by remember { mutableStateOf(false) }
    var showNameDialog by remember { mutableStateOf(false) }
    var showPhotoOptions by remember { mutableStateOf(false) }
    var editingBitmap by remember { mutableStateOf<android.graphics.Bitmap?>(null) }
    val photoPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) {
            scope.launch(kotlinx.coroutines.Dispatchers.IO) {
                val bmp = Store.loadOrientedProfileBitmap(context, uri, 1024)
                if (bmp != null) {
                    kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main) {
                        editingBitmap = bmp
                    }
                }
            }
        }
    }
    val openPhotoPicker = {
        photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
    }

    val notifOn = Store.notificationsOn.value
    val isPro = Store.isPro.value
    val themeMode = Store.themeMode.value
    val fontScale = Store.fontScale.value
    val hideRead = Store.hideRead.value
    val activeAlertsCount = Store.priceAlerts.count { it.enabled }
    val favTeamsCount = Store.favoriteTeams.value.size

    BackHandler(enabled = activeSection != null) {
        activeSection = null
    }

    editingBitmap?.let { rawBmp ->
        AvatarEditorDialog(
            bitmap = rawBmp,
            onDismiss = { editingBitmap = null },
            onSave = { rot, zoom, ox, oy, cropSq ->
                scope.launch(kotlinx.coroutines.Dispatchers.IO) {
                    Store.saveEditedProfilePhoto(context, rawBmp, rot, zoom, ox, oy, cropSq)
                    kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main) {
                        editingBitmap = null
                    }
                }
            },
        )
    }

    if (showNameDialog) {
        var nameDraft by remember { mutableStateOf(Store.userName.value) }
        AlertDialog(
            onDismissRequest = { showNameDialog = false },
            title = { Text(tl("Como podemos te chamar?")) },
            text = {
                OutlinedTextField(
                    value = nameDraft,
                    onValueChange = { nameDraft = it.take(40) },
                    singleLine = true,
                    placeholder = { Text(tl("Seu nome")) },
                    modifier = Modifier.fillMaxWidth(),
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    Store.setUserName(nameDraft)
                    showNameDialog = false
                    scope.launch { runCatching { Api.pingDevice() } }
                }) { Text(tl("Salvar")) }
            },
            dismissButton = {
                TextButton(onClick = { showNameDialog = false }) { Text(tl("Cancelar")) }
            },
        )
    }

    if (showDeleteConfirm) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            title = { Text(tl("Excluir dados da conta")) },
            text = {
                Text(
                    tl("Isso remove sua assinatura salva no aparelho, matérias salvas, alertas e preferências locais") +
                        if (isPro) " e apaga seu e-mail do servidor." else ".",
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    scope.launch {
                        if (isPro) runCatching { Api.deleteProAccount(Store.proToken()) }
                        Store.clearProSession()
                        Store.clearContinueReading()
                        Store.clearAllSaved()
                        Store.clearFavoriteTeams()
                        Store.clearProfilePhoto(context)
                        showDeleteConfirm = false
                        privacyMsg = "Dados da conta removidos."
                    }
                }) { Text(tl("Excluir"), color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirm = false }) { Text(tl("Cancelar")) }
            },
        )
    }

    if (showPhotoOptions) {
        AlertDialog(
            onDismissRequest = { showPhotoOptions = false },
            title = { Text(tl("Foto de perfil")) },
            text = {
                Text(tl("Sua foto fica salva apenas na memória deste celular e nunca é enviada para o servidor."))
            },
            confirmButton = {
                TextButton(onClick = {
                    showPhotoOptions = false
                    openPhotoPicker()
                }) { Text(tl("Trocar foto")) }
            },
            dismissButton = {
                TextButton(onClick = {
                    showPhotoOptions = false
                    Store.clearProfilePhoto(context)
                }) { Text(tl("Remover foto"), color = MaterialTheme.colorScheme.error) }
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

    updateInfo?.let { UpdateDialog(info = it, onDismiss = { updateInfo = null }) }

    GlassBackground {
        LazyColumn(
            Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 36.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            // Cabeçalho unificado (Hub ou Sub-tela)
            item {
                val title = when (activeSection) {
                    "appearance" -> tl("Aparência e leitura")
                    "notifications" -> tl("Notificações e sons")
                    "interests" -> tl("Campeonatos e interesses")
                    "privacy" -> tl("Privacidade e sistema")
                    else -> tr("profile")
                }
                Row(
                    Modifier.fillMaxWidth().padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IconButton(onClick = { if (activeSection != null) activeSection = null else onBack() }) {
                        Icon(Icons.Filled.ArrowBack, "Voltar", tint = g.textPrimary)
                    }
                    Text(
                        title,
                        color = g.textPrimary,
                        fontSize = 24.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            when (activeSection) {
                null -> {
                    // 1. Cartão Hero do Usuário + Plano
                    item {
                        GlassCard(
                            onClick = onPro,
                            active = isPro,
                            shape = RoundedCornerShape(24.dp),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                                val avatarPath = Store.profilePhotoPath.value
                                val avatarTick = Store.profilePhotoTick.value
                                Box(
                                    Modifier
                                        .size(58.dp)
                                        .clickable {
                                            if (avatarPath.isNotBlank()) showPhotoOptions = true else openPhotoPicker()
                                        },
                                ) {
                                    Box(
                                        Modifier
                                            .size(54.dp)
                                            .clip(CircleShape)
                                            .background(Brush.radialGradient(listOf(g.accent.copy(alpha = 0.45f), g.accentSoft))),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        if (avatarPath.isNotBlank()) {
                                            val req = remember(avatarPath, avatarTick) {
                                                ImageRequest.Builder(context)
                                                    .data(java.io.File(avatarPath))
                                                    .memoryCacheKey("profile_avatar_$avatarTick")
                                                    .diskCacheKey("profile_avatar_$avatarTick")
                                                    .build()
                                            }
                                            AsyncImage(
                                                model = req,
                                                contentDescription = tl("Foto de perfil"),
                                                contentScale = ContentScale.Crop,
                                                modifier = Modifier.fillMaxSize().clip(CircleShape),
                                            )
                                        } else {
                                            Icon(Icons.Outlined.Person, null, tint = g.textPrimary, modifier = Modifier.size(30.dp))
                                        }
                                    }
                                    Surface(
                                        shape = CircleShape,
                                        color = g.surfaceActive,
                                        border = BorderStroke(1.dp, g.borderActive),
                                        modifier = Modifier.align(Alignment.BottomEnd).size(22.dp),
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Icon(Icons.Filled.CameraAlt, tl("Alterar foto"), tint = g.accent, modifier = Modifier.size(12.dp))
                                        }
                                    }
                                }
                                Spacer(Modifier.width(12.dp))
                                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Text(
                                            Store.userName.value.ifBlank { tl("Leitor Harpia") },
                                            color = g.textPrimary,
                                            fontSize = 18.sp,
                                            fontWeight = FontWeight.Bold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f, fill = false),
                                        )
                                        Spacer(Modifier.width(4.dp))
                                        IconButton(onClick = { showNameDialog = true }, modifier = Modifier.size(28.dp)) {
                                            Icon(Icons.Filled.Edit, tl("Editar nome"), tint = g.textMuted, modifier = Modifier.size(16.dp))
                                        }
                                    }
                                    Surface(
                                        shape = RoundedCornerShape(50),
                                        color = g.surfaceActive,
                                        border = BorderStroke(1.dp, g.borderActive),
                                    ) {
                                        Text(
                                            "Plano ${Store.planBadgeLabel()}",
                                            color = g.accent,
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.Bold,
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp),
                                        )
                                    }
                                    val sub = if (isPro) {
                                        val expStr = if (Store.proExpiresAt.value > 0L) SimpleDateFormat("dd/MM/yyyy", Locale("pt", "BR")).format(Date(Store.proExpiresAt.value)) else "—"
                                        if (Store.proExpiresAt.value >= 4102444800000L - 86_400_000L) "Sem vencimento ∞" else "Válido até $expStr"
                                    } else {
                                        tl("Ative com convite ou conheça o Pro")
                                    }
                                    Text(sub, color = g.textMuted, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                                Spacer(Modifier.width(8.dp))
                                Surface(
                                    onClick = onPro,
                                    shape = RoundedCornerShape(12.dp),
                                    color = g.surfaceElevated,
                                    border = BorderStroke(1.dp, g.border),
                                ) {
                                    Text(
                                        if (isPro) tl("Gerenciar") else tl("Ativar"),
                                        color = g.textPrimary,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                    )
                                }
                            }
                        }
                    }

                    // 2. 3 Blocos rápidos (Salvas · Alertas · Times)
                    item {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            GlassStatTile(Icons.Filled.Bookmark, "${Store.saved.size}", tl("Salvas"), Modifier.weight(1f)) { onOpenSaved() }
                            GlassStatTile(Icons.Filled.Notifications, "$activeAlertsCount", tl("Alertas"), Modifier.weight(1f)) { onJumpTab(3) }
                            GlassStatTile(Icons.Filled.Groups, "$favTeamsCount", tl("Times"), Modifier.weight(1f)) { onJumpTab(2) }
                        }
                    }

                    // 3. 5 Seções organizadas
                    item {
                        ProfileMenuRow(
                            icon = Icons.Outlined.HelpOutline,
                            title = tl("Como usar o app (Tutorial)"),
                            subtitle = tl("Guia interativo passo a passo com áudio"),
                            onClick = onOpenTutorial,
                        )
                    }
                    item {
                        ProfileMenuRow(
                            icon = Icons.Outlined.Translate,
                            title = tl("Aparência e leitura"),
                            subtitle = tl("Idioma, tema, fonte e notícias lidas"),
                            onClick = { activeSection = "appearance" },
                        )
                    }
                    item {
                        ProfileMenuRow(
                            icon = Icons.Outlined.Notifications,
                            title = tl("Notificações e sons"),
                            subtitle = tl("Alertas da redação, som de gol e e-mail"),
                            onClick = { activeSection = "notifications" },
                        )
                    }
                    item {
                        ProfileMenuRow(
                            icon = Icons.Outlined.EmojiEvents,
                            title = tl("Campeonatos e interesses"),
                            subtitle = tl("Ligas de futebol e assuntos do feed"),
                            onClick = { activeSection = "interests" },
                        )
                    }
                    item {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            ProfileMenuRow(
                                icon = Icons.Outlined.Widgets,
                                title = tl("Galeria de Widgets (8 modelos)"),
                                subtitle = tl("Clima, Finanças, Conversor, Meu Time, Áudio e VIP ★"),
                                onClick = {
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                    onOpenWidgets()
                                },
                            )
                            if (widgetMsg.isNotBlank()) {
                                Text(widgetMsg, color = g.accent, fontSize = 12.sp, modifier = Modifier.padding(horizontal = 8.dp))
                            }
                        }
                    }
                    item {
                        ProfileMenuRow(
                            icon = Icons.Outlined.Lock,
                            title = tl("Privacidade e sistema"),
                            subtitle = tl("Dados da conta, redefinir app e versão"),
                            onClick = { activeSection = "privacy" },
                        )
                    }

                    // 4. Rodapé de versão + Verificar atualização
                    item {
                        Spacer(Modifier.height(4.dp))
                        GlassCard(shape = RoundedCornerShape(50), modifier = Modifier.fillMaxWidth()) {
                            Row(
                                Modifier.padding(start = 16.dp, end = 8.dp, top = 8.dp, bottom = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    "Harpia Notícias v${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})",
                                    color = g.textMuted,
                                    fontSize = 12.sp,
                                    modifier = Modifier.weight(1f),
                                )
                                if (BuildConfig.ENABLE_SELF_UPDATE) {
                                    Surface(
                                        onClick = {
                                            if (updateMsg == "Verificando...") return@Surface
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
                                        shape = RoundedCornerShape(50),
                                        color = g.surfaceActive,
                                        border = BorderStroke(1.dp, g.borderActive),
                                    ) {
                                        Text(
                                            if (updateMsg == "Verificando...") tl("Verificando...") else tl("Verificar atualização"),
                                            color = g.accent,
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                                        )
                                    }
                                }
                            }
                        }
                        if (updateMsg.isNotBlank() && updateMsg != "Verificando...") {
                            Spacer(Modifier.height(6.dp))
                            Text(updateMsg, color = g.accent, fontSize = 12.sp, modifier = Modifier.padding(horizontal = 8.dp))
                        }
                    }
                }

                "appearance" -> {
                    item {
                        GlassCard(shape = RoundedCornerShape(22.dp), modifier = Modifier.fillMaxWidth()) {
                            Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                                val curLang = Store.appLang.value
                                Text(tr("language"), color = g.textPrimary, fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
                                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    listOf("auto" to tl("Idioma do celular"), "pt" to "Português", "en" to "English", "es" to "Español", "ja" to "日本語").forEach { (code, lbl) ->
                                        FilterChip(
                                            selected = curLang == code,
                                            onClick = {
                                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                                Store.setAppLang(code)
                                                onServerChanged()
                                            },
                                            label = { Text(lbl, fontSize = 12.sp) },
                                            shape = RoundedCornerShape(50),
                                        )
                                    }
                                }
                                Text(tr("theme"), color = g.textPrimary, fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
                                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    listOf("system" to "Sistema", "light" to "Claro", "dark" to "Escuro").forEach { (key, label) ->
                                        FilterChip(
                                            selected = themeMode == key,
                                            onClick = { Store.setThemeMode(key) },
                                            label = { Text(tl(label), fontSize = 12.sp) },
                                            shape = RoundedCornerShape(50),
                                        )
                                    }
                                }
                                Text(tr("font_size"), color = g.textPrimary, fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
                                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    listOf(-1 to "A-", 0 to "Padrão", 1 to "A+").forEach { (sc, label) ->
                                        FilterChip(
                                            selected = fontScale == sc,
                                            onClick = { Store.setFontScale(sc) },
                                            label = { Text(tl(label), fontSize = 12.sp) },
                                            shape = RoundedCornerShape(50),
                                        )
                                    }
                                }
                            }
                        }
                    }
                    item {
                        GlassCard(shape = RoundedCornerShape(20.dp), modifier = Modifier.fillMaxWidth()) {
                            Row(Modifier.padding(horizontal = 18.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                                Text(tl("Ocultar notícias já lidas"), color = g.textPrimary, fontSize = 15.sp, modifier = Modifier.weight(1f))
                                Switch(checked = hideRead, onCheckedChange = { Store.setHideRead(it) })
                            }
                        }
                    }
                }

                "notifications" -> {
                    item {
                        GlassCard(shape = RoundedCornerShape(20.dp), modifier = Modifier.fillMaxWidth()) {
                            Row(Modifier.padding(18.dp), verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f)) {
                                    Text(tl("Alertas da redação"), color = g.textPrimary, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                                    Text(tl("Receba as notícias mais importantes"), color = g.textMuted, fontSize = 12.sp)
                                }
                                Switch(
                                    checked = notifOn,
                                    onCheckedChange = {
                                        Store.setNotificationsOn(it)
                                        if (it) onEnableNotifications()
                                    },
                                )
                            }
                        }
                    }
                    item {
                        val goalSound = Store.goalSoundMode.value
                        GlassCard(shape = RoundedCornerShape(20.dp), modifier = Modifier.fillMaxWidth()) {
                            Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text(tl("Som de gol (notificações e secador)"), color = g.textPrimary, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                                Text(
                                    tl("Toca mesmo com a tela bloqueada quando sai gol ou a secada dá certo"),
                                    color = g.textMuted,
                                    fontSize = 12.sp,
                                )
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
                            }
                        }
                    }
                    item {
                        val evOn = Store.eveningSummaryOn.value
                        val evHour = Store.eveningSummaryHour.value
                        val myTags = remember(Store.userInterestsOrder.value, Store.favoriteTeams.value) {
                            (Store.userInterestsOrder.value.take(3) + Store.favoriteTeams.value.take(1)).distinct()
                        }
                        GlassCard(shape = RoundedCornerShape(20.dp), modifier = Modifier.fillMaxWidth()) {
                            Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Column(Modifier.weight(1f)) {
                                        Text(tl("Resumo de fim do dia"), color = g.textPrimary, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                                        Text(tl("Notificação automática com base nos seus interesses e time"), color = g.textMuted, fontSize = 12.sp)
                                    }
                                    Switch(
                                        checked = evOn,
                                        onCheckedChange = {
                                            Store.setEveningSummaryOn(it)
                                            if (it) onEnableNotifications()
                                        },
                                    )
                                }
                                if (evOn) {
                                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        listOf(18, 19, 20, 21).forEach { hr ->
                                            val sel = evHour == hr
                                            FilterChip(
                                                selected = sel,
                                                onClick = { Store.setEveningSummaryHour(hr) },
                                                label = { Text("${hr}h") },
                                                leadingIcon = checkIcon(sel),
                                                shape = RoundedCornerShape(50),
                                            )
                                        }
                                    }
                                    if (myTags.isNotEmpty()) {
                                        Text(
                                            "Seus temas: ${myTags.joinToString(" · ")}",
                                            color = g.accent,
                                            fontSize = 11.sp,
                                        )
                                    }
                                }
                            }
                        }
                    }
                    item {
                        val isVip = Store.isVip()
                        val copVisible = Store.copilotVisible.value
                        val copVoice = Store.copilotVoiceAlerts.value
                        val copWindow = Store.copilotWindowDays.value
                        GlassCard(shape = RoundedCornerShape(20.dp), modifier = Modifier.fillMaxWidth()) {
                            Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Icon(Icons.Filled.AutoAwesome, null, tint = g.accent, modifier = Modifier.size(18.dp))
                                    Text(tl("Harpia Copiloto Proativo"), color = g.textPrimary, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                                    Surface(shape = RoundedCornerShape(50), color = g.surfaceActive, border = BorderStroke(1.dp, g.borderActive)) {
                                        Text("VIP ★", color = g.accent, fontSize = 10.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp))
                                    }
                                }
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Column(Modifier.weight(1f)) {
                                        Text(tl("Botão flutuante na tela"), color = g.textPrimary, fontSize = 14.sp)
                                        Text(tl("Mostra o atalho discreto no canto inferior direito"), color = g.textMuted, fontSize = 12.sp)
                                    }
                                    Switch(checked = copVisible, onCheckedChange = { Store.setCopilotVisible(it) })
                                }
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Column(Modifier.weight(1f)) {
                                        Text(tl("Falar aviso ao abrir notificação"), color = g.textPrimary, fontSize = 14.sp)
                                        Text(tl("Lê em voz alta a saudação quando sua meta é atingida"), color = g.textMuted, fontSize = 12.sp)
                                    }
                                    Switch(
                                        checked = copVoice && isVip,
                                        onCheckedChange = { on ->
                                            if (!isVip) onPro() else Store.setCopilotVoiceAlerts(on)
                                        },
                                    )
                                }
                                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Text(tl("Janela de mínima/máxima das moedas"), color = g.textMuted, fontSize = 12.sp)
                                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        listOf(7, 15, 30, 90).forEach { days ->
                                            val sel = copWindow == days
                                            FilterChip(
                                                selected = sel,
                                                onClick = {
                                                    if (!isVip) onPro() else Store.setCopilotWindowDays(days)
                                                },
                                                label = { Text("${days}d") },
                                                leadingIcon = checkIcon(sel),
                                                shape = RoundedCornerShape(50),
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                    item {
                        GlassCard(shape = RoundedCornerShape(20.dp), modifier = Modifier.fillMaxWidth()) {
                            Row(Modifier.padding(18.dp), verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f)) {
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        Text(tl("Resumo diário por e-mail"), color = g.textPrimary, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                                        Surface(shape = RoundedCornerShape(50), color = g.surfaceActive, border = BorderStroke(1.dp, g.borderActive)) {
                                            Text("Pro", color = g.accent, fontSize = 10.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp))
                                        }
                                    }
                                    Text(
                                        if (isPro) "Enviado para ${Store.proEmail.value}" else "Disponível para assinantes Pro/VIP",
                                        color = g.textMuted,
                                        fontSize = 12.sp,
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

                "interests" -> {
                    item {
                        val selLeagues = Store.selectedLeagues.value
                        GlassCard(shape = RoundedCornerShape(20.dp), modifier = Modifier.fillMaxWidth()) {
                            Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text(tr("championships"), color = g.textPrimary, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                                Text(tl("Escolha quais ligas aparecem nos cards de jogos"), color = g.textMuted, fontSize = 12.sp)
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
                    item {
                        GlassCard(shape = RoundedCornerShape(20.dp), modifier = Modifier.fillMaxWidth()) {
                            Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Text(tl("Seus assuntos do feed"), color = g.textPrimary, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                                Text(tl("Toque na ★ para fixar 1 categoria favorita na barra inferior."), color = g.textMuted, fontSize = 12.sp)
                                InterestsSelectorList(showInfoCard = true)
                            }
                        }
                    }
                }

                "privacy" -> {
                    item {
                        GlassCard(
                            onClick = { openLink(context, "${Store.workerUrl()}/privacy") },
                            shape = RoundedCornerShape(18.dp),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Row(Modifier.padding(horizontal = 18.dp, vertical = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                                Text(tl("Política de privacidade"), color = g.textPrimary, fontSize = 15.sp, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f))
                                Icon(Icons.Filled.ChevronRight, null, tint = g.textMuted)
                            }
                        }
                    }
                    item {
                        GlassCard(
                            onClick = { showDeleteConfirm = true },
                            shape = RoundedCornerShape(18.dp),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Row(Modifier.padding(horizontal = 18.dp, vertical = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                                Text(tl("Excluir dados da conta"), color = g.textPrimary, fontSize = 15.sp, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f))
                                Icon(Icons.Filled.ChevronRight, null, tint = g.textMuted)
                            }
                        }
                    }
                    item {
                        Spacer(Modifier.height(10.dp))
                        Surface(
                            onClick = { showResetConfirm = true },
                            shape = RoundedCornerShape(18.dp),
                            color = g.dangerSurface,
                            border = BorderStroke(1.dp, g.dangerBorder),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Row(Modifier.padding(horizontal = 18.dp, vertical = 15.dp), verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f)) {
                                    Text(tl("Redefinir app (voltar ao zero)"), color = g.dangerText, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                                    Text(
                                        tl("Apaga preferências, sessões e reabre a tela inicial"),
                                        color = g.textMuted,
                                        fontSize = 12.sp,
                                    )
                                }
                                Icon(Icons.Filled.ChevronRight, null, tint = g.dangerText)
                            }
                        }
                        if (privacyMsg.isNotBlank()) {
                            Spacer(Modifier.height(8.dp))
                            Text(privacyMsg, color = g.accent, fontSize = 12.sp, modifier = Modifier.padding(horizontal = 8.dp))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun GlassStatTile(icon: ImageVector, count: String, label: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val g = glassPalette()
    GlassCard(onClick = onClick, shape = RoundedCornerShape(18.dp), modifier = modifier) {
        Column(Modifier.padding(horizontal = 12.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                Text(count, color = g.textPrimary, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                Icon(icon, null, Modifier.size(18.dp), tint = g.textSecondary)
            }
            Text(label, color = g.textMuted, fontSize = 12.sp, maxLines = 1)
        }
    }
}

@Composable
private fun ProfileMenuRow(icon: ImageVector, title: String, subtitle: String, onClick: () -> Unit) {
    val g = glassPalette()
    GlassCard(onClick = onClick, shape = RoundedCornerShape(20.dp), modifier = Modifier.fillMaxWidth()) {
        Row(Modifier.padding(horizontal = 14.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(g.surfaceElevated),
                contentAlignment = Alignment.Center,
            ) {
                Icon(icon, null, tint = g.accent, modifier = Modifier.size(20.dp))
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(title, color = g.textPrimary, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(subtitle, color = g.textMuted, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Icon(Icons.Filled.ChevronRight, null, tint = g.textMuted)
        }
    }
}

private fun checkIcon(selected: Boolean): (@Composable () -> Unit)? =
    if (selected) {
        { Icon(Icons.Filled.Check, null) }
    } else {
        null
    }


@Composable
private fun AvatarEditorDialog(
    bitmap: android.graphics.Bitmap,
    onDismiss: () -> Unit,
    onSave: (rotationDeg: Int, zoom: Float, offsetXNorm: Float, offsetYNorm: Float, cropToSquare: Boolean) -> Unit,
) {
    var rotation by remember(bitmap) { mutableStateOf(0) }
    var zoom by remember(bitmap) { mutableStateOf(1f) }
    var offsetX by remember(bitmap) { mutableStateOf(0f) } // -1f..1f
    var offsetY by remember(bitmap) { mutableStateOf(0f) } // -1f..1f
    val imgBmp = remember(bitmap) { bitmap.asImageBitmap() }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(
            shape = RoundedCornerShape(26.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f)),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp),
        ) {
            Column(
                Modifier.padding(20.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text("Ajustar foto de perfil", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
                Text(
                    "Arraste para enquadrar, dê zoom ou gire se precisar",
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )

                Box(
                    Modifier
                        .size(220.dp)
                        .clip(CircleShape)
                        .background(Color(0xFF0E1117))
                        .pointerInput(zoom) {
                            detectDragGestures { change, dragAmount ->
                                change.consume()
                                val sens = 0.0045f
                                offsetX = (offsetX + dragAmount.x * sens).coerceIn(-1f, 1f)
                                offsetY = (offsetY + dragAmount.y * sens).coerceIn(-1f, 1f)
                            }
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    Image(
                        bitmap = imgBmp,
                        contentDescription = "Prévia da foto",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer {
                                rotationZ = rotation.toFloat()
                                scaleX = zoom
                                scaleY = zoom
                                translationX = offsetX * 140f * (zoom - 0.65f).coerceAtLeast(0.35f)
                                translationY = offsetY * 140f * (zoom - 0.65f).coerceAtLeast(0.35f)
                            },
                    )
                    Surface(
                        shape = CircleShape,
                        color = Color.Transparent,
                        border = BorderStroke(2.dp, Color(0xFF38BDF8).copy(alpha = 0.75f)),
                        modifier = Modifier.fillMaxSize(),
                    ) {}
                }

                Column(Modifier.fillMaxWidth()) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Zoom", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text("${String.format(java.util.Locale.US, "%.1f", zoom)}x", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.primary)
                    }
                    Slider(value = zoom, onValueChange = { zoom = it }, valueRange = 1f..3f)
                }

                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Surface(
                        onClick = { rotation = (rotation + 90) % 360 },
                        shape = RoundedCornerShape(50),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                        modifier = Modifier.weight(1f),
                    ) {
                        Row(Modifier.padding(vertical = 9.dp), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Filled.RotateRight, null, Modifier.size(16.dp), tint = MaterialTheme.colorScheme.primary)
                            Spacer(Modifier.width(5.dp))
                            Text("Girar 90°", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                        }
                    }
                    Surface(
                        onClick = { zoom = 1f; offsetX = 0f; offsetY = 0f; rotation = 0 },
                        shape = RoundedCornerShape(50),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                        modifier = Modifier.weight(1f),
                    ) {
                        Box(Modifier.padding(vertical = 9.dp), contentAlignment = Alignment.Center) {
                            Text("Centralizar", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }

                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TextButton(
                        onClick = { onSave(rotation, 1f, 0f, 0f, false) },
                        modifier = Modifier.weight(1f),
                    ) { Text("Usar inteira", fontSize = 12.sp) }
                    Button(
                        onClick = { onSave(rotation, zoom, offsetX, offsetY, true) },
                        shape = RoundedCornerShape(50),
                        modifier = Modifier.weight(1.2f),
                    ) { Text("Salvar foto", fontWeight = FontWeight.Bold) }
                }
            }
        }
    }
}
