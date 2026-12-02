package com.harpia.noticias.ui

import android.content.Context
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.background
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.harpia.noticias.data.Store

/*
 * v0.15 — Boas-vindas em 30 segundos: assuntos, time do coração e localização do clima.
 * Só aparece para quem instala agora (quem já usava o app não vê).
 */
object Onboarding {
    private fun prefs(ctx: Context) = ctx.getSharedPreferences("onboarding", Context.MODE_PRIVATE)
    fun needed(ctx: Context): Boolean = !prefs(ctx).getBoolean("done", false) && !Store.askedInitialPermissions()
    fun markDone(ctx: Context) = prefs(ctx).edit().putBoolean("done", true).apply()
}

private val INTERESTS = listOf(
    "Brasil" to "🇧🇷", "Economia" to "💼", "Mercados" to "📈", "Futebol" to "⚽", "F1" to "🏎️",
    "Esportes" to "🏅", "Mundo" to "🌍", "Tecnologia" to "💻", "Finanças" to "💰",
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun OnboardingScreen(onFinish: (askLocation: Boolean) -> Unit) {
    var step by remember { mutableIntStateOf(0) }
    var picked by remember { mutableStateOf(Store.topics.value.filter { it != "Geral" }.toSet().ifEmpty { setOf("Brasil", "Futebol", "Economia") }) }
    var showTeamPicker by remember { mutableStateOf(false) }

    fun applyTopics() {
        val want = picked + "Geral"
        Store.ALL_TOPICS.forEach { t -> if ((t in want) != (t in Store.topics.value)) Store.toggleTopic(t) }
    }

    if (showTeamPicker) {
        TeamPickerDialog(onDismiss = { showTeamPicker = false }, onPicked = { showTeamPicker = false })
    }

    Surface(color = MaterialTheme.colorScheme.background, modifier = Modifier.fillMaxSize()) {
        Column(
            Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().padding(24.dp),
        ) {
            // indicador de passos
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                repeat(3) { i ->
                    Box(
                        Modifier.size(if (i == step) 22.dp else 8.dp, 8.dp)
                            .background(if (i <= step) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant, CircleShape),
                    )
                }
                Spacer(Modifier.weight(1f))
                TextButton(onClick = { applyTopics(); onFinish(false) }) { Text("Pular") }
            }
            Spacer(Modifier.height(16.dp))
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                when (step) {
                    0 -> {
                        Text("Bem-vindo ao Harpia Notícias", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
                        Text("Escolha o que você quer acompanhar. Dá para mudar depois no Perfil.", style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            INTERESTS.forEach { (t, emoji) ->
                                FilterChip(
                                    selected = t in picked,
                                    onClick = { picked = if (t in picked) picked - t else picked + t },
                                    label = { Text("$emoji  $t", fontSize = 15.sp, modifier = Modifier.padding(vertical = 6.dp)) },
                                    shape = RoundedCornerShape(50),
                                )
                            }
                        }
                    }
                    1 -> {
                        Text("Qual é o seu time?", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
                        Text(
                            "Você recebe a contagem para o próximo jogo, onde assistir, a posição na tabela e pode acompanhar o jogo ao vivo com alerta de gol.",
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        val favs = Store.favoriteTeams.value
                        if (favs.isNotEmpty()) {
                            Surface(shape = RoundedCornerShape(18.dp), color = MaterialTheme.colorScheme.secondaryContainer, modifier = Modifier.fillMaxWidth()) {
                                Text("⚽  " + favs.joinToString(", "), Modifier.padding(16.dp), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                            }
                        }
                        OutlinedButton(onClick = { showTeamPicker = true }, modifier = Modifier.fillMaxWidth()) {
                            Text(if (favs.isEmpty()) "Escolher meu time" else "Trocar time")
                        }
                    }
                    else -> {
                        Text("Clima da sua cidade", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
                        Text(
                            "Usamos só a localização aproximada para mostrar o tempo e avisar de chuva forte. Também vamos pedir permissão para notificações de gols, alertas e notícias.",
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Text("Prefere escolher a cidade na mão? Dá para fazer isso no Perfil.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
            Spacer(Modifier.height(12.dp))
            if (step < 2) {
                Button(
                    onClick = { if (step == 0) applyTopics(); step++ },
                    enabled = step != 0 || picked.isNotEmpty(),
                    modifier = Modifier.fillMaxWidth().height(52.dp),
                ) { Text(if (step == 1 && Store.favoriteTeams.value.isEmpty()) "Agora não" else "Continuar") }
            } else {
                Button(onClick = { onFinish(true) }, modifier = Modifier.fillMaxWidth().height(52.dp)) { Text("Permitir e começar") }
                TextButton(onClick = { onFinish(false) }, modifier = Modifier.fillMaxWidth()) {
                    Text("Agora não", textAlign = TextAlign.Center)
                }
            }
        }
    }
}
