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
                        val radarHtml = remember(effLat, effLon, radarMode, I18n.activeLang()) { buildRadarHtml(effLat, effLon, radarMode, com.harpia.noticias.data.Store.workerUrl()) }
                        Box(
                            Modifier
                                .fillMaxWidth()
                                .height(310.dp)
                                .clip(RoundedCornerShape(16.dp))
                                .background(Color(0xFF0B1220)),
                        ) {
                            AndroidView(
                                modifier = Modifier.fillMaxSize(),
                                factory = { ctx ->
                                    WebView(ctx).apply {
                                        setBackgroundColor(AndroidColor.parseColor("#0B1220"))
                                        settings.javaScriptEnabled = true
                                        settings.domStorageEnabled = true
                                        settings.mixedContentMode = WebSettings.MIXED_CONTENT_ALWAYS_ALLOW
                                        webViewClient = WebViewClient()
                                        webChromeClient = WebChromeClient()
                                        tag = radarMode
                                        loadDataWithBaseURL("https://tilecache.rainviewer.com/", radarHtml, "text/html", "utf-8", null)
                                    }
                                },
                                update = { view ->
                                    if (view.tag != radarMode) {
                                        view.tag = radarMode
                                        view.loadDataWithBaseURL("https://tilecache.rainviewer.com/", radarHtml, "text/html", "utf-8", null)
                                    }
                                },
                            )
                        }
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

/*
 * v0.17 — Radar e satélite gratuitos (a RainViewer cortou o satélite, a previsão e limitou o zoom a 7 em 2026):
 *  - Chuva: quadros das últimas ~2 h da RainViewer (zoom nativo 7, ampliado pelo mapa) — crédito obrigatório na tela;
 *  - Satélite: nuvens no infravermelho da NASA GIBS (GOES-East/West para as Américas, Himawari para a Ásia/Oceania);
 *  - Mapa de fundo: CARTO escuro; se não carregar, troca sozinho para OpenStreetMap e depois Esri.
 */
private fun buildRadarHtml(lat: Double, lon: Double, mode: String, workerUrl: String): String {
    val latStr = String.format(Locale.US, "%.4f", lat)
    val lonStr = String.format(Locale.US, "%.4f", lon)
    fun js(s: String) = "'" + s.replace("\\", "\\\\").replace("'", "\\'") + "'"
    val txtLoading = js(tl("Carregando radar..."))
    val txtNoFrames = js(tl("Sem dados de radar agora"))
    val txtUnavailable = js(tl("Radar indisponível agora"))
    val txtNow = js(tl("Agora"))
    val txtPause = js(tl("Pausar"))
    val txtPlay = js(tl("Rodar"))
    val txtNoSat = js(tl("Satélite indisponível para esta região"))
    val worker = js(workerUrl.trimEnd('/'))
    val credit = if (mode == "satellite") "Satélite: NASA GIBS / NOAA" else "Radar: RainViewer.com"
    return """<!DOCTYPE html>
<html>
<head>
<meta charset="utf-8" />
<meta name="viewport" content="width=device-width,initial-scale=1,maximum-scale=1,user-scalable=no" />
<link rel="stylesheet" href="https://unpkg.com/leaflet@1.9.4/dist/leaflet.css" />
<script src="https://unpkg.com/leaflet@1.9.4/dist/leaflet.js"></script>
<style>
  html, body, #map { margin:0; padding:0; width:100%; height:100%; background:#0B1220; font-family:system-ui,sans-serif; }
  .hud { position:fixed; bottom:10px; left:10px; right:10px; z-index:999; display:flex; align-items:center; gap:8px;
         background:rgba(11,18,32,0.86); border:1px solid rgba(255,255,255,0.16); border-radius:999px; padding:6px 12px; color:#fff; }
  .btn { background:#2563EB; border:none; color:#fff; border-radius:999px; padding:5px 12px; font-size:12px; font-weight:700; }
  .ts { font-size:12px; color:#cbd5e1; flex:1; text-align:right; }
  .credit { position:fixed; top:6px; right:8px; z-index:999; font-size:10px; color:#cbd5e1; background:rgba(11,18,32,0.7); padding:2px 6px; border-radius:6px; }
</style>
</head>
<body>
<div id="map"></div>
<div class="credit">$credit</div>
<div class="hud">
  <button id="toggle" class="btn"></button>
  <span id="status" class="ts"></span>
</div>
<script>
  const T = { loading: $txtLoading, noFrames: $txtNoFrames, unavailable: $txtUnavailable, now: $txtNow, pause: $txtPause, play: $txtPlay, noSat: $txtNoSat };
  const statusEl = document.getElementById('status');
  const btn = document.getElementById('toggle');
  btn.textContent = T.pause;
  statusEl.textContent = T.loading;
  const LAT = $latStr, LON = $lonStr;
  const map = L.map('map', { zoomControl: false, attributionControl: false, maxZoom: 10 }).setView([LAT, LON], 7);

  // Mapa de fundo com reserva automática
  const bases = [
    ['https://{s}.basemaps.cartocdn.com/dark_all/{z}/{x}/{y}{r}.png', {}],
    ['https://tile.openstreetmap.org/{z}/{x}/{y}.png', { className: 'osm-dark' }],
    ['https://server.arcgisonline.com/ArcGIS/rest/services/Canvas/World_Dark_Gray_Base/MapServer/tile/{z}/{y}/{x}', {}],
  ];
  let baseIdx = 0, baseLayer = null, baseOk = false, baseErr = 0;
  function loadBase() {
    if (baseLayer) map.removeLayer(baseLayer);
    baseOk = false; baseErr = 0;
    const [url, opt] = bases[baseIdx];
    baseLayer = L.tileLayer(url, Object.assign({ maxZoom: 10 }, opt)).addTo(map);
    baseLayer.bringToBack();
    baseLayer.on('tileload', () => { baseOk = true; });
    baseLayer.on('tileerror', () => { baseErr++; if (!baseOk && baseErr >= 3 && baseIdx < bases.length - 1) { baseIdx++; loadBase(); } });
  }
  const st = document.createElement('style');
  st.textContent = '.osm-dark { filter: invert(1) hue-rotate(180deg) brightness(0.85) contrast(0.9); }';
  document.head.appendChild(st);
  loadBase();
  L.circleMarker([LAT, LON], { radius: 7, color: '#ffffff', weight: 2, fillColor: '#38BDF8', fillOpacity: 1 }).addTo(map);

  let layers = [], labels = [], idx = 0, playing = true;
  btn.onclick = () => { playing = !playing; btn.textContent = playing ? T.pause : T.play; };
  function fmtTime(ms) { return new Date(ms).toLocaleTimeString([], { hour: '2-digit', minute: '2-digit' }); }
  function showFrame(n) {
    if (!layers.length) return;
    layers.forEach((l, i) => l.setOpacity(i === n ? 0.8 : 0));
    statusEl.textContent = labels[n];
  }
  function startLoop() {
    idx = layers.length - 1; showFrame(idx);
    setInterval(() => { if (!playing || layers.length < 2) return; idx = (idx + 1) % layers.length; showFrame(idx); }, 800);
  }

  function radar(data) {
    const frames = (data && data.frames) ? data.frames : ((data && data.radar && data.radar.past) ? data.radar.past : []);
    if (!frames.length) { statusEl.textContent = T.noFrames; return; }
    const host = (data && data.host) || 'https://tilecache.rainviewer.com';
    frames.slice(-8).forEach((f, i, arr) => {
      // zoom nativo 7 (limite grátis) — o mapa amplia as imagens nos zooms maiores
      layers.push(L.tileLayer(host + f.path + '/256/{z}/{x}/{y}/2/1_1.png', { opacity: 0, maxNativeZoom: 7, maxZoom: 10 }).addTo(map));
      labels.push((i === arr.length - 1 ? T.now + ' · ' : '') + fmtTime(f.time * 1000));
    });
    startLoop();
  }

  function satellite() {
    let layer = '';
    if (LON >= -110 && LON <= -15) layer = 'GOES-East_ABI_Band13_Clean_Infrared';
    else if (LON < -110) layer = 'GOES-West_ABI_Band13_Clean_Infrared';
    else if (LON >= 80) layer = 'Himawari_AHI_Band13_Clean_Infrared';
    if (!layer) { statusEl.textContent = T.noSat; return; }
    // últimas imagens de 10 em 10 min (as mais recentes levam ~30 min para chegar à NASA)
    const step = 10 * 60 * 1000;
    const base = Math.floor((Date.now() - 40 * 60 * 1000) / step) * step;
    for (let k = 5; k >= 0; k--) {
      const t = new Date(base - k * step);
      const iso = t.toISOString().slice(0, 17) + '00Z';
      layers.push(L.tileLayer.wms('https://gibs.earthdata.nasa.gov/wms/epsg3857/best/wms.cgi', {
        layers: layer, format: 'image/png', transparent: true, version: '1.1.1', time: iso, opacity: 0, maxZoom: 10,
      }).addTo(map));
      labels.push((k === 0 ? T.now + ' · ' : '') + fmtTime(t.getTime()));
    }
    startLoop();
  }

  if ('$mode' === 'satellite') {
    satellite();
  } else {
    const viaWorker = $worker ? fetch($worker + '/api/radar').then(r => r.json()) : Promise.reject();
    viaWorker
      .then(d => { if (d && d.frames && d.frames.length) return d; throw new Error('vazio'); })
      .catch(() => fetch('https://api.rainviewer.com/public/weather-maps.json').then(r => r.json()))
      .then(radar)
      .catch(() => { statusEl.textContent = T.unavailable; });
  }
</script>
</body>
</html>"""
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
