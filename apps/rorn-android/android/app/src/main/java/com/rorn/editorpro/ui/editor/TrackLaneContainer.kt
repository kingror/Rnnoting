package com.rorn.editorpro.ui.editor

import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.width
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

@Composable
fun TrackLaneContainer(
    ed: EditorController,
    laneData: List<Pair<com.rorn.editorpro.core.LaneInfo, Pair<Dp, Dp>>>,
    scrollRange: Float,
    onVerticalScroll: (Float) -> Unit,
    modifier: Modifier = Modifier,
) {
    val scroll by rememberUpdatedState(onVerticalScroll)
    Box(
        modifier.width(112.dp).fillMaxHeight().clipToBounds().pointerInput(scrollRange) {
            if (scrollRange > 0f) {
                detectVerticalDragGestures { change, dragAmount ->
                    change.consume()
                    scroll(dragAmount)
                }
            }
        },
    ) {
        laneData.forEach { (lane, position) ->
            val top = position.first
            TrackLaneHeader(
                lane = lane,
                ed = ed,
                modifier = Modifier.offset(y = top).width(112.dp),
            )
        }
    }
}
