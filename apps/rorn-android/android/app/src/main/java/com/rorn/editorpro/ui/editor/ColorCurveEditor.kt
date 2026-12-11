package com.rorn.editorpro.ui.editor

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import com.rorn.editorpro.ui.Fc
import com.rorn.editorpro.ui.ToolPanel

@Composable
fun ColorCurveEditor(ed: EditorController, close: () -> Unit, modifier: Modifier = Modifier) {
    ToolPanel("RGB / luma curves", close, modifier, tag = "color_curve_editor") {
        Canvas(
            Modifier.fillMaxWidth().height(220.dp).padding(24.dp),
        ) {
            drawRect(Fc.Raised)
            val w = size.width
            val h = size.height
            fun curve(color: Color) {
                val path = Path().apply {
                    moveTo(0f, h)
                    cubicTo(w * 0.28f, h * 0.82f, w * 0.72f, h * 0.18f, w, 0f)
                }
                drawPath(path, color, style = Stroke(3.dp.toPx()))
            }
            curve(Color(0xFFFF5A5A))
            curve(Color(0xFF5AFF87))
            curve(Color(0xFF5AAFFF))
            drawLine(Color.White.copy(alpha = 0.6f), Offset(w * 0.5f, 0f), Offset(w * 0.5f, h), 1.dp.toPx())
            drawLine(Color.White.copy(alpha = 0.6f), Offset(0f, h * 0.5f), Offset(w, h * 0.5f), 1.dp.toPx())
        }
    }
}
