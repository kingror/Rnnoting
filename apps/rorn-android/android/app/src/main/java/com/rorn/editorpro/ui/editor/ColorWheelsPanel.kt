package com.rorn.editorpro.ui.editor

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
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
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.unit.dp
import com.rorn.editorpro.ui.Fc
import com.rorn.editorpro.ui.FcType
import com.rorn.editorpro.ui.ToolPanel
import kotlin.math.atan2
import kotlin.math.hypot
import kotlin.math.min

@Composable
fun ColorWheelsPanel(ed: EditorController, close: () -> Unit, modifier: Modifier = Modifier) {
    LaunchedEffect(ed.selectedClip?.id) { ed.applyLumetri() }
    ToolPanel("Color wheels", close, modifier, tag = "color_wheels_panel") {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 12.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
        ) {
            listOf("Lift", "Gamma", "Gain").forEach { label ->
                ColorWheel(label) { red, green, blue ->
                    ed.setLumetriWheel(label.lowercase(), red.toDouble(), green.toDouble(), blue.toDouble())
                }
            }
        }
        Spacer(Modifier.height(12.dp))
    }
}

@Composable
private fun ColorWheel(label: String, onChange: (Float, Float, Float) -> Unit) {
    var selector by remember(label) { mutableStateOf(Offset.Zero) }
    var channels by remember(label) { mutableStateOf(Triple(0f, 0f, 0f)) }

    fun update(position: Offset, size: androidx.compose.ui.geometry.Size) {
        val center = Offset(size.width / 2f, size.height / 2f)
        val radius = (min(size.width, size.height) / 2f).coerceAtLeast(1f)
        val vector = position - center
        val distance = hypot(vector.x.toDouble(), vector.y.toDouble()).toFloat()
        val strength = (distance / radius).coerceIn(0f, 1f)
        val hue = ((Math.toDegrees(atan2(vector.y.toDouble(), vector.x.toDouble())).toFloat() + 450f) % 360f)
        val color = Color.hsv(hue, 1f, 1f)
        val red = (color.red - 0.5f) * 2f * strength
        val green = (color.green - 0.5f) * 2f * strength
        val blue = (color.blue - 0.5f) * 2f * strength
        selector = if (distance == 0f) Offset.Zero else vector / distance * (radius * strength)
        channels = Triple(red, green, blue)
        onChange(red, green, blue)
    }

    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(label, style = FcType.Caption, color = Fc.Body)
        Canvas(
            Modifier.size(100.dp).padding(5.dp)
                .pointerInput(label) {
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        val canvasSize = Size(size.width.toFloat(), size.height.toFloat())
                        update(down.position, canvasSize)
                        while (true) {
                            val event = awaitPointerEvent()
                            val change = event.changes.firstOrNull { it.id == down.id } ?: break
                            if (!change.pressed) break
                            if (change.positionChange() != Offset.Zero) {
                                update(change.position, canvasSize)
                                change.consume()
                            }
                        }
                    }
                },
        ) {
            val center = Offset(size.width / 2f, size.height / 2f)
            val radius = min(size.width, size.height) / 2f
            val ringWidth = 12.dp.toPx()
            for (step in 0 until 120) {
                drawArc(
                    color = Color.hsv(step * 3f, 1f, 1f),
                    startAngle = step * 3f - 90f,
                    sweepAngle = 2.5f,
                    useCenter = false,
                    topLeft = Offset(center.x - radius + ringWidth / 2f, center.y - radius + ringWidth / 2f),
                    size = androidx.compose.ui.geometry.Size((radius - ringWidth / 2f) * 2f, (radius - ringWidth / 2f) * 2f),
                    style = Stroke(ringWidth),
                )
            }
            drawCircle(Color(0xFF20252B), radius - ringWidth, center)
            drawCircle(Color.White.copy(alpha = 0.14f), radius - ringWidth, center, style = Stroke(1.dp.toPx()))
            drawCircle(Color.White, 5.dp.toPx(), center + selector, style = Stroke(2.dp.toPx()))
            drawCircle(Color.Black.copy(alpha = 0.65f), 2.dp.toPx(), center + selector)
        }
        Spacer(Modifier.height(3.dp))
        Text(
            "R ${channels.first.formatChannel()}  G ${channels.second.formatChannel()}  B ${channels.third.formatChannel()}",
            style = FcType.Badge,
            color = Fc.Secondary,
        )
    }
}

private fun Float.formatChannel(): String = "%+.2f".format(this)
