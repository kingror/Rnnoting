package com.rorn.editorpro.ui.editor

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope

fun DrawScope.drawSnapGuide(
    x: Float,
    top: Float,
    bottom: Float,
    dp: Float,
) {
    drawLine(
        Color(0xFF00FFFF),
        Offset(x, top),
        Offset(x, bottom),
        strokeWidth = 1f * dp,
    )
}
