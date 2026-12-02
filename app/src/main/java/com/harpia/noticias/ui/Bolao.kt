package com.harpia.noticias.ui

import android.content.Context
import android.content.Intent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.background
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
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.outlined.EmojiEvents
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.harpia.noticias.data.ApiX
import com.harpia.noticias.data.MatchTime
import com.harpia.noticias.data.PoolDetail
import com.harpia.noticias.data.PoolOpenMatch
import com.harpia.noticias.data.PoolSummary
import com.harpia.noticias.data.Store
import kotlinx.coroutines.launch

/*
 * v0.15 — Bolão entre amigos (só pontos, sem dinheiro).
 * Placar exato = 10 pontos; acertar vencedor/empate = 5. Palpites fecham no apito inicial.
 */

private fun savedNick(context: Context): String =
    context.getSharedPreferences("bolao", Context.MODE_PRIVATE).getString("nick", "").orEmpty()
        .ifBlank { Store.userName.value.substringBefore(" ").take(24) }

private fun saveNick(context: Context, nick: String) =
    context.getSharedPreferences("bolao", Context.MODE_PRIVATE).edit().putString("nick", nick.trim()).apply()

fun sharePoolInvite(context: Context, code: String, name: String) {
    val link = Store.workerUrl().trimEnd('/') + "/bolao/" + code
    val text = "Bora pro meu bolão \"$name\" no Harpia Notícias! ⚽\n\nEntre por aqui: $link\n\nOu no app: Esportes → Bolão → Entrar com código $code"
    val send = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_TEXT, text)
    }
    context.startActivity(Intent.createChooser(send, "Convidar para o bolão").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
}

@Composable
fun BolaoEntryCard(onOpen: () -> Unit, modifier: Modifier = Modifier) {
    Surface(onClick = onOpen, shape = RoundedCornerShape(18.dp), color = LocalNewsColors.current.card, modifier = modifier.fillMaxWidth()) {
        Row(Modifier.padding(horizontal = 16.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Outlined.EmojiEvents, null, tint = Color(0xFFE2B857))
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(tl("Bolão entre amigos"), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                Text(tl("Palpite nos jogos e dispute o ranking com a galera"), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Text("›", style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BolaoScreen(onBack: () -> Unit, onPro: () -> Unit, initialJoinCode: String? = null) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var pools by remember { mutableStateOf<List<PoolSummary>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf("") }
    var openCode by remember { mutableStateOf<String?>(null) }
    var showCreate by remember { mutableStateOf(false) }
    var showJoin by remember { mutableStateOf(!initialJoinCode.isNullOrBlank()) }
    var reload by remember { mutableIntStateOf(0) }

    LaunchedEffect(reload) {
        loading = true
        val r = runCatching { ApiX.myPools() }
        pools = r.getOrDefault(pools)
        error = r.exceptionOrNull()?.message.orEmpty()
        loading = false
    }

    val code = openCode
    if (code != null) {
        PoolScreen(code = code, onBack = { openCode = null; reload++ })
        return
    }

    val limitReached = !Store.isPro.value && pools.size >= Store.proConfig.value.freeMaxPools.coerceAtLeast(1)

    if (showCreate || showJoin) {
        val creating = showCreate
        PoolEntryScreen(
            creating = creating,
            initialCode = if (creating) "" else initialJoinCode.orEmpty(),
            onCancel = { showCreate = false; showJoin = false },
            onDone = { code, name ->
                showCreate = false
                showJoin = false
                reload++
                openCode = code
                if (creating) sharePoolInvite(context, code, name)
            },
        )
        return
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(containerColor = LocalNewsColors.current.card),
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.Filled.ArrowBack, "Voltar") } },
                title = { Text(tl("Bolão entre amigos"), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold) },
            )
        },
    ) { pad ->
        LazyColumn(
            Modifier.fillMaxSize().padding(pad),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item(key = "intro") {
                Surface(shape = RoundedCornerShape(22.dp), color = MaterialTheme.colorScheme.secondaryContainer, modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(tl("Como funciona"), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                        Text(tl("Crie um bolão, mande o código para os amigos e palpite no placar dos jogos. Placar exato vale 10 pontos; acertar o vencedor (ou o empate) vale 5. Só pontos, sem dinheiro."), style = MaterialTheme.typography.bodySmall)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(onClick = { if (limitReached) error = "limit" else showCreate = true }) { Text(tl("Criar bolão")) }
                            OutlinedButton(onClick = { if (limitReached) error = "limit" else showJoin = true }) { Text(tl("Entrar com código")) }
                        }
                    }
                }
            }
            if (error == "limit") {
                item(key = "limit") {
                    Surface(shape = RoundedCornerShape(18.dp), color = LocalNewsColors.current.highlight, modifier = Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(14.dp)) {
                            Text("No plano grátis você participa de até ${Store.proConfig.value.freeMaxPools} bolões. Com o Pro, sem limite.", style = MaterialTheme.typography.bodySmall)
                            TextButton(onClick = onPro) { Text(tl("Conhecer o Harpia Pro")) }
                        }
                    }
                }
            } else if (error.isNotBlank() && pools.isEmpty()) {
                item(key = "err") { MessageState("Não deu para carregar", error, onRetry = { reload++ }) }
            }
            if (loading && pools.isEmpty()) {
                item(key = "loading") { Box(Modifier.fillMaxWidth().padding(30.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator() } }
            }
            items(pools, key = { it.code }) { p ->
                Surface(onClick = { openCode = p.code }, shape = RoundedCornerShape(20.dp), color = LocalNewsColors.current.card, modifier = Modifier.fillMaxWidth()) {
                    Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(p.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                            Text(
                                "${p.members} participantes · código ${p.code}" + if (p.openCount > 0) " · ${p.openCount} jogos sem palpite" else "",
                                style = MaterialTheme.typography.bodySmall,
                                color = if (p.openCount > 0) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text(if (p.myPosition > 0) "${p.myPosition}º" else "–", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                            Text("${p.myPoints} pts", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PoolScreen(code: String, onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var detail by remember { mutableStateOf<PoolDetail?>(null) }
    var loading by remember { mutableStateOf(true) }
    var tab by remember { mutableIntStateOf(0) }
    var reload by remember { mutableIntStateOf(0) }
    var toast by remember { mutableStateOf("") }
    var confirmLeave by remember { mutableStateOf(false) }
    val drafts = remember { mutableStateMapOf<String, Pair<Int, Int>>() }

    LaunchedEffect(reload) {
        loading = true
        detail = runCatching { ApiX.pool(code) }.getOrNull() ?: detail
        loading = false
    }

    if (confirmLeave) {
        AlertDialog(
            onDismissRequest = { confirmLeave = false },
            title = { Text(tl("Sair do bolão?")) },
            text = { Text(tl("Seus palpites neste bolão serão apagados.")) },
            confirmButton = {
                TextButton(onClick = {
                    confirmLeave = false
                    scope.launch { ApiX.leavePool(code); onBack() }
                }) { Text(tl("Sair")) }
            },
            dismissButton = { TextButton(onClick = { confirmLeave = false }) { Text(tl("Cancelar")) } },
        )
    }

    val d = detail
    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(containerColor = LocalNewsColors.current.card),
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.Filled.ArrowBack, "Voltar") } },
                title = { Text(d?.name ?: tl("Bolão"), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, maxLines = 1) },
                actions = {
                    IconButton(onClick = { sharePoolInvite(context, code, d?.name ?: "Bolão") }) { Icon(Icons.Outlined.Share, "Convidar") }
                    TextButton(onClick = { confirmLeave = true }) { Text(tl("Sair")) }
                },
            )
        },
    ) { pad ->
        Column(Modifier.fillMaxSize().padding(pad)) {
            TabRow(selectedTabIndex = tab, containerColor = LocalNewsColors.current.card) {
                listOf("Palpites", "Ranking", "Resultados").forEachIndexed { i, t ->
                    Tab(selected = tab == i, onClick = { tab = i }, text = { Text(tl(t)) })
                }
            }
            if (toast.isNotBlank()) {
                Text(toast, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp))
            }
            if (loading && d == null) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
            } else if (d == null) {
                MessageState(tl("Não deu para abrir o bolão"), tl("Verifique a conexão."), onRetry = { reload++ })
            } else LazyColumn(
                Modifier.fillMaxSize(),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                when (tab) {
                    0 -> {
                        item(key = "code") {
                            Text("Código: ${d.code} · ${d.members} participantes · ${d.rules}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        if (d.open.isEmpty()) {
                            item(key = "noopen") { MessageState(tl("Sem jogos abertos agora"), tl("Os próximos jogos aparecem aqui até o apito inicial.")) }
                        }
                        items(d.open, key = { "o_" + it.id }) { m ->
                            val cur = drafts[m.id] ?: Pair(m.myHome ?: 0, m.myAway ?: 0)
                            PredictionRow(
                                m = m,
                                home = cur.first,
                                away = cur.second,
                                saved = m.myHome != null && drafts[m.id] == null,
                                onChange = { h, a -> drafts[m.id] = Pair(h, a) },
                                onSave = {
                                    scope.launch {
                                        val r = ApiX.predict(code, m.id, cur.first, cur.second)
                                        toast = if (r.ok) "Palpite salvo: ${m.home} ${cur.first} x ${cur.second} ${m.away}" else r.error
                                        if (r.ok) { drafts.remove(m.id); reload++ }
                                    }
                                },
                            )
                        }
                        if (d.pending.isNotEmpty()) {
                            item(key = "pend_t") { Text(tl("Aguardando resultado"), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold) }
                            items(d.pending, key = { "p_" + it.matchId }) { p ->
                                Text("${p.home} x ${p.away} · seu palpite ${p.homePred} x ${p.awayPred}", style = MaterialTheme.typography.bodySmall)
                            }
                        }
                    }
                    1 -> {
                        items(d.ranking, key = { "r_" + it.nickname }) { r ->
                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = if (r.me) MaterialTheme.colorScheme.primary.copy(alpha = 0.12f) else LocalNewsColors.current.card,
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        when (r.position) { 1 -> "🥇"; 2 -> "🥈"; 3 -> "🥉"; else -> "${r.position}º" },
                                        fontSize = 18.sp,
                                        modifier = Modifier.width(44.dp),
                                    )
                                    Column(Modifier.weight(1f)) {
                                        Text(r.nickname + if (r.me) tl(" (você)") else "", fontWeight = FontWeight.SemiBold)
                                        Text(tf("%d placares exatos · %d acertos em %d jogos", r.exact, r.hits, r.played), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                    Text("${r.points}", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                                    Text(tl(" pts"), style = MaterialTheme.typography.labelSmall)
                                }
                            }
                        }
                    }
                    else -> {
                        if (d.results.isEmpty()) {
                            item(key = "nores") { MessageState(tl("Nenhum jogo pontuado ainda"), tl("Quando os jogos com palpite terminarem, o placar e os pontos de cada um aparecem aqui.")) }
                        }
                        items(d.results, key = { "res_" + it.matchId }) { r ->
                            Surface(shape = RoundedCornerShape(18.dp), color = LocalNewsColors.current.card, modifier = Modifier.fillMaxWidth()) {
                                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Text("${r.home} ${r.homeScore} x ${r.awayScore} ${r.away}", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                    r.guesses.sortedByDescending { it.points }.forEach { g ->
                                        Row {
                                            Text(g.nickname + if (g.me) tl(" (você)") else "", Modifier.weight(1f), style = MaterialTheme.typography.bodySmall)
                                            Text("${g.homePred} x ${g.awayPred}", style = MaterialTheme.typography.bodySmall, modifier = Modifier.width(60.dp))
                                            Text(
                                                "+${g.points}",
                                                style = MaterialTheme.typography.bodySmall,
                                                fontWeight = FontWeight.Bold,
                                                color = when (g.points) { 10 -> Color(0xFF22C55E); 5 -> MaterialTheme.colorScheme.primary; else -> MaterialTheme.colorScheme.onSurfaceVariant },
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
}

@Composable
private fun PredictionRow(m: PoolOpenMatch, home: Int, away: Int, saved: Boolean, onChange: (Int, Int) -> Unit, onSave: () -> Unit) {
    Surface(shape = RoundedCornerShape(18.dp), color = LocalNewsColors.current.card, modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                listOf(m.league, MatchTime.kickoffLabel(m.dateIso).ifBlank { m.statusText }).filter { it.isNotBlank() }.joinToString(" · "),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                TeamSide(m.home, m.homeLogo, Modifier.weight(1f))
                Stepper(home) { onChange(it, away) }
                Text("x", Modifier.padding(horizontal = 6.dp), fontWeight = FontWeight.Bold)
                Stepper(away) { onChange(home, it) }
                TeamSide(m.away, m.awayLogo, Modifier.weight(1f))
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    if (saved) "✓ Palpite salvo" else "Ajuste o placar e salve",
                    style = MaterialTheme.typography.labelSmall,
                    color = if (saved) Color(0xFF22C55E) else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f),
                )
                TextButton(onClick = onSave, enabled = !saved) { Text(tl("Salvar")) }
            }
        }
    }
}

@Composable
private fun TeamSide(name: String, logo: String, modifier: Modifier) {
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        if (logo.isNotBlank()) AsyncImage(model = logo, contentDescription = null, modifier = Modifier.size(30.dp), contentScale = ContentScale.Fit)
        Text(name, style = MaterialTheme.typography.labelMedium, maxLines = 2, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center)
    }
}

@Composable
private fun Stepper(value: Int, onValue: (Int) -> Unit) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        FilledTonalIconButton(onClick = { onValue((value + 1).coerceAtMost(20)) }, modifier = Modifier.size(30.dp)) { Icon(Icons.Filled.Add, "Mais", Modifier.size(16.dp)) }
        Text("$value", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, modifier = Modifier.padding(vertical = 2.dp))
        FilledTonalIconButton(onClick = { onValue((value - 1).coerceAtLeast(0)) }, modifier = Modifier.size(30.dp)) { Icon(Icons.Filled.Remove, "Menos", Modifier.size(16.dp)) }
    }
}


// ---------------------------------------------------------------- v0.17 — tela de entrar / criar bolão

@OptIn(ExperimentalMaterial3Api::class, androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
private fun PoolEntryScreen(
    creating: Boolean,
    initialCode: String,
    onCancel: () -> Unit,
    onDone: (code: String, name: String) -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val clipboard = androidx.compose.ui.platform.LocalClipboardManager.current
    var name by remember { mutableStateOf("") }
    var nick by remember { mutableStateOf(savedNick(context)) }
    var code by remember { mutableStateOf(initialCode.uppercase().filter { it.isLetterOrDigit() }.take(8)) }
    var busy by remember { mutableStateOf(false) }
    var msg by remember { mutableStateOf("") }
    val gold = Color(0xFFE2B857)
    val canGo = !busy && nick.isNotBlank() && (creating || code.length >= 4)

    fun submit() {
        if (!canGo) return
        busy = true
        msg = ""
        scope.launch {
            val res = if (creating) ApiX.createPool(name.ifBlank { "Bolão da galera" }, nick) else ApiX.joinPool(code, nick)
            busy = false
            if (res.ok) {
                saveNick(context, nick)
                onDone(res.code.ifBlank { code }, res.name.ifBlank { name })
            } else {
                msg = res.error.ifBlank { tl("Não deu certo. Tente de novo.") }
            }
        }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
                navigationIcon = { IconButton(onClick = onCancel) { Icon(Icons.Filled.ArrowBack, "Voltar") } },
                title = { Text(if (creating) tl("Criar bolão") else tl("Entrar no bolão"), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold) },
            )
        },
    ) { pad ->
        Column(
            Modifier.fillMaxSize().padding(pad).verticalScrollCompat().padding(horizontal = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Spacer(Modifier.height(8.dp))
            // Ilustração
            Box(
                Modifier.size(104.dp).background(
                    androidx.compose.ui.graphics.Brush.radialGradient(listOf(gold.copy(alpha = 0.45f), Color.Transparent)),
                    androidx.compose.foundation.shape.CircleShape,
                ),
                contentAlignment = Alignment.Center,
            ) {
                Text(if (creating) "🏆" else "⚽", fontSize = 52.sp)
            }
            Spacer(Modifier.height(10.dp))
            Text(
                if (creating) "Monte o bolão da galera" else "Bora pro bolão!",
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center,
            )
            Text(
                if (creating) "Depois é só mandar o link no grupo. Quem abrir já entra." else "Digite o código que seu amigo mandou (ou abra o link do convite).",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(top = 4.dp, bottom = 18.dp),
            )

            if (creating) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it.take(24) },
                    singleLine = true,
                    label = { Text(tl("Nome do bolão")) },
                    placeholder = { Text(tl("Ex.: Bolão da firma")) },
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(8.dp))
                androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                    listOf("Bolão da firma", "Família", "Galera do futebol", "Amigos da faculdade").forEach { sug ->
                        androidx.compose.material3.SuggestionChip(onClick = { name = sug }, label = { Text(sug, fontSize = 12.sp) }, shape = RoundedCornerShape(50))
                    }
                }
            } else {
                // Código grande, estilo "ingresso"
                Surface(
                    shape = RoundedCornerShape(22.dp),
                    color = LocalNewsColors.current.card,
                    border = androidx.compose.foundation.BorderStroke(1.5.dp, if (code.length >= 4) gold else MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(Modifier.padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(tl("CÓDIGO DO CONVITE"), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, letterSpacing = 2.sp)
                        androidx.compose.foundation.text.BasicTextField(
                            value = code,
                            onValueChange = { code = it.uppercase().filter { c -> c.isLetterOrDigit() }.take(8) },
                            singleLine = true,
                            textStyle = MaterialTheme.typography.headlineMedium.copy(
                                fontWeight = FontWeight.Bold,
                                letterSpacing = 8.sp,
                                textAlign = TextAlign.Center,
                                color = MaterialTheme.colorScheme.onSurface,
                                fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace,
                            ),
                            cursorBrush = androidx.compose.ui.graphics.SolidColor(gold),
                            keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(
                                capitalization = androidx.compose.ui.text.input.KeyboardCapitalization.Characters,
                                imeAction = androidx.compose.ui.text.input.ImeAction.Next,
                            ),
                            decorationBox = { inner ->
                                Box(Modifier.fillMaxWidth().padding(vertical = 10.dp), contentAlignment = Alignment.Center) {
                                    if (code.isEmpty()) {
                                        Text("ABC123", style = MaterialTheme.typography.headlineMedium.copy(letterSpacing = 8.sp, fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace), color = MaterialTheme.colorScheme.outlineVariant)
                                    }
                                    inner()
                                }
                            },
                            modifier = Modifier.fillMaxWidth(),
                        )
                        TextButton(onClick = {
                            val clip = clipboard.getText()?.text.orEmpty()
                            val found = Regex("(?:/bolao/)?([A-Za-z0-9]{6})\\b").find(clip.trim())?.groupValues?.get(1)
                            if (found != null) code = found.uppercase() else msg = tl("Nada de código na área de transferência.")
                        }) { Text(tl("Colar código")) }
                    }
                }
            }

            Spacer(Modifier.height(14.dp))
            OutlinedTextField(
                value = nick,
                onValueChange = { nick = it.take(24) },
                singleLine = true,
                label = { Text(tl("Seu apelido no ranking")) },
                leadingIcon = {
                    Box(
                        Modifier.size(28.dp).background(gold.copy(alpha = 0.25f), androidx.compose.foundation.shape.CircleShape),
                        contentAlignment = Alignment.Center,
                    ) { Text(nick.trim().take(1).uppercase().ifBlank { "?" }, fontWeight = FontWeight.Bold, color = gold) }
                },
                keyboardActions = androidx.compose.foundation.text.KeyboardActions(onDone = { submit() }),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth(),
            )

            if (msg.isNotBlank()) {
                Text(msg, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 8.dp))
            }

            Spacer(Modifier.height(18.dp))
            Button(
                onClick = { submit() },
                enabled = canGo,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth().height(54.dp),
            ) {
                if (busy) CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
                else Text(if (creating) tl("Criar e convidar a galera") else tl("Entrar no bolão"), fontWeight = FontWeight.Bold)
            }

            Spacer(Modifier.height(18.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                RuleBadge("🎯", "Placar exato", "10 pts")
                RuleBadge("✅", "Vencedor", "5 pts")
                RuleBadge("🤝", "Sem dinheiro", "só zoeira")
            }
            Spacer(Modifier.height(24.dp))
        }
    }
}

@Composable
private fun RuleBadge(emoji: String, title: String, value: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(emoji, fontSize = 22.sp)
        Text(title, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
        Text(value, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun Modifier.verticalScrollCompat(): Modifier =
    this.verticalScroll(androidx.compose.foundation.rememberScrollState())
