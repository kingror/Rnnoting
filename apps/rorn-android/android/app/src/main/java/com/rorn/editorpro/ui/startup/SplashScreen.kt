package com.rorn.editorpro.ui.startup

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTagsAsResourceId
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.rorn.editorpro.R
import com.rorn.editorpro.ui.Fc
import com.rorn.editorpro.ui.FcType

@Composable
fun SplashScreen(progress: StartupProgress) {
    var entered by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { entered = true }
    val entrance by animateFloatAsState(
        targetValue = if (entered) 1f else 0f,
        animationSpec = tween(700, easing = FastOutSlowInEasing),
        label = "splashEntrance",
    )
    val motion = rememberInfiniteTransition(label = "splashMotion")
    val glowScale by motion.animateFloat(0.94f, 1.08f, infiniteRepeatable(tween(1800, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "splashGlow")
    val logoPulse by motion.animateFloat(0.985f, 1.015f, infiniteRepeatable(tween(2400, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "splashLogoPulse")
    val backgroundPhase by motion.animateFloat(
        0f,
        (Math.PI * 2.0).toFloat(),
        infiniteRepeatable(tween(12_000, easing = LinearEasing), RepeatMode.Restart),
        label = "splashBackground",
    )
    val progressValue by animateFloatAsState(progress.progress, tween(160, easing = FastOutSlowInEasing), label = "realSplashProgress")

    Box(
        Modifier.fillMaxSize()
            .background(Color(0xFF000000))
            .semantics { testTagsAsResourceId = true },
        contentAlignment = Alignment.Center,
    ) {
        SplashAnimatedBackground(backgroundPhase)
        Box(
            Modifier.offset(y = (-58).dp).size(300.dp).graphicsLayer {
                scaleX = glowScale
                scaleY = glowScale
            }.background(Brush.radialGradient(listOf(Fc.Accent.copy(alpha = 0.12f), Color.Transparent))),
        )
        Column(
            Modifier.fillMaxWidth().padding(horizontal = 32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box(Modifier.size(300.dp, 132.dp), contentAlignment = Alignment.Center) {
                Image(
                    painterResource(R.drawable.ic_rorn_logo),
                    contentDescription = "RORN logo",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.size(258.dp, 94.dp).graphicsLayer {
                        alpha = entrance
                        scaleX = (0.9f + 0.1f * entrance) * logoPulse
                        scaleY = (0.9f + 0.1f * entrance) * logoPulse
                        rotationZ = kotlin.math.sin(backgroundPhase) * 1.2f
                        translationY = (1f - entrance) * 14.dp.toPx()
                    },
                )
            }
            Text(
                stringResource(R.string.splash_subtitle),
                Modifier.padding(top = 10.dp),
                color = Fc.AccentLight,
                style = FcType.PanelTitle.copy(fontSize = 24.sp, letterSpacing = (6f - 3f * entrance).sp),
                textAlign = TextAlign.Center,
            )
            SplashProgress(progressValue, Modifier.fillMaxWidth().padding(top = 36.dp).semantics { contentDescription = "Loading RORN" })
            Text("${progress.percentage}%", Modifier.padding(top = 10.dp), color = Fc.AccentLight, style = FcType.Label)
            val stageText = when (progress.stageLabel) {
                "Checking resources..." -> stringResource(R.string.loading_check_resources)
                "Checking for updates..." -> stringResource(R.string.loading_check_updates)
                "Loading engines..." -> stringResource(R.string.loading_engines)
                else -> progress.stageLabel
            }
            Text(stageText, Modifier.padding(top = 4.dp), style = FcType.BodySmall, color = Fc.Secondary)
        }
    }
}

@Composable
private fun SplashAnimatedBackground(phase: Float) {
    Canvas(Modifier.fillMaxSize()) {
        drawRect(Brush.verticalGradient(listOf(Color(0xFF02070A), Color.Black, Color(0xFF050A12))))
        for (index in 0..2) {
            val angle = phase + index * (Math.PI.toFloat() * 2f / 3f)
            val center = androidx.compose.ui.geometry.Offset(
                x = size.width * (0.5f + 0.36f * kotlin.math.cos(angle)),
                y = size.height * (0.5f + 0.38f * kotlin.math.sin(angle)),
            )
            val radius = size.minDimension * 0.42f
            drawCircle(
                brush = Brush.radialGradient(
                    listOf(Fc.Accent.copy(alpha = 0.13f), Fc.Accent.copy(alpha = 0.035f), Color.Transparent),
                    center = center,
                    radius = radius,
                ),
                radius = radius,
                center = center,
            )
        }
    }
}

@Composable
private fun SplashProgress(progress: Float, modifier: Modifier = Modifier) {
    Canvas(modifier.height(6.dp)) {
        val radius = size.height / 2
        drawRoundRect(color = Fc.Title.copy(alpha = 0.12f), cornerRadius = CornerRadius(radius))
        drawRoundRect(
            brush = Brush.horizontalGradient(listOf(Fc.Accent, Fc.AccentLight)),
            size = Size(size.width * progress.coerceIn(0f, 1f), size.height),
            cornerRadius = CornerRadius(radius),
        )
    }
}
