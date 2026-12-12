package com.rorn.editorpro.ui.editor

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope

fun DrawScope.drawCanvasWaveform(
    rect: Rect,
    peaks: FloatArray?,
    dp: Float,
    color: Color,
) {
    if (peaks == null || peaks.isEmpty() || rect.width <= 0f) return
    val bars = peaks.size.coerceAtMost(160)
    val barWidth = rect.width / bars
    val centerY = rect.top + rect.height / 2f
    val half = rect.height * 0.42f
    for (i in 0 until bars) {
        val peak = peaks[(i.toLong() * peaks.size / bars).toInt()].coerceIn(0f, 1f)
        val x = rect.left + i * barWidth
        drawRect(
            color.copy(alpha = 0.72f),
            Offset(x, centerY - peak * half),
            Size((barWidth * 0.65f).coerceAtLeast(1f), peak * half * 2f),
        )
    }
}
