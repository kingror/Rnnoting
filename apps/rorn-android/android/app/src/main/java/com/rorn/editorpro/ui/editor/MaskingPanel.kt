package com.rorn.editorpro.ui.editor

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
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
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.rorn.editorpro.core.MaskShape
import com.rorn.editorpro.ui.Fc
import com.rorn.editorpro.ui.FcType
import com.rorn.editorpro.ui.ToolPanel

@Composable
fun MaskingPanel(ed: EditorController, close: () -> Unit, modifier: Modifier = Modifier) {
    var feather by remember { mutableFloatStateOf(0f) }
    var invert by remember { mutableStateOf(false) }
    val shapes = listOf(
        "Rectangle" to MaskShape.RECTANGLE,
        "Circle" to MaskShape.CIRCLE,
        "Ellipse" to MaskShape.ELLIPSE,
        "Linear" to MaskShape.LINEAR,
        "Polygon" to MaskShape.POLYGON,
    )

    ToolPanel("Masking", close, modifier, tag = "masking_panel") {
        LazyRow(
            Modifier.fillMaxWidth().padding(horizontal = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            items(shapes) { (label, shape) ->
                Box(
                    Modifier.height(36.dp).clip(RoundedCornerShape(18.dp))
                        .background(Fc.Raised)
                        .clickable(role = Role.Button) { ed.addMask(shape, invert, feather.toDouble()) }
                        .padding(horizontal = 12.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(label, style = FcType.Caption, color = Fc.Body)
                }
            }
        }
        Spacer(Modifier.height(12.dp))
        Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            MaskToggle("Invert", invert) { invert = it }
        }
        Spacer(Modifier.height(12.dp))
    }
}

@Composable
private fun MaskToggle(label: String, selected: Boolean, onClick: (Boolean) -> Unit) {
    Box(
        Modifier.height(36.dp).clip(RoundedCornerShape(18.dp))
            .background(if (selected) Fc.Accent else Fc.Raised)
            .clickable(role = Role.Button) { onClick(!selected) }
            .padding(horizontal = 12.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(label, style = FcType.Caption, color = if (selected) Fc.Black else Fc.Body)
    }
}
