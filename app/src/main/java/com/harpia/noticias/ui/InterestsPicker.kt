package com.harpia.noticias.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material.icons.filled.Eco
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Flight
import androidx.compose.material.icons.filled.Restaurant
import androidx.compose.material.icons.filled.RocketLaunch
import androidx.compose.material.icons.filled.Work
import androidx.compose.material.icons.filled.KeyboardArrowDown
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
import androidx.compose.material.icons.outlined.Eco
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.Flight
import androidx.compose.material.icons.outlined.Restaurant
import androidx.compose.material.icons.outlined.RocketLaunch
import androidx.compose.material.icons.outlined.WorkOutline
import androidx.compose.material.icons.outlined.Memory
import androidx.compose.material.icons.outlined.Movie
import androidx.compose.material.icons.outlined.MusicNote
import androidx.compose.material.icons.outlined.Public
import androidx.compose.material.icons.outlined.SportsEsports
import androidx.compose.material.icons.outlined.SportsSoccer
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.material.icons.outlined.TrendingUp
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Tv
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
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
    InterestOption("Saúde", "🏥", "Saúde & Medicina", "Saúde", listOf("Ciência & Saúde", "Saúde"), Icons.Outlined.FavoriteBorder, Icons.Filled.Favorite),
    InterestOption("Carros", "🚗", "Carros & Motos", "Carros", listOf("Carros"), Icons.Outlined.DirectionsCar, Icons.Filled.DirectionsCar),
    InterestOption("Música", "🎵", "Música & Cultura", "Música", listOf("Música", "Entretenimento"), Icons.Outlined.MusicNote, Icons.Filled.MusicNote),
    InterestOption("Brasil", "📰", "Brasil & Mundo", "Brasil", listOf("Brasil", "Mundo", "Política"), Icons.Outlined.Public, Icons.Filled.Public),
    InterestOption("Astronomia", "🔭", "Astronomia & Espaço", "Espaço", listOf("Astronomia", "Ciência & Saúde"), Icons.Outlined.RocketLaunch, Icons.Filled.RocketLaunch),
    InterestOption("Viagens", "✈️", "Viagens & Turismo", "Viagens", listOf("Viagens"), Icons.Outlined.Flight, Icons.Filled.Flight),
    InterestOption("Gastronomia", "🍽️", "Gastronomia", "Culinária", listOf("Gastronomia"), Icons.Outlined.Restaurant, Icons.Filled.Restaurant),
    InterestOption("Agro", "🌱", "Agro & Natureza", "Agro", listOf("Agro"), Icons.Outlined.Eco, Icons.Filled.Eco),
    InterestOption("Carreira", "💼", "Carreira & Negócios", "Carreira", listOf("Carreira", "Economia"), Icons.Outlined.WorkOutline, Icons.Filled.Work),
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
    val collator = java.text.Collator.getInstance(java.util.Locale("pt", "BR")).apply {
        strength = java.text.Collator.PRIMARY
    }
    return (ALL_INTEREST_OPTIONS + extras).sortedWith { a, b -> collator.compare(a.label, b.label) }
}

/**
 * v0.39 — Lista Glassmorphism de interesses com ícone único limpo, destaque ciano nos marcados,
 * estrela dourada na categoria fixada na barra inferior e legenda resumida.
 */
internal fun String.foldAccents(): String =
    java.text.Normalizer.normalize(this, java.text.Normalizer.Form.NFD)
        .replace(Regex("""\p{Mn}+"""), "")
        .lowercase()

@Composable
fun InterestsSelectorList(showInfoCard: Boolean = true) {
    val g = glassPalette()
    val orderList = Store.userInterestsOrder.value
    val favId = Store.favoriteInterest.value
    val options = remember(Store.dynamicCategories.value) { dynamicInterestOptions() }
    var query by remember { mutableStateOf("") }
    val shown = remember(options, query) {
        val q = query.trim().foldAccents()
        if (q.isBlank()) options
        else options.filter { opt ->
            opt.label.foldAccents().contains(q) ||
                opt.id.foldAccents().contains(q) ||
                opt.categories.any { it.foldAccents().contains(q) }
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedTextField(
            value = query,
            onValueChange = { query = it.take(40) },
            singleLine = true,
            placeholder = { Text(tl("Pesquisar categoria..."), fontSize = 13.sp, color = g.textMuted) },
            leadingIcon = { Icon(Icons.Outlined.Search, null, tint = g.textMuted, modifier = Modifier.size(18.dp)) },
            shape = RoundedCornerShape(14.dp),
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = g.accent,
                unfocusedBorderColor = g.border,
                focusedContainerColor = g.surface,
                unfocusedContainerColor = g.surface,
                focusedTextColor = g.textPrimary,
                unfocusedTextColor = g.textPrimary,
            ),
            modifier = Modifier.fillMaxWidth(),
        )
        if (shown.isEmpty()) {
            Text(
                tl("Nenhuma categoria encontrada para essa busca."),
                color = g.textMuted,
                fontSize = 13.sp,
                modifier = Modifier.padding(vertical = 8.dp),
            )
        }
        shown.forEach { opt ->
            val orderPos = orderList.indexOf(opt.id)
            val isSel = orderPos >= 0
            val isFav = favId == opt.id
            val canStar = opt.id != "Esportes" && opt.id != "Finanças"

            Surface(
                onClick = { Store.toggleUserInterest(opt.id) },
                shape = RoundedCornerShape(16.dp),
                color = if (isSel) g.surfaceActive else g.surface,
                border = BorderStroke(if (isSel) 1.3.dp else 1.dp, if (isSel) g.borderActive else g.border),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 12.dp, end = 6.dp, top = 11.dp, bottom = 11.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (isSel) {
                        Box(
                            Modifier
                                .size(22.dp)
                                .clip(CircleShape)
                                .background(g.accentSoft)
                                .border(1.dp, g.borderActive, CircleShape),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                "${orderPos + 1}",
                                color = g.accent,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                            )
                        }
                        Spacer(Modifier.width(8.dp))
                    }
                    Icon(
                        imageVector = if (isSel) opt.selectedIcon else opt.icon,
                        contentDescription = null,
                        tint = if (isSel) g.accent else g.textSecondary,
                        modifier = Modifier.size(20.dp),
                    )
                    Spacer(Modifier.width(10.dp))
                    Text(
                        text = opt.label,
                        color = if (isSel) g.textPrimary else g.textSecondary,
                        fontSize = 14.sp,
                        fontWeight = if (isSel) FontWeight.SemiBold else FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    if (isSel) {
                        Icon(
                            imageVector = Icons.Filled.Check,
                            contentDescription = "Selecionado",
                            tint = g.accent,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                    if (canStar) {
                        Spacer(Modifier.width(4.dp))
                        IconButton(
                            onClick = { Store.setFavoriteInterest(opt.id) },
                            modifier = Modifier.size(34.dp),
                        ) {
                            Icon(
                                imageVector = if (isFav) Icons.Filled.Star else Icons.Outlined.StarBorder,
                                contentDescription = "Fixar na barra inferior",
                                tint = if (isFav) g.gold else g.textMuted.copy(alpha = 0.7f),
                                modifier = Modifier.size(20.dp),
                            )
                        }
                    } else {
                        Spacer(Modifier.width(10.dp))
                    }
                }
            }
        }
        if (showInfoCard) {
            Spacer(Modifier.height(2.dp))
            GlassCard(
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                val favOpt = options.firstOrNull { it.id == favId }
                val info = buildString {
                    if (favOpt != null) appendLine("★ Barra inferior: ${favOpt.shortTab} fixada.")
                    else appendLine("★ Toque na estrela ao lado de uma categoria para criar 1 atalho na barra inferior.")
                    if (!Store.hasSportsInterest()) appendLine("• Futebol oculto da Home e da barra.")
                    if (!Store.hasFinanceInterest()) appendLine("• Finanças ocultas da Home e da barra.")
                }.trim()
                Text(
                    info,
                    style = MaterialTheme.typography.labelSmall,
                    color = g.textMuted,
                    modifier = Modifier.padding(12.dp),
                )
            }
        }
    }
}

/**
 * Indicador visual de rolagem (fade + setinha para baixo) enquanto houver mais categorias abaixo.
 */
@Composable
fun ScrollMoreHint(visible: Boolean, modifier: Modifier = Modifier) {
    val g = glassPalette()
    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(),
        exit = fadeOut(),
        modifier = modifier,
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(Brush.verticalGradient(listOf(Color.Transparent, g.bgMid.copy(alpha = 0.92f))))
                .padding(top = 18.dp, bottom = 4.dp),
            contentAlignment = Alignment.BottomCenter,
        ) {
            Row(
                Modifier
                    .clip(CircleShape)
                    .background(g.surfaceElevated)
                    .border(1.dp, g.borderActive, CircleShape)
                    .padding(horizontal = 10.dp, vertical = 3.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                Icon(
                    Icons.Filled.KeyboardArrowDown,
                    contentDescription = "Role para ver mais categorias",
                    tint = g.accent,
                    modifier = Modifier.size(16.dp),
                )
                Text(
                    tl("Mais categorias"),
                    color = g.accent,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                )
            }
        }
    }
}

@Composable
fun InterestsPickerDialog(onDismiss: () -> Unit) {
    val g = glassPalette()
    val scrollState = rememberScrollState()

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(
            shape = RoundedCornerShape(26.dp),
            color = g.bgMid.copy(alpha = 0.96f),
            border = BorderStroke(1.dp, g.borderActive.copy(alpha = 0.55f)),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp, vertical = 24.dp),
        ) {
            Column(Modifier.padding(20.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        Modifier
                            .size(34.dp)
                            .clip(CircleShape)
                            .background(g.accentSoft),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(Icons.Filled.AutoAwesome, null, tint = g.accent, modifier = Modifier.size(18.dp))
                    }
                    Spacer(Modifier.width(10.dp))
                    Text(
                        tl("Monte o app do seu jeito"),
                        color = g.textPrimary,
                        fontSize = 19.sp,
                        fontWeight = FontWeight.Bold,
                    )
                }
                Spacer(Modifier.height(6.dp))
                Text(
                    tl("Marque na ordem que quiser ver na Home (1, 2, 3...) e fixe 1 favorita com ★ na barra inferior."),
                    color = g.textMuted,
                    fontSize = 12.sp,
                    lineHeight = 17.sp,
                )
                Spacer(Modifier.height(14.dp))

                Box(
                    Modifier
                        .fillMaxWidth()
                        .heightIn(max = 420.dp),
                ) {
                    Column(
                        Modifier
                            .fillMaxWidth()
                            .verticalScroll(scrollState)
                            .padding(bottom = 26.dp),
                    ) {
                        InterestsSelectorList(showInfoCard = true)
                    }
                    ScrollMoreHint(
                        visible = scrollState.canScrollForward,
                        modifier = Modifier.align(Alignment.BottomCenter),
                    )
                }

                Spacer(Modifier.height(14.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    Surface(
                        onClick = onDismiss,
                        shape = RoundedCornerShape(50),
                        color = g.surfaceActive,
                        border = BorderStroke(1.2.dp, g.borderActive),
                    ) {
                        Text(
                            tl("Aplicar"),
                            color = g.textPrimary,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(horizontal = 24.dp, vertical = 10.dp),
                        )
                    }
                }
            }
        }
    }
}
