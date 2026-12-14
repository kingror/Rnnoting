package com.rorn.editorpro.ui.editor

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.rorn.editorpro.R
import com.rorn.editorpro.core.DecoderMode
import com.rorn.editorpro.core.NormalizedRect
import com.rorn.editorpro.core.Placement
import com.rorn.editorpro.core.SafeZoneKind
import com.rorn.editorpro.core.SafeZonePreset
import com.rorn.editorpro.core.SafeZoneRegion
import com.rorn.editorpro.core.safeZoneGuides
import com.rorn.editorpro.ui.Fc
import com.rorn.editorpro.ui.FcType
import com.rorn.editorpro.ui.ToolPanel

@Composable
fun EditorSettingsPanel(ed: EditorController, close: () -> Unit, modifier: Modifier = Modifier) {
    var pendingDecoder by remember { mutableStateOf<DecoderMode?>(null) }
    val settings = ed.settings
    ToolPanel(stringResource(R.string.editor_settings_title), close, modifier, tag = "editor_settings_panel") {
        Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(stringResource(R.string.decoder_mode_title), style = FcType.Body, color = Fc.Title)
            DecoderMode.entries.forEach { mode ->
                val label = when (mode) {
                    DecoderMode.V264 -> stringResource(R.string.decoder_mode_v264)
                    DecoderMode.V264V265 -> stringResource(R.string.decoder_mode_hybrid)
                    DecoderMode.V265 -> stringResource(R.string.decoder_mode_v265)
                }
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp))
                        .background(if (settings.decoderMode == mode) Fc.Raised else Fc.Lane)
                        .clickable(role = Role.RadioButton) {
                            if (mode == DecoderMode.V264) ed.setDecoderMode(mode) else pendingDecoder = mode
                        }
                        .padding(horizontal = 10.dp, vertical = 6.dp)
                        .testTag("decoder_mode_${mode.name.lowercase()}"),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    RadioButton(selected = settings.decoderMode == mode, onClick = null)
                    Spacer(Modifier.width(6.dp))
                    Text(label, style = FcType.Body, color = Fc.Title, modifier = Modifier.weight(1f))
                    DecoderModeBadge(mode)
                }
            }
            if (settings.decoderMode != DecoderMode.V264) {
                Text(stringResource(R.string.decoder_mode_warning), style = FcType.BodySmall, color = Color(0xFFFFC857))
            }

            SettingToggle(
                title = stringResource(R.string.clean_slate_title),
                checked = settings.cleanSlate,
                tag = "clean_slate_toggle",
                onCheckedChange = { enabled -> ed.updateSettings(settings.copy(cleanSlate = enabled)) },
            )
            SettingToggle(
                title = stringResource(R.string.onion_skin_title),
                checked = settings.onionSkin,
                tag = "onion_skin_toggle",
                onCheckedChange = ed::setOnionSkin,
            )
            SettingToggle(
                title = stringResource(R.string.safe_zone_title),
                checked = settings.safeZones,
                tag = "safe_zone_toggle",
                onCheckedChange = ed::setSafeZones,
            )
            if (settings.safeZones) SafeZonePresetPicker(settings.safeZonePreset, ed::setSafeZonePreset)

            Spacer(Modifier.height(2.dp))
            Text(stringResource(R.string.audio_drop_markers_title), style = FcType.Body, color = Fc.Title)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                Button(
                    onClick = ed::suggestAudioDropMarkers,
                    enabled = ed.selectedClip?.hasAudio == true,
                    modifier = Modifier.weight(1f).testTag("suggest_audio_drop_markers"),
                ) { Text(stringResource(R.string.audio_drop_markers_suggest)) }
                if (ed.suggestedAudioMarkers.isNotEmpty()) {
                    Button(onClick = ed::applySuggestedAudioMarkers, modifier = Modifier.testTag("apply_audio_drop_markers")) {
                        Text(stringResource(R.string.audio_drop_markers_apply, ed.suggestedAudioMarkers.size))
                    }
                }
            }
            if (ed.suggestedAudioMarkers.isEmpty()) {
                Text(stringResource(R.string.audio_drop_markers_hint), style = FcType.BodySmall, color = Fc.Detail)
            }
        }
    }

    pendingDecoder?.let { mode ->
        AlertDialog(
            onDismissRequest = { pendingDecoder = null },
            title = { Text(stringResource(R.string.decoder_warning_title)) },
            text = { Text(stringResource(R.string.decoder_warning_body)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        ed.setDecoderMode(mode)
                        pendingDecoder = null
                    },
                    modifier = Modifier.testTag("confirm_decoder_mode"),
                ) { Text(stringResource(R.string.decoder_warning_enable)) }
            },
            dismissButton = {
                TextButton(onClick = { pendingDecoder = null }, modifier = Modifier.testTag("cancel_decoder_mode")) {
                    Text(stringResource(R.string.cancel))
                }
            },
            containerColor = Fc.Panel,
            titleContentColor = Fc.Title,
            textContentColor = Fc.Body,
        )
    }
}

@Composable
private fun DecoderModeBadge(mode: DecoderMode) {
    val label = when (mode) {
        DecoderMode.V264 -> "v264"
        DecoderMode.V264V265 -> "v264-v265"
        DecoderMode.V265 -> "v265"
    }
    Box(
        Modifier.clip(RoundedCornerShape(8.dp))
            .background(Fc.Black)
            .border(1.dp, Fc.Accent, RoundedCornerShape(8.dp))
            .padding(horizontal = 8.dp, vertical = 5.dp)
            .semantics { contentDescription = label },
    ) {
        Text(label, style = FcType.Label, color = Fc.Accent)
    }
}

@Composable
private fun SettingToggle(title: String, checked: Boolean, tag: String, onCheckedChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().height(48.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(title, style = FcType.Body, color = Fc.Title, modifier = Modifier.weight(1f))
        Switch(checked = checked, onCheckedChange = onCheckedChange, modifier = Modifier.size(width = 52.dp, height = 40.dp).testTag(tag))
    }
}

@Composable
private fun SafeZonePresetPicker(preset: SafeZonePreset, onSelect: (SafeZonePreset) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    val label = when (preset) {
        SafeZonePreset.AUTO -> stringResource(R.string.safe_zone_auto)
        SafeZonePreset.PORTRAIT9X16 -> stringResource(R.string.safe_zone_portrait)
        SafeZonePreset.LANDSCAPE16X9 -> stringResource(R.string.safe_zone_landscape)
        SafeZonePreset.SQUARE -> stringResource(R.string.safe_zone_square)
    }
    Box {
        Text(
            "${stringResource(R.string.safe_zone_preset)}: $label",
            style = FcType.Body,
            color = Fc.Accent,
            modifier = Modifier.clip(RoundedCornerShape(10.dp)).background(Fc.Raised)
                .clickable(role = Role.Button) { expanded = true }
                .padding(horizontal = 12.dp, vertical = 10.dp)
                .testTag("safe_zone_preset"),
        )
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            SafeZonePreset.entries.forEach { option ->
                val optionLabel = when (option) {
                    SafeZonePreset.AUTO -> stringResource(R.string.safe_zone_auto)
                    SafeZonePreset.PORTRAIT9X16 -> stringResource(R.string.safe_zone_portrait)
                    SafeZonePreset.LANDSCAPE16X9 -> stringResource(R.string.safe_zone_landscape)
                    SafeZonePreset.SQUARE -> stringResource(R.string.safe_zone_square)
                }
                DropdownMenuItem(
                    text = { Text(optionLabel) },
                    onClick = {
                        onSelect(option)
                        expanded = false
                    },
                )
            }
        }

        @Composable
        fun SafeZoneOverlay(preset: SafeZonePreset, width: UInt, height: UInt, placement: Placement?, modifier: Modifier = Modifier) {
            val regions = remember(preset, width, height) {
                runCatching { safeZoneGuides(preset, width, height) }.getOrElse { emptyList<SafeZoneRegion>() }
            }
            val density = LocalDensity.current
            Canvas(modifier) {
                if (width == 0u || height == 0u) return@Canvas
                val selected = placement?.let {
                    val halfWidth = it.width * it.scale / 2.0
                    val halfHeight = it.height * it.scale / 2.0
                    NormalizedRect(
                        left = ((it.x - halfWidth) / width.toDouble()).toFloat().coerceIn(0f, 1f),
                        top = ((it.y - halfHeight) / height.toDouble()).toFloat().coerceIn(0f, 1f),
                        right = ((it.x + halfWidth) / width.toDouble()).toFloat().coerceIn(0f, 1f),
                        bottom = ((it.y + halfHeight) / height.toDouble()).toFloat().coerceIn(0f, 1f),
                    )
                }
                for (region in regions) {
                    val bounds = region.bounds
                    val collision = selected?.let { intersects(bounds, it) } == true
                    val color = if (collision) Color(0xFFFF5B66) else if (region.kind == SafeZoneKind.THUMB_REACH) Color(0xFFFFC857) else Fc.Accent
                    val topLeft = Offset(bounds.left * size.width, bounds.top * size.height)
                    val rectSize = androidx.compose.ui.geometry.Size((bounds.right - bounds.left) * size.width, (bounds.bottom - bounds.top) * size.height)
                    drawRect(color.copy(alpha = 0.13f), topLeft, rectSize)
                    drawRect(color.copy(alpha = 0.8f), topLeft, rectSize, style = Stroke(with(density) { 1.dp.toPx() }))
                }
            }
        }

        private fun intersects(a: NormalizedRect, b: NormalizedRect): Boolean =
            a.left < b.right && b.left < a.right && a.top < b.bottom && b.top < a.bottom
    }
}
