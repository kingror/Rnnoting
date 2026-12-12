package com.rorn.editorpro.ui.editor

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import com.rorn.editorpro.core.SpeedRampKnot
import com.rorn.editorpro.ui.Fc

@Composable
fun SpeedCurveGraph(points: List<SpeedRampKnot>, onSpeedChange: (Int, Double) -> Unit, modifier: Modifier = Modifier) {
    val latestOnSpeedChange by rememberUpdatedState(onSpeedChange)
    val pointCount = points.size
    Canvas(
        modifier.fillMaxWidth().height(150.dp).pointerInput(pointCount) {
            detectDragGestures { change, _ ->
                val index = ((change.position.x / size.width).coerceIn(0f, 0.999f) * pointCount).toInt().coerceIn(0, pointCount - 1)
                val speed = (10.0 - (change.position.y / size.height).coerceIn(0f, 1f) * 9.9).coerceIn(0.1, 10.0)
                latestOnSpeedChange(index, speed)
                change.consume()
            }
        },
    ) {
        val top = 8.dp.toPx()
        val bottom = size.height - top
        val coords = points.map { knot ->
            Offset(size.width * knot.position.toFloat(), bottom - ((knot.speed - 0.1) / 9.9).toFloat() * (bottom - top))
        }
        for (i in 1..4) {
            val y = top + (bottom - top) * i / 5
            drawLine(Fc.Detail.copy(alpha = 0.35f), Offset(0f, y), Offset(size.width, y), strokeWidth = 1.dp.toPx())
        }
        if (coords.size >= 2) {
            val path = Path().apply {
                moveTo(coords.first().x, coords.first().y)
                coords.drop(1).forEach { lineTo(it.x, it.y) }
            }
            drawPath(path, Fc.Accent, style = Stroke(width = 3.dp.toPx()))
            coords.forEach { drawCircle(Fc.Title, 6.dp.toPx(), it) }
        }
    }
}
