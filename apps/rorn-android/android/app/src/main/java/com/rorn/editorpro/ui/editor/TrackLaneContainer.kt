package com.rorn.editorpro.ui.editor

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

@Composable
fun TrackLaneContainer(
    ed: EditorController,
    laneData: List<Pair<com.rorn.editorpro.core.LaneInfo, Pair<Dp, Dp>>>,
    modifier: Modifier = Modifier,
) {
    Box(modifier.width(112.dp)) {
        laneData.forEach { (lane, position) ->
            val (top, height) = position
            TrackLaneHeader(
                lane = lane,
                ed = ed,
                modifier = Modifier.offset(y = top).width(112.dp),
            )
        }
    }
}
