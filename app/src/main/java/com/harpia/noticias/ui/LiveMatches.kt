package com.harpia.noticias.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.harpia.noticias.data.Api
import com.harpia.noticias.data.SportMatch
import kotlinx.coroutines.delay

/**
 * v0.12 — Placar ao vivo turbo.
 *
 * Lista de jogos que se atualiza sozinha enquanto a tela está visível:
 * ~20 s quando há jogo rolando, ~2 min quando não há (o Worker diz o intervalo em `refresh_s`).
 * Para quando o app vai para segundo plano e volta a buscar na hora em que o usuário retorna.
 * Se a rede falhar, mantém o último placar na tela em vez de apagar os cards.
 */
@Composable
fun rememberLiveMatches(enabled: Boolean = true): List<SportMatch> {
    var items by remember { mutableStateOf<List<SportMatch>>(emptyList()) }
    val lifecycleOwner = LocalLifecycleOwner.current
    if (enabled) {
        LaunchedEffect(Unit) {
            lifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
                while (true) {
                    val feed = runCatching { Api.sportsFeed() }.getOrNull()
                    if (feed != null) items = feed.items
                    val waitS = (feed?.refreshS ?: 30).coerceIn(15, 300)
                    delay(waitS * 1000L)
                }
            }
        }
    }
    return items
}
