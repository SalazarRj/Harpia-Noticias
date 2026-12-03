package com.harpia.noticias.ui

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.harpia.noticias.R
import kotlinx.coroutines.delay

/**
 * v0.24 — Tela de Splash moderna e impactante (Harpia Studios).
 * Roda em ~1,25 s enquanto a Home já pré-carrega em segundo plano.
 */
@Composable
fun HarpiaSplashScreen(onFinished: () -> Unit) {
    var started by remember { mutableStateOf(false) }
    val scale by animateFloatAsState(
        targetValue = if (started) 1f else 0.72f,
        animationSpec = tween(durationMillis = 620, easing = FastOutSlowInEasing),
        label = "splashScale",
    )
    val alpha by animateFloatAsState(
        targetValue = if (started) 1f else 0f,
        animationSpec = tween(durationMillis = 520),
        label = "splashAlpha",
    )
    val subAlpha by animateFloatAsState(
        targetValue = if (started) 1f else 0f,
        animationSpec = tween(durationMillis = 700, delayMillis = 220),
        label = "splashSubAlpha",
    )

    LaunchedEffect(Unit) {
        started = true
        delay(1250L)
        onFinished()
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(Color(0xFF070B14), Color(0xFF0E172A), Color(0xFF060911)),
                ),
            ),
    ) {
        // Aura radial central azul/dourada sutil
        Box(
            modifier = Modifier
                .align(Alignment.Center)
                .size(280.dp)
                .scale(scale)
                .alpha(alpha * 0.55f)
                .background(
                    Brush.radialGradient(
                        colors = listOf(Color(0x662962FF), Color(0x2238BDF8), Color.Transparent),
                    ),
                    CircleShape,
                ),
        )

        Column(
            modifier = Modifier
                .align(Alignment.Center)
                .padding(horizontal = 32.dp)
                .alpha(alpha),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Box(
                modifier = Modifier
                    .size(116.dp)
                    .scale(scale)
                    .clip(CircleShape)
                    .background(Color(0xFF0F1B33))
                    .border(
                        width = 2.dp,
                        brush = Brush.linearGradient(listOf(Color(0xFF38BDF8), Color(0xFF2962FF), Color(0xFFF59E0B))),
                        shape = CircleShape,
                    ),
                contentAlignment = Alignment.Center,
            ) {
                Image(
                    painter = painterResource(R.drawable.ic_widget_logo),
                    contentDescription = "Harpia Notícias",
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.size(82.dp),
                )
            }
            Spacer(Modifier.height(22.dp))
            Text(
                "Harpia Notícias",
                color = Color(0xFFF8FAFC),
                fontSize = 28.sp,
                fontWeight = FontWeight.ExtraBold,
                letterSpacing = (-0.5).sp,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(6.dp))
            Text(
                tl("Notícias, esporte e clima do seu jeito"),
                color = Color(0xFF94A3B8),
                fontSize = 14.sp,
                textAlign = TextAlign.Center,
                modifier = Modifier.alpha(subAlpha),
            )
        }

        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(bottom = 28.dp)
                .alpha(subAlpha),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                "HARPIA STUDIOS",
                color = Color(0xFFF59E0B),
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 3.sp,
            )
        }
    }
}
