package com.harpia.noticias.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.harpia.noticias.data.Store

data class InterestOption(
    val id: String,
    val emoji: String,
    val label: String,
    val shortTab: String,
    val categories: List<String>,
)

val ALL_INTEREST_OPTIONS = listOf(
    InterestOption("Esportes", "⚽", "Futebol & Esportes", "Esportes", listOf("Esportes", "Futebol", "F1")),
    InterestOption("Finanças", "📈", "Finanças & Mercado", "Finanças", listOf("Economia", "Mercados", "Finanças")),
    InterestOption("Novelas & TV", "📺", "Novelas, TV & Famosos", "Novelas", listOf("Novelas & TV", "Entretenimento")),
    InterestOption("Cinema", "🎬", "Cinema & Séries", "Cinema", listOf("Cinema", "Entretenimento")),
    InterestOption("Games", "🎮", "Games", "Games", listOf("Games", "Tecnologia")),
    InterestOption("Tecnologia", "💻", "Tecnologia & IA", "Tech", listOf("Tecnologia")),
    InterestOption("Saúde", "🏥", "Saúde & Ciência", "Saúde", listOf("Ciência & Saúde", "Saúde")),
    InterestOption("Carros", "🚗", "Carros & Motos", "Carros", listOf("Carros")),
    InterestOption("Música", "🎵", "Música & Cultura", "Música", listOf("Música", "Entretenimento")),
    InterestOption("Brasil", "📰", "Brasil & Mundo", "Brasil", listOf("Brasil", "Mundo", "Política")),
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun InterestsPickerDialog(onDismiss: () -> Unit) {
    val selected = Store.userInterests.value

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Filled.AutoAwesome, null, tint = MaterialTheme.colorScheme.primary)
                Spacer(Modifier.width(8.dp))
                Text(tl("Monte o app do seu jeito"), fontWeight = FontWeight.Bold)
            }
        },
        text = {
            Column(
                Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(
                    tl("Escolha o que você gosta de acompanhar. A Home e as abas se adaptam na hora — e você pode mudar quando quiser."),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    ALL_INTEREST_OPTIONS.forEach { opt ->
                        val isSel = opt.id in selected
                        FilterChip(
                            selected = isSel,
                            onClick = { Store.toggleUserInterest(opt.id) },
                            leadingIcon = if (isSel) {
                                { Icon(Icons.Filled.Check, null, Modifier.size(16.dp)) }
                            } else null,
                            label = { Text("${opt.emoji} ${opt.label}", fontSize = 12.sp, fontWeight = if (isSel) FontWeight.SemiBold else FontWeight.Normal) },
                            shape = RoundedCornerShape(50),
                        )
                    }
                }
                Spacer(Modifier.height(2.dp))
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = LocalNewsColors.current.card,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    val info = buildString {
                        if (!Store.hasSportsInterest()) append("• Futebol oculto da Home e da barra.\n")
                        if (!Store.hasFinanceInterest()) append("• Finanças ocultas da Home e da barra.\n")
                        append("• Suas categorias escolhidas ganham destaque nas abas e na Home.")
                    }
                    Text(
                        info,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(10.dp),
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text(tl("Aplicar")) }
        },
    )
}
