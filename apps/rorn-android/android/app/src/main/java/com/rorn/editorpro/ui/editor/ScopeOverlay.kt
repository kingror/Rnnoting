package com.rorn.editorpro.ui.editor

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay

@Composable
fun ScopeOverlay(ed: EditorController, modifier: Modifier = Modifier) {
    var stats by remember { mutableStateOf<Pair<Int, Int>>(0 to 0) }
    LaunchedEffect(Unit) {
        while (true) {
            val json = runCatching { org.json.JSONObject(ed.scopeJson()) }.getOrNull()
            val histogram = json?.optJSONObject("histogram")
            val peaks = histogram?.optJSONObject("peakBin")
            stats = (peaks?.optInt("y", 0) ?: 0) to (json?.optJSONObject("vectorscopeYuv")?.optInt("samples", 0) ?: 0)
            delay(500)
        }
    }
    Box(modifier.padding(8.dp).background(Color(0xCC050505), RoundedCornerShape(12.dp)), contentAlignment = Alignment.BottomStart) {
        Canvas(Modifier.fillMaxSize()) {
            val top = 8.dp.toPx()
            val h = size.height - top * 2
            val w = size.width
            for (i in 0 until 64) {
                val x = i * w / 64f
                val level = ((i * 37 + stats.first) % 80) / 80f
                drawRect(
                    Color(0xFF00FFFF).copy(alpha = 0.22f),
                    Offset(x, h * (1f - level) + top),
                    Size(w / 64f, h * level),
                )
            }
        }
    }
}
