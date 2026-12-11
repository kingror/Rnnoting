package com.rorn.editorpro.ui.editor

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.rorn.editorpro.ui.Fc
import com.rorn.editorpro.ui.FcType
import com.rorn.editorpro.ui.ToolPanel

@Composable
fun AudioDuckingPanel(ed: EditorController, close: () -> Unit, modifier: Modifier = Modifier) {
    var kind by remember { mutableStateOf("music") }
    ToolPanel("Audio ducking", close, modifier, tag = "audio_ducking_panel") {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            listOf("dialogue", "music", "sfx", "ambience").forEach { audioKind ->
                val selected = kind == audioKind
                Box(
                    Modifier.weight(1f).height(36.dp).clip(RoundedCornerShape(18.dp))
                        .background(if (selected) Fc.Accent else Fc.Raised)
                        .clickable(role = Role.Button) { kind = audioKind },
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        audioKind.replaceFirstChar { it.uppercase() },
                        style = FcType.Caption,
                        color = if (selected) Fc.Black else Fc.Body,
                    )
                }
            }
        }
        Spacer(Modifier.height(12.dp))
        Canvas(Modifier.fillMaxWidth().height(100.dp).padding(horizontal = 12.dp)) {
            val w = size.width
            val h = size.height
            drawRect(Fc.Raised, size = size)
            val points = listOf(
                Offset(0f, h * 0.25f),
                Offset(w * 0.18f, h * 0.25f),
                Offset(w * 0.28f, h * 0.78f),
                Offset(w * 0.68f, h * 0.78f),
                Offset(w * 0.78f, h * 0.25f),
                Offset(w, h * 0.25f),
            )
            for (i in 0 until points.size - 1) {
                drawLine(Fc.AccentLight, points[i], points[i + 1], 3.dp.toPx())
            }
            for (point in points) drawCircle(Color.White, 5.dp.toPx(), point)
        }
        Spacer(Modifier.height(12.dp))
        Box(
            Modifier.fillMaxWidth().padding(horizontal = 12.dp).height(44.dp)
                .clip(RoundedCornerShape(12.dp)).background(Fc.Accent)
                .clickable(role = Role.Button) {
                    ed.setSelectedAudioType(kind)
                    ed.generateAudioDucking()
                },
            contentAlignment = Alignment.Center,
        ) {
            Text("Generate ducking", style = FcType.Label, color = Fc.Black)
        }
        Spacer(Modifier.height(12.dp))
    }
}
