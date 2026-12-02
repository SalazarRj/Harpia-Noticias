package com.harpia.noticias.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.harpia.noticias.data.ApiX
import com.harpia.noticias.data.Article
import com.harpia.noticias.data.Story

/*
 * v0.15 — Histórias: a mesma notícia contada por várias fontes, com resumo e "por que importa".
 */

object StoriesCache {
    var items by mutableStateOf<List<Story>>(emptyList())
    private var loadedAt = 0L

    suspend fun load(force: Boolean = false) {
        if (!force && items.isNotEmpty() && System.currentTimeMillis() - loadedAt < 10 * 60_000L) return
        val fresh = runCatching { ApiX.stories() }.getOrNull() ?: return
        items = fresh
        loadedAt = System.currentTimeMillis()
    }
}

@Composable
fun StoriesShelf(onOpenStory: (Story) -> Unit, modifier: Modifier = Modifier) {
    LaunchedEffect(Unit) { StoriesCache.load() }
    val stories = StoriesCache.items
    if (stories.isEmpty()) return
    Column(modifier) {
        Row(Modifier.padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Outlined.AutoAwesome, null, Modifier.size(18.dp), tint = MaterialTheme.colorScheme.primary)
            Spacer(Modifier.width(6.dp))
            Text(tl("Em várias fontes"), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
        }
        Text(
            tl("O mesmo fato contado por veículos diferentes, com resumo."),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 16.dp),
        )
        Spacer(Modifier.height(8.dp))
        LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            items(stories, key = { it.key }) { s -> StoryCard(s, onOpenStory) }
        }
    }
}

@Composable
private fun StoryCard(s: Story, onOpenStory: (Story) -> Unit) {
    Surface(onClick = { onOpenStory(s) }, shape = RoundedCornerShape(18.dp), color = LocalNewsColors.current.card, modifier = Modifier.width(270.dp)) {
        Column {
            if (s.image.isNotBlank()) {
                AsyncImage(
                    model = s.image,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxWidth().height(120.dp).clip(RoundedCornerShape(topStart = 18.dp, topEnd = 18.dp)),
                )
            }
            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    "${s.sourceCount} fontes · " + s.items.map { it.brand }.distinct().take(3).joinToString(", "),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(s.title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, maxLines = 3, overflow = TextOverflow.Ellipsis)
                if (s.summary.isNotBlank()) {
                    Text(s.summary, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 3, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StoryScreen(story: Story, onBack: () -> Unit, onOpen: (Article) -> Unit) {
    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(containerColor = LocalNewsColors.current.card),
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.Filled.ArrowBack, "Voltar") } },
                title = { Text(tf("%d fontes", story.sourceCount), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold) },
            )
        },
    ) { pad ->
        LazyColumn(
            Modifier.fillMaxSize().padding(pad),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            item(key = "head") {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (story.image.isNotBlank()) {
                        AsyncImage(
                            model = story.image,
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxWidth().height(190.dp).clip(RoundedCornerShape(20.dp)),
                        )
                    }
                    CategoryChip(story.category)
                    Text(story.title, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                }
            }
            if (story.summary.isNotBlank()) {
                item(key = "summary") {
                    Surface(shape = RoundedCornerShape(20.dp), color = LocalNewsColors.current.card, modifier = Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Outlined.AutoAwesome, null, Modifier.size(16.dp), tint = MaterialTheme.colorScheme.primary)
                                Spacer(Modifier.width(6.dp))
                                Text(tl("Resumo"), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                            }
                            Text(story.summary, style = MaterialTheme.typography.bodyMedium)
                            if (story.why.isNotBlank()) {
                                Spacer(Modifier.height(4.dp))
                                Text(tl("Por que importa"), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                                Text(story.why, style = MaterialTheme.typography.bodyMedium)
                            }
                            Text(
                                if (story.ai) "Resumo gerado automaticamente a partir das fontes abaixo. Confira os detalhes nas matérias." else "Trecho da matéria mais completa entre as fontes.",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
            item(key = "sources_title") { SectionTitle(tl("Como cada fonte contou")) }
            items(story.items, key = { "s_" + it.link }) { a -> CompactNewsCard(a, onOpen) }
            item(key = "bottom") { Box(Modifier.height(12.dp)) }
        }
    }
}
