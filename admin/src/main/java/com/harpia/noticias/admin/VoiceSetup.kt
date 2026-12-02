package com.harpia.noticias.admin

import android.content.Context
import android.content.Intent
import android.media.MediaPlayer
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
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
import kotlinx.coroutines.launch
import java.io.File

/*
 * v0.17 — Guia para ativar a voz natural da narração, passo a passo, com botões que abrem cada página.
 * A chave colada aqui fica guardada no Worker (protegida pela ADMIN_KEY) e nunca volta inteira para o app.
 */

private fun openUrl(context: Context, url: String) {
    runCatching {
        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }
}

@Composable
private fun Step(
    number: Int,
    title: String,
    description: String,
    buttonLabel: String? = null,
    extra: (@Composable () -> Unit)? = null,
    onButton: (() -> Unit)? = null,
) {
    Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.Top) {
        Box(
            Modifier.size(26.dp).background(AdminColors.goldBg, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Text("$number", color = AdminColors.gold, fontWeight = FontWeight.Bold, fontSize = 13.sp)
        }
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text(title, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
            if (description.isNotBlank()) Text(description, color = AdminColors.muted, fontSize = 12.sp)
            if (buttonLabel != null && onButton != null) {
                Spacer(Modifier.height(6.dp))
                OutlinedButton(onClick = onButton) { Text(buttonLabel, fontSize = 12.sp) }
            }
            extra?.invoke()
        }
    }
}

@Composable
fun VoiceSetupPanel(snack: (String) -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var status by remember { mutableStateOf<TtsStatus?>(null) }
    var reload by remember { mutableIntStateOf(0) }
    var option by remember { mutableStateOf("azure") }
    var keyInput by remember { mutableStateOf("") }
    var region by remember { mutableStateOf("brazilsouth") }
    var busy by remember { mutableStateOf(false) }
    var player by remember { mutableStateOf<MediaPlayer?>(null) }

    LaunchedEffect(reload) {
        status = runCatching { AdminApi.ttsStatus() }.getOrNull()
        status?.let { if (it.azureRegion.isNotBlank()) region = it.azureRegion }
    }
    DisposableEffect(Unit) {
        onDispose { runCatching { player?.stop(); player?.release() } }
    }

    fun save() {
        val k = keyInput.trim()
        if (k.length < 10) { snack("Cole a chave completa."); return }
        busy = true
        scope.launch {
            runCatching {
                if (option == "azure") AdminApi.saveTts(azureKey = k, azureRegion = region.trim().ifBlank { "brazilsouth" })
                else AdminApi.saveTts(googleKey = k)
            }.onSuccess {
                keyInput = ""
                snack("Chave salva no Worker. Agora toque em Ouvir teste.")
                reload++
            }.onFailure { snack("Erro: ${it.message}") }
            busy = false
        }
    }

    fun test(voice: String) {
        busy = true
        scope.launch {
            runCatching {
                val bytes = AdminApi.testTts(voice)
                val f = File(context.cacheDir, "tts_teste.mp3").apply { writeBytes(bytes) }
                runCatching { player?.stop(); player?.release() }
                player = MediaPlayer().apply {
                    setDataSource(f.absolutePath)
                    prepare()
                    start()
                }
            }.onSuccess { snack("Tocando o teste da voz natural…"); reload++ }
                .onFailure { snack("Não funcionou: ${it.message}") }
            busy = false
        }
    }

    Panel {
        Text("Voz natural (narração)", style = MaterialTheme.typography.titleMedium)
        Spacer(Modifier.height(6.dp))
        val st = status
        val active = st != null && st.provider.isNotBlank()
        Surface(
            shape = RoundedCornerShape(12.dp),
            color = if (active) Color(0x2622C55E) else AdminColors.tile,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(Modifier.padding(12.dp)) {
                Text(
                    when {
                        st == null -> "Verificando…"
                        !active -> "Desligada — o app usa a voz do próprio celular (mais robótica)."
                        st.provider == "azure" -> "Ativa · Microsoft Azure (${st.azureKey})"
                        else -> "Ativa · Google Cloud (${st.googleKey})"
                    },
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 13.sp,
                    color = if (active) Color(0xFF22C55E) else MaterialTheme.colorScheme.onSurface,
                )
                if (active && st != null) {
                    Text(
                        "Uso no mês: ${"%,d".format(st.usedChars).replace(',', '.')} de ${"%,d".format(st.limitChars).replace(',', '.')} caracteres" +
                            if (st.source == "github") " · chave vinda dos secrets do GitHub" else "",
                        color = AdminColors.muted,
                        fontSize = 11.sp,
                    )
                }
            }
        }

        Spacer(Modifier.height(12.dp))
        Text("Escolha onde gerar a voz:", color = AdminColors.muted, fontSize = 12.sp)
        Spacer(Modifier.height(6.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(selected = option == "azure", onClick = { option = "azure" }, label = { Text("Azure · grátis", fontSize = 12.sp) }, shape = RoundedCornerShape(50))
            FilterChip(selected = option == "google", onClick = { option = "google" }, label = { Text("Google · voz melhor", fontSize = 12.sp) }, shape = RoundedCornerShape(50))
        }
        Spacer(Modifier.height(6.dp))
        Text(
            if (option == "azure")
                "Plano Free (F0): 500 mil caracteres por mês. Quando acaba, a voz natural só para até virar o mês e o app usa a voz do celular. Não gera cobrança."
            else
                "Vozes Chirp 3 HD, as mais naturais. Tem cota grátis mensal, mas o Google exige faturamento ativo. O app tem um teto para não passar da cota.",
            color = AdminColors.muted,
            fontSize = 12.sp,
        )
        Spacer(Modifier.height(8.dp))

        if (option == "azure") {
            Step(1, "Crie uma conta gratuita na Microsoft", "Pode pedir um cartão só para confirmar a identidade; o plano F0 não cobra.", "Abrir Azure grátis") {
                openUrl(context, "https://azure.microsoft.com/pt-br/free/")
            }
            Step(
                2,
                "Crie o recurso de Fala (Speech)",
                "Em \"Tipo de preço\" escolha Free F0. Em \"Região\" escolha Brazil South. Dê qualquer nome e toque em Criar.",
                "Criar recurso de Fala",
            ) { openUrl(context, "https://portal.azure.com/#create/Microsoft.CognitiveServicesSpeechServices") }
            Step(
                3,
                "Copie a chave",
                "Abra o recurso criado → \"Chaves e ponto de extremidade\" → copie a CHAVE 1 (e confira a região, ex.: brazilsouth).",
                "Abrir meus recursos",
            ) { openUrl(context, "https://portal.azure.com/#browse/Microsoft.CognitiveServices%2Faccounts") }
            Step(4, "Cole a chave aqui e salve", "", extra = {
                Spacer(Modifier.height(6.dp))
                OutlinedTextField(value = keyInput, onValueChange = { keyInput = it }, singleLine = true, label = { Text("CHAVE 1 do Azure") }, modifier = Modifier.fillMaxWidth())
                Spacer(Modifier.height(6.dp))
                OutlinedTextField(value = region, onValueChange = { region = it }, singleLine = true, label = { Text("Região (ex.: brazilsouth)") }, modifier = Modifier.fillMaxWidth())
                Spacer(Modifier.height(6.dp))
                Button(onClick = { save() }, enabled = !busy) { Text("Salvar no Worker") }
            })
        } else {
            Step(1, "Crie um projeto no Google Cloud", "", "Criar projeto") {
                openUrl(context, "https://console.cloud.google.com/projectcreate")
            }
            Step(2, "Ative o faturamento do projeto", "Necessário mesmo para usar só a cota grátis.", "Abrir faturamento") {
                openUrl(context, "https://console.cloud.google.com/billing")
            }
            Step(3, "Ative a Cloud Text-to-Speech API", "", "Ativar a API") {
                openUrl(context, "https://console.cloud.google.com/apis/library/texttospeech.googleapis.com")
            }
            Step(
                4,
                "Crie uma chave de API",
                "Criar credenciais → Chave de API. Depois, em \"Restrições de API\", deixe só a Cloud Text-to-Speech API.",
                "Abrir credenciais",
            ) { openUrl(context, "https://console.cloud.google.com/apis/credentials") }
            Step(5, "Cole a chave aqui e salve", "", extra = {
                Spacer(Modifier.height(6.dp))
                OutlinedTextField(value = keyInput, onValueChange = { keyInput = it }, singleLine = true, label = { Text("Chave de API do Google") }, modifier = Modifier.fillMaxWidth())
                Spacer(Modifier.height(6.dp))
                Button(onClick = { save() }, enabled = !busy) { Text("Salvar no Worker") }
            })
        }
        Step(if (option == "azure") 5 else 6, "Teste a voz", "Gera um áudio curto no Worker e toca aqui no celular.", extra = {
            Spacer(Modifier.height(6.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { test("female") }, enabled = !busy) { Text("Ouvir feminina", fontSize = 12.sp) }
                OutlinedButton(onClick = { test("male") }, enabled = !busy) { Text("Ouvir masculina", fontSize = 12.sp) }
            }
        })
        if (status?.source == "admin") {
            Spacer(Modifier.height(4.dp))
            TextButton(onClick = {
                scope.launch {
                    runCatching { AdminApi.saveTts(clear = true) }
                        .onSuccess { snack("Chaves removidas. O app volta a usar a voz do celular."); reload++ }
                        .onFailure { snack("Erro: ${it.message}") }
                }
            }) { Text("Remover chaves salvas", color = Color(0xFFEF4444), fontSize = 12.sp) }
        }
    }
}
