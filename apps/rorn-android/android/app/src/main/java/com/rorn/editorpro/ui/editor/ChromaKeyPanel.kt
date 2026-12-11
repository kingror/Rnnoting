package com.rorn.editorpro.ui.editor

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.rorn.editorpro.ui.Fc
import com.rorn.editorpro.ui.FcSize
import com.rorn.editorpro.ui.FcSlider
import com.rorn.editorpro.ui.FcType
import com.rorn.editorpro.ui.ToolPanel

@Composable
fun ChromaKeyPanel(ed: EditorController, close: () -> Unit, modifier: Modifier = Modifier) {
    var red by remember { mutableFloatStateOf(0f) }
    var green by remember { mutableFloatStateOf(0.8f) }
    var blue by remember { mutableFloatStateOf(0.2f) }
    var tolerance by remember { mutableFloatStateOf(50f) }
    var soften by remember { mutableFloatStateOf(0f) }
    var spill by remember { mutableFloatStateOf(50f) }

    ToolPanel("Chroma key", close, modifier, tag = "chroma_key_panel") {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                Modifier.size(72.dp).clip(CircleShape)
                    .background(Color(red, green, blue))
                    .border(2.dp, Fc.AccentLight, CircleShape)
                    .pointerInput(Unit) {
                        detectTapGestures {
                            ed.setChromaColor(red.toDouble(), green.toDouble(), blue.toDouble())
                        }
                    },
            )
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                ChromaSlider("R", red) { red = it; ed.setChromaColor(red.toDouble(), green.toDouble(), blue.toDouble()) }
                ChromaSlider("G", green) { green = it; ed.setChromaColor(red.toDouble(), green.toDouble(), blue.toDouble()) }
                ChromaSlider("B", blue) { blue = it; ed.setChromaColor(red.toDouble(), green.toDouble(), blue.toDouble()) }
            }
        }
        Spacer(Modifier.height(8.dp))
        Box(
            Modifier.fillMaxWidth().padding(horizontal = 12.dp).height(44.dp)
                .clip(RoundedCornerShape(12.dp)).background(Fc.Accent)
                .clickable(role = Role.Button) { ed.applyChromaKey() },
            contentAlignment = Alignment.Center,
        ) {
            Text("Apply key", style = FcType.Label, color = Fc.Black)
        }
        Spacer(Modifier.height(12.dp))
        ChromaParameter(ed, "Tolerance", tolerance) { tolerance = it; ed.setChromaParam("tolerance", it.toDouble()) }
        ChromaParameter(ed, "Smoothness", soften) { soften = it; ed.setChromaParam("soften", it.toDouble()) }
        ChromaParameter(ed, "Spill suppression", spill) { spill = it; ed.setChromaParam("spill", it.toDouble()) }
        Spacer(Modifier.height(12.dp))
    }
}

@Composable
private fun ChromaSlider(label: String, value: Float, onChange: (Float) -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.size(18.dp), style = FcType.Caption, color = Fc.Body)
        FcSlider(
            fraction = value,
            onChange = onChange,
            description = "Chroma $label",
            tag = "chroma_${label.lowercase()}",
            modifier = Modifier.weight(1f),
        )
    }
}

@Composable
private fun ChromaParameter(ed: EditorController, label: String, value: Float, onChange: (Float) -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = FcSize.PanelPadding - 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, Modifier.weight(1f), style = FcType.Label, color = Fc.Body)
        Text("${value.toInt()}%", Modifier.padding(end = 8.dp), style = FcType.Caption, color = Fc.Secondary)
        FcSlider(
            fraction = value / 100f,
            onChange = { onChange(it * 100f) },
            description = label,
            tag = "chroma_${label.replace(' ', '_').lowercase()}",
            modifier = Modifier.weight(1f),
        )
    }
}
