package com.rorn.editorpro.ui.editor

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.rorn.editorpro.core.ClipInfo
import com.rorn.editorpro.core.SpeedRampKnot
import com.rorn.editorpro.ui.Fc
import com.rorn.editorpro.ui.FcSize
import com.rorn.editorpro.ui.FcType
import com.rorn.editorpro.ui.PanelAction
import com.rorn.editorpro.ui.LucideIcons
import com.rorn.editorpro.ui.glyph
import com.rorn.editorpro.ui.ToolPanel
import kotlin.math.roundToInt
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.roundToLong

@Composable
fun SpeedRampSheet(ed: EditorController, clip: ClipInfo, close: () -> Unit, modifier: Modifier = Modifier) {
    var points by remember(clip.id, clip.speedRamp) {
        mutableStateOf(
            clip.speedRamp.takeIf { it.size >= 2 } ?: listOf(
                SpeedRampKnot(0.0, 1.0),
                SpeedRampKnot(0.25, 1.0),
                SpeedRampKnot(0.5, 1.0),
                SpeedRampKnot(0.75, 1.0),
                SpeedRampKnot(1.0, 1.0),
            ),
        )
    }
    val onSpeedChange: (Int, Double) -> Unit = { index, speed ->
        points = points.mapIndexed { i, knot -> if (i == index) SpeedRampKnot(knot.position, (speed * 100).roundToInt() / 100.0) else knot }
    }
    val sourceDuration = clip.speedRampSourceDuration.takeIf { it > 0 } ?: (clip.duration * clip.speed).toLong()
    var timeScale = 0.0
    points.zipWithNext().forEach { (a, b) ->
        val span = b.position - a.position
        val slope = (b.speed - a.speed) / span
        timeScale += if (kotlin.math.abs(slope) < 1e-12) span / a.speed else ln(b.speed / a.speed) / slope
    }
    val projectedDuration = max(ed.frameTicks, (sourceDuration * timeScale).roundToLong())
    ToolPanel(
        "Speed ramp", close, modifier, tag = "speed_ramp_sheet",
        actions = {
            PanelAction(
                LucideIcons.Undo2.glyph(),
                "Reset speed ramp",
                { points = points.map { SpeedRampKnot(it.position, 1.0) }; ed.setSpeedRamp(emptyList()) },
                tag = "speed_ramp_reset",
            )
        },
    ) {
        Text("Drag the curve to set playback speed (0.1×–10×). Audio pitch follows the ramp.", style = FcType.Caption, color = Fc.Detail, modifier = Modifier.padding(horizontal = FcSize.PanelPadding))
        Spacer(Modifier.height(8.dp))
        SpeedCurveGraph(points, onSpeedChange, Modifier.padding(horizontal = FcSize.PanelPadding).testTag("speed_curve_graph"))
        Row(Modifier.fillMaxWidth().padding(horizontal = FcSize.PanelPadding), horizontalArrangement = Arrangement.SpaceBetween) {
            Text("0.1×", style = FcType.Caption, color = Fc.Detail)
            Text("10×", style = FcType.Caption, color = Fc.Detail)
        }
        Spacer(Modifier.height(8.dp))
        Text(
            "Duration: ${TimelineMath.clock(projectedDuration)} ${TimelineMath.frameOfSecond(projectedDuration, ed.rateNum, ed.rateDen)}",
            style = FcType.Caption, color = Fc.Secondary, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(12.dp))
        androidx.compose.material3.Button(
            onClick = { ed.setSpeedRamp(points) },
            modifier = Modifier.fillMaxWidth().padding(horizontal = FcSize.PanelPadding).testTag("speed_ramp_apply"),
        ) { Text("Apply speed ramp") }
        Spacer(Modifier.height(8.dp))
    }
}
