package com.harpia.noticias.ui

import android.content.Context
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.LocationOn
import androidx.compose.material.icons.outlined.SportsSoccer
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.harpia.noticias.data.Api
import com.harpia.noticias.data.Store

/*
 * v0.39 — Boas-vindas dinâmicas em Glassmorphism na primeira abertura:
 * usa exatamente o mesmo seletor de categorias do Personalizar (sincronizado com o Admin)
 * com indicador visual de rolagem (setinha) quando há mais categorias abaixo.
 */
object Onboarding {
    private fun prefs(ctx: Context) = ctx.getSharedPreferences("onboarding", Context.MODE_PRIVATE)
    fun needed(ctx: Context): Boolean = !prefs(ctx).getBoolean("done", false) && !Store.askedInitialPermissions()
    fun markDone(ctx: Context) = prefs(ctx).edit().putBoolean("done", true).apply()
    fun reset(ctx: Context) = prefs(ctx).edit().clear().commit()
}

@Composable
fun OnboardingScreen(onFinish: (askLocation: Boolean) -> Unit) {
    val g = glassPalette()
    var step by remember { mutableIntStateOf(0) }
    var showTeamPicker by remember { mutableStateOf(false) }
    var name by remember { mutableStateOf(Store.userName.value) }
    val scrollState = rememberScrollState()
    LaunchedEffect(step) { scrollState.scrollTo(0) }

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

    GlassBackground {
        Column(
            Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 22.dp, vertical = 16.dp),
        ) {
            // Barra de progresso em cápsulas + Pular
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                repeat(3) { i ->
                    Box(
                        Modifier
                            .size(width = if (i == step) 28.dp else 12.dp, height = 6.dp)
                            .clip(CircleShape)
                            .background(if (i <= step) g.accent else g.border),
                    )
                }
                Spacer(Modifier.weight(1f))
                TextButton(onClick = { saveName(); onFinish(false) }) {
                    Text(tl("Pular"), color = g.textMuted, fontWeight = FontWeight.Medium)
                }
            }

            Spacer(Modifier.height(10.dp))

            // Conteúdo principal com indicador de rolagem (setinha para baixo)
            Box(Modifier.weight(1f).fillMaxWidth()) {
                Column(
                    Modifier
                        .fillMaxSize()
                        .verticalScroll(scrollState)
                        .padding(bottom = 32.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    when (step) {
                        0 -> {
                            Text(
                                tl("Bem-vindo ao Harpia"),
                                color = g.textPrimary,
                                fontSize = 28.sp,
                                fontWeight = FontWeight.Bold,
                            )
                            Text(
                                tl("Escolha seus assuntos e toque na ★ para fixar 1 categoria favorita na barra inferior."),
                                color = g.textMuted,
                                fontSize = 14.sp,
                                lineHeight = 20.sp,
                            )
                            OutlinedTextField(
                                value = name,
                                onValueChange = { name = it.take(40) },
                                singleLine = true,
                                label = { Text(tl("Como podemos te chamar? (opcional)")) },
                                shape = RoundedCornerShape(16.dp),
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedBorderColor = g.accent,
                                    unfocusedBorderColor = g.border,
                                    focusedContainerColor = g.surface,
                                    unfocusedContainerColor = g.surface,
                                    focusedTextColor = g.textPrimary,
                                    unfocusedTextColor = g.textPrimary,
                                    focusedLabelColor = g.accent,
                                    unfocusedLabelColor = g.textMuted,
                                ),
                                modifier = Modifier.fillMaxWidth(),
                            )
                            InterestsSelectorList(showInfoCard = true)
                        }
                        1 -> {
                            Box(
                                Modifier
                                    .size(56.dp)
                                    .clip(CircleShape)
                                    .background(g.accentSoft),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(Icons.Outlined.SportsSoccer, null, tint = g.accent, modifier = Modifier.size(28.dp))
                            }
                            Text(
                                tl("Qual é o seu time?"),
                                color = g.textPrimary,
                                fontSize = 26.sp,
                                fontWeight = FontWeight.Bold,
                            )
                            Text(
                                tl("Você recebe a contagem para o próximo jogo, onde assistir, a posição na tabela e pode acompanhar o jogo ao vivo com alerta de gol."),
                                color = g.textSecondary,
                                fontSize = 15.sp,
                                lineHeight = 22.sp,
                            )
                            val favs = Store.favoriteTeams.value
                            if (favs.isNotEmpty()) {
                                GlassCard(active = true, shape = RoundedCornerShape(18.dp), modifier = Modifier.fillMaxWidth()) {
                                    Text(
                                        favs.joinToString(", "),
                                        color = g.textPrimary,
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        modifier = Modifier.padding(16.dp),
                                    )
                                }
                            }
                            GlassCard(
                                onClick = { showTeamPicker = true },
                                active = favs.isEmpty(),
                                shape = RoundedCornerShape(50),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Text(
                                    if (favs.isEmpty()) tl("Escolher meu time") else tl("Trocar time"),
                                    color = g.accent,
                                    fontWeight = FontWeight.SemiBold,
                                    textAlign = TextAlign.Center,
                                    modifier = Modifier.fillMaxWidth().padding(vertical = 14.dp),
                                )
                            }
                        }
                        else -> {
                            Box(
                                Modifier
                                    .size(56.dp)
                                    .clip(CircleShape)
                                    .background(g.accentSoft),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(Icons.Outlined.LocationOn, null, tint = g.accent, modifier = Modifier.size(28.dp))
                            }
                            Text(
                                tl("Clima da sua cidade"),
                                color = g.textPrimary,
                                fontSize = 26.sp,
                                fontWeight = FontWeight.Bold,
                            )
                            Text(
                                tl("Usamos a localização para mostrar o tempo exato da sua cidade e avisar de chuva forte. Também vamos pedir permissão para notificações de alertas e notícias."),
                                color = g.textSecondary,
                                fontSize = 15.sp,
                                lineHeight = 22.sp,
                            )
                            GlassCard(shape = RoundedCornerShape(16.dp), modifier = Modifier.fillMaxWidth()) {
                                Text(
                                    tl("Prefere escolher a cidade na mão? Dá para fazer isso direto no card do Clima."),
                                    color = g.textMuted,
                                    fontSize = 13.sp,
                                    modifier = Modifier.padding(14.dp),
                                )
                            }
                        }
                    }
                }

                // Setinha indicadora de rolagem quando existem mais categorias abaixo
                ScrollMoreHint(
                    visible = step == 0 && scrollState.canScrollForward,
                    modifier = Modifier.align(Alignment.BottomCenter),
                )
            }

            Spacer(Modifier.height(12.dp))
            if (step < 2) {
                val canContinue = step != 0 || Store.userInterests.value.isNotEmpty()
                Surface(
                    onClick = {
                        if (step == 0) {
                            saveName()
                            step = if (Store.hasSportsInterest()) 1 else 2
                        } else {
                            step = 2
                        }
                    },
                    enabled = canContinue,
                    shape = RoundedCornerShape(50),
                    color = if (canContinue) g.surfaceActive else g.surface,
                    border = BorderStroke(1.4.dp, if (canContinue) g.borderActive else g.border),
                    modifier = Modifier.fillMaxWidth().height(52.dp),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Text(
                            if (step == 1 && Store.favoriteTeams.value.isEmpty()) tl("Agora não") else tl("Continuar"),
                            color = if (canContinue) g.textPrimary else g.textMuted,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                }
            } else {
                Surface(
                    onClick = { onFinish(true) },
                    shape = RoundedCornerShape(50),
                    color = g.surfaceActive,
                    border = BorderStroke(1.4.dp, g.borderActive),
                    modifier = Modifier.fillMaxWidth().height(52.dp),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Text(
                            tl("Permitir e começar"),
                            color = g.textPrimary,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                }
                TextButton(onClick = { onFinish(false) }, modifier = Modifier.fillMaxWidth()) {
                    Text(tl("Agora não"), color = g.textMuted, textAlign = TextAlign.Center)
                }
            }
        }
    }
}
