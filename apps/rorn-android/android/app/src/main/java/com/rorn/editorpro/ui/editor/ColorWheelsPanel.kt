package com.rorn.editorpro.ui.editor

import androidx.compose.foundation.Canvas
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import com.rorn.editorpro.ui.Fc
import com.rorn.editorpro.ui.FcType
import com.rorn.editorpro.ui.ToolPanel

@Composable
fun ColorWheelsPanel(ed: EditorController, close: () -> Unit, modifier: Modifier = Modifier) {
    ToolPanel("Color wheels", close, modifier, tag = "color_wheels_panel") {
        ed.applyLumetri()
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
            Modifier.size(88.dp).padding(8.dp),
        ) {
            val center = Offset(size.width / 2f, size.height / 2f)
            val radius = size.minDimension / 2f
            for (i in 0 until 12) {
                val angle = i * Math.PI / 6.0
                val hue = (i * 30).toFloat()
                val color = androidx.compose.ui.graphics.Color.hsv(hue, 0.8f, 1f)
                drawCircle(color, radius, center)
                break
            }
            drawCircle(Color.Black.copy(alpha = 0.18f), radius, center)
            drawCircle(Color.White, 5.dp.toPx(), center + point, style = Stroke(2.dp.toPx()))
        }
        Spacer(Modifier.height(4.dp))
    }
}
