package com.harpia.noticias.ui

import android.annotation.SuppressLint
import android.graphics.Color as AndroidColor
import android.webkit.WebChromeClient
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Radar
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material.icons.outlined.LocationOn
import androidx.compose.material.icons.outlined.WaterDrop
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.harpia.noticias.data.HourlyForecast
import com.harpia.noticias.data.Store
import com.harpia.noticias.data.Weather
import java.text.SimpleDateFormat
import java.util.Locale

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun WeatherDetailScreen(
    weather: Weather?,
    lat: Double?,
    lon: Double?,
    onBack: () -> Unit,
) {
    val city = Store.manualCity.value.ifBlank { "Sua localização" }
    val effLat = lat ?: -22.7592
    val effLon = lon ?: -43.4511
    var radarMode by remember { mutableStateOf("radar") } // radar | satellite

    val gradientColors = when {
        weather == null -> listOf(Color(0xFF1A2A44), Color(0xFF0E1624))
        weather.icon == "storm" || weather.icon == "rain" -> listOf(Color(0xFF233246), Color(0xFF142133), Color(0xFF0D1623))
        !weather.isDay -> listOf(Color(0xFF121C36), Color(0xFF0B1120))
        weather.icon == "clear" -> listOf(Color(0xFF1E56A0), Color(0xFF15386B), Color(0xFF0F2342))
        else -> listOf(Color(0xFF28466E), Color(0xFF172A45), Color(0xFF0E1828))
    }

    Box(
        Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(gradientColors))
            .statusBarsPadding()
            .navigationBarsPadding(),
    ) {
        LazyColumn(
            Modifier.fillMaxSize(),
            contentPadding = PaddingValues(bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            item {
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IconButton(onClick = onBack) {
                        Icon(Icons.Filled.ArrowBack, "Voltar", tint = Color.White)
                    }
                    Icon(Icons.Outlined.LocationOn, null, tint = Color.White.copy(alpha = 0.9f), modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(city, color = Color.White, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
                }
            }

            item {
                Column(Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 4.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            weather?.let { "${it.temp}°" } ?: "--°",
                            color = Color.White,
                            fontSize = 68.sp,
                            fontWeight = FontWeight.Light,
                        )
                        Spacer(Modifier.weight(1f))
                        WeatherArt(weather?.icon ?: "partly", weather?.isDay ?: true)
                    }
                    Text(
                        weather?.description ?: "Carregando previsão...",
                        color = Color.White,
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Medium,
                    )
                    if (weather != null) {
                        Spacer(Modifier.height(4.dp))
                        Text(
                            "↑ ${weather.max}° / ↓ ${weather.min}° · Sensação térmica de ${weather.feels}°",
                            color = Color.White.copy(alpha = 0.82f),
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    }
                }
            }

            weather?.alert?.let { al ->
                item {
                    val bg = when (al.level) {
                        "severe" -> Color(0x55E53935)
                        "heat" -> Color(0x55FB8C00)
                        else -> Color(0x55FBC02D)
                    }
                    val fg = when (al.level) {
                        "severe" -> Color(0xFFFF8A80)
                        "heat" -> Color(0xFFFFCC80)
                        else -> Color(0xFFFFE082)
                    }
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = bg,
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                    ) {
                        Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Filled.Warning, null, tint = fg, modifier = Modifier.size(20.dp))
                            Spacer(Modifier.width(10.dp))
                            Column {
                                Text(al.title, color = fg, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                                Text(al.message, color = Color.White.copy(alpha = 0.92f), fontSize = 12.sp)
                            }
                        }
                    }
                }
            }

            if (weather != null && weather.hourly.isNotEmpty()) {
                item {
                    Surface(
                        shape = RoundedCornerShape(22.dp),
                        color = Color(0x330A1322),
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                    ) {
                        Column(Modifier.padding(16.dp)) {
                            Text(
                                "${weather.description}. Mínima de ${weather.min}°C.",
                                color = Color.White,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 14.sp,
                            )
                            Spacer(Modifier.height(14.dp))
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                                items(weather.hourly) { h ->
                                    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.width(48.dp)) {
                                        Text(h.time, color = Color.White.copy(alpha = 0.8f), fontSize = 12.sp)
                                        Spacer(Modifier.height(6.dp))
                                        Text(weatherEmoji(h.icon), fontSize = 20.sp)
                                        Spacer(Modifier.height(4.dp))
                                        Text("${h.rain}%", color = Color(0xFF93C5FD), fontSize = 11.sp)
                                        Spacer(Modifier.height(4.dp))
                                        Text("${h.temp}°", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                                    }
                                }
                            }
                            Spacer(Modifier.height(12.dp))
                            HourlyTempCurve(weather.hourly.take(8), Modifier.fillMaxWidth().height(42.dp))
                        }
                    }
                }

                item {
                    Surface(
                        shape = RoundedCornerShape(22.dp),
                        color = Color(0x330A1322),
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                    ) {
                        Column(Modifier.padding(16.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Outlined.WaterDrop, null, tint = Color(0xFF60A5FA), modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(tl("Probabilidade de chuva por hora"), color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                            }
                            Spacer(Modifier.height(14.dp))
                            val bars = weather.hourly.take(8)
                            Row(
                                Modifier.fillMaxWidth().height(96.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.Bottom,
                            ) {
                                bars.forEach { h ->
                                    val frac = (h.rain.coerceIn(0, 100) / 100f).coerceAtLeast(0.06f)
                                    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.weight(1f)) {
                                        Text("${h.rain}%", color = Color(0xFF93C5FD), fontSize = 10.sp)
                                        Spacer(Modifier.height(4.dp))
                                        Box(
                                            Modifier
                                                .width(18.dp)
                                                .height((60 * frac).dp)
                                                .clip(RoundedCornerShape(topStart = 6.dp, topEnd = 6.dp))
                                                .background(Brush.verticalGradient(listOf(Color(0xFF60A5FA), Color(0xFF2563EB).copy(alpha = 0.45f)))),
                                        )
                                        Spacer(Modifier.height(4.dp))
                                        Text(h.time.take(2) + "h", color = Color.White.copy(alpha = 0.7f), fontSize = 10.sp)
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Live Animated Storm Radar (Leaflet 2D + CartoDB Dark + RainViewer API — nunca fica branco!)
            item {
                Surface(
                    shape = RoundedCornerShape(22.dp),
                    color = Color(0x330A1322),
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                ) {
                    Column(Modifier.padding(16.dp)) {
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Filled.Radar, null, tint = Color(0xFF38BDF8), modifier = Modifier.size(20.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(tl("Radar de Tempestade ao vivo"), color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = 15.sp, modifier = Modifier.weight(1f))
                        }
                        Spacer(Modifier.height(8.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf("radar" to "Chuva / Tempestade", "satellite" to "Satélite / Nuvens").forEach { (key, lbl) ->
                                FilterChip(
                                    selected = radarMode == key,
                                    onClick = { radarMode = key },
                                    label = { Text(tl(lbl), fontSize = 12.sp) },
                                    shape = RoundedCornerShape(50),
                                )
                            }
                        }
                        Spacer(Modifier.height(10.dp))
                        // v0.18 — mapa nativo (sem WebView): fundo CARTO + chuva RainViewer / satélite NOAA
                        NativeRadarMap(
                            lat = effLat,
                            lon = effLon,
                            mode = radarMode,
                            windSpeedKmh = weather?.windSpeed ?: 0.0,
                            windDirDeg = weather?.windDir ?: 0.0,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(340.dp)
                                .clip(RoundedCornerShape(16.dp)),
                        )
                    }
                }
            }

            if (weather != null && weather.daily.isNotEmpty()) {
                item {
                    Surface(
                        shape = RoundedCornerShape(22.dp),
                        color = Color(0x330A1322),
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                    ) {
                        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text(tl("Próximos 7 dias"), color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
                            weather.daily.forEachIndexed { idx, day ->
                                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                    Text(formatDayLabel(day.date, idx), color = Color.White, fontWeight = FontWeight.Medium, fontSize = 13.sp, modifier = Modifier.width(86.dp))
                                    Text(weatherEmoji(day.icon), fontSize = 18.sp)
                                    Spacer(Modifier.width(8.dp))
                                    Text("${day.rain}%", color = Color(0xFF93C5FD), fontSize = 12.sp, modifier = Modifier.width(38.dp))
                                    Text(day.description, color = Color.White.copy(alpha = 0.78f), fontSize = 12.sp, maxLines = 1, modifier = Modifier.weight(1f))
                                    Text("${day.min}° / ${day.max}°", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun formatDayLabel(isoDate: String, index: Int): String {
    if (index == 0) return "Hoje"
    if (index == 1) return "Amanhã"
    return runCatching {
        val dt = SimpleDateFormat("yyyy-MM-dd", Locale.US).parse(isoDate)
        val out = SimpleDateFormat("EEE dd/MM", Locale("pt", "BR")).format(dt!!)
        out.replaceFirstChar { it.uppercase() }
    }.getOrDefault(isoDate)
}


@Composable
private fun HourlyTempCurve(items: List<HourlyForecast>, modifier: Modifier = Modifier) {
    if (items.size < 2) return
    val minT = items.minOf { it.temp }.toFloat()
    val maxT = items.maxOf { it.temp }.toFloat()
    val span = (maxT - minT).coerceAtLeast(1f)
    Canvas(modifier) {
        val w = size.width
        val h = size.height
        val pad = 12f
        val step = (w - pad * 2) / (items.size - 1)
        val pts = items.mapIndexed { i, it ->
            val x = pad + i * step
            val y = h - pad - ((it.temp - minT) / span) * (h - pad * 2)
            Offset(x, y)
        }
        val path = Path().apply {
            moveTo(pts.first().x, pts.first().y)
            for (i in 1 until pts.size) {
                val prev = pts[i - 1]
                val cur = pts[i]
                val cx = (prev.x + cur.x) / 2f
                cubicTo(cx, prev.y, cx, cur.y, cur.x, cur.y)
            }
        }
        drawPath(path, color = Color(0xFFFDE047), style = Stroke(width = 4f, cap = StrokeCap.Round))
        pts.forEach { p ->
            drawCircle(color = Color.White, radius = 5.5f, center = p)
        }
    }
}

private fun weatherEmoji(icon: String): String = when (icon) {
    "storm" -> "⛈️"
    "rain" -> "🌧️"
    "clear" -> "☀️"
    "partly" -> "⛅"
    else -> "☁️"
}
