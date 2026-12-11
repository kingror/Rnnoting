package com.rorn.editorpro.ui.editor

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke

fun DrawScope.drawKeyframeDiamond(
    rect: Rect,
    dp: Float,
    selected: Boolean,
) {
    val center = Offset(rect.left + rect.width / 2f, rect.top + 9f * dp)
    val size = 7f * dp
    val diamond = Path().apply {
        moveTo(center.x, center.y - size)
        lineTo(center.x + size, center.y)
        lineTo(center.x, center.y + size)
        lineTo(center.x - size, center.y)
        close()
    }
    drawPath(diamond, if (selected) Color(0xFF00FFFF) else Color(0xFFEAFDFF))
    drawPath(diamond, Color.Black, style = Stroke(1f * dp))
}
