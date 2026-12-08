package com.rorn.studio.ui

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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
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
import com.rorn.studio.R
import com.rorn.studio.ui.editor.EditorScreen
import com.rorn.studio.ui.export.ExportScreen
import com.rorn.studio.ui.home.AboutScreen
import com.rorn.studio.ui.home.HomeScreen
import com.rorn.studio.ui.home.LicencesScreen
import com.rorn.studio.ui.home.SettingsScreen

/** The app: the current screen, and messages along the bottom. */
@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun AppRoot(vm: AppViewModel) {
    val snackbars = remember { SnackbarHostState() }
    LaunchedEffect(Unit) {
        for (m in vm.messages) snackbars.showSnackbar(m)
    }
    // test tags double as resource ids, so on-device checks can find controls by name
    Box(Modifier.fillMaxSize().background(Fc.Black).semantics { testTagsAsResourceId = true }) {
        if (vm.initializing) {
            RornSplashScreen()
        } else {
            val ed = vm.editor
            when (vm.screen) {
                Screen.Home -> HomeScreen(vm)
                Screen.Editor -> if (ed != null) EditorScreen(ed) else HomeScreen(vm)
                Screen.Export -> ExportScreen(vm)
                Screen.Settings -> SettingsScreen(vm)
                Screen.About -> AboutScreen(vm)
                Screen.Licences -> LicencesScreen(vm)
            }
            SnackbarHost(snackbars, Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = 96.dp)) { data ->
                Snackbar(shape = RoundedCornerShape(8.dp), containerColor = Fc.Raised, contentColor = Fc.Title) {
                    Text(data.visuals.message, style = FcType.BodySmall, color = Fc.Title)
                }
            }
        }
    }
}

@Composable
private fun RornSplashScreen() {
    var entered by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { entered = true }
    val entrance by animateFloatAsState(
        targetValue = if (entered) 1f else 0f,
        animationSpec = tween(700, easing = FastOutSlowInEasing),
        label = "splashEntrance",
    )
    val motion = rememberInfiniteTransition(label = "splashMotion")
    val glowScale by motion.animateFloat(
        initialValue = 0.94f,
        targetValue = 1.08f,
        animationSpec = infiniteRepeatable(
            animation = tween(1800, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "splashGlow",
    )
    val progress by motion.animateFloat(
        initialValue = -0.3f,
        targetValue = 1.3f,
        animationSpec = infiniteRepeatable(animation = tween(1500, easing = LinearEasing)),
        label = "splashProgress",
    )
    val orbit by motion.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(animation = tween(7200, easing = LinearEasing)),
        label = "splashOrbit",
    )
    val logoSway by motion.animateFloat(
        initialValue = -1.2f,
        targetValue = 1.2f,
        animationSpec = infiniteRepeatable(
            animation = tween(2400, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "splashLogoSway",
    )

    Box(
        Modifier.fillMaxSize()
            .background(Brush.verticalGradient(listOf(Color(0xFF080B14), Fc.Black, Fc.Black)))
            .semantics { testTagsAsResourceId = true },
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier.offset(y = (-58).dp)
                .size(340.dp)
                .graphicsLayer { scaleX = glowScale; scaleY = glowScale }
                .background(
                    Brush.radialGradient(
                        colors = listOf(Fc.Accent.copy(alpha = 0.17f), Fc.Accent.copy(alpha = 0.04f), Color.Transparent),
                    ),
                ),
        )
        Column(
            Modifier.fillMaxWidth().padding(horizontal = 32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Box(
                Modifier.size(width = 300.dp, height = 132.dp),
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    Modifier.size(width = 278.dp, height = 92.dp)
                        .border(1.dp, Fc.Accent.copy(alpha = 0.26f), RoundedCornerShape(48.dp)),
                )
                Box(
                    Modifier.size(width = 278.dp, height = 92.dp).rotate(orbit),
                    contentAlignment = Alignment.TopCenter,
                ) {
                    Box(
                        Modifier.offset(y = (-3).dp).size(6.dp)
                            .background(Fc.AccentLight, CircleShape),
                    )
                }
                Image(
                    painterResource(R.drawable.ic_rorn_logo),
                    contentDescription = "RORN logo",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.size(width = 258.dp, height = 94.dp).graphicsLayer {
                        alpha = entrance
                        scaleX = 0.9f + 0.1f * entrance
                        scaleY = 0.9f + 0.1f * entrance
                        rotationZ = logoSway
                        translationY = (1f - entrance) * 14.dp.toPx()
                    },
                )
            }
            Text(
                "R O R N   S T U D I O",
                Modifier.padding(top = 10.dp),
                color = Fc.AccentLight,
                style = FcType.Caption,
                letterSpacing = 2.sp,
            )
            Text(
                "Your story, in motion.",
                Modifier.padding(top = 18.dp),
                color = Fc.Title,
                style = FcType.PanelTitle,
                textAlign = TextAlign.Center,
            )
            Text(
                "Video, audio and transitions in one studio.",
                Modifier.padding(top = 7.dp),
                color = Fc.Secondary,
                style = FcType.BodySmall,
                textAlign = TextAlign.Center,
            )
            Row(
                Modifier.fillMaxWidth().padding(top = 24.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                SplashFeature("VIDEO", Modifier.weight(1f))
                SplashFeature("AUDIO", Modifier.weight(1f))
                SplashFeature("TRANSITIONS", Modifier.weight(1f))
            }
            SplashProgress(
                progress = progress,
                modifier = Modifier.fillMaxWidth().padding(top = 34.dp)
                    .semantics { contentDescription = "Loading RORN" },
            )
            Text(
                "Preparing your studio",
                Modifier.padding(top = 14.dp),
                style = FcType.BodySmall,
                color = Fc.Secondary,
            )
        }
    }
}

@Composable
private fun SplashFeature(label: String, modifier: Modifier = Modifier) {
    Box(
        modifier.height(32.dp)
            .background(Fc.Panel.copy(alpha = 0.8f), RoundedCornerShape(16.dp))
            .border(1.dp, Fc.Hairline, RoundedCornerShape(16.dp)),
        contentAlignment = Alignment.Center,
    ) {
        Text(label, color = Fc.Body, style = FcType.Badge, letterSpacing = 0.6.sp)
    }
}

@Composable
private fun SplashProgress(progress: Float, modifier: Modifier = Modifier) {
    Canvas(modifier.height(3.dp)) {
        val radius = size.height / 2
        drawRoundRect(
            color = Fc.Title.copy(alpha = 0.12f),
            cornerRadius = CornerRadius(radius),
        )
        val segmentWidth = size.width * 0.32f
        val segmentStart = progress * (size.width + segmentWidth) - segmentWidth
        drawRoundRect(
            brush = Brush.horizontalGradient(
                colors = listOf(Color.Transparent, Fc.AccentLight, Color.Transparent),
                startX = segmentStart,
                endX = segmentStart + segmentWidth,
            ),
            topLeft = Offset(segmentStart, 0f),
            size = Size(segmentWidth, size.height),
            cornerRadius = CornerRadius(radius),
        )
    }
}
