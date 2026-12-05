package com.harpia.noticias.ui

import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.os.Build
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.outlined.Article
import androidx.compose.material.icons.outlined.Cloud
import androidx.compose.material.icons.outlined.CurrencyExchange
import androidx.compose.material.icons.outlined.Headphones
import androidx.compose.material.icons.outlined.SportsSoccer
import androidx.compose.material.icons.outlined.TrendingUp
import androidx.compose.material.icons.outlined.Widgets
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.harpia.noticias.data.Store
import com.harpia.noticias.widget.AudioWidgetProvider
import com.harpia.noticias.widget.ConverterWidgetProvider
import com.harpia.noticias.widget.CopilotWidgetProvider
import com.harpia.noticias.widget.FinanceWidgetProvider
import com.harpia.noticias.widget.HarpiaWidgetProvider
import com.harpia.noticias.widget.HeadlinesWidgetProvider
import com.harpia.noticias.widget.ScoreWidgetProvider
import com.harpia.noticias.widget.WeatherWidgetProvider
import com.harpia.noticias.widget.WidgetStyleHelper

private data class WidgetCatalogItem(
    val id: String,
    val title: String,
    val sizeTag: String,
    val tier: String, // "free" | "pro" | "vip"
    val preview: String,
    val subtitle: String,
    val icon: ImageVector,
    val providerClass: Class<*>,
    val customizable: Boolean = false,
)

/**
 * v0.49 — Galeria & Estúdio de Widgets com diferenciação visual Gratuito / Pro ★ / VIP ★,
 * personalização de moedas/valor no Conversor e adição em 1 toque à tela inicial.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun WidgetGalleryScreen(
    onBack: () -> Unit,
    onPro: () -> Unit,
) {
    val g = glassPalette()
    val context = LocalContext.current
    val isPro = Store.isPro.value
    val isVip = Store.isVip()
    var filterTab by remember { mutableIntStateOf(0) } // 0=Todos, 1=Gratuitos, 2=Pro, 3=VIP
    var statusMsg by remember { mutableStateOf("") }
    var showConverterConfig by remember { mutableStateOf(false) }
    var showNewsConfig by remember { mutableStateOf(false) }

    val catalog = remember {
        listOf(
            WidgetCatalogItem(
                id = "harpia_main",
                title = "Harpia Notícias (Completo)",
                sizeTag = "4×2",
                tier = "free",
                preview = "Clima atual · Dólar & IBOV · Destaque do dia",
                subtitle = "Resumo completo na tela inicial com atualização automática",
                icon = Icons.Outlined.Widgets,
                providerClass = HarpiaWidgetProvider::class.java,
            ),
            WidgetCatalogItem(
                id = "weather",
                title = "Clima & Radar",
                sizeTag = "2×2",
                tier = "free",
                preview = "22°C · Chuva nas próximas horas",
                subtitle = "Temperatura da sua cidade e toque direto para o Radar",
                icon = Icons.Outlined.Cloud,
                providerClass = WeatherWidgetProvider::class.java,
            ),
            WidgetCatalogItem(
                id = "score",
                title = "Meu Time + Notícia",
                sizeTag = "4×2",
                tier = "free",
                preview = "Placar / próximo jogo + manchete recente do time",
                subtitle = "Acompanha o jogo ao vivo e destaca notícias novas do seu clube",
                icon = Icons.Outlined.SportsSoccer,
                providerClass = ScoreWidgetProvider::class.java,
            ),
            WidgetCatalogItem(
                id = "headlines",
                title = "Manchetes dos seus temas",
                sizeTag = "4×2",
                tier = "free",
                preview = "3 notícias filtradas pelos seus interesses",
                subtitle = "Mostra apenas os assuntos que você marcou no app",
                icon = Icons.Outlined.Article,
                providerClass = HeadlinesWidgetProvider::class.java,
                customizable = true,
            ),
            WidgetCatalogItem(
                id = "finance",
                title = "Finanças (4 ativos)",
                sizeTag = "4×2",
                tier = "pro",
                preview = "Dólar · Euro · Bitcoin · Ibovespa ao vivo",
                subtitle = "4 cotações com variação verde/vermelha e acesso rápido ao mercado",
                icon = Icons.Outlined.TrendingUp,
                providerClass = FinanceWidgetProvider::class.java,
            ),
            WidgetCatalogItem(
                id = "converter",
                title = "Conversor Rápido",
                sizeTag = "2×2",
                tier = "pro",
                preview = "100 USD / EUR / USDT / GBP em Reais",
                subtitle = "Escolha a moeda e o valor base para ver a conversão na hora",
                icon = Icons.Outlined.CurrencyExchange,
                providerClass = ConverterWidgetProvider::class.java,
                customizable = true,
            ),
            WidgetCatalogItem(
                id = "audio",
                title = "Player Harpia em 5 min",
                sizeTag = "3×1",
                tier = "pro",
                preview = "▶ Ouvir resumo do dia na sua voz salva",
                subtitle = "Atalho rápido para dar play no áudio diário sem procurar no app",
                icon = Icons.Outlined.Headphones,
                providerClass = AudioWidgetProvider::class.java,
            ),
            WidgetCatalogItem(
                id = "copilot",
                title = "Radar Copiloto VIP ★",
                sizeTag = "4×2",
                tier = "vip",
                preview = "Dólar perto da mínima 30d · Alertas proativos",
                subtitle = "Exibe o aviso mais importante do seu Copiloto direto na tela inicial",
                icon = Icons.Filled.AutoAwesome,
                providerClass = CopilotWidgetProvider::class.java,
            ),
        )
    }

    val shown = remember(catalog, filterTab) {
        when (filterTab) {
            1 -> catalog.filter { it.tier == "free" }
            2 -> catalog.filter { it.tier == "pro" }
            3 -> catalog.filter { it.tier == "vip" }
            else -> catalog
        }
    }

    fun pinWidget(item: WidgetCatalogItem) {
        if (Build.VERSION.SDK_INT >= 26) {
            val mgr = AppWidgetManager.getInstance(context)
            if (mgr.isRequestPinAppWidgetSupported) {
                val ok = mgr.requestPinAppWidget(ComponentName(context, item.providerClass), null, null)
                statusMsg = if (ok) "Confirme na janela do sistema para fixar \"${item.title}\"." else "Segure na tela inicial > Widgets > Harpia."
                return
            }
        }
        statusMsg = "Para adicionar: segure o dedo na tela inicial > Widgets > Harpia."
    }

    if (showConverterConfig) {
        val curSym = Store.widgetConverterSymbol.value
        val curAmt = Store.widgetConverterAmount.value
        AlertDialog(
            onDismissRequest = { showConverterConfig = false },
            title = { Text("Personalizar Conversor") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Moeda exibida no widget:", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        listOf("USD", "USDT", "EUR", "GBP", "BTC").forEach { sym ->
                            FilterChip(
                                selected = curSym == sym,
                                onClick = {
                                    Store.setWidgetConverter(sym, curAmt)
                                    ConverterWidgetProvider.refresh(context)
                                },
                                label = { Text(sym) },
                                shape = RoundedCornerShape(50),
                            )
                        }
                    }
                    Text("Valor base:", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf(1, 50, 100, 500, 1000).forEach { amt ->
                            FilterChip(
                                selected = curAmt == amt,
                                onClick = {
                                    Store.setWidgetConverter(curSym, amt)
                                    ConverterWidgetProvider.refresh(context)
                                },
                                label = { Text("$amt") },
                                shape = RoundedCornerShape(50),
                            )
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showConverterConfig = false }) { Text("Pronto") }
            },
        )
    }

    if (showNewsConfig) {
        val curTopic = Store.widgetNewsTopic.value
        AlertDialog(
            onDismissRequest = { showNewsConfig = false },
            title = { Text("Personalizar Widget de Notícias") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Escolha qual tema aparece nas manchetes do widget:", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        listOf("all" to "Meus temas", "brasil" to "Brasil", "economia" to "Economia", "esportes" to "Esportes", "tech" to "Tecnologia").forEach { (k, lbl) ->
                            FilterChip(
                                selected = curTopic == k,
                                onClick = {
                                    Store.setWidgetNewsTopic(k)
                                    HeadlinesWidgetProvider.refresh(context)
                                },
                                label = { Text(lbl) },
                                shape = RoundedCornerShape(50),
                            )
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showNewsConfig = false }) { Text("Pronto") }
            },
        )
    }

    GlassBackground {
        LazyColumn(
            Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 36.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onBack) {
                        Icon(Icons.Filled.ArrowBack, "Voltar", tint = g.textPrimary)
                    }
                    Column(Modifier.weight(1f)) {
                        Text("Galeria de Widgets", color = g.textPrimary, fontSize = 22.sp, fontWeight = FontWeight.Bold)
                        Text("${catalog.size} modelos · VIP inclui tudo do Pro ★", color = g.textMuted, fontSize = 12.sp)
                    }
                }
            }

            item {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    listOf("Todos", "Gratuitos", "Pro ★", "VIP ★").forEachIndexed { idx, lbl ->
                        FilterChip(
                            selected = filterTab == idx,
                            onClick = { filterTab = idx },
                            label = { Text(lbl, fontSize = 12.sp) },
                            shape = RoundedCornerShape(50),
                        )
                    }
                }
            }

            item {
                val curStyle = Store.widgetStyle.value
                val curFont = Store.widgetFontSize.value
                val themesLocked = !isPro && Store.proConfig.value.proWidgetThemes
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = LocalNewsColors.current.card,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("Estilo & Tamanho do Texto", color = g.textPrimary, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                            if (themesLocked) {
                                Text("Pro ★", color = Color(0xFF38BDF8), fontSize = 11.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            listOf("dark" to "Escuro Fosco", "glass" to "Vidro", "light" to "Claro").forEach { (k, lbl) ->
                                FilterChip(
                                    selected = curStyle == k,
                                    onClick = {
                                        if (themesLocked && k != "dark") {
                                            statusMsg = "Os estilos Vidro e Claro nos widgets são liberados no Pro ★ e VIP ★."
                                        } else {
                                            Store.setWidgetStyle(k)
                                            WidgetStyleHelper.refreshAll(context)
                                            statusMsg = "Estilo $lbl salvo para os seus widgets."
                                        }
                                    },
                                    label = { Text(lbl, fontSize = 11.sp) },
                                    shape = RoundedCornerShape(50),
                                )
                            }
                        }
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text("Texto:", color = g.textMuted, fontSize = 12.sp)
                            listOf("S" to "P", "M" to "M", "L" to "G").forEach { (k, lbl) ->
                                FilterChip(
                                    selected = curFont == k,
                                    onClick = {
                                        Store.setWidgetFontSize(k)
                                        WidgetStyleHelper.refreshAll(context)
                                        statusMsg = "Tamanho de fonte $lbl salvo para os widgets."
                                    },
                                    label = { Text(lbl, fontSize = 11.sp) },
                                    shape = RoundedCornerShape(50),
                                )
                            }
                        }
                    }
                }
            }

            if (statusMsg.isNotBlank()) {
                item {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = g.surfaceActive,
                        border = BorderStroke(1.dp, g.borderActive),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(statusMsg, color = g.textPrimary, fontSize = 12.sp, modifier = Modifier.padding(12.dp))
                    }
                }
            }

            items(shown, key = { it.id }) { item ->
                val unlocked = when (item.tier) {
                    "free" -> true
                    "pro" -> isPro // VIP também tem isPro = true!
                    "vip" -> isVip
                    else -> false
                }
                val accent = when (item.tier) {
                    "vip" -> Color(0xFFF59E0B)
                    "pro" -> Color(0xFF38BDF8)
                    else -> g.textMuted
                }
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = LocalNewsColors.current.card,
                    border = BorderStroke(1.dp, if (item.tier != "free") accent.copy(alpha = 0.55f) else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Surface(
                                shape = RoundedCornerShape(50),
                                color = accent.copy(alpha = 0.16f),
                                border = BorderStroke(1.dp, accent.copy(alpha = 0.45f)),
                            ) {
                                Text(
                                    when (item.tier) {
                                        "vip" -> "VIP ★ EXCLUSIVO"
                                        "pro" -> "PRO ★"
                                        else -> "GRATUITO"
                                    },
                                    color = if (item.tier == "free") g.textPrimary else accent,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                                )
                            }
                            Spacer(Modifier.width(8.dp))
                            Text(item.sizeTag, fontSize = 11.sp, color = g.textMuted)
                            Spacer(Modifier.weight(1f))
                            Icon(item.icon, null, tint = if (item.tier == "free") g.accent else accent, modifier = Modifier.size(20.dp))
                        }

                        Text(item.title, color = g.textPrimary, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(item.preview, color = g.textPrimary, fontSize = 12.sp, fontWeight = FontWeight.Medium, modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp))
                        }
                        Text(item.subtitle, color = g.textMuted, fontSize = 12.sp, lineHeight = 17.sp)

                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            if (unlocked) {
                                if (item.customizable) {
                                    Surface(
                                        onClick = { if (item.id == "headlines") showNewsConfig = true else showConverterConfig = true },
                                        shape = RoundedCornerShape(50),
                                        color = Color.Transparent,
                                        border = BorderStroke(1.dp, g.accent.copy(alpha = 0.6f)),
                                        modifier = Modifier.weight(1f),
                                    ) {
                                        Box(Modifier.padding(vertical = 10.dp), contentAlignment = Alignment.Center) {
                                            Text("Personalizar", color = g.accent, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                                        }
                                    }
                                }
                                Surface(
                                    onClick = { pinWidget(item) },
                                    shape = RoundedCornerShape(50),
                                    color = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.weight(1f),
                                ) {
                                    Box(Modifier.padding(vertical = 10.dp), contentAlignment = Alignment.Center) {
                                        Text("Adicionar à tela", color = MaterialTheme.colorScheme.onPrimary, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                                    }
                                }
                            } else {
                                Surface(
                                    onClick = onPro,
                                    shape = RoundedCornerShape(50),
                                    color = accent.copy(alpha = 0.2f),
                                    border = BorderStroke(1.dp, accent.copy(alpha = 0.65f)),
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Row(
                                        Modifier.padding(vertical = 10.dp),
                                        horizontalArrangement = Arrangement.Center,
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Icon(Icons.Filled.Lock, null, tint = accent, modifier = Modifier.size(15.dp))
                                        Spacer(Modifier.width(6.dp))
                                        Text(
                                            if (item.tier == "vip") "Conhecer plano VIP ★" else "Desbloquear no Pro ★",
                                            color = accent,
                                            fontSize = 13.sp,
                                            fontWeight = FontWeight.Bold,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
