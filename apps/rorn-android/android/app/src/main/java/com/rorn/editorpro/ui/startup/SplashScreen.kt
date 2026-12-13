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
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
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
    val progressValue by animateFloatAsState(progress.progress, tween(160, easing = FastOutSlowInEasing), label = "realSplashProgress")
    val orbit by motion.animateFloat(0f, 360f, infiniteRepeatable(tween(7200, easing = LinearEasing)), label = "splashOrbit")
    val logoSway by motion.animateFloat(-1.2f, 1.2f, infiniteRepeatable(tween(2400, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "splashLogoSway")

    Box(
        Modifier.fillMaxSize()
            .background(Brush.verticalGradient(listOf(Color(0xFF080B14), Fc.Black, Fc.Black)))
            .semantics { testTagsAsResourceId = true },
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier.offset(y = (-58).dp).size(340.dp).graphicsLayer {
                scaleX = glowScale
                scaleY = glowScale
            }.background(
                Brush.radialGradient(listOf(Fc.Accent.copy(alpha = 0.17f), Fc.Accent.copy(alpha = 0.04f), Color.Transparent)),
            ),
        )
        Column(
            Modifier.fillMaxWidth().padding(horizontal = 32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box(Modifier.size(300.dp, 132.dp), contentAlignment = Alignment.Center) {
                Box(Modifier.size(278.dp, 92.dp).border(1.dp, Fc.Accent.copy(alpha = 0.26f), RoundedCornerShape(48.dp)))
                Box(Modifier.size(278.dp, 92.dp).rotate(orbit), contentAlignment = Alignment.TopCenter) {
                    Box(Modifier.offset(y = (-3).dp).size(6.dp).background(Fc.AccentLight, CircleShape))
                }
                Image(
                    painterResource(R.drawable.ic_rorn_logo),
                    contentDescription = "RORN logo",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.size(258.dp, 94.dp).graphicsLayer {
                        alpha = entrance
                        scaleX = 0.9f + 0.1f * entrance
                        scaleY = 0.9f + 0.1f * entrance
                        rotationZ = logoSway
                        translationY = (1f - entrance) * 14.dp.toPx()
                    },
                )
            }
            Text("R O R N   S T U D I O", Modifier.padding(top = 10.dp), color = Fc.AccentLight, style = FcType.Caption, letterSpacing = 2.sp)
            Text("Your story, in motion.", Modifier.padding(top = 18.dp), color = Fc.Title, style = FcType.PanelTitle, textAlign = TextAlign.Center)
            Text("Video, audio and transitions in one studio.", Modifier.padding(top = 7.dp), color = Fc.Secondary, style = FcType.BodySmall, textAlign = TextAlign.Center)
            Row(Modifier.fillMaxWidth().padding(top = 24.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SplashFeature("VIDEO", Modifier.weight(1f))
                SplashFeature("AUDIO", Modifier.weight(1f))
                SplashFeature("TRANSITIONS", Modifier.weight(1f))
            }
            SplashProgress(progressValue, Modifier.fillMaxWidth().padding(top = 34.dp).semantics { contentDescription = "Loading RORN" })
            Text("${progress.percentage}%", Modifier.padding(top = 10.dp), color = Fc.AccentLight, style = FcType.Label)
            Text(progress.stageLabel, Modifier.padding(top = 4.dp), style = FcType.BodySmall, color = Fc.Secondary)
        }
    }
}

@Composable
private fun SplashFeature(label: String, modifier: Modifier = Modifier) {
    Box(modifier.height(32.dp).background(Fc.Panel.copy(alpha = 0.8f), RoundedCornerShape(16.dp)).border(1.dp, Fc.Hairline, RoundedCornerShape(16.dp)), contentAlignment = Alignment.Center) {
        Text(label, color = Fc.Body, style = FcType.Badge, letterSpacing = 0.6.sp)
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
