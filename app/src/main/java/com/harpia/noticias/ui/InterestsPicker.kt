package com.harpia.noticias.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.SportsEsports
import androidx.compose.material.icons.filled.SportsSoccer
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.TrendingUp
import androidx.compose.material.icons.filled.Tv
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.DirectionsCar
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.Memory
import androidx.compose.material.icons.outlined.Movie
import androidx.compose.material.icons.outlined.MusicNote
import androidx.compose.material.icons.outlined.Public
import androidx.compose.material.icons.outlined.SportsEsports
import androidx.compose.material.icons.outlined.SportsSoccer
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.material.icons.outlined.TrendingUp
import androidx.compose.material.icons.outlined.Tv
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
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
    val icon: ImageVector,
    val selectedIcon: ImageVector,
)

val ALL_INTEREST_OPTIONS = listOf(
    InterestOption("Esportes", "⚽", "Futebol & Esportes", "Esportes", listOf("Esportes", "Futebol", "F1"), Icons.Outlined.SportsSoccer, Icons.Filled.SportsSoccer),
    InterestOption("Finanças", "📈", "Finanças & Mercado", "Finanças", listOf("Economia", "Mercados", "Finanças"), Icons.Outlined.TrendingUp, Icons.Filled.TrendingUp),
    InterestOption("Novelas & TV", "📺", "Novelas, TV & Famosos", "Novelas", listOf("Novelas & TV", "Entretenimento"), Icons.Outlined.Tv, Icons.Filled.Tv),
    InterestOption("Cinema", "🎬", "Cinema & Séries", "Cinema", listOf("Cinema", "Entretenimento"), Icons.Outlined.Movie, Icons.Filled.Movie),
    InterestOption("Games", "🎮", "Games", "Games", listOf("Games", "Tecnologia"), Icons.Outlined.SportsEsports, Icons.Filled.SportsEsports),
    InterestOption("Tecnologia", "💻", "Tecnologia & IA", "Tech", listOf("Tecnologia"), Icons.Outlined.Memory, Icons.Filled.Memory),
    InterestOption("Saúde", "🏥", "Saúde & Ciência", "Saúde", listOf("Ciência & Saúde", "Saúde"), Icons.Outlined.FavoriteBorder, Icons.Filled.Favorite),
    InterestOption("Carros", "🚗", "Carros & Motos", "Carros", listOf("Carros"), Icons.Outlined.DirectionsCar, Icons.Filled.DirectionsCar),
    InterestOption("Música", "🎵", "Música & Cultura", "Música", listOf("Música", "Entretenimento"), Icons.Outlined.MusicNote, Icons.Filled.MusicNote),
    InterestOption("Brasil", "📰", "Brasil & Mundo", "Brasil", listOf("Brasil", "Mundo", "Política"), Icons.Outlined.Public, Icons.Filled.Public),
)

/**
 * Combina os 10 temas base com qualquer categoria extra criada/ativada pelo Admin no Worker (/api/categories).
 */
fun dynamicInterestOptions(): List<InterestOption> {
    val covered = ALL_INTEREST_OPTIONS.flatMap { it.categories + it.id }.map { it.lowercase() }.toSet()
    val extras = Store.dynamicCategories.value
        .map { it.trim() }
        .filter { it.isNotBlank() && !it.equals("Geral", true) && it.lowercase() !in covered }
        .distinctBy { it.lowercase() }
        .map { cat ->
            InterestOption(
                id = cat,
                emoji = "🏷️",
                label = cat,
                shortTab = cat.take(10),
                categories = listOf(cat),
                icon = Icons.Outlined.AutoAwesome,
                selectedIcon = Icons.Filled.AutoAwesome,
            )
        }
    return ALL_INTEREST_OPTIONS + extras
}

@Composable
fun InterestsSelectorList() {
    val selected = Store.userInterests.value
    val favId = Store.favoriteInterest.value
    val options = dynamicInterestOptions()

    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        options.forEach { opt ->
            val isSel = opt.id in selected
            val isFav = favId == opt.id
            val canStar = opt.id != "Esportes" && opt.id != "Finanças"
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                FilterChip(
                    selected = isSel,
                    onClick = { Store.toggleUserInterest(opt.id) },
                    leadingIcon = {
                        Icon(
                            if (isSel) Icons.Filled.Check else opt.icon,
                            null,
                            Modifier.size(16.dp),
                        )
                    },
                    label = {
                        Text(
                            "${opt.emoji} ${opt.label}",
                            fontSize = 12.sp,
                            fontWeight = if (isSel) FontWeight.SemiBold else FontWeight.Normal,
                        )
                    },
                    shape = RoundedCornerShape(50),
                    modifier = Modifier.weight(1f),
                )
                if (canStar) {
                    IconButton(
                        onClick = { Store.setFavoriteInterest(opt.id) },
                        modifier = Modifier.size(36.dp),
                    ) {
                        Icon(
                            imageVector = if (isFav) Icons.Filled.Star else Icons.Outlined.StarBorder,
                            contentDescription = "Fixar na barra inferior",
                            tint = if (isFav) Color(0xFFF59E0B) else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f),
                            modifier = Modifier.size(20.dp),
                        )
                    }
                } else {
                    Spacer(Modifier.width(36.dp))
                }
            }
        }
        Spacer(Modifier.height(4.dp))
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = LocalNewsColors.current.card,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)),
            modifier = Modifier.fillMaxWidth(),
        ) {
            val favOpt = options.firstOrNull { it.id == favId }
            val info = buildString {
                if (favOpt != null) appendLine("⭐ Barra inferior: ${favOpt.emoji} ${favOpt.shortTab} fixada.")
                else appendLine("⭐ Toque na estrela ao lado de uma categoria para criar 1 atalho na barra inferior.")
                if (!Store.hasSportsInterest()) appendLine("• Futebol oculto da Home e da barra.")
                if (!Store.hasFinanceInterest()) appendLine("• Finanças ocultas da Home e da barra.")
            }.trim()
            Text(
                info,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(10.dp),
            )
        }
    }
}

@Composable
fun InterestsPickerDialog(onDismiss: () -> Unit) {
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
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    tl("Marque o que você acompanha na Home e toque na ⭐ para fixar 1 categoria favorita na barra inferior."),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                InterestsSelectorList()
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text(tl("Aplicar")) }
        },
    )
}
