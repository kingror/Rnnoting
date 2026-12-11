package com.rorn.editorpro.ui.editor

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.rorn.editorpro.core.KeyframeProperty
import com.rorn.editorpro.ui.Fc
import com.rorn.editorpro.ui.FcType
import com.rorn.editorpro.ui.ToolPanel

@Composable
fun KeyframePanel(ed: EditorController, close: () -> Unit, modifier: Modifier = Modifier) {
    var property by remember { mutableStateOf(KeyframeProperty.POSITION_X) }
    val properties = listOf(
        "Position X" to KeyframeProperty.POSITION_X,
        "Position Y" to KeyframeProperty.POSITION_Y,
        "Scale" to KeyframeProperty.SCALE,
        "Rotation" to KeyframeProperty.ROTATION,
        "Opacity" to KeyframeProperty.OPACITY,
        "Effect" to KeyframeProperty.EFFECT_INTENSITY,
    )
    ToolPanel("Keyframes", close, modifier, tag = "keyframe_panel") {
        LazyRow(
            Modifier.fillMaxWidth().padding(horizontal = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            items(properties) { (label, item) ->
                val selected = property == item
                Box(
                    Modifier.height(36.dp).clip(RoundedCornerShape(18.dp))
                        .background(if (selected) Fc.Accent else Fc.Raised)
                        .clickable(role = Role.Button) { property = item }
                        .padding(horizontal = 12.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(label, style = FcType.Caption, color = if (selected) Fc.Black else Fc.Body)
                }
            }
        }
        Spacer(Modifier.height(12.dp))
        Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            KeyframeAction("Add", Modifier.weight(1f)) {
                ed.addKeyframe(property, 0.0)
            }
            KeyframeAction("Remove", Modifier.weight(1f)) { ed.deleteKeyframe(property) }
            KeyframeAction("Bezier", Modifier.weight(1f)) { ed.panel = Panel.BezierEditor }
        }
        Spacer(Modifier.height(16.dp))
    }
}

@Composable
private fun KeyframeAction(label: String, modifier: Modifier, onClick: () -> Unit) {
    Box(
        modifier.height(44.dp).clip(RoundedCornerShape(12.dp)).background(Fc.Raised)
            .clickable(role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(label, style = FcType.Label, color = Fc.Body)
    }
}
