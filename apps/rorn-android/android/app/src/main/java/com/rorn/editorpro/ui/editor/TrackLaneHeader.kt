package com.rorn.editorpro.ui.editor

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.rorn.editorpro.core.LaneInfo
import com.rorn.editorpro.core.LaneKind
import com.rorn.editorpro.core.ClipKind
import com.rorn.editorpro.ui.Fc
import com.rorn.editorpro.ui.FcType
import com.rorn.editorpro.ui.GlyphIcon
import com.rorn.editorpro.ui.LucideIcons
import com.rorn.editorpro.ui.glyph

@Composable
fun TrackLaneHeader(
    lane: LaneInfo,
    ed: EditorController,
    modifier: Modifier = Modifier,
) {
    val light = Fc.Black == Color.White
    val accent = when (lane.kind) {
        LaneKind.MAIN -> Fc.Accent
        LaneKind.OVERLAY -> if (lane.clips.any { it.kind == ClipKind.TEXT }) {
            if (light) Color(0xFF9C276E) else Color(0xFFF59FFF)
        } else {
            if (light) Color(0xFF005E8C) else Color(0xFF6BC7FF)
        }
        LaneKind.AUDIO -> if (light) Color(0xFF007A44) else Color(0xFF19D979)
    }
    val label = when (lane.kind) {
        LaneKind.MAIN -> "V1 · MAIN VIDEO"
        LaneKind.OVERLAY -> if (lane.clips.any { it.kind == ClipKind.TEXT }) "T${lane.index} · TITLE" else "V${lane.index.toLong() + 1} · OVERLAY"
        LaneKind.AUDIO -> "A${-lane.index.toLong()} · AUDIO"
    }
    Row(
        modifier
            .height(48.dp)
            .background(Fc.Black)
            .border(1.dp, accent.copy(alpha = 0.38f), RoundedCornerShape(topEnd = 10.dp, bottomEnd = 10.dp))
            .padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Box(Modifier.size(3.dp, 32.dp).background(accent, RoundedCornerShape(2.dp)))
        Text(label, Modifier.weight(1f), style = FcType.Badge, color = accent)
        TrackToggle(
            (if (lane.muted) LucideIcons.VolumeX else LucideIcons.Volume2).glyph(),
            if (lane.muted) "Unmute track" else "Mute track",
        ) { ed.setTrackMuted(lane.track, !lane.muted) }
        TrackToggle(
            (if (lane.locked) LucideIcons.Ban else LucideIcons.Snowflake).glyph(),
            if (lane.locked) "Unlock track" else "Lock track",
        ) { ed.setTrackLocked(lane.track, !lane.locked) }
        if (lane.kind != LaneKind.AUDIO) {
            TrackToggle(
                (if (lane.enabled) LucideIcons.Layers else LucideIcons.Ban).glyph(),
                if (lane.enabled) "Hide track" else "Show track",
            ) { ed.setTrackVisible(lane.track, !lane.enabled) }
        }
    }
}

@Composable
private fun TrackToggle(glyph: com.rorn.editorpro.ui.Glyph, description: String, onClick: () -> Unit) {
    Box(
        Modifier
            .size(28.dp)
            .clip(RoundedCornerShape(7.dp))
            .clickable(role = Role.Button, onClick = onClick)
            .semantics { contentDescription = description },
        contentAlignment = Alignment.Center,
    ) {
        GlyphIcon(glyph, Fc.Icon, size = 17.dp)
    }
}
