package com.harpia.noticias.ui

import android.content.ClipboardManager
import android.content.Context
import android.os.Build
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.harpia.noticias.data.Api
import com.harpia.noticias.data.Store

/*
 * v0.17 — Convite VIP por link.
 * O link /convite/CODIGO baixa o APK e copia o código. Depois:
 *  - o botão "Já instalei — ativar" abre harpianoticias://vip?code=... → ativa direto; ou
 *  - ao abrir o app, ele acha o código copiado e pergunta se quer ativar.
 */
object VipInvite {
    private val CODE_RE = Regex("HRPA-[A-Z0-9]{4}-[A-Z0-9]{4}-[A-Z0-9]{4}", RegexOption.IGNORE_CASE)

    fun extract(text: String?): String? = text?.let { CODE_RE.find(it)?.value?.uppercase() }

    /** Código VIP na área de transferência que ainda não foi oferecido. */
    fun fromClipboard(context: Context): String? {
        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return null
        val clip = runCatching { cm.primaryClip }.getOrNull() ?: return null
        if (clip.itemCount == 0) return null
        val text = runCatching { clip.getItemAt(0).coerceToText(context)?.toString() }.getOrNull()
        val code = extract(text) ?: return null
        val prefs = context.getSharedPreferences("vip_invite", Context.MODE_PRIVATE)
        if (prefs.getString("offered", "") == code) return null
        prefs.edit().putString("offered", code).apply()
        return code
    }

    fun deviceLabel(): String = "${Build.MANUFACTURER} ${Build.MODEL}".trim()
}

@Composable
fun VipActivationDialog(code: String, askFirst: Boolean, onClose: () -> Unit) {
    var confirmed by remember { mutableStateOf(!askFirst) }
    var working by remember { mutableStateOf(false) }
    var done by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf("") }
    var planLabel by remember { mutableStateOf("VIP") }
    var attempt by remember { mutableIntStateOf(0) }

    LaunchedEffect(confirmed, attempt) {
        if (!confirmed || done) return@LaunchedEffect
        working = true
        error = ""
        val res = runCatching { Api.activatePro(code, Store.deviceId(), VipInvite.deviceLabel()) }.getOrNull()
        working = false
        if (res != null && res.ok && res.token.isNotBlank()) {
            Store.saveProSession(res.token, res.email, res.expiresAt, res.plan)
            planLabel = if (res.plan.equals("vip", true)) "VIP" else "Pro"
            done = true
        } else {
            error = res?.error?.ifBlank { null } ?: tl("Não foi possível ativar agora. Verifique a internet e tente de novo.")
        }
    }

    AlertDialog(
        onDismissRequest = { if (!working) onClose() },
        title = {
            Text(
                when {
                    done -> "⭐ $planLabel ativado!"
                    !confirmed -> "Convite VIP encontrado"
                    else -> "Ativando seu acesso…"
                },
                fontWeight = FontWeight.Bold,
            )
        },
        text = {
            Column {
                when {
                    done -> Text(tl("Tudo liberado: placar ao vivo com alerta de gol, resumo diário completo, bolões e alertas ilimitados. Aproveite!"))
                    !confirmed -> Text("Encontramos o código $code copiado no seu celular. Quer ativar seu acesso agora?")
                    working -> CircularProgressIndicator(Modifier.size(28.dp))
                    else -> {}
                }
                if (error.isNotBlank()) {
                    Spacer(Modifier.height(8.dp))
                    Text(error, color = MaterialTheme.colorScheme.error, fontSize = 13.sp)
                }
            }
        },
        confirmButton = {
            when {
                done -> Button(onClick = onClose) { Text(tl("Começar")) }
                !confirmed -> Button(onClick = { confirmed = true }) { Text(tl("Ativar")) }
                error.isNotBlank() -> Button(onClick = { error = ""; attempt++ }) { Text(tl("Tentar de novo")) }
                else -> {}
            }
        },
        dismissButton = {
            if (!working && !done) TextButton(onClick = onClose) { Text(if (!confirmed) tl("Agora não") else tl("Fechar")) }
        },
    )
}
