package com.harpia.noticias.ui

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.harpia.noticias.data.Api
import com.harpia.noticias.data.Store

/*
 * v0.37 — Boas-vindas dinâmicas na primeira abertura:
 * usa exatamente o mesmo seletor de categorias do Personalizar (sincronizado com o Admin).
 */
object Onboarding {
    private fun prefs(ctx: Context) = ctx.getSharedPreferences("onboarding", Context.MODE_PRIVATE)
    fun needed(ctx: Context): Boolean = !prefs(ctx).getBoolean("done", false) && !Store.askedInitialPermissions()
    fun markDone(ctx: Context) = prefs(ctx).edit().putBoolean("done", true).apply()
    fun reset(ctx: Context) = prefs(ctx).edit().clear().commit()
}

@Composable
fun OnboardingScreen(onFinish: (askLocation: Boolean) -> Unit) {
    var step by remember { mutableIntStateOf(0) }
    var showTeamPicker by remember { mutableStateOf(false) }
    var name by remember { mutableStateOf(Store.userName.value) }

    // Busca categorias ativas do Admin já na primeira abertura
    LaunchedEffect(Unit) {
        runCatching {
            val cats = Api.activeCategories()
            if (cats.isNotEmpty()) Store.dynamicCategories.value = cats
        }
    }

    fun saveName() {
        if (name.trim() != Store.userName.value) Store.setUserName(name)
    }

    if (showTeamPicker) {
        TeamPickerDialog(onDismiss = { showTeamPicker = false }, onPicked = { showTeamPicker = false })
    }

    Surface(color = MaterialTheme.colorScheme.background, modifier = Modifier.fillMaxSize()) {
        Column(
            Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().padding(24.dp),
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                repeat(3) { i ->
                    Box(
                        Modifier.size(if (i == step) 22.dp else 8.dp, 8.dp)
                            .background(if (i <= step) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant, CircleShape),
                    )
                }
                Spacer(Modifier.weight(1f))
                TextButton(onClick = { saveName(); onFinish(false) }) { Text(tl("Pular")) }
            }
            Spacer(Modifier.height(14.dp))
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                when (step) {
                    0 -> {
                        Text(tl("Monte o app do seu jeito"), style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
                        androidx.compose.material3.OutlinedTextField(
                            value = name,
                            onValueChange = { name = it.take(40) },
                            singleLine = true,
                            label = { Text(tl("Como podemos te chamar? (opcional)")) },
                            modifier = Modifier.fillMaxWidth(),
                        )
                        Text(
                            tl("Escolha os assuntos que você quer acompanhar e toque na ⭐ para fixar 1 categoria favorita na barra inferior. Você pode mudar quando quiser."),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        InterestsSelectorList()
                    }
                    1 -> {
                        Text(tl("Qual é o seu time?"), style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
                        Text(
                            tl("Você recebe a contagem para o próximo jogo, onde assistir, a posição na tabela e pode acompanhar o jogo ao vivo com alerta de gol."),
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
                            Text(if (favs.isEmpty()) tl("Escolher meu time") else tl("Trocar time"))
                        }
                    }
                    else -> {
                        Text(tl("Clima da sua cidade"), style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
                        Text(
                            tl("Usamos a localização para mostrar o tempo exato da sua cidade e avisar de chuva forte. Também vamos pedir permissão para notificações de alertas e notícias."),
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Text(tl("Prefere escolher a cidade na mão? Dá para fazer isso direto no card do Clima."), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
            Spacer(Modifier.height(12.dp))
            if (step < 2) {
                Button(
                    onClick = {
                        if (step == 0) {
                            saveName()
                            step = if (Store.hasSportsInterest()) 1 else 2
                        } else {
                            step = 2
                        }
                    },
                    enabled = step != 0 || Store.userInterests.value.isNotEmpty(),
                    modifier = Modifier.fillMaxWidth().height(52.dp),
                ) { Text(if (step == 1 && Store.favoriteTeams.value.isEmpty()) tl("Agora não") else tl("Continuar")) }
            } else {
                Button(onClick = { onFinish(true) }, modifier = Modifier.fillMaxWidth().height(52.dp)) { Text(tl("Permitir e começar")) }
                TextButton(onClick = { onFinish(false) }, modifier = Modifier.fillMaxWidth()) {
                    Text(tl("Agora não"), textAlign = TextAlign.Center)
                }
            }
        }
    }
}
