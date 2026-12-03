package com.harpia.noticias.ui

/*
 * v0.18 — Radar e satélite NATIVOS (sem WebView, sem Leaflet, sem CDN).
 * O mapa é montado com quadradinhos (tiles) carregados pelo Coil, igual às fotos das notícias:
 *  - Fundo: CARTO escuro (sem nomes) + camada só de nomes por cima de tudo.
 *  - Chuva: RainViewer (grátis, últimas ~2 h, zoom máximo 7) — quadros vêm do Worker (/api/radar).
 *  - Satélite: NOAA/NESDIS GOES-East infravermelho (grátis, sem chave, cobre as Américas), últimas 2 h.
 * Arraste para mover, +/− para zoom, ◎ para voltar à sua cidade.
 */

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.harpia.noticias.data.Store
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.ln
import kotlin.math.sin
import kotlin.math.tan

private data class RadarFrame(val timeMs: Long, val path: String, val forecastMin: Int = 0)
private data class RadarSource(val host: String, val frames: List<RadarFrame>)

private const val R_EARTH = 6378137.0
private val TILE_DP: Dp = 200.dp

private fun httpGetText(u: String): String {
    val c = URL(u).openConnection() as HttpURLConnection
    c.connectTimeout = 8000
    c.readTimeout = 8000
    c.setRequestProperty("User-Agent", "HarpiaNoticias-Android")
    return try { c.inputStream.bufferedReader().use { it.readText() } } finally { c.disconnect() }
}

/** Quadros do radar: primeiro pelo Worker (com cache), senão direto na RainViewer. */
private suspend fun loadSatFrames(): RadarSource? = withContext(Dispatchers.IO) {
    runCatching {
        val j = JSONObject(httpGetText("https://api.rainviewer.com/public/weather-maps.json"))
        val host = j.optString("host").ifBlank { "https://tilecache.rainviewer.com" }
        val arr = j.optJSONObject("satellite")?.optJSONArray("infrared")
        if (arr == null) return@runCatching null
        val frames = (0 until arr.length()).mapNotNull { i ->
            val o = arr.optJSONObject(i) ?: return@mapNotNull null
            val path = o.optString("path")
            if (path.isBlank()) return@mapNotNull null
            RadarFrame(o.optLong("time", 0L) * 1000L, path)
        }.takeLast(8)
        if (frames.isNotEmpty()) RadarSource(host, frames) else null
    }.getOrNull()
}

private suspend fun loadRainFrames(): RadarSource? = withContext(Dispatchers.IO) {
    val urls = listOf(
        Store.workerUrl().trimEnd('/') + "/api/radar",
        "https://api.rainviewer.com/public/weather-maps.json",
    )
    for (u in urls) {
        val src = runCatching {
            val j = JSONObject(httpGetText(u))
            val host = j.optString("host").ifBlank { "https://tilecache.rainviewer.com" }
            val arr = j.optJSONArray("frames") ?: j.optJSONObject("radar")?.optJSONArray("past")
            val past = (0 until (arr?.length() ?: 0)).mapNotNull { i ->
                val o = arr!!.optJSONObject(i) ?: return@mapNotNull null
                val p = o.optString("path")
                if (p.isBlank()) null else RadarFrame(o.optLong("time") * 1000L, p, 0)
            }.takeLast(6)
            val future = if (past.isNotEmpty()) {
                val last = past.last()
                listOf(10, 20, 30, 40, 50, 60).map { min ->
                    RadarFrame(last.timeMs + min * 60_000L, last.path, min)
                }
            } else emptyList()
            RadarSource(host, past + future)
        }.getOrNull()
        if (src != null && src.frames.isNotEmpty()) return@withContext src
    }
    null
}

/** Horários do satélite: últimas 2 h, de 20 em 20 min (a NOAA publica com ~15 min de atraso). */
private fun satelliteTimes(): List<Long> {
    val step = 10 * 60_000L
    val end = (System.currentTimeMillis() - 20 * 60_000L) / step * step
    return (5 downTo 0).map { end - it * 2 * step }
}

private fun lonToTileX(lon: Double, n: Int) = (lon + 180.0) / 360.0 * n
private fun latToTileY(lat: Double, n: Int): Double {
    val r = Math.toRadians(lat.coerceIn(-85.0, 85.0))
    return (1.0 - ln(tan(r) + 1.0 / cos(r)) / PI) / 2.0 * n
}
private fun tileXToMeters(x: Double, n: Int) = x / n * 2 * PI * R_EARTH - PI * R_EARTH
private fun tileYToMeters(y: Double, n: Int) = PI * R_EARTH - y / n * 2 * PI * R_EARTH

private fun hhmm(ms: Long) = SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(ms))

@Composable
fun NativeRadarMap(
    lat: Double,
    lon: Double,
    mode: String,
    windSpeedKmh: Double = 0.0,
    windDirDeg: Double = 0.0,
    modifier: Modifier = Modifier,
) {
    val satellite = mode == "satellite"
    var zoom by remember(mode) { mutableIntStateOf(if (satellite) 5 else 7) }
    var panX by remember(mode) { mutableFloatStateOf(0f) } // deslocamento em "tiles" no zoom atual
    var panY by remember(mode) { mutableFloatStateOf(0f) }
    var settleTick by remember(mode) { mutableIntStateOf(0) } // satélite só pede imagem nova quando para de arrastar
    var playing by remember(mode) { mutableStateOf(true) }
    var frameIdx by remember(mode) { mutableIntStateOf(0) }
    var rain by remember { mutableStateOf<RadarSource?>(null) }
    var satSrc by remember { mutableStateOf<RadarSource?>(null) }
    var loadingRain by remember { mutableStateOf(false) }
    var rainFailed by remember { mutableStateOf(false) }
    var retry by remember { mutableIntStateOf(0) }

    LaunchedEffect(mode, retry) {
        loadingRain = true
        rainFailed = false
        if (!satellite) {
            val src = loadRainFrames()
            rain = src
            rainFailed = src == null
            val lastReal = src?.frames?.indexOfLast { it.forecastMin == 0 } ?: 0
            frameIdx = lastReal.coerceAtLeast(0)
        } else {
            val s = loadSatFrames()
            satSrc = s
            frameIdx = if (s != null && s.frames.isNotEmpty()) s.frames.lastIndex else 0
        }
        loadingRain = false
    }
    val satTimes = remember(mode, retry) { satelliteTimes() }

    val frameCount = if (satellite) (satSrc?.frames?.size ?: 1) else (rain?.frames?.size ?: 0)
    LaunchedEffect(playing, frameCount, mode) {
        while (playing && frameCount > 1) {
            delay(if (frameIdx >= frameCount - 1) 1600L else 700L)
            frameIdx = (frameIdx + 1) % frameCount
        }
    }

    // NOAA GOES-East cobre do Pacífico até o Atlântico (Américas)
    val satCovered = lon in -150.0..0.0 && lat in -75.0..75.0

    BoxWithConstraints(
        modifier
            .clipToBounds()
            .background(Color(0xFF0B1220)),
    ) {
        val density = LocalDensity.current
        val wDp = maxWidth
        val hDp = maxHeight
        val tilePx = with(density) { TILE_DP.toPx() }
        val n = 1 shl zoom
        val cx0 = lonToTileX(lon, n)
        val cy0 = latToTileY(lat, n)
        val cx = cx0 + panX
        val cy = (cy0 + panY).coerceIn(0.0, n.toDouble())
        val halfW = wDp.value / TILE_DP.value / 2.0
        val halfH = hDp.value / TILE_DP.value / 2.0
        val xs = (floor(cx - halfW).toInt()..floor(cx + halfW).toInt()).toList()
        val ys = (floor(cy - halfH).toInt()..floor(cy + halfH).toInt()).filter { it in 0 until n }

        fun tileOffsetX(tx: Int) = (wDp.value / 2f + ((tx - cx) * TILE_DP.value).toFloat()).dp
        fun tileOffsetY(ty: Int) = (hDp.value / 2f + ((ty - cy) * TILE_DP.value).toFloat()).dp
        fun wrap(tx: Int) = ((tx % n) + n) % n

        Box(
            Modifier
                .fillMaxSize()
                .pointerInput(mode, zoom) {
                    detectDragGestures(
                        onDragEnd = { settleTick++ },
                        onDragCancel = { settleTick++ },
                    ) { change, drag ->
                        change.consume()
                        panX -= drag.x / tilePx
                        panY -= drag.y / tilePx
                    }
                },
        ) {
            // 1) Fundo sem nomes
            for (ty in ys) for (tx in xs) key("b", zoom, tx, ty) {
                AsyncImage(
                    model = "https://server.arcgisonline.com/ArcGIS/rest/services/Canvas/World_Dark_Gray_Base/MapServer/tile/$zoom/$ty/${wrap(tx)}",
                    contentDescription = null,
                    contentScale = ContentScale.FillBounds,
                    modifier = Modifier.offset(tileOffsetX(tx), tileOffsetY(ty)).size(TILE_DP),
                )
            }

            // 2) Chuva ou satélite (quadros reais carregados; projeção futura desloca o último quadro real pelo vento)
            if (!satellite) {
                val src = rain
                if (src != null && src.frames.isNotEmpty()) {
                    val realFrames = src.frames.filter { it.forecastMin == 0 }
                    val lastRealIdx = realFrames.lastIndex.coerceAtLeast(0)
                    val curFrame = src.frames.getOrNull(frameIdx)
                    val projMin = curFrame?.forecastMin ?: 0
                    val shiftTiles = if (projMin > 0 && windSpeedKmh > 1.0) {
                        // Vento em altitude (~700 hPa) desloca nuvens ~1.4x mais rápido que a 10m; direção meteorológica indica de onde vem
                        val effKmh = (windSpeedKmh * 1.4).coerceIn(4.0, 75.0)
                        val distMeters = effKmh * 1000.0 * (projMin / 60.0)
                        val bearingRad = Math.toRadians((windDirDeg + 180.0) % 360.0)
                        val dxMeters = distMeters * sin(bearingRad)
                        val dyMeters = -distMeters * cos(bearingRad)
                        val metersPerTile = (2.0 * PI * R_EARTH * cos(Math.toRadians(lat.coerceIn(-80.0, 80.0)))) / n
                        (dxMeters / metersPerTile) to (dyMeters / metersPerTile)
                    } else 0.0 to 0.0
                    val shiftDp = ((shiftTiles.first * TILE_DP.value).toFloat().dp) to ((shiftTiles.second * TILE_DP.value).toFloat().dp)
                    val xsProj = if (projMin > 0) {
                        (floor(cx - halfW - shiftTiles.first).toInt()..floor(cx + halfW - shiftTiles.first).toInt()).toList()
                    } else xs
                    val ysProj = if (projMin > 0) {
                        (floor(cy - halfH - shiftTiles.second).toInt()..floor(cy + halfH - shiftTiles.second).toInt()).filter { it in 0 until n }
                    } else ys
                    realFrames.forEachIndexed { i, f ->
                        val isActive = if (projMin > 0) (i == lastRealIdx) else (i == frameIdx)
                        val a = when {
                            !isActive -> 0f
                            projMin > 0 -> (0.80f - projMin * 0.0035f).coerceAtLeast(0.45f)
                            else -> 0.82f
                        }
                        val ox = if (isActive && projMin > 0) shiftDp.first else 0.dp
                        val oy = if (isActive && projMin > 0) shiftDp.second else 0.dp
                        val useXs = if (isActive && projMin > 0) xsProj else xs
                        val useYs = if (isActive && projMin > 0) ysProj else ys
                        for (ty in useYs) for (tx in useXs) key("r", i, zoom, tx, ty) {
                            AsyncImage(
                                model = "${src.host}${f.path}/256/$zoom/${wrap(tx)}/$ty/2/1_1.png",
                                contentDescription = null,
                                alpha = a,
                                contentScale = ContentScale.FillBounds,
                                modifier = Modifier.offset(tileOffsetX(tx) + ox, tileOffsetY(ty) + oy).size(TILE_DP),
                            )
                        }
                    }
                }
            } else {
                val sSrc = satSrc
                if (sSrc != null && sSrc.frames.isNotEmpty()) {
                    sSrc.frames.forEachIndexed { i, f ->
                        val a = if (i == frameIdx) 0.78f else 0f
                        for (ty in ys) for (tx in xs) key("sat", i, zoom, tx, ty) {
                            AsyncImage(
                                model = "${sSrc.host}${f.path}/256/$zoom/${wrap(tx)}/$ty/0/0_0.png",
                                contentDescription = null,
                                alpha = a,
                                contentScale = ContentScale.FillBounds,
                                modifier = Modifier.offset(tileOffsetX(tx), tileOffsetY(ty)).size(TILE_DP),
                            )
                        }
                    }
                } else if (satCovered) {
                    // Fallback direto para a última imagem GOES-East da NOAA (sem janela fixa de horário)
                    val box = remember(settleTick, zoom, wDp, hDp) {
                        val sx = cx; val sy = cy
                        val x0 = tileXToMeters(sx - halfW, n); val x1 = tileXToMeters(sx + halfW, n)
                        val y0 = tileYToMeters(sy + halfH, n); val y1 = tileYToMeters(sy - halfH, n)
                        val pxW = (wDp.value * density.density).toInt().coerceIn(256, 1024)
                        val pxH = (pxW * hDp.value / wDp.value).toInt().coerceAtLeast(128)
                        Triple(String.format(Locale.US, "%.0f,%.0f,%.0f,%.0f", x0, y0, x1, y1), "$pxW,$pxH", Pair(sx, sy))
                    }
                    val (bbox, size, center) = box
                    val dx = ((center.first - cx) * TILE_DP.value).toFloat().dp
                    val dy = ((center.second - cy) * TILE_DP.value).toFloat().dp
                    AsyncImage(
                        model = "https://satellitemaps.nesdis.noaa.gov/arcgis/rest/services/Most_Recent_ABI13/ImageServer/exportImage" +
                            "?bbox=$bbox&bboxSR=3857&imageSR=3857&size=$size&format=png&transparent=true&f=image",
                        contentDescription = null,
                        alpha = 0.85f,
                        contentScale = ContentScale.FillBounds,
                        modifier = Modifier.offset(dx, dy).size(wDp, hDp),
                    )
                }
            }

            // 3) Nomes das cidades por cima
            for (ty in ys) for (tx in xs) key("l", zoom, tx, ty) {
                AsyncImage(
                    model = "https://server.arcgisonline.com/ArcGIS/rest/services/Canvas/World_Dark_Gray_Reference/MapServer/tile/$zoom/$ty/${wrap(tx)}",
                    contentDescription = null,
                    contentScale = ContentScale.FillBounds,
                    modifier = Modifier.offset(tileOffsetX(tx), tileOffsetY(ty)).size(TILE_DP),
                )
            }

            // 4) Você está aqui
            val mx = (wDp.value / 2f + ((cx0 - cx) * TILE_DP.value).toFloat()).dp
            val my = (hDp.value / 2f + ((cy0 - cy) * TILE_DP.value).toFloat()).dp
            Box(
                Modifier
                    .offset(mx - 8.dp, my - 8.dp)
                    .size(16.dp)
                    .clip(CircleShape)
                    .background(Color(0xFF38BDF8))
                    .border(3.dp, Color.White, CircleShape),
            )
        }

        // Crédito obrigatório
        val curRainFrame = if (!satellite) rain?.frames?.getOrNull(frameIdx) else null
        Text(
            when {
                satellite -> if (satSrc != null) "Satélite: RainViewer · Mapa: Esri" else "Satélite: NOAA · Mapa: Esri"
                (curRainFrame?.forecastMin ?: 0) > 0 -> "Projeção pelo vento (Open-Meteo) · RainViewer"
                else -> "Radar: RainViewer.com · Mapa: Esri"
            },
            color = if ((curRainFrame?.forecastMin ?: 0) > 0) Color(0xFFFDE68A) else Color(0xFFCBD5E1),
            fontSize = 10.sp,
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(6.dp)
                .clip(RoundedCornerShape(6.dp))
                .background(Color(0xB30B1220))
                .padding(horizontal = 6.dp, vertical = 2.dp),
        )

        // Zoom e centralizar
        Column(Modifier.align(Alignment.TopStart).padding(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            MapRoundButton(Icons.Filled.Add, tl("Aproximar"), enabled = zoom < 7) {
                zoom += 1; panX *= 2f; panY *= 2f; settleTick++
            }
            MapRoundButton(Icons.Filled.Remove, tl("Afastar"), enabled = zoom > 3) {
                zoom -= 1; panX /= 2f; panY /= 2f; settleTick++
            }
            MapRoundButton(Icons.Filled.MyLocation, tl("Centralizar"), enabled = panX != 0f || panY != 0f) {
                panX = 0f; panY = 0f; settleTick++
            }
        }

        // Estados
        when {
            satellite && !satCovered -> Box(Modifier.align(Alignment.Center)) {
                MapMessage(tl("Satélite disponível só para as Américas. Use a aba Chuva."))
            }
            !satellite && loadingRain && rain == null -> {
                Column(Modifier.align(Alignment.Center), horizontalAlignment = Alignment.CenterHorizontally) {
                    CircularProgressIndicator(color = Color(0xFF38BDF8))
                    Spacer(Modifier.height(8.dp))
                    Text(tl("Carregando radar..."), color = Color.White, fontSize = 12.sp)
                }
            }
            !satellite && rainFailed -> {
                Column(Modifier.align(Alignment.Center), horizontalAlignment = Alignment.CenterHorizontally) {
                    MapMessage(tl("Radar indisponível agora"))
                    TextButton(onClick = { retry++ }) { Text(tl("Tentar de novo"), color = Color(0xFF93C5FD)) }
                }
            }
        }

        // Barra de tempo
        if (frameCount > 0 && (!satellite || satCovered)) {
            val rainFrames = rain?.frames.orEmpty()
            val times = if (satellite) (satSrc?.frames?.map { it.timeMs } ?: listOf(satTimes.last())) else rainFrames.map { it.timeMs }
            val lastRealIdx = if (satellite) times.lastIndex else rainFrames.indexOfLast { it.forecastMin == 0 }.coerceAtLeast(0)
            val curF = if (!satellite) rainFrames.getOrNull(frameIdx) else null
            val isProj = (curF?.forecastMin ?: 0) > 0
            val t = times.getOrNull(frameIdx) ?: 0L
            Column(
                Modifier
                    .align(Alignment.BottomCenter)
                    .padding(8.dp)
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(Color(0xE00B1220))
                    .padding(horizontal = 10.dp, vertical = 6.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Surface(
                        onClick = { playing = !playing },
                        shape = CircleShape,
                        color = if (isProj) Color(0xFFD97706) else Color(0xFF2563EB),
                        modifier = Modifier.size(32.dp),
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(if (playing) Icons.Filled.Pause else Icons.Filled.PlayArrow, if (playing) tl("Pausar") else tl("Rodar"), tint = Color.White, modifier = Modifier.size(20.dp))
                        }
                    }
                    Spacer(Modifier.width(10.dp))
                    // pontinhos dos quadros (azul = real, âmbar = projeção +10 a +60 min)
                    Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(3.dp), verticalAlignment = Alignment.CenterVertically) {
                        times.indices.forEach { i ->
                            val dotProj = !satellite && (rainFrames.getOrNull(i)?.forecastMin ?: 0) > 0
                            val dotColor = when {
                                dotProj && i <= frameIdx -> Color(0xFFF59E0B)
                                dotProj -> Color(0x55F59E0B)
                                i <= frameIdx -> Color(0xFF38BDF8)
                                else -> Color(0x55FFFFFF)
                            }
                            Box(
                                Modifier
                                    .weight(1f)
                                    .height(if (i == frameIdx) 8.dp else 5.dp)
                                    .clip(RoundedCornerShape(50))
                                    .background(dotColor)
                                    .clickable { frameIdx = i; playing = false },
                            )
                        }
                    }
                    Spacer(Modifier.width(10.dp))
                    Text(
                        when {
                            isProj -> "+${curF!!.forecastMin}m · ${hhmm(t)}"
                            frameIdx == lastRealIdx -> tl("Agora") + " · " + hhmm(t)
                            else -> hhmm(t)
                        },
                        color = if (isProj) Color(0xFFFBBF24) else Color.White,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                    )
                }
                if (!satellite) {
                    Spacer(Modifier.height(5.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(tl("Fraca"), color = Color(0xFFCBD5E1), fontSize = 10.sp)
                        Spacer(Modifier.width(6.dp))
                        Box(
                            Modifier
                                .weight(1f)
                                .height(6.dp)
                                .clip(RoundedCornerShape(50))
                                .background(
                                    Brush.horizontalGradient(
                                        listOf(Color(0xFF88DDEE), Color(0xFF0099CC), Color(0xFF005588), Color(0xFFFFEE00), Color(0xFFFF9900), Color(0xFFFF4400), Color(0xFFC10000)),
                                    ),
                                ),
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(tl("Forte"), color = Color(0xFFCBD5E1), fontSize = 10.sp)
                    }
                }
            }
        }
    }
}

@Composable
private fun MapRoundButton(icon: androidx.compose.ui.graphics.vector.ImageVector, desc: String, enabled: Boolean, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        enabled = enabled,
        shape = CircleShape,
        color = Color(0xE00B1220),
        modifier = Modifier.size(36.dp).border(1.dp, Color(0x33FFFFFF), CircleShape),
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(icon, desc, tint = if (enabled) Color.White else Color(0x66FFFFFF), modifier = Modifier.size(20.dp))
        }
    }
}

@Composable
private fun MapMessage(text: String) {
    Text(
        text,
        color = Color.White,
        fontSize = 13.sp,
        modifier = Modifier
            .padding(24.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(Color(0xCC0B1220))
            .padding(horizontal = 12.dp, vertical = 8.dp),
    )
}
