package com.harpia.noticias.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.harpia.noticias.R
import kotlinx.coroutines.delay

private val SplashGold = Color(0xFFFACC15)
private val SplashAmber = Color(0xFFF59E0B)
private val SplashBlue = Color(0xFF38BDF8)

/**
 * v0.27 — Tela de Splash animada "Evolução da Notícia":
 * Primórdios -> Jornal Impresso -> Rádio -> TV -> Celular + Harpia Notícias (~3,8s).
 */
@Composable
fun HarpiaSplashScreen(onFinished: () -> Unit) {
    var step by remember { mutableIntStateOf(0) }
    val latestOnFinished by rememberUpdatedState(onFinished)
    var finished by remember { mutableStateOf(false) }
    fun finishOnce() {
        if (!finished) {
            finished = true
            latestOnFinished()
        }
    }

    val progress by animateFloatAsState(
        targetValue = (step + 1) / 5f,
        animationSpec = tween(durationMillis = 320, easing = FastOutSlowInEasing),
        label = "splashProgress",
    )

    LaunchedEffect(Unit) {
        delay(620L); step = 1
        delay(620L); step = 2
        delay(620L); step = 3
        delay(620L); step = 4
        delay(1300L)
        finishOnce()
    }

    val labels = listOf(
        tl("Primórdios"),
        tl("Jornal Impresso"),
        tl("Rádio"),
        tl("TV"),
        "HARPIA NOTÍCIAS",
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(Color(0xFF060A14), Color(0xFF0B1325), Color(0xFF050811)),
                ),
            )
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
            ) { finishOnce() },
    ) {
        Box(
            modifier = Modifier
                .align(Alignment.Center)
                .size(290.dp)
                .background(
                    Brush.radialGradient(
                        colors = if (step == 4) {
                            listOf(Color(0x55FACC15), Color(0x2238BDF8), Color.Transparent)
                        } else {
                            listOf(Color(0x3338BDF8), Color(0x1AF59E0B), Color.Transparent)
                        },
                    ),
                    CircleShape,
                ),
        )

        Column(
            modifier = Modifier
                .align(Alignment.Center)
                .padding(horizontal = 32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            AnimatedContent(
                targetState = step,
                transitionSpec = {
                    (fadeIn(tween(220)) + scaleIn(tween(260), initialScale = 0.86f))
                        .togetherWith(fadeOut(tween(160)))
                },
                label = "splashEra",
            ) { current ->
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(
                        modifier = Modifier.size(168.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        when (current) {
                            0 -> EraPrimordiosCanvas(Modifier.size(136.dp))
                            1 -> EraJornalCanvas(Modifier.size(136.dp))
                            2 -> EraRadioCanvas(Modifier.size(144.dp))
                            3 -> EraTvCanvas(Modifier.size(144.dp))
                            else -> Image(
                                painter = painterResource(R.drawable.ic_splash_harpia),
                                contentDescription = "Harpia Notícias",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .size(162.dp)
                                    .clip(RoundedCornerShape(36.dp)),
                            )
                        }
                    }
                    Spacer(Modifier.height(22.dp))
                    Text(
                        text = labels[current],
                        color = if (current == 4) SplashGold else Color(0xFFF8FAFC),
                        fontSize = if (current == 4) 26.sp else 21.sp,
                        fontWeight = FontWeight.ExtraBold,
                        letterSpacing = if (current == 4) 1.2.sp else 0.sp,
                        textAlign = TextAlign.Center,
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = if (current == 4) tl("A notícia evoluiu. Agora na sua mão.") else tl("A evolução da notícia"),
                        color = Color(0xFF94A3B8),
                        fontSize = 13.sp,
                        textAlign = TextAlign.Center,
                    )
                }
            }
        }

        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(horizontal = 40.dp, vertical = 28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                repeat(5) { idx ->
                    val active = idx <= step
                    Box(
                        modifier = Modifier
                            .size(width = if (idx == step) 18.dp else 6.dp, height = 6.dp)
                            .clip(CircleShape)
                            .background(if (active) SplashGold else Color(0xFF28354E)),
                    )
                }
            }
            Spacer(Modifier.height(14.dp))
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(5.dp)
                    .clip(CircleShape)
                    .background(Color(0xFF1A2338)),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(progress)
                        .fillMaxHeight()
                        .clip(CircleShape)
                        .background(Brush.horizontalGradient(listOf(SplashAmber, SplashGold, SplashBlue))),
                )
            }
            Spacer(Modifier.height(18.dp))
            Text(
                "HARPIA STUDIOS",
                color = SplashAmber,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 3.sp,
            )
        }
    }
}

@Composable
private fun EraPrimordiosCanvas(modifier: Modifier) {
    Canvas(modifier) {
        val w = size.width
        val h = size.height
        val strokeGold = Stroke(width = w * 0.032f, cap = StrokeCap.Round, join = StrokeJoin.Round)
        val strokeBlue = Stroke(width = w * 0.03f, cap = StrokeCap.Round, join = StrokeJoin.Round)

        val stone = Path().apply {
            moveTo(w * 0.14f, h * 0.80f)
            lineTo(w * 0.14f, h * 0.24f)
            quadraticTo(w * 0.16f, h * 0.14f, w * 0.34f, h * 0.14f)
            quadraticTo(w * 0.52f, h * 0.14f, w * 0.54f, h * 0.24f)
            lineTo(w * 0.54f, h * 0.80f)
            close()
        }
        drawPath(stone, SplashGold, style = strokeGold)
        drawLine(SplashGold.copy(alpha = 0.75f), Offset(w * 0.22f, h * 0.32f), Offset(w * 0.44f, h * 0.32f), w * 0.024f, StrokeCap.Round)
        drawLine(SplashGold.copy(alpha = 0.75f), Offset(w * 0.22f, h * 0.44f), Offset(w * 0.40f, h * 0.44f), w * 0.024f, StrokeCap.Round)
        drawLine(SplashGold.copy(alpha = 0.75f), Offset(w * 0.22f, h * 0.56f), Offset(w * 0.44f, h * 0.56f), w * 0.024f, StrokeCap.Round)

        drawRoundRect(
            color = SplashAmber,
            topLeft = Offset(w * 0.44f, h * 0.36f),
            size = Size(w * 0.40f, h * 0.48f),
            cornerRadius = CornerRadius(w * 0.06f, w * 0.06f),
            style = strokeGold,
        )
        val quill = Path().apply {
            moveTo(w * 0.60f, h * 0.72f)
            quadraticTo(w * 0.72f, h * 0.48f, w * 0.88f, h * 0.26f)
            quadraticTo(w * 0.68f, h * 0.32f, w * 0.60f, h * 0.72f)
        }
        drawPath(quill, SplashBlue, style = strokeBlue)
    }
}

@Composable
private fun EraJornalCanvas(modifier: Modifier) {
    Canvas(modifier) {
        val w = size.width
        val h = size.height
        val stroke = Stroke(width = w * 0.032f, cap = StrokeCap.Round, join = StrokeJoin.Round)
        drawRoundRect(
            color = SplashGold,
            topLeft = Offset(w * 0.16f, h * 0.14f),
            size = Size(w * 0.68f, h * 0.72f),
            cornerRadius = CornerRadius(w * 0.06f, w * 0.06f),
            style = stroke,
        )
        drawRoundRect(
            color = SplashBlue,
            topLeft = Offset(w * 0.24f, h * 0.23f),
            size = Size(w * 0.52f, h * 0.11f),
            cornerRadius = CornerRadius(w * 0.02f, w * 0.02f),
            style = stroke,
        )
        drawRoundRect(
            color = SplashAmber,
            topLeft = Offset(w * 0.24f, h * 0.42f),
            size = Size(w * 0.24f, h * 0.22f),
            cornerRadius = CornerRadius(w * 0.02f, w * 0.02f),
            style = stroke,
        )
        val lw = w * 0.026f
        drawLine(SplashGold, Offset(w * 0.54f, h * 0.45f), Offset(w * 0.76f, h * 0.45f), lw, StrokeCap.Round)
        drawLine(SplashGold, Offset(w * 0.54f, h * 0.54f), Offset(w * 0.76f, h * 0.54f), lw, StrokeCap.Round)
        drawLine(SplashGold, Offset(w * 0.54f, h * 0.63f), Offset(w * 0.72f, h * 0.63f), lw, StrokeCap.Round)
        drawLine(SplashGold, Offset(w * 0.24f, h * 0.74f), Offset(w * 0.76f, h * 0.74f), lw, StrokeCap.Round)
    }
}

@Composable
private fun EraRadioCanvas(modifier: Modifier) {
    Canvas(modifier) {
        val w = size.width
        val h = size.height
        val strokeGold = Stroke(width = w * 0.032f, cap = StrokeCap.Round, join = StrokeJoin.Round)
        val strokeBlue = Stroke(width = w * 0.028f, cap = StrokeCap.Round)

        for (i in 1..3) {
            val r = w * (0.14f + i * 0.09f)
            drawArc(
                color = SplashBlue.copy(alpha = 1f - i * 0.2f),
                startAngle = 210f,
                sweepAngle = 120f,
                useCenter = false,
                topLeft = Offset(w * 0.5f - r, h * 0.42f - r),
                size = Size(r * 2f, r * 2f),
                style = strokeBlue,
            )
        }
        drawLine(SplashGold, Offset(w * 0.26f, h * 0.48f), Offset(w * 0.72f, h * 0.26f), w * 0.028f, StrokeCap.Round)
        drawRoundRect(
            color = SplashGold,
            topLeft = Offset(w * 0.14f, h * 0.48f),
            size = Size(w * 0.72f, h * 0.38f),
            cornerRadius = CornerRadius(w * 0.07f, w * 0.07f),
            style = strokeGold,
        )
        drawCircle(SplashAmber, radius = w * 0.10f, center = Offset(w * 0.34f, h * 0.69f), style = strokeGold)
        drawRoundRect(
            color = SplashBlue,
            topLeft = Offset(w * 0.52f, h * 0.56f),
            size = Size(w * 0.26f, h * 0.08f),
            cornerRadius = CornerRadius(w * 0.02f, w * 0.02f),
            style = strokeBlue,
        )
        drawCircle(SplashGold, radius = w * 0.05f, center = Offset(w * 0.68f, h * 0.74f), style = strokeGold)
    }
}

@Composable
private fun EraTvCanvas(modifier: Modifier) {
    Canvas(modifier) {
        val w = size.width
        val h = size.height
        val strokeGold = Stroke(width = w * 0.032f, cap = StrokeCap.Round, join = StrokeJoin.Round)
        val strokeBlue = Stroke(width = w * 0.028f, cap = StrokeCap.Round)

        drawLine(SplashGold, Offset(w * 0.50f, h * 0.34f), Offset(w * 0.34f, h * 0.16f), w * 0.028f, StrokeCap.Round)
        drawLine(SplashGold, Offset(w * 0.50f, h * 0.34f), Offset(w * 0.66f, h * 0.16f), w * 0.028f, StrokeCap.Round)
        drawRoundRect(
            color = SplashGold,
            topLeft = Offset(w * 0.14f, h * 0.34f),
            size = Size(w * 0.72f, h * 0.48f),
            cornerRadius = CornerRadius(w * 0.07f, w * 0.07f),
            style = strokeGold,
        )
        drawRoundRect(
            color = SplashBlue,
            topLeft = Offset(w * 0.21f, h * 0.41f),
            size = Size(w * 0.46f, h * 0.34f),
            cornerRadius = CornerRadius(w * 0.05f, w * 0.05f),
            style = strokeBlue,
        )
        drawCircle(SplashAmber, radius = w * 0.035f, center = Offset(w * 0.76f, h * 0.49f), style = strokeGold)
        drawCircle(SplashAmber, radius = w * 0.035f, center = Offset(w * 0.76f, h * 0.63f), style = strokeGold)
        drawLine(SplashGold, Offset(w * 0.26f, h * 0.82f), Offset(w * 0.20f, h * 0.90f), w * 0.03f, StrokeCap.Round)
        drawLine(SplashGold, Offset(w * 0.74f, h * 0.82f), Offset(w * 0.80f, h * 0.90f), w * 0.03f, StrokeCap.Round)
    }
}
