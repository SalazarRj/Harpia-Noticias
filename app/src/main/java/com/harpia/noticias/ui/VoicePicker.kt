package com.harpia.noticias.ui

import android.content.Context
import android.content.Intent
import android.speech.tts.TextToSpeech
import android.speech.tts.Voice
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.RecordVoiceOver
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.harpia.noticias.data.Store

private val PT_MONTHS = arrayOf(
    "", "janeiro", "fevereiro", "março", "abril", "maio", "junho",
    "julho", "agosto", "setembro", "outubro", "novembro", "dezembro",
)

private val FULL_DATE_RE = Regex("""(\()?((?<![/\d])\d{1,2})/(\d{1,2})/(\d{4}|\d{2})(?![/\d])(\))?""")
private val SHORT_DATE_RE = Regex("""(\()?((?<![/\d])\d{1,2})/(\d{1,2})(?![/\d])(\))?""")

/**
 * v0.44 — Prepara texto para fala natural no TTS em português:
 * converte datas como (3/12) ou 03/12/2026 em "3 de dezembro" (evitando ler "3 doze avos").
 */
fun formatTextForSpeech(raw: String): String {
    if (raw.isBlank()) return ""
    var out = raw
    out = FULL_DATE_RE.replace(out) { m ->
        val openP = m.groupValues[1]
        val d = m.groupValues[2].toIntOrNull() ?: return@replace m.value
        val mo = m.groupValues[3].toIntOrNull() ?: return@replace m.value
        val yRaw = m.groupValues[4]
        val closeP = m.groupValues[5]
        if (d in 1..31 && mo in 1..12) {
            val y = if (yRaw.length == 2) "20$yRaw" else yRaw
            val dayStr = if (d == 1) "primeiro" else d.toString()
            val body = "$dayStr de ${PT_MONTHS[mo]} de $y"
            if (openP == "(" && closeP == ")") body else "$openP$body$closeP"
        } else m.value
    }
    out = SHORT_DATE_RE.replace(out) { m ->
        val openP = m.groupValues[1]
        val d = m.groupValues[2].toIntOrNull() ?: return@replace m.value
        val mo = m.groupValues[3].toIntOrNull() ?: return@replace m.value
        val closeP = m.groupValues[4]
        if (d in 1..31 && mo in 1..12) {
            val dayStr = if (d == 1) "primeiro" else d.toString()
            val body = "$dayStr de ${PT_MONTHS[mo]}"
            if (openP == "(" && closeP == ")") body else "$openP$body$closeP"
        } else m.value
    }
    return out
        .replace(Regex("""\s+([.,!?;:])"""), "$1")
        .replace(Regex("""\s+"""), " ")
        .trim()
}

/** Lista vozes instaladas no aparelho para o idioma atual, ordenadas das mais naturais primeiro. */
fun listDeviceVoices(engine: TextToSpeech?): List<Voice> {
    if (engine == null) return emptyList()
    val targetLang = I18n.ttsLocale().language
    val targetCountry = I18n.ttsLocale().country
    return runCatching {
        engine.voices.orEmpty()
            .filter { it.locale.language.equals(targetLang, ignoreCase = true) }
            .sortedByDescending { v ->
                var score = v.quality
                val n = v.name.lowercase()
                if (v.locale.country.equals(targetCountry, ignoreCase = true)) score += 120
                if (v.isNetworkConnectionRequired) score += 60 // vozes de rede costumam ser neurais/mais naturais
                if (n.contains("neural") || n.contains("wavenet") || n.contains("network")) score += 80
                score
            }
    }.getOrDefault(emptyList())
}

/** Aplica a voz salva pelo usuário ou a melhor voz natural disponível no aparelho. */
fun applySavedOrBestVoice(engine: TextToSpeech?, genderHint: String = Store.ttsVoiceGender.value): Voice? {
    if (engine == null) return null
    val voices = listDeviceVoices(engine)
    if (voices.isEmpty()) return null
    val saved = Store.preferredVoiceName.value
    if (saved.isNotBlank()) {
        voices.firstOrNull { it.name == saved }?.let { v ->
            runCatching { engine.voice = v }
            return v
        }
    }
    val best = voices.sortedByDescending { v ->
        var score = v.quality
        val n = v.name.lowercase()
        if (v.locale.country.equals(I18n.ttsLocale().country, ignoreCase = true)) score += 120
        if (v.isNetworkConnectionRequired) score += 60
        if (genderHint == "male" && (n.contains("-ptd-") || n.contains("-pte-") || n.contains("male"))) score += 90
        if (genderHint == "female" && (n.contains("-pta-") || n.contains("-ptc-") || n.contains("female"))) score += 90
        score
    }.first()
    runCatching { engine.voice = best }
    return best
}

fun friendlyVoiceLabel(v: Voice, idx: Int): Pair<String, String> {
    val n = v.name.lowercase()
    val genderTag = when {
        n.contains("-ptd-") || n.contains("-pte-") || n.contains("male") -> "Masculina"
        n.contains("-pta-") || n.contains("-ptc-") || n.contains("female") -> "Feminina"
        else -> ""
    }
    val qualityTag = when {
        v.quality >= Voice.QUALITY_VERY_HIGH -> "Alta qualidade"
        v.quality >= Voice.QUALITY_HIGH -> "Natural"
        else -> "Padrão"
    }
    val netTag = if (v.isNetworkConnectionRequired) "Online" else "Offline"
    val region = v.locale.country.ifBlank { v.locale.language.uppercase() }
    val title = listOf("Voz ${idx + 1}", genderTag.ifBlank { null }).filterNotNull().joinToString(" · ")
    val sub = "$qualityTag · $netTag · $region"
    return title to sub
}

private fun openTtsSettings(ctx: Context) {
    val install = Intent(TextToSpeech.Engine.ACTION_INSTALL_TTS_DATA).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    val settings = Intent("com.android.settings.TTS_SETTINGS").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    runCatching { ctx.startActivity(install) }.onFailure { runCatching { ctx.startActivity(settings) } }
}

@Composable
fun VoicePickerDialog(
    tts: TextToSpeech?,
    onDismiss: () -> Unit,
    onSelected: (Voice) -> Unit = {},
) {
    val context = LocalContext.current
    val voices = remember(tts) { listDeviceVoices(tts) }
    val savedName = Store.preferredVoiceName.value

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Outlined.RecordVoiceOver, null, tint = MaterialTheme.colorScheme.primary)
                Spacer(Modifier.width(8.dp))
                Text(tl("Escolher voz do celular"), fontWeight = FontWeight.Bold)
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    tl("Toque em uma voz ou em ▶ para ouvir e salvar. A voz escolhida vale para todo o app (áudio diário, matérias e Copiloto)."),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (voices.isEmpty()) {
                    Text(
                        tl("Nenhuma voz adicional encontrada. Baixe pacotes de voz de alta qualidade nas configurações do aparelho."),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                } else {
                    LazyColumn(
                        modifier = Modifier.fillMaxWidth().heightIn(max = 280.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        itemsIndexed(voices, key = { _, v -> v.name }) { idx, v ->
                            val selected = v.name == savedName || (savedName.isBlank() && idx == 0)
                            val (title, sub) = friendlyVoiceLabel(v, idx)
                            Surface(
                                onClick = {
                                    Store.setPreferredVoiceName(v.name)
                                    runCatching { tts?.voice = v }
                                    onSelected(v)
                                },
                                shape = RoundedCornerShape(14.dp),
                                color = if (selected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f) else LocalNewsColors.current.card,
                                border = BorderStroke(
                                    1.dp,
                                    if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
                                ),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Row(
                                    Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Column(Modifier.weight(1f)) {
                                        Text(title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        Text(sub, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                                    }
                                    IconButton(
                                        onClick = {
                                            Store.setPreferredVoiceName(v.name)
                                            runCatching {
                                                tts?.stop()
                                                tts?.voice = v
                                                tts?.setSpeechRate(Store.audioSpeed.value)
                                                tts?.speak("Olá! Esta é a voz escolhida para todo o app Harpia.", TextToSpeech.QUEUE_FLUSH, null, "preview_${v.name}")
                                            }
                                        },
                                        modifier = Modifier.size(34.dp),
                                    ) {
                                        Icon(Icons.Filled.PlayArrow, tl("Testar voz"), tint = MaterialTheme.colorScheme.primary)
                                    }
                                    if (selected) {
                                        Icon(Icons.Filled.CheckCircle, null, tint = Color(0xFF22C55E), modifier = Modifier.size(20.dp))
                                    }
                                }
                            }
                        }
                    }
                }
                OutlinedButton(
                    onClick = { openTtsSettings(context) },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp),
                ) {
                    Icon(Icons.Outlined.Download, null, Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(tl("Baixar vozes mais naturais"), fontSize = 12.sp)
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text(tl("Pronto")) }
        },
    )
}
