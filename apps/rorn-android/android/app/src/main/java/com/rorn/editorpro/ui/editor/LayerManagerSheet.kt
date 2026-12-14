package com.rorn.editorpro.ui.editor

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.rorn.editorpro.core.LaneKind
import com.rorn.editorpro.ui.Fc
import com.rorn.editorpro.ui.FcType
import com.rorn.editorpro.ui.GlyphIcon
import com.rorn.editorpro.ui.LucideIcons
import com.rorn.editorpro.ui.ToolPanel
import com.rorn.editorpro.ui.glyph

@Composable
fun LayerManagerSheet(ed: EditorController, close: () -> Unit, modifier: Modifier = Modifier) {
    val lanes = ed.timeline?.lanes.orEmpty()
        .filter { it.kind == LaneKind.OVERLAY }
        .sortedByDescending { it.zIndex }

    ToolPanel("Layer manager", close, modifier, tag = "layer_manager_sheet") {
        Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp)) {
            if (lanes.isEmpty()) {
                Text("No overlay or title tracks yet.", style = FcType.BodySmall, color = Fc.Secondary)
            } else {
                lanes.forEach { lane ->
                    val label = if (lane.clips.any { it.kind == com.rorn.editorpro.core.ClipKind.TEXT }) {
                        "T${lane.index} · TITLE"
                    } else {
                        "V${lane.index.toLong() + 1} · OVERLAY"
                    }
                    Row(
                        Modifier.fillMaxWidth().padding(vertical = 5.dp)
                            .clip(RoundedCornerShape(12.dp)).background(Fc.Raised)
                            .padding(10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            Modifier.size(36.dp).clip(RoundedCornerShape(9.dp)).background(Fc.Accent.copy(alpha = 0.12f)),
                            contentAlignment = Alignment.Center,
                        ) {
                            GlyphIcon(LucideIcons.Layers.glyph(), Fc.AccentLight, size = 20.dp)
                        }
                        Column(Modifier.weight(1f).padding(horizontal = 10.dp)) {
                            Text(label, style = FcType.Label, color = Fc.Title)
                            Text("${Math.round(lane.opacity * 100)}% · ${lane.blendMode}", style = FcType.Caption, color = Fc.Secondary)
                        }
                        TrackOrderButton("Move up", lane.zIndex < Int.MAX_VALUE) { ed.setTrackOrder(lane.track, lane.zIndex.saturatingPlusOne()) }
                        TrackOrderButton("Move down", lane.zIndex > Int.MIN_VALUE) { ed.setTrackOrder(lane.track, lane.zIndex.saturatingMinusOne()) }
                    }
                }
            }
            }
        }
        Spacer(Modifier.height(12.dp))
    }
}

@Composable
private fun TrackOrderButton(label: String, enabled: Boolean, onClick: () -> Unit) {
    Box(
        Modifier.padding(start = 4.dp).height(36.dp).clip(RoundedCornerShape(9.dp))
            .background(if (enabled) Fc.Chip else Fc.Raised).clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(horizontal = 8.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(label, style = FcType.Badge, color = if (enabled) Fc.Body else Fc.Detail)
    }
}

private fun Int.saturatingPlusOne() = if (this == Int.MAX_VALUE) this else this + 1
private fun Int.saturatingMinusOne() = if (this == Int.MIN_VALUE) this else this - 1
