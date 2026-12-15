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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.rorn.editorpro.ui.Fc
import com.rorn.editorpro.ui.FcType
import com.rorn.editorpro.ui.ToolPanel
import kotlinx.coroutines.delay
import org.json.JSONArray

@Composable
fun ProxyPanel(ed: EditorController, close: () -> Unit, modifier: Modifier = Modifier) {
    var proxiesEnabled by remember(ed.proxyEnabledState) { mutableStateOf(ed.proxyEnabledState) }
    var progress by remember { mutableFloatStateOf(0f) }
    var statusText by remember { mutableStateOf("Ready") }

    LaunchedEffect(proxiesEnabled) {
        while (proxiesEnabled) {
            val jobs = runCatching { JSONArray(ed.proxyStatus()) }.getOrNull()
            var active = false
            var current = 0f
            if (jobs != null) {
                for (i in 0 until jobs.length()) {
                    val job = jobs.optJSONObject(i) ?: continue
                    if (!job.optBoolean("finished", false)) {
                        active = true
                        current = maxOf(current, job.optDouble("progress", 0.0).toFloat())
                    }
                }
            }
            progress = current
            statusText = if (active) "Generating proxy… ${Math.round(progress * 100)}%" else "Proxy ready"
            delay(750)
        }
    }

    ToolPanel("Proxy performance", close, modifier, tag = "proxy_panel") {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text("Use proxies", style = FcType.Label, color = Fc.Title)
                Text("Playback preview; export uses originals", style = FcType.Caption, color = Fc.Secondary)
            }
            Switch(
                checked = proxiesEnabled,
                onCheckedChange = { on ->
                    proxiesEnabled = on
                    ed.setProxiesEnabled(on)
                },
                colors = SwitchDefaults.colors(
                    checkedTrackColor = Fc.Accent,
                    checkedThumbColor = Color.White,
                    uncheckedTrackColor = Fc.Chip,
                    uncheckedThumbColor = Fc.Detail,
                ),
            )
        }
        Spacer(Modifier.height(12.dp))
        ProxyAction("Generate 540p proxy") {
            ed.createProxies("h264_quarter")
        }
        Spacer(Modifier.height(8.dp))
        ProxyAction("Generate 720p proxy") {
            ed.createProxies("h264_half")
        }
        Spacer(Modifier.height(12.dp))
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.weight(1f).height(6.dp).clip(CircleShape).background(Fc.Raised)) {
                Box(Modifier.fillMaxWidth(progress).height(6.dp).clip(CircleShape).background(Fc.Accent))
            }
            Text(statusText, Modifier.padding(start = 10.dp), style = FcType.Caption, color = Fc.Secondary)
        }
        Spacer(Modifier.height(8.dp))
        ProxyAction("Detach proxies") { ed.detachSelectedProxies() }
        Spacer(Modifier.height(8.dp))
        ProxyAction("Clean proxy cache") { ed.cleanupProxyCache() }
    }
}

@Composable
private fun ProxyAction(label: String, onClick: () -> Unit) {
    Box(
        Modifier.padding(horizontal = 12.dp).fillMaxWidth().height(44.dp)
            .clip(RoundedCornerShape(12.dp)).background(Fc.Raised)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 12.dp),
        contentAlignment = Alignment.CenterStart,
    ) {
        Text(label, style = FcType.Label, color = Fc.Body)
    }
}
