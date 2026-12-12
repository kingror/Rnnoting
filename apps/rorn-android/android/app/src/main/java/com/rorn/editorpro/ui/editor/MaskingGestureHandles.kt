package com.rorn.editorpro.ui.editor

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp

@Composable
fun MaskingGestureHandles(modifier: Modifier = Modifier) {
    var rect by remember { mutableStateOf(Rect(Offset(120f, 120f), Offset(420f, 520f))) }
    var dragIndex by remember { mutableStateOf(-1) }
    Canvas(
        modifier.fillMaxSize().pointerInput(Unit) {
            detectDragGestures(
                onDragStart = { pos ->
                    val handles = listOf(rect.topLeft, rect.topRight, rect.bottomRight, rect.bottomLeft)
                    dragIndex = handles.indices.minByOrNull { (handles[it] - pos).getDistance() } ?: -1
                },
                onDrag = { _, delta ->
                    if (dragIndex < 0) return@detectDragGestures
                    val points = mutableListOf(rect.topLeft, rect.topRight, rect.bottomRight, rect.bottomLeft)
                    points[dragIndex] = points[dragIndex] + delta
                    rect = Rect(
                        Offset(minOf(points[0].x, points[2].x), minOf(points[0].y, points[2].y)),
                        Offset(maxOf(points[0].x, points[2].x), maxOf(points[0].y, points[2].y)),
                    )
                },
                onDragEnd = { dragIndex = -1 },
            )
        },
    ) {
        drawRect(Color(0x6600FFFF), rect.topLeft, rect.size, style = Stroke(2.dp.toPx()))
        for (point in listOf(rect.topLeft, rect.topRight, rect.bottomRight, rect.bottomLeft)) {
            drawCircle(Color(0xFF00FFFF), 8.dp.toPx(), point)
        }
    }
}
