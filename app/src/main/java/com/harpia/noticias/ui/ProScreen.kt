package com.harpia.noticias.ui

import android.os.Build
import android.speech.tts.TextToSpeech
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material.icons.filled.VolumeUp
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
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.harpia.noticias.BuildConfig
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
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val isPro = Store.isPro.value
    val proEmail = Store.proEmail.value
    val proExpires = Store.proExpiresAt.value
    val cfg = Store.proConfig.value

    var posts by remember { mutableStateOf<List<ProPost>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var statusNotice by remember { mutableStateOf("") }
    var showActivateDialog by remember { mutableStateOf(false) }
    var selectedPlan by remember(cfg.highlightAnnual) { mutableStateOf(if (cfg.highlightAnnual) "annual" else "monthly") }
    var speakingPostId by remember { mutableLongStateOf(-1L) }
    var tts by remember { mutableStateOf<TextToSpeech?>(null) }

    DisposableEffect(context) {
        var engine: TextToSpeech? = null
        val mainHandler = android.os.Handler(android.os.Looper.getMainLooper())
        val listener = TextToSpeech.OnInitListener { st ->
            if (st == TextToSpeech.SUCCESS) {
                engine?.language = I18n.ttsLocale()
                applySavedOrBestVoice(engine)
                engine?.setOnUtteranceProgressListener(object : android.speech.tts.UtteranceProgressListener() {
                    override fun onStart(utteranceId: String?) {}
                    override fun onDone(utteranceId: String?) { mainHandler.post { speakingPostId = -1L } }
                    @Deprecated("Deprecated in Java")
                    override fun onError(utteranceId: String?) { mainHandler.post { speakingPostId = -1L } }
                })
            }
        }
        engine = runCatching { TextToSpeech(context.applicationContext, listener, "com.google.android.tts") }
            .getOrElse { TextToSpeech(context.applicationContext, listener) }
        tts = engine
        onDispose {
            engine.stop()
            engine.shutdown()
            tts = null
        }
    }

    fun loadPosts() {
        scope.launch {
            loading = true
            runCatching { Store.proConfig.value = Api.proConfig() }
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
            title = { Text(tl("Ativar convite ou restaurar Pro")) },
            text = {
                Column {
                    Text(
                        tl("Informe o e-mail cadastrado ou o código de convite (HRPA-XXXX-XXXX-XXXX)."),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(12.dp))
                    OutlinedTextField(
                        value = identifier,
                        onValueChange = { identifier = it },
                        label = { Text(tl("E-mail ou código de convite")) },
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
                                    "Acesso transferido com sucesso para este aparelho!"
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
                ) { Text(if (activating) tl("Validando...") else tl("Ativar")) }
            },
            dismissButton = {
                if (!activating) TextButton(onClick = { showActivateDialog = false }) { Text(tl("Cancelar")) }
            },
        )
    }

    Scaffold(
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(containerColor = LocalNewsColors.current.card),
                navigationIcon = {
                    IconButton(onClick = { tts?.stop(); onBack() }) { Icon(Icons.Filled.ArrowBack, "Voltar") }
                },
                title = { Text(tl("Harpia Pro"), fontWeight = FontWeight.Bold) },
            )
        },
    ) { pad ->
        LazyColumn(
            Modifier.fillMaxSize().padding(pad),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (isPro) {
                item {
                    Surface(
                        shape = RoundedCornerShape(24.dp),
                        color = LocalNewsColors.current.highlight,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(Modifier.padding(18.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Filled.Verified, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(24.dp))
                                Spacer(Modifier.width(8.dp))
                                Text("Plano ${Store.planBadgeLabel()} Ativo", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                            }
                            Spacer(Modifier.height(6.dp))
                            val expStr = if (proExpires > 0L) SimpleDateFormat("dd/MM/yyyy", Locale("pt", "BR")).format(Date(proExpires)) else "—"
                            Text(tl("Conta") + ": $proEmail · " + if (proExpires >= 4102444800000L - 86_400_000L) tl("sem vencimento ∞") else tl("Válido até") + " $expStr", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Spacer(Modifier.height(10.dp))
                            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                Text(tl("Resumo diário por e-mail"), style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                                Switch(
                                    checked = Store.emailDigestOn.value,
                                    onCheckedChange = { on ->
                                        Store.setEmailDigestOn(on)
                                        scope.launch { runCatching { Api.setEmailDigest(Store.proToken(), on) } }
                                    },
                                )
                            }
                            Spacer(Modifier.height(6.dp))
                            OutlinedButton(onClick = { Store.clearProSession(); loadPosts() }) { Text(tl("Sair da conta Pro")) }
                        }
                    }
                }
            } else {
                // Paywall Material 3 no padrão Google Play
                item {
                    Surface(
                        shape = RoundedCornerShape(24.dp),
                        color = LocalNewsColors.current.card,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            if (cfg.promoBanner.isNotBlank()) {
                                Surface(shape = RoundedCornerShape(50), color = Color(0x33E2B857)) {
                                    Text(
                                        cfg.promoBanner,
                                        color = Color(0xFFE2B857),
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
                                    )
                                }
                            }
                            Text(tl("Desbloqueie o Harpia Pro"), style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                            Text(
                                tl("Placar ao vivo de vários jogos, o Harpia em 5 minutos completo, alertas e times ilimitados."),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            val extraProLines = cfg.proExtraBenefits.lines().map { it.trim() }.filter { it.isNotBlank() }
                            val benefits = listOf(
                                "Todas as 10 bolsas e mercados sem limite (grátis: ${cfg.freeMaxExchanges})",
                                "Minha Carteira BRL/USD ilimitada com aporte rápido (grátis: ${cfg.freeMaxWalletAssets} ativos)",
                                "Comparador Dólar Comercial × USDT Binance 24h com ágio ao vivo",
                                "Harpia Copiloto: ${cfg.proCopilotDaily} perguntas/dia (grátis: ${cfg.freeCopilotDaily}/dia)",
                                "Estúdio de Widgets completo com temas Vidro/Claro e 3 widgets Pro",
                                "Acompanhe até 5 jogos ao vivo com alerta de gol (grátis: ${cfg.freeMaxLiveFollow})",
                                "Alertas ilimitados de preço e compra/venda (grátis: ${cfg.freeMaxAlerts})",
                                "Harpia em 5 minutos completo, bolões, times e leitura offline ilimitados",
                            ) + extraProLines
                            benefits.forEach { b ->
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Icon(Icons.Filled.CheckCircle, null, Modifier.size(17.dp), tint = LocalNewsColors.current.up)
                                    Text(b, style = MaterialTheme.typography.bodySmall)
                                }
                            }
                            Spacer(Modifier.height(6.dp))
                            val extraVipLines = cfg.vipExtraBenefits.lines().map { it.trim() }.filter { it.isNotBlank() }
                            val vipBenefits = buildList {
                                add("Inclui 100% dos recursos do Pro ★")
                                add("Harpia Copiloto VIP: até ${cfg.vipCopilotDaily} perguntas/dia + alertas proativos")
                                add("Widget Radar Copiloto VIP ★ exclusivo na tela inicial")
                                if (cfg.vipNaturalVoice) add("Voz Natural premium no resumo diário")
                                addAll(extraVipLines)
                            }
                            Surface(
                                shape = RoundedCornerShape(18.dp),
                                color = MaterialTheme.colorScheme.primary.copy(alpha = 0.08f),
                                border = BorderStroke(1.dp, Color(0xFF38BDF8).copy(alpha = 0.65f)),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                        Text("Plano VIP ★ · Mais completo", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = Color(0xFF38BDF8))
                                        Text("${cfg.vipMonthlyPriceLabel}/mês", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
                                    }
                                    Text("Anual: ${cfg.vipAnnualMonthlyEquiv}/mês (${cfg.vipAnnualPriceLabel}/ano)", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    vipBenefits.forEach { vb ->
                                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                                            Icon(Icons.Filled.CheckCircle, null, Modifier.size(15.dp), tint = Color(0xFF38BDF8))
                                            Text(vb, style = MaterialTheme.typography.bodySmall)
                                        }
                                    }
                                }
                            }

                            if (cfg.storeMode == "active_plans" && BuildConfig.ENABLE_SELF_UPDATE) {
                                Spacer(Modifier.height(4.dp))
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                    val annualSel = selectedPlan == "annual"
                                    Surface(
                                        onClick = { selectedPlan = "annual" },
                                        shape = RoundedCornerShape(18.dp),
                                        color = if (annualSel) LocalNewsColors.current.highlight else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
                                        border = BorderStroke(if (annualSel) 2.dp else 1.dp, if (annualSel) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant),
                                        modifier = Modifier.weight(1f),
                                    ) {
                                        Column(Modifier.padding(12.dp)) {
                                            if (cfg.highlightAnnual) {
                                                Surface(shape = RoundedCornerShape(50), color = MaterialTheme.colorScheme.primary) {
                                                    Text(
                                                        "Economize ${cfg.annualSavingsPct}%",
                                                        color = MaterialTheme.colorScheme.onPrimary,
                                                        style = MaterialTheme.typography.labelSmall,
                                                        fontWeight = FontWeight.Bold,
                                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                                                    )
                                                }
                                                Spacer(Modifier.height(6.dp))
                                            }
                                            Text(tl("Anual"), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                            Text("${cfg.annualMonthlyEquiv}/mês", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                                            Text("${cfg.annualPriceLabel}/ano", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        }
                                    }

                                    val monthlySel = selectedPlan == "monthly"
                                    Surface(
                                        onClick = { selectedPlan = "monthly" },
                                        shape = RoundedCornerShape(18.dp),
                                        color = if (monthlySel) LocalNewsColors.current.highlight else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
                                        border = BorderStroke(if (monthlySel) 2.dp else 1.dp, if (monthlySel) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant),
                                        modifier = Modifier.weight(1f),
                                    ) {
                                        Column(Modifier.padding(12.dp)) {
                                            Spacer(Modifier.height(if (cfg.highlightAnnual) 24.dp else 0.dp))
                                            Text(tl("Mensal"), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                            Text(cfg.monthlyPriceLabel, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                                            Text(tl("por mês"), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        }
                                    }
                                }
                                Spacer(Modifier.height(4.dp))
                                Button(
                                    onClick = {
                                        val sku = if (selectedPlan == "annual") cfg.annualProductId else cfg.monthlyProductId
                                        statusNotice = "Assinatura via Google Play ($sku) será habilitada assim que o app for publicado na Play Store. Já tem convite VIP? Toque abaixo."
                                    },
                                    modifier = Modifier.fillMaxWidth().height(50.dp),
                                    shape = RoundedCornerShape(16.dp),
                                ) {
                                    val cta = if (cfg.trialDays > 0) "Começar ${cfg.trialDays} dias grátis" else "Assinar Harpia Pro"
                                    Text(cta, fontWeight = FontWeight.Bold)
                                }
                                Text(
                                    tl("Cobrança segura via Google Play · Cancele quando quiser"),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                TextButton(onClick = { showActivateDialog = true }, modifier = Modifier.align(Alignment.CenterHorizontally)) {
                                    Text(tl("Tenho um código de convite VIP"))
                                }
                            } else {
                                Spacer(Modifier.height(4.dp))
                                Button(
                                    onClick = { showActivateDialog = true },
                                    modifier = Modifier.fillMaxWidth().height(48.dp),
                                    shape = RoundedCornerShape(16.dp),
                                ) {
                                    Text(tl("Ativar código de convite VIP"))
                                }
                            }

                            if (statusNotice.isNotBlank()) {
                                Text(statusNotice, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
                            }
                        }
                    }
                }
            }

            item {
                Text(tl("Boletins e Radar Pro"), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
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
                        tl("Nenhum boletim exclusivo publicado ainda."),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            } else {
                items(posts, key = { it.id }) { p ->
                    val isSpeakingThis = speakingPostId == p.id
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
                                if (!p.locked) {
                                    TextButton(onClick = {
                                        if (isSpeakingThis) {
                                            tts?.stop()
                                            speakingPostId = -1L
                                        } else {
                                            applySavedOrBestVoice(tts)
                                            tts?.setSpeechRate(Store.audioSpeed.value)
                                            tts?.speak(formatTextForSpeech("${p.title}. ${p.body}"), TextToSpeech.QUEUE_FLUSH, null, "pro_${p.id}")
                                            speakingPostId = p.id
                                        }
                                    }) {
                                        Icon(if (isSpeakingThis) Icons.Filled.Stop else Icons.Filled.VolumeUp, null, Modifier.size(16.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text(if (isSpeakingThis) tl("Parar") else tl("Ouvir"), fontSize = 12.sp)
                                    }
                                }
                                Text(timeAgo(p.createdAt), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Spacer(Modifier.height(6.dp))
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
                                    Text(tl("Desbloquear conteúdo completo"))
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
