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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.rorn.editorpro.ui.Fc
import com.rorn.editorpro.ui.FcSize
import com.rorn.editorpro.ui.FcSlider
import com.rorn.editorpro.ui.FcType
import com.rorn.editorpro.ui.SliderLook
import com.rorn.editorpro.ui.ToolPanel

@Composable
fun BlendModeOpacityPanel(ed: EditorController, close: () -> Unit, modifier: Modifier = Modifier) {
    val lane = ed.selectedLane
    if (lane == null) {
        close()
        return
    }
    var opacity by remember(lane.track) { mutableDoubleStateOf(lane.opacity) }
    val modes = listOf("Normal", "Multiply", "Screen", "Overlay", "Add", "Darken", "Lighten")

    ToolPanel("Blend & opacity", close, modifier, tag = "blend_opacity_panel") {
        LazyRow(
            Modifier.fillMaxWidth().padding(horizontal = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            items(modes) { mode ->
                val selected = lane.blendMode.lowercase() == mode.lowercase()
                Box(
                    Modifier.height(36.dp).clip(RoundedCornerShape(18.dp))
                        .background(if (selected) Fc.Accent else Fc.Raised)
                        .clickable(role = Role.Button) { ed.setTrackBlend(lane.track, mode) }
                        .padding(horizontal = 12.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(mode, style = FcType.Caption, color = if (selected) Fc.Black else Fc.Body)
                }
            }
        }
        Spacer(Modifier.height(12.dp))
        Row(
            Modifier.fillMaxWidth().padding(
                start = FcSize.PanelPadding - 10.dp,
                end = FcSize.PanelPadding - 10.dp,
                bottom = 24.dp,
            ),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            FcSlider(
                fraction = opacity.toFloat(),
                onChange = { fraction ->
                    opacity = Math.round(fraction * 100) / 100.0
                    ed.setTrackOpacity(lane.track, opacity)
                },
                look = SliderLook.Opacity,
                description = "Track opacity",
                tag = "track_opacity_slider",
                modifier = Modifier.weight(1f),
            )
            Text(
                "${Math.round(opacity * 100)}%",
                style = FcType.Value,
                color = Fc.Secondary,
                textAlign = TextAlign.End,
                modifier = Modifier.width(56.dp),
            )
        }
    }
}
