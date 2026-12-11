package com.rorn.editorpro.ui.editor

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import com.rorn.editorpro.core.KeyframeCurve
import com.rorn.editorpro.core.KeyframeProperty
import com.rorn.editorpro.ui.Fc
import com.rorn.editorpro.ui.ToolPanel

@Composable
fun BezierCurveEditorSheet(ed: EditorController, close: () -> Unit, modifier: Modifier = Modifier) {
    val lane = ed.selectedLane
    val clip = ed.selectedClip
    var x1 by remember { mutableStateOf(0.25f) }
    var y1 by remember { mutableStateOf(0.1f) }
    var x2 by remember { mutableStateOf(0.25f) }
    var y2 by remember { mutableStateOf(1f) }

    ToolPanel("Cubic Bezier", close, modifier, tag = "bezier_curve_editor") {
        Canvas(
            Modifier.fillMaxWidth().height(220.dp).padding(24.dp),
        ) {
            val w = size.width
            val h = size.height
            drawRect(Fc.Raised)
            val path = Path().apply {
                moveTo(0f, h)
                cubicTo(x1 * w, (1f - y1) * h, x2 * w, (1f - y2) * h, w, 0f)
            }
            drawPath(path, brush = Brush.horizontalGradient(listOf(Fc.Accent, Fc.AccentLight)), style = Stroke(4.dp.toPx()))
            drawCircle(Fc.AccentLight, 8.dp.toPx(), Offset(x1 * w, (1f - y1) * h))
            drawCircle(Fc.AccentLight, 8.dp.toPx(), Offset(x2 * w, (1f - y2) * h))
        }
        if (clip != null) {
            ed.setKeyframeCurve(KeyframeProperty.POSITION_X, KeyframeCurve.CUBIC_BEZIER)
        }
    }
}
