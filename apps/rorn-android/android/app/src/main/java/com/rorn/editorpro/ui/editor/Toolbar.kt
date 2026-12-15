package com.rorn.editorpro.ui.editor

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.rorn.editorpro.core.ClipInfo
import com.rorn.editorpro.core.ClipKind
import com.rorn.editorpro.core.BatchAction
import com.rorn.editorpro.ui.Fc
import com.rorn.editorpro.ui.FcSize
import com.rorn.editorpro.ui.Glyph
import com.rorn.editorpro.ui.GlyphIcon
import com.rorn.editorpro.ui.Glyphs
import com.rorn.editorpro.ui.LucideIcons
import com.rorn.editorpro.ui.ToolTile
import com.rorn.editorpro.ui.glyph

/** One tool on the bar. */
data class Tool(val tag: String, val label: String, val glyph: Glyph, val enabled: Boolean = true, val active: Boolean = false, val onClick: () -> Unit)

/**
 * The tool bar under the timeline: what can be added when nothing is selected, the selected
 * clip's tools otherwise, and the submenus some of them open.
 */
@Composable
fun EditorToolbar(ed: EditorController, modifier: Modifier = Modifier) {
    val clip = ed.selectedClip
    val caption = ed.selectedCaptionInfo
    val (back, tools) = when {
        ed.batchMode -> Pair<(() -> Unit)?, List<Tool>>({ ed.toggleBatchMode() }, batchTools(ed))
        ed.submenu == Submenu.Files -> Pair({ ed.submenu = Submenu.None }, filesTools(ed))
        clip != null && ed.submenu == Submenu.Retime -> Pair({ ed.submenu = Submenu.None }, retimeTools(ed, clip))
        clip != null && ed.submenu == Submenu.ClipAudio -> Pair({ ed.submenu = Submenu.None }, clipAudioTools(ed, clip))
        clip != null -> Pair({ ed.select(null) }, clipTools(ed, clip))
        caption != null -> Pair({ ed.selectedCaption = null }, captionTools(ed, caption.id))
        else -> Pair(null, addTools(ed))
    }
    // a submenu's back button goes up a level (a double chevron); a clip's clears the selection
    ToolRow(tools, back, deep = clip != null && (ed.submenu == Submenu.Retime || ed.submenu == Submenu.ClipAudio), modifier)
}

@Composable
private fun ToolRow(tools: List<Tool>, back: (() -> Unit)?, deep: Boolean, modifier: Modifier) {
    BoxWithConstraints(modifier.fillMaxWidth().height(FcSize.ToolTile)) {
        // with a back button the tools start clear of it and centre in what is left
        val start = if (back != null) 43.5.dp else 0.dp
        val end = if (back != null) 15.dp else 0.dp
        val fits = FcSize.ToolTile * tools.size <= maxWidth - start - end
        val scrollState = rememberScrollState()
        Box(
            Modifier
                .fillMaxWidth()
                .clipToBounds()
                .padding(start = start, end = end),
        ) {
            if (fits) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
                    for (t in tools) ToolTile(t.glyph, t.label, t.onClick, enabled = t.enabled, active = t.active, tag = t.tag)
                }
            } else {
                Row(
                    Modifier.horizontalScroll(scrollState),
                    horizontalArrangement = Arrangement.Start,
                ) {
                    Spacer(Modifier.width(8.dp))
                    for (t in tools) ToolTile(t.glyph, t.label, t.onClick, enabled = t.enabled, active = t.active, tag = t.tag)
                    Spacer(Modifier.width(8.dp))
                }
            }
        }
        if (back != null) {
            Box(
                Modifier
                    .align(Alignment.CenterStart)
                    .width(48.dp)
                    .height(FcSize.ToolTile)
                    .background(Brush.horizontalGradient(0.7f to Fc.Black, 1f to Color.Transparent)),
            )
            Box(
                Modifier
                    // level with the top of the tool row, not centred in it
                    .align(Alignment.TopStart)
                    .padding(start = 10.dp)
                    .size(width = 28.dp, height = 58.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(Fc.Raised)
                    .clickable(role = Role.Button, onClick = back)
                    .testTag("editor_toolbar_back")
                    .semantics { contentDescription = "Back" },
                contentAlignment = Alignment.Center,
            ) {
                GlyphIcon((if (deep) LucideIcons.ChevronsLeft else LucideIcons.ChevronLeft).glyph(), Fc.Icon, size = 20.dp)
            }
        }
    }
}

private fun batchTools(ed: EditorController) = listOf(
    Tool("batch_delete", "Delete", LucideIcons.Trash2.glyph(), enabled = ed.batchSelection.isNotEmpty()) { ed.batch(BatchAction.DELETE) },
    Tool("batch_mute", "Mute", LucideIcons.VolumeX.glyph(), enabled = ed.batchSelection.isNotEmpty()) { ed.batch(BatchAction.MUTE) },
    Tool("batch_normalize", "Normalize", LucideIcons.AudioLines.glyph(), enabled = ed.batchSelection.isNotEmpty()) { ed.batch(BatchAction.NORMALIZE_VOLUME) },
    Tool("batch_speed", "Speed 1x", LucideIcons.Gauge.glyph(), enabled = ed.batchSelection.isNotEmpty()) { ed.batch(BatchAction.SET_SPEED, 1.0) },
    Tool("batch_duration", "4 sec", LucideIcons.Timer.glyph(), enabled = ed.batchSelection.isNotEmpty()) { ed.batch(BatchAction.SET_DURATION, 4.0) },
    Tool("batch_transition", "Transition", LucideIcons.Columns2.glyph(), enabled = ed.batchSelection.size >= 2) { ed.batch(BatchAction.APPLY_TRANSITION, 0.4) },
)

private fun addTools(ed: EditorController) = listOf(
    Tool("editor_tool_audio", "Audio", LucideIcons.Music.glyph()) { ed.openAudioPicker() },
    Tool("editor_tool_text", "Text", LucideIcons.Type.glyph()) { ed.panel = Panel.TextInput(null) },
    Tool("editor_tool_watermark", "Watermark", LucideIcons.Layers.glyph()) { ed.panel = Panel.Watermark },
    Tool("editor_tool_captions", "Captions", LucideIcons.Captions.glyph(), enabled = ed.duration > 0) { ed.panel = Panel.Captions },
    Tool("editor_tool_files", "Files", LucideIcons.File.glyph()) { ed.submenu = Submenu.Files },
    Tool("editor_tool_blank", "Blank", LucideIcons.RectangleHorizontal.glyph()) { ed.addBlank() },
    Tool("editor_tool_aspect_ratio", "Aspect ratio", LucideIcons.Ratio.glyph()) { ed.panel = Panel.AspectRatio },
    Tool("editor_tool_select_multiple", "Select multiple", LucideIcons.CopyCheck.glyph()) { ed.toggleBatchMode() },
)

private fun filesTools(ed: EditorController) = listOf(
    Tool("editor_tool_files_visual", "Images and videos", LucideIcons.Images.glyph()) { ed.addMedia(PickKind.FilesVisual) },
    Tool("editor_tool_files_audio", "Audio files", LucideIcons.Music.glyph()) { ed.addMedia(PickKind.FilesAudio) },
)

/** Whether the playhead is far enough inside [c] to split it (two frames from each end). */
private fun canSplit(ed: EditorController, c: ClipInfo): Boolean {
    val margin = ed.frameTicks * 2
    return ed.playhead >= c.start + margin && ed.playhead <= c.start + c.duration - margin
}

private fun clipTools(ed: EditorController, c: ClipInfo): List<Tool> {
    val split = Tool("editor_tool_split", "Split", LucideIcons.Scissors.glyph(), enabled = canSplit(ed, c)) { ed.split() }
    val trim = Tool("editor_tool_trim", "Trim", LucideIcons.Replace.glyph()) { ed.panel = Panel.Trim }
    val delete = Tool("editor_tool_delete", "Delete", LucideIcons.Trash2.glyph()) { ed.delete() }
    val duplicate = Tool("editor_tool_duplicate", "Duplicate", LucideIcons.CopyPlus.glyph()) { ed.duplicate() }
    val replace = Tool("editor_tool_replace", "Replace", LucideIcons.Replace.glyph()) { ed.replaceSelected() }
    val onMain = ed.isMain(c.id)
    val picture = listOfNotNull(
        Tool("editor_tool_filters", "Filters", LucideIcons.SwatchBook.glyph()) { ed.panel = Panel.Filters },
        if (onMain) Tool("editor_tool_effects", "Effects", LucideIcons.WandSparkles.glyph()) { ed.panel = Panel.Effects } else null,
        Tool("editor_tool_opacity", "Opacity", Glyphs.Checker) { ed.panel = Panel.Opacity },
        Tool("editor_tool_keyframes", "Keyframes", LucideIcons.Timer.glyph()) { ed.panel = Panel.Keyframes },
        Tool("editor_tool_layers", "Layers", LucideIcons.Layers.glyph()) { ed.panel = Panel.LayerManager },
        Tool("editor_tool_blend", "Blend", LucideIcons.Blend.glyph()) { ed.panel = Panel.BlendMode },
        Tool("editor_tool_chroma", "Chroma Key", LucideIcons.Snowflake.glyph()) { ed.panel = Panel.ChromaKey },
        Tool("editor_tool_mask", "Mask", LucideIcons.SquareDashed.glyph()) { ed.panel = Panel.Masking },
        Tool("editor_tool_color_wheels", "Wheels", LucideIcons.SwatchBook.glyph()) { ed.panel = Panel.ColorWheels },
        Tool("editor_tool_color_curves", "Curves", LucideIcons.ChartSpline.glyph()) { ed.panel = Panel.ColorCurves },
        Tool("editor_tool_lut", "LUT", LucideIcons.Layers.glyph()) { ed.panel = Panel.LutBrowser },
        Tool("editor_tool_color_grading", "Color", LucideIcons.SwatchBook.glyph()) { ed.panel = Panel.ColorGrading },
        Tool("editor_tool_scopes", "Scopes", LucideIcons.ChartSpline.glyph()) { ed.panel = Panel.ScopeOverlay },
        Tool("editor_tool_proxy", "Proxy", LucideIcons.Gauge.glyph()) { ed.panel = Panel.Proxy },
        Tool("editor_tool_ducking", "Ducking", LucideIcons.ChartSpline.glyph()) { ed.panel = Panel.AudioDucking },
        // Lucide names these by their axis line: "flip-vertical-2" has left/right arrows (a mirror)
        // one-tap toggles with no on/off look: the preview shows which way the picture faces
        Tool("editor_tool_flip_h", "Mirror", LucideIcons.FlipVertical2.glyph()) { ed.toggleMirror() },
        Tool("editor_tool_flip_v", "Flip", LucideIcons.FlipHorizontal2.glyph()) { ed.toggleFlip() },
    )
    return when (c.kind) {
        ClipKind.MISSING -> listOf(delete, replace)
        ClipKind.TEXT -> listOf(
            Tool("editor_tool_edit_text", "Edit text", LucideIcons.Keyboard.glyph()) { ed.panel = Panel.TextInput(c.id) },
            Tool("editor_tool_style", "Style", LucideIcons.Paintbrush.glyph()) { ed.panel = Panel.TextStyle },
            split, trim, delete, duplicate,
        )
        ClipKind.AUDIO -> listOfNotNull(
            if (c.speech) Tool("editor_tool_edit_speech", "Edit speech", LucideIcons.Speech.glyph()) { ed.panel = Panel.Speech(c.id) } else null,
            split, trim, delete,
            Tool("editor_tool_volume", "Volume", (if (c.muted) LucideIcons.VolumeX else LucideIcons.Volume2).glyph()) { ed.panel = Panel.Volume },
            Tool("editor_tool_fade", "Fade", LucideIcons.ChartSpline.glyph()) { ed.panel = Panel.Fade },
            duplicate, replace,
        )
        ClipKind.BLANK -> listOf(split, trim, delete, duplicate, replace)
        ClipKind.IMAGE -> listOf(split, trim, delete) + picture + listOf(duplicate, replace)
        ClipKind.VIDEO -> listOfNotNull(
            split, trim, delete,
            Tool("editor_tool_retime_submenu", "Retime", LucideIcons.Timer.glyph()) { ed.submenu = Submenu.Retime },
            if (c.hasAudio) Tool("editor_tool_audio_submenu", "Audio", (if (c.muted) LucideIcons.VolumeX else LucideIcons.Volume2).glyph()) { ed.submenu = Submenu.ClipAudio } else null,
        ) + picture + listOf(duplicate, replace)
    }
}

private fun captionTools(ed: EditorController, id: ULong) = listOf(
    Tool("editor_tool_edit_caption", "Edit text", LucideIcons.Keyboard.glyph()) { ed.panel = Panel.TextInput(null, caption = id) },
    Tool("editor_tool_caption_style", "Style", LucideIcons.Paintbrush.glyph()) { ed.panel = Panel.Captions },
    Tool("editor_tool_delete_caption", "Delete", LucideIcons.Trash2.glyph()) { ed.deleteCaption(id) },
)

private fun retimeTools(ed: EditorController, c: ClipInfo) = listOf(
    Tool("editor_tool_speed", "Speed", LucideIcons.Gauge.glyph(), active = ed.panel == Panel.Speed) { ed.panel = Panel.Speed },
    Tool("editor_tool_speed_ramp", "Ramp", LucideIcons.ChartSpline.glyph(), active = ed.panel == Panel.SpeedRamp) { ed.panel = Panel.SpeedRamp },
    Tool("editor_tool_reverse", if (c.isReversed) "Reverse ON" else "Reverse", LucideIcons.Timer.glyph(), active = c.isReversed) { ed.toggleReverse() },
    Tool("editor_tool_freeze", "Freeze", LucideIcons.Snowflake.glyph(), enabled = ed.playhead >= c.start && ed.playhead < c.start + c.duration - ed.frameTicks) { ed.freeze() },
)

private fun clipAudioTools(ed: EditorController, c: ClipInfo) = listOf(
    Tool("editor_tool_volume", "Volume", (if (c.muted) LucideIcons.VolumeX else LucideIcons.Volume2).glyph(), active = ed.panel == Panel.Volume) { ed.panel = Panel.Volume },
    Tool("editor_tool_fade", "Fade", LucideIcons.ChartSpline.glyph(), active = ed.panel == Panel.Fade) { ed.panel = Panel.Fade },
    Tool("editor_tool_extract_audio", "Extract audio", LucideIcons.AudioLines.glyph(), enabled = c.speed < 5.0) { ed.extractAudio() },
)

@Suppress("unused")
private val minTile = Modifier.widthIn(min = FcSize.ToolTile)
