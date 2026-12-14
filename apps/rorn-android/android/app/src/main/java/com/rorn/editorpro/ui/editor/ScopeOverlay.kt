package com.rorn.editorpro.ui.editor

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.rorn.editorpro.R
import com.rorn.editorpro.ui.Fc
import com.rorn.editorpro.ui.FcType
import kotlinx.coroutines.delay
import org.json.JSONObject

private data class WaveLevel(val min: Float, val max: Float, val mean: Float)
private data class WaveTrace(val name: String, val color: Color, val levels: List<WaveLevel?>)
private data class HistogramTrace(val color: Color, val bins: List<Int>)
private data class VectorPoint(val cb: Float, val cr: Float, val share: Float)
private data class ScopeData(
    val waveform: List<WaveTrace> = emptyList(),
    val parade: List<WaveTrace> = emptyList(),
    val histogram: List<HistogramTrace> = emptyList(),
    val vectorscope: List<VectorPoint> = emptyList(),
)

@Composable
fun ScopeOverlay(ed: EditorController, modifier: Modifier = Modifier) {
    var data by remember { mutableStateOf(ScopeData()) }
    LaunchedEffect(ed) {
        while (true) {
            data = runCatching { parseScopes(JSONObject(ed.scopeJson())) }.getOrDefault(ScopeData())
            delay(500)
        }
    }

    Column(
        modifier.fillMaxSize().padding(8.dp)
            .background(Color(0xE605070B), RoundedCornerShape(12.dp))
            .padding(horizontal = 10.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        ScopeChart("Waveform", Modifier.weight(1f)) { drawWaveform(data.waveform) }
        ScopeChart(stringResource(R.string.scope_rgb_parade), Modifier.weight(1f)) { drawParade(data.parade) }
        ScopeChart("Histogram", Modifier.weight(1f)) { drawHistogram(data.histogram) }
        ScopeChart("Vectorscope", Modifier.weight(1f)) { drawVectorscope(data.vectorscope) }
    }
}

@Composable
private fun ScopeChart(label: String, modifier: Modifier = Modifier, draw: androidx.compose.ui.graphics.drawscope.DrawScope.() -> Unit) {
    Column(modifier.fillMaxWidth()) {
        Text(label, style = FcType.Caption, color = Fc.Secondary)
        Canvas(Modifier.fillMaxWidth().weight(1f)) {
            drawRect(Color.White.copy(alpha = 0.04f))
            draw()
        }
    }
}

private fun parseScopes(json: JSONObject): ScopeData {
    val waveform = parseWaveTraces(json, "waveform")
    val parade = parseWaveTraces(json, "parade")

    val histogram = listOf(
        "r" to Color(0xFFFF6464),
        "g" to Color(0xFF66E08A),
        "b" to Color(0xFF689CFF),
    ).mapNotNull { (channel, color) ->
        val bins = json.optJSONObject("histogram")?.optJSONArray(channel) ?: return@mapNotNull null
        HistogramTrace(color, List(bins.length()) { bins.optInt(it) })
    }

    val vectorscope = json.optJSONObject("vectorscopeYuv")?.optJSONArray("peaks")
        ?.let { peaks ->
            List(peaks.length()) { index ->
                peaks.optJSONObject(index)?.let { peak ->
                    VectorPoint(
                        peak.optDouble("cb").toFloat(),
                        peak.optDouble("cr").toFloat(),
                        peak.optDouble("share").toFloat(),
                    )
                }
            }.filterNotNull()
        }.orEmpty()

    return ScopeData(waveform, parade, histogram, vectorscope)
}

private fun parseWaveTraces(json: JSONObject, scope: String): List<WaveTrace> {
    val traces = json.optJSONObject(scope)?.optJSONObject("traces") ?: return emptyList()
    val colors = mapOf(
        "r" to Color(0xFFFF6464),
        "g" to Color(0xFF66E08A),
        "b" to Color(0xFF689CFF),
    )
    return listOf("r", "g", "b").mapNotNull { name ->
        val values = traces.optJSONArray(name.uppercase()) ?: return@mapNotNull null
        WaveTrace(
            name,
            colors.getValue(name),
            List(values.length()) { index ->
                values.optJSONObject(index)?.let { level ->
                    WaveLevel(
                        level.optDouble("min").toFloat(),
                        level.optDouble("max").toFloat(),
                        level.optDouble("mean").toFloat(),
                    )
                }
            },
        )
    }
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawWaveform(traces: List<WaveTrace>) {
    val top = size.height * 0.08f
    val bottom = size.height * 0.92f
    for (line in 1..3) {
        val y = top + (bottom - top) * line / 4f
        drawLine(Color.White.copy(alpha = 0.10f), Offset(0f, y), Offset(size.width, y), 1f)
    }
    traces.forEach { trace ->
        val levels = trace.levels
        if (levels.size < 2) return@forEach
        val xStep = size.width / (levels.size - 1).coerceAtLeast(1)
        levels.forEachIndexed { index, level ->
            if (level != null) {
                val x = index * xStep
                val high = bottom - (level.max / 100f).coerceIn(0f, 1f) * (bottom - top)
                val low = bottom - (level.min / 100f).coerceIn(0f, 1f) * (bottom - top)
                drawLine(trace.color.copy(alpha = 0.38f), Offset(x, high), Offset(x, low), 2f)
                if (index > 0) {
                    val previous = levels[index - 1]
                    if (previous != null) {
                        val previousMean = bottom - (previous.mean / 100f).coerceIn(0f, 1f) * (bottom - top)
                        val mean = bottom - (level.mean / 100f).coerceIn(0f, 1f) * (bottom - top)
                        drawLine(trace.color, Offset((index - 1) * xStep, previousMean), Offset(x, mean), 1.5f)
                    }
                }
            }
        }
    }
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawParade(traces: List<WaveTrace>) {
    val channelWidth = size.width / 3f
    for (channel in 1..2) {
        val x = channel * channelWidth
        drawLine(Color.White.copy(alpha = 0.12f), Offset(x, 0f), Offset(x, size.height), 1f)
    }
    for (line in 1..3) {
        val y = size.height * line / 4f
        drawLine(Color.White.copy(alpha = 0.10f), Offset(0f, y), Offset(size.width, y), 1f)
    }
    traces.forEach { trace ->
        val channel = when (trace.name) {
            "r" -> 0
            "g" -> 1
            "b" -> 2
            else -> return@forEach
        }
        val levels = trace.levels
        if (levels.size < 2) return@forEach
        val xStart = channel * channelWidth
        val xStep = channelWidth / (levels.size - 1)
        levels.forEachIndexed { index, level ->
            if (level != null) {
                val x = xStart + index * xStep
                val high = size.height * (1f - (level.max / 100f).coerceIn(0f, 1f))
                val low = size.height * (1f - (level.min / 100f).coerceIn(0f, 1f))
                drawLine(trace.color.copy(alpha = 0.38f), Offset(x, high), Offset(x, low), 2f)
                if (index > 0) {
                    val previous = levels[index - 1]
                    if (previous != null) {
                        val previousMean = size.height * (1f - (previous.mean / 100f).coerceIn(0f, 1f))
                        val mean = size.height * (1f - (level.mean / 100f).coerceIn(0f, 1f))
                        drawLine(trace.color, Offset(x - xStep, previousMean), Offset(x, mean), 1.5f)
                    }
                }
            }
        }
    }
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawHistogram(traces: List<HistogramTrace>) {
    val maxBin = traces.maxOfOrNull { trace -> trace.bins.maxOrNull() ?: 0 }?.coerceAtLeast(1) ?: 1
    traces.forEach { trace ->
        if (trace.bins.size < 2) return@forEach
        val xStep = size.width / (trace.bins.size - 1)
        for (index in 1 until trace.bins.size) {
            val previousY = size.height * (1f - trace.bins[index - 1].toFloat() / maxBin)
            val y = size.height * (1f - trace.bins[index].toFloat() / maxBin)
            drawLine(
                trace.color.copy(alpha = 0.78f),
                Offset((index - 1) * xStep, previousY),
                Offset(index * xStep, y),
                1.2f,
            )
        }
    }
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawVectorscope(points: List<VectorPoint>) {
    val radius = size.minDimension * 0.44f
    val center = Offset(size.width / 2f, size.height / 2f)
    for (fraction in listOf(0.35f, 0.68f, 1f)) {
        drawCircle(Color.White.copy(alpha = 0.12f), radius * fraction, center, style = Stroke(1f))
    }
    drawLine(Color.White.copy(alpha = 0.12f), Offset(center.x - radius, center.y), Offset(center.x + radius, center.y), 1f)
    drawLine(Color.White.copy(alpha = 0.12f), Offset(center.x, center.y - radius), Offset(center.x, center.y + radius), 1f)
    val skinAngle = Math.toRadians(123.0)
    val skinDirection = Offset(
        (kotlin.math.cos(skinAngle) * radius).toFloat(),
        (-kotlin.math.sin(skinAngle) * radius).toFloat(),
    )
    drawLine(Color(0xFFFFB38A).copy(alpha = 0.45f), center - skinDirection, center + skinDirection, 1.2f)
    points.forEach { point ->
        val position = Offset(
            center.x + (point.cb / 50f).coerceIn(-1f, 1f) * radius,
            center.y - (point.cr / 50f).coerceIn(-1f, 1f) * radius,
        )
        drawCircle(Color(0xFF6DD6FF).copy(alpha = (0.25f + point.share * 8f).coerceIn(0.25f, 0.9f)), 2.5f, position)
    }
}
