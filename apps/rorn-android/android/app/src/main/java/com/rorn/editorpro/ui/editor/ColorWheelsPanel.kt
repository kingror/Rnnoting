package com.rorn.editorpro.ui.editor

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import com.rorn.editorpro.ui.Fc
import com.rorn.editorpro.ui.FcType
import com.rorn.editorpro.ui.ToolPanel

@Composable
fun ColorWheelsPanel(ed: EditorController, close: () -> Unit, modifier: Modifier = Modifier) {
    ToolPanel("Color wheels", close, modifier, tag = "color_wheels_panel") {
        LaunchedEffect(ed) { ed.applyLumetri() }
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 12.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
        ) {
            ColorWheel("Lift", "lift", ed)
            ColorWheel("Gamma", "gamma", ed)
            ColorWheel("Gain", "gain", ed)
        }
        Spacer(Modifier.height(12.dp))
    }
}

@Composable
private fun ColorWheel(label: String, wheel: String, ed: EditorController) {
    var point by remember { mutableStateOf(Offset.Zero) }
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(label, style = FcType.Caption, color = Fc.Body)
        Canvas(
            Modifier.size(88.dp).padding(8.dp).pointerInput(wheel) {
                fun apply(position: Offset) {
                    val radius = (size.minDimension * 0.34f).coerceAtLeast(1f)
                    val raw = Offset(position.x - size.width / 2f, position.y - size.height / 2f)
                    val rawDistance = raw.getDistance()
                    val positionOnWheel = if (rawDistance > radius) raw * (radius / rawDistance) else raw
                    val distance = (positionOnWheel.getDistance() / radius).coerceIn(0f, 1f)
                    point = positionOnWheel
                    if (distance == 0f) {
                        ed.setLumetriWheel(wheel, 0.0, 0.0, 0.0)
                    } else {
                        val hue = Math.toDegrees(kotlin.math.atan2(-positionOnWheel.y, positionOnWheel.x).toDouble())
                            .toFloat().let { (it + 360f) % 360f }
                        val color = Color.hsv(hue, 1f, 1f)
                        ed.setLumetriWheel(
                            wheel,
                            ((color.red - 0.5f) * 2f * distance).toDouble(),
                            ((color.green - 0.5f) * 2f * distance).toDouble(),
                            ((color.blue - 0.5f) * 2f * distance).toDouble(),
                        )
                    }
                }
                detectDragGestures(
                    onDragStart = ::apply,
                    onDrag = { change, _ ->
                        change.consume()
                        apply(change.position)
                    },
                )
            },
        ) {
            val center = Offset(size.width / 2f, size.height / 2f)
            val radius = size.minDimension / 2f
            val colors = (0..6).map { Color.hsv(it * 60f, 0.9f, 1f) }
            drawCircle(Brush.sweepGradient(colors), radius * 0.82f, center, style = Stroke(radius * 0.36f))
            drawCircle(Color.Black.copy(alpha = 0.42f), radius * 0.61f, center)
            drawCircle(Color.White, 5.dp.toPx(), center + point, style = Stroke(2.dp.toPx()))
        }
        Spacer(Modifier.height(4.dp))
    }
}
