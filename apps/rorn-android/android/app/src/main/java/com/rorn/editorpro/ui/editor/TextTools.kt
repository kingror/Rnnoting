package com.rorn.editorpro.ui.editor

import android.content.ClipData
import android.content.Context
import android.net.Uri
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle as UiTextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.json.JSONArray
import org.json.JSONObject
import com.rorn.editorpro.core.ClipInfo
import com.rorn.editorpro.core.TextAlign
import com.rorn.editorpro.core.TextStyle
import com.rorn.editorpro.core.textPresets
import com.rorn.editorpro.ui.Fc
import com.rorn.editorpro.ui.FcDialog
import com.rorn.editorpro.ui.FcIconButton
import com.rorn.editorpro.ui.FcSize
import com.rorn.editorpro.ui.FcSlider
import com.rorn.editorpro.ui.FcType
import com.rorn.editorpro.ui.GlyphIcon
import com.rorn.editorpro.ui.Glyphs
import com.rorn.editorpro.ui.Inter
import com.rorn.editorpro.ui.LucideIcons
import com.rorn.editorpro.ui.PanelAction
import com.rorn.editorpro.ui.SelectChip
import com.rorn.editorpro.ui.SliderRow
import com.rorn.editorpro.ui.ToolPanel
import com.rorn.editorpro.ui.glyph
import com.rorn.editorpro.ui.ads.GoogleAdsManager

data class NeonPreset(
    val id: String,
    val name: String,
    val color: Int,
    val intensity: Float,
    val radius: Float,
    val opacity: Float,
    val pulse: Boolean,
)

object NeonPresetStore {
    private val curated = listOf(
        NeonPreset("cyber_cyan", "Cyber Cyan", 0xFF00FFFF.toInt(), 0.85f, 0.18f, 1f, false),
        NeonPreset("electric_blue", "Electric Blue", 0xFF248FFF.toInt(), 0.8f, 0.16f, 1f, false),
        NeonPreset("neon_pink", "Neon Pink", 0xFFFF2BD6.toInt(), 0.82f, 0.18f, 1f, true),
        NeonPreset("acid_lime", "Acid Lime", 0xFFB6FF00.toInt(), 0.8f, 0.16f, 1f, false),
        NeonPreset("plasma_violet", "Plasma Violet", 0xFF9D4EDD.toInt(), 0.84f, 0.2f, 1f, true),
        NeonPreset("amber_neon", "Amber Neon", 0xFFFFBF00.toInt(), 0.78f, 0.16f, 1f, false),
    )

    fun presets(context: Context): List<NeonPreset> = curated + load(context)

    fun save(context: Context, preset: NeonPreset) {
        val custom = load(context).filterNot { it.id == preset.id }.toMutableList()
        custom.add(preset)
        val array = JSONArray()
        custom.forEach { p ->
            array.put(JSONObject().apply {
                put("id", p.id); put("name", p.name); put("color", p.color)
                put("intensity", p.intensity.toDouble()); put("radius", p.radius.toDouble())
                put("opacity", p.opacity.toDouble()); put("pulse", p.pulse)
            })
        }
        context.getSharedPreferences("rorn_neon_presets", Context.MODE_PRIVATE)
            .edit().putString("custom", array.toString()).apply()
    }

    fun delete(context: Context, id: String) {
        val remaining = load(context).filterNot { it.id == id }
        val array = JSONArray()
        remaining.forEach { p ->
            array.put(JSONObject().apply {
                put("id", p.id); put("name", p.name); put("color", p.color)
                put("intensity", p.intensity.toDouble()); put("radius", p.radius.toDouble())
                put("opacity", p.opacity.toDouble()); put("pulse", p.pulse)
            })
        }
        context.getSharedPreferences("rorn_neon_presets", Context.MODE_PRIVATE)
            .edit().putString("custom", array.toString()).apply()
    }

    private fun load(context: Context): List<NeonPreset> {
        val raw = context.getSharedPreferences("rorn_neon_presets", Context.MODE_PRIVATE)
            .getString("custom", "[]") ?: "[]"
        return runCatching {
            val array = JSONArray(raw)
            (0 until array.length()).map { i ->
                val o = array.getJSONObject(i)
                NeonPreset(
                    o.optString("id"), o.optString("name"), o.optInt("color"),
                    o.optDouble("intensity", 0.8).toFloat(), o.optDouble("radius", 0.16).toFloat(),
                    o.optDouble("opacity", 1.0).toFloat(), o.optBoolean("pulse"),
                )
            }
        }.getOrDefault(emptyList())
    }
}

data class WatermarkProfile(
    val id: String,
    val name: String,
    val kind: String,
    val text: String,
    val imageUri: String,
    val position: String,
    val scale: Float,
    val opacity: Float,
    val rotation: Float,
    val color: Int,
)

object WatermarkStore {
    fun load(context: Context): List<WatermarkProfile> {
        val raw = context.getSharedPreferences("rorn_watermarks", Context.MODE_PRIVATE)
            .getString("profiles", "[]") ?: "[]"
        return runCatching {
            val array = JSONArray(raw)
            (0 until array.length()).map { i ->
                val o = array.getJSONObject(i)
                WatermarkProfile(
                    o.optString("id"), o.optString("name"), o.optString("kind"),
                    o.optString("text"), o.optString("imageUri"), o.optString("position"),
                    o.optDouble("scale", 0.2).toFloat(), o.optDouble("opacity", 0.8).toFloat(),
                    o.optDouble("rotation", 0.0).toFloat(), o.optInt("color", 0xFFFFFFFF.toInt()),
                )
            }
        }.getOrDefault(emptyList())
    }

    fun save(context: Context, profile: WatermarkProfile) {
        val profiles = load(context).filterNot { it.id == profile.id }.toMutableList().apply { add(profile) }
        val array = JSONArray()
        profiles.forEach { p ->
            array.put(JSONObject().apply {
                put("id", p.id); put("name", p.name); put("kind", p.kind)
                put("text", p.text); put("imageUri", p.imageUri); put("position", p.position)
                put("scale", p.scale.toDouble()); put("opacity", p.opacity.toDouble())
                put("rotation", p.rotation.toDouble()); put("color", p.color)
            })
        }
        context.getSharedPreferences("rorn_watermarks", Context.MODE_PRIVATE)
            .edit().putString("profiles", array.toString()).apply()
    }

    fun delete(context: Context, id: String) {
        saveAll(context, load(context).filterNot { it.id == id })
    }

    private fun saveAll(context: Context, profiles: List<WatermarkProfile>) {
        val array = JSONArray()
        profiles.forEach { p ->
            array.put(JSONObject().apply {
                put("id", p.id); put("name", p.name); put("kind", p.kind)
                put("text", p.text); put("imageUri", p.imageUri); put("position", p.position)
                put("scale", p.scale.toDouble()); put("opacity", p.opacity.toDouble())
                put("rotation", p.rotation.toDouble()); put("color", p.color)
            })
        }
        context.getSharedPreferences("rorn_watermarks", Context.MODE_PRIVATE)
            .edit().putString("profiles", array.toString()).apply()
    }
}

/** The strip on top of the keyboard where text is typed: a field and a round check. */
@Composable
fun WatermarkPanel(ed: EditorController, close: () -> Unit, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    var previewWatermark by remember { mutableStateOf(PreviewWatermarkState.text) }
    var customPreviewWatermark by remember {
        mutableStateOf(PreviewWatermarkState.text.takeUnless { it == PreviewWatermarkState.DEFAULT_TEXT }.orEmpty())
    }
    var adLoading by remember { mutableStateOf(false) }
    var adMessage by remember { mutableStateOf<String?>(null) }
    var text by remember { mutableStateOf("RORN") }
    var hex by remember { mutableStateOf("#FFFFFF") }
    var position by remember { mutableStateOf("Bottom-Right") }
    var scale by remember { mutableFloatStateOf(0.25f) }
    var opacity by remember { mutableFloatStateOf(0.8f) }
    var rotation by remember { mutableFloatStateOf(0f) }
    var neon by remember { mutableStateOf(false) }
    var imageUri by remember { mutableStateOf<Uri?>(null) }
    var profiles by remember { mutableStateOf(WatermarkStore.load(context)) }

    fun requestWatermarkAd(onGranted: () -> Unit) {
        if (adLoading) return
        adLoading = true
        adMessage = null
        GoogleAdsManager.showRewardedVideo(context) { rewarded, message ->
            adLoading = false
            if (rewarded) {
                onGranted()
                previewWatermark = PreviewWatermarkState.text
            } else {
                adMessage = message ?: "The video ad did not complete."
            }
        }
    }

    fun corner(): Pair<Double, Double> {
        val w = (ed.timeline?.width?.toDouble() ?: 1080.0)
        val h = (ed.timeline?.height?.toDouble() ?: 1920.0)
        val marginX = w * 0.08
        val marginY = h * 0.08
        return when (position) {
            "Top-Left" -> marginX to marginY
            "Top-Right" -> w - marginX to marginY
            "Bottom-Left" -> marginX to h - marginY
            "Center" -> w / 2.0 to h / 2.0
            else -> w - marginX to h - marginY
        }
    }

    ToolPanel("Watermark", close, modifier, tag = "watermark_panel") {
        Column(
            Modifier.fillMaxWidth().height(252.dp).verticalScroll(rememberScrollState()).padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text("Live preview badge: ${previewWatermark.ifBlank { "hidden" }}", style = FcType.Label, color = Fc.Body)
            Text("Shown on the preview canvas only; it is not included in exported video.", style = FcType.Caption, color = Fc.Secondary)
            Text("Custom preview text (up to 32 characters)", style = FcType.Caption, color = Fc.Secondary)
            BasicTextField(
                value = customPreviewWatermark,
                onValueChange = { customPreviewWatermark = it.take(32) },
                singleLine = true,
                textStyle = UiTextStyle(fontFamily = Inter, fontSize = 16.sp, color = Fc.Title),
                cursorBrush = SolidColor(Fc.Title),
                modifier = Modifier.fillMaxWidth().border(1.dp, Fc.Divider, RoundedCornerShape(10.dp)).padding(12.dp),
            )
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SelectChip(if (adLoading) "Loading ad…" else "Set custom · watch ad", adLoading, {
                    if (adLoading) return@SelectChip
                    val value = customPreviewWatermark.trim()
                    if (value.isBlank()) {
                        adMessage = "Enter custom watermark text first."
                    } else {
                        requestWatermarkAd { PreviewWatermarkState.set(context, value) }
                    }
                })
                SelectChip(if (adLoading) "Loading ad…" else "Remove · watch ad", false, {
                    if (!adLoading) requestWatermarkAd { PreviewWatermarkState.set(context, "") }
                })
                SelectChip("Restore default", false, {
                    if (!adLoading) {
                        PreviewWatermarkState.set(context, PreviewWatermarkState.DEFAULT_TEXT)
                        previewWatermark = PreviewWatermarkState.text
                        adMessage = null
                    }
                })
            }
            adMessage?.let { Text(it, style = FcType.Caption, color = Fc.Negative) }
            HorizontalDivider(color = Fc.Divider)
            Text("Text watermark", style = FcType.Label, color = Fc.Body)
            BasicTextField(
                value = text,
                onValueChange = { text = it },
                singleLine = true,
                textStyle = UiTextStyle(fontFamily = Inter, fontSize = 16.sp, color = Fc.Title),
                cursorBrush = SolidColor(Fc.Title),
                modifier = Modifier.fillMaxWidth().border(1.dp, Fc.Divider, RoundedCornerShape(10.dp)).padding(12.dp),
            )
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf("Top-Left", "Top-Right", "Bottom-Left", "Bottom-Right", "Center").forEach { label ->
                    SelectChip(label, position == label, { position = label })
                }
            }
            SliderRow("Size", "${(scale * 100).toInt()}%") {
                FcSlider(scale, { scale = it }, description = "Watermark size", tag = "watermark_scale")
            }
            SliderRow("Opacity", "${(opacity * 100).toInt()}%") {
                FcSlider(opacity, { opacity = it }, description = "Watermark opacity", tag = "watermark_opacity")
            }
            SliderRow("Rotation", "${rotation.toInt()}°") {
                FcSlider(((rotation + 180f) / 360f).coerceIn(0f, 1f), { rotation = (it * 360f - 180f) }, description = "Watermark rotation", tag = "watermark_rotation")
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SelectChip("Neon", neon, { neon = !neon })
                SelectChip("Add text", true, {
                    val rgb = runCatching {
                        val clean = hex.trim().removePrefix("#").padStart(6, '0').take(6)
                        (0xFF000000.toInt() or clean.toInt(16))
                    }.getOrDefault(0xFFFFFFFF.toInt())
                    val (x, y) = corner()
                    val style = TextStyle(
                        "Inter", "SemiBold", 96.0, rgb.toUInt(), null,
                        if (neon) 0xFF00FFFF.toUInt() else null,
                        neon, TextAlign.CENTER, 0.8,
                    )
                    val w = ed.timeline?.width?.toDouble() ?: 1080.0
                    val h = ed.timeline?.height?.toDouble() ?: 1920.0
                    ed.addTextWatermark(
                        text,
                        style,
                        com.rorn.editorpro.core.Placement(x, y, w * 0.8, h * 0.1, scale.toDouble().coerceIn(0.15, 2.0), rotation.toDouble()),
                    )
                })
                SelectChip("Image", true, {
                    ed.pickWatermarkImage { uri -> imageUri = uri }
                })
            }
            imageUri?.let { uri ->
                val (x, y) = corner()
                SelectChip("Apply image", true, {
                    ed.addImageWatermark(uri, scale.toDouble().coerceIn(0.15, 2.0), opacity.toDouble(), x, y)
                })
            }
            HorizontalDivider(color = Fc.Divider)
            Text("Saved profiles", style = FcType.Label, color = Fc.Body)
            if (profiles.isEmpty()) Text("No saved profiles.", style = FcType.Caption, color = Fc.Detail)
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                profiles.forEach { profile ->
                    SelectChip(profile.name, false, {
                        text = profile.text
                        position = profile.position
                        scale = profile.scale
                        opacity = profile.opacity
                        rotation = profile.rotation
                        profile.imageUri.takeIf { it.isNotEmpty() }?.let {
                            runCatching { Uri.parse(it) }.getOrNull()?.let { uri -> imageUri = uri }
                        }
                    })
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SelectChip("Save profile", true, {
                    val profile = WatermarkProfile(
                        "wm_${System.currentTimeMillis()}", "Watermark ${profiles.size + 1}",
                        if (imageUri != null) "image" else "text", text, imageUri?.toString().orEmpty(),
                        position, scale, opacity, rotation, 0xFFFFFFFF.toInt(),
                    )
                    WatermarkStore.save(context, profile)
                    profiles = WatermarkStore.load(context)
                })
                if (profiles.isNotEmpty()) SelectChip("Delete profile", true, {
                    WatermarkStore.delete(context, profiles.last().id)
                    profiles = WatermarkStore.load(context)
                })
                SelectChip("Clear", true, { ed.clearWatermarks() })
            }
        }
    }
}

@Composable
fun TextInputStrip(ed: EditorController, panel: Panel.TextInput, modifier: Modifier = Modifier) {
    val initial = remember(panel) {
        when {
            panel.caption != null -> ed.timeline?.captions?.firstOrNull { it.id == panel.caption }?.text?.replace('\n', ' ')
            else -> panel.clip?.let { id -> ed.timeline?.lanes?.flatMap { it.clips }?.firstOrNull { it.id == id }?.text }
        }.orEmpty()
    }
    var text by remember(panel) { mutableStateOf(initial) }
    // new text shows on the preview while it is typed
    LaunchedEffect(text, panel) { ed.typing = if (panel.clip == null && panel.caption == null) text else "" }
    androidx.compose.runtime.DisposableEffect(panel) { onDispose { ed.typing = "" } }
    val focus = remember { FocusRequester() }
    val done = {
        val c = panel.clip
        val cap = panel.caption
        when {
            cap != null -> if (text != initial) ed.setCaptionText(cap, text)
            c == null -> ed.addText(text)
            text != initial -> ed.setText(c, text)
        }
        ed.panel = null
    }
    Row(
        modifier
            .fillMaxWidth()
            .imePadding()
            .padding(horizontal = FcSize.PanelInset)
            .clip(RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp))
            .background(Fc.Panel)
            .padding(12.dp)
            .testTag("text_input_field"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        BasicTextField(
            value = text,
            onValueChange = { text = it },
            textStyle = UiTextStyle(fontFamily = Inter, fontSize = 17.sp, color = Fc.Title),
            cursorBrush = SolidColor(Fc.Title),
            // Return starts a new line; the check button adds the text
            maxLines = 4,
            modifier = Modifier
                .weight(1f)
                .heightIn(min = 36.dp)
                .border(1.dp, Fc.Divider, RoundedCornerShape(12.dp))
                .padding(horizontal = 14.dp, vertical = 7.dp)
                .focusRequester(focus),
        )
        // a 32 dp button in a 48 dp touch area
        Box(
            Modifier
                .size(48.dp)
                .clip(CircleShape)
                .clickable(role = Role.Button) { done() }
                .semantics { contentDescription = "Done" },
            contentAlignment = Alignment.Center,
        ) {
            Box(Modifier.size(32.dp).clip(CircleShape).background(Fc.Accent), contentAlignment = Alignment.Center) {
                GlyphIcon(LucideIcons.Check.glyph(), Color.White, size = 18.dp)
            }
        }
    }
    LaunchedEffect(panel) { runCatching { focus.requestFocus() } }
}

private enum class StyleTab(val label: String) { Presets("Presets"), Font("Font"), Color("Color"), Layout("Layout"), Neon("Neon") }

/** Text ▸ Style: presets, fonts, colours, alignment and width. */
@Composable
fun TextStylePanel(ed: EditorController, c: ClipInfo, close: () -> Unit, modifier: Modifier = Modifier) {
    var tab by remember { mutableStateOf(StyleTab.Presets) }
    val loaded by produceState<TextStyle?>(null, c.id, ed.timeline?.revision) { value = ed.textStyle(c.id) }
    var style by remember(c.id) { mutableStateOf<TextStyle?>(null) }
    LaunchedEffect(loaded) { if (loaded != null) style = loaded }
    val st = style ?: return
    fun update(s: TextStyle, merge: Boolean = false) {
        style = s
        ed.setTextStyle(c.id, s, merge)
    }
    ToolPanel(
        "Style", close, modifier, tag = "text_style_panel",
        actions = { PanelAction(LucideIcons.CopyCheck.glyph(), "Apply to all", { ed.setTextStyle(c.id, st, false, all = true) }, tag = "text_style_action_apply_to_all") },
    ) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp)) {
            for (t in StyleTab.entries) {
                Column(
                    Modifier
                        .weight(1f)
                        .clickable(role = Role.Tab) { tab = t }
                        .testTag("text_style_tab_${t.name.lowercase()}")
                        .semantics { selected = tab == t },
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(t.label, style = FcType.Label, color = if (tab == t) Fc.Title else Fc.Detail, modifier = Modifier.padding(top = 6.dp, bottom = 10.dp))
                    Box(Modifier.width(48.dp).height(3.dp).clip(CircleShape).background(if (tab == t) Fc.Title else Color.Transparent))
                }
            }
        }
        HorizontalDivider(color = Fc.Divider, thickness = 1.dp)
        // the same height on every tab
        Box(Modifier.fillMaxWidth().height(252.dp)) {
            when (tab) {
                StyleTab.Presets -> PresetsTab(ed, c, st) { update(it) }
                StyleTab.Font -> FontTab(ed, st) { update(it) }
                StyleTab.Color -> ColorTab(st) { s, merge -> update(s, merge) }
                StyleTab.Layout -> LayoutTab(st) { s, merge -> update(s, merge) }
                StyleTab.Neon -> NeonTab(st) { s -> update(s) }
            }
        }
    }
}

@Composable
private fun PresetsTab(ed: EditorController, c: ClipInfo, st: TextStyle, apply: (TextStyle) -> Unit) {
    val presets = remember { textPresets() }
    val styles by produceState<List<Pair<String, TextStyle>>>(emptyList(), c.id) {
        value = (listOf("") + presets.map { it.id }).mapNotNull { id ->
            runCatching { ed.engine.command { textPresetStyle(c.id, id) } }.getOrNull()?.let { id to it }
        }
    }
    LazyVerticalGrid(
        columns = GridCells.Fixed(2),
        modifier = Modifier.fillMaxWidth().padding(12.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        items(styles, key = { it.first }) { (id, s) ->
            val selected = s.font == st.font && s.color == st.color && s.background == st.background && s.stroke == st.stroke && s.shadow == st.shadow
            Box(
                Modifier
                    .height(64.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(Fc.SliderOff)
                    .then(if (selected) Modifier.border(2.dp, Fc.Accent, RoundedCornerShape(12.dp)) else Modifier)
                    .clickable(role = Role.RadioButton) { apply(s) }
                    .testTag("text_preset_${id.ifEmpty { "none" }}"),
                contentAlignment = Alignment.Center,
            ) {
                if (id.isEmpty()) {
                    GlyphIcon(LucideIcons.Ban.glyph(), Fc.Body, size = 22.dp)
                } else {
                    val bg = s.background?.let { Color(it.toInt()) }
                    Text(
                        c.text.lines().firstOrNull().orEmpty().ifBlank { "Title" },
                        style = UiTextStyle(fontFamily = familyFor(s.font), fontSize = 20.sp, fontWeight = weightFor(s.fontStyle), color = Color(s.color.toInt())),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .padding(horizontal = 12.dp)
                            .then(if (bg != null) Modifier.background(bg) else Modifier)
                            .padding(horizontal = 8.dp, vertical = 4.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun NeonTab(st: TextStyle, apply: (TextStyle) -> Unit) {
    val context = LocalContext.current
    var presets by remember { mutableStateOf(NeonPresetStore.presets(context)) }
    var intensity by remember { mutableFloatStateOf(0.85f) }
    var radius by remember { mutableFloatStateOf(0.18f) }
    var opacity by remember { mutableFloatStateOf(1f) }
    var pulse by remember { mutableStateOf(false) }
    var hex by remember { mutableStateOf("#00FFFF") }
    var selectedPresetId by remember { mutableStateOf<String?>(null) }

    Column(
        Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text("Neon presets", style = FcType.Label, color = Fc.Body)
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            presets.forEach { preset ->
                val selected = st.stroke?.toInt() == preset.color
                Column(
                    Modifier
                        .width(92.dp).height(58.dp).clip(RoundedCornerShape(10.dp))
                        .background(if (selected) Color(preset.color.and(0x55FFFFFF)) else Fc.Raised)
                        .border(1.dp, Color(preset.color), RoundedCornerShape(10.dp))
                        .clickable(role = Role.RadioButton) {
                            selectedPresetId = preset.id
                            intensity = preset.intensity
                            radius = preset.radius
                            opacity = preset.opacity
                            pulse = preset.pulse
                            hex = "#%06X".format(preset.color and 0x00FFFFFF)
                            apply(st.copy(stroke = preset.color.toUInt(), shadow = preset.intensity > 0.6f))
                        }
                        .padding(8.dp),
                    verticalArrangement = Arrangement.Center,
                ) {
                    Text(preset.name, style = FcType.Caption, color = Color(preset.color), maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
            }
        }
        BasicTextField(
            value = hex,
            onValueChange = { hex = it },
            singleLine = true,
            textStyle = UiTextStyle(fontFamily = Inter, fontSize = 16.sp, color = Fc.Title),
            cursorBrush = SolidColor(Fc.Title),
            modifier = Modifier.fillMaxWidth().border(1.dp, Fc.Divider, RoundedCornerShape(10.dp)).padding(12.dp),
        )
        SliderRow("Intensity", "${(intensity * 100).toInt()}%") {
            FcSlider(intensity, { intensity = it }, description = "Neon intensity", tag = "neon_intensity")
        }
        SliderRow("Glow spread", "${(radius * 100).toInt()}%") {
            FcSlider(radius, { radius = it }, description = "Neon glow spread", tag = "neon_radius")
        }
        SliderRow("Opacity", "${(opacity * 100).toInt()}%") {
            FcSlider(opacity, { opacity = it }, description = "Neon opacity", tag = "neon_opacity")
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            SelectChip("Pulse", pulse, { pulse = !pulse })
            SelectChip("Apply", true, {
                val rgb = runCatching {
                    val clean = hex.trim().removePrefix("#").padStart(6, '0').take(6)
                    val rgb = clean.toInt(16)
                    (0xFF000000.toInt() or rgb)
                }.getOrDefault(0xFF00FFFF.toInt())
                val alpha = (opacity * 255f).toInt().coerceIn(0, 255)
                val argb = (alpha shl 24) or (rgb and 0x00FFFFFF)
                apply(st.copy(stroke = argb.toUInt(), shadow = pulse || intensity > 0.7f))
            })
            SelectChip("Save", true, {
                val rgb = runCatching {
                    val clean = hex.trim().removePrefix("#").padStart(6, '0').take(6)
                    (0xFF000000.toInt() or clean.toInt(16))
                }.getOrDefault(0xFF00FFFF.toInt())
                val preset = NeonPreset(
                    "custom_${System.currentTimeMillis()}", "Custom Neon",
                    rgb, intensity, radius, opacity, pulse,
                )
                NeonPresetStore.save(context, preset)
                presets = NeonPresetStore.presets(context)
            })
            if (selectedPresetId?.startsWith("custom_") == true) {
                SelectChip("Delete", true, {
                    selectedPresetId?.let { NeonPresetStore.delete(context, it) }
                    presets = NeonPresetStore.presets(context)
                    selectedPresetId = null
                })
            }
        }
    }
}

/** A Compose family for an engine font name: the app's Inter, else the phone's matching face. */
fun familyFor(name: String): FontFamily = when {
    name.equals("Inter", ignoreCase = true) -> Inter
    name.contains("Mono", ignoreCase = true) -> FontFamily.Monospace
    name.contains("Serif", ignoreCase = true) && !name.contains("Sans", ignoreCase = true) -> FontFamily.Serif
    name.contains("Cursive", ignoreCase = true) || name.contains("Script", ignoreCase = true) -> FontFamily.Cursive
    else -> runCatching { FontFamily(android.graphics.Typeface.create(name, android.graphics.Typeface.NORMAL)) }.getOrDefault(FontFamily.SansSerif)
}

fun weightFor(style: String): FontWeight = when {
    style.contains("Black", true) -> FontWeight.Black
    style.contains("ExtraBold", true) -> FontWeight.ExtraBold
    style.contains("SemiBold", true) -> FontWeight.SemiBold
    style.contains("Bold", true) -> FontWeight.Bold
    style.contains("Medium", true) -> FontWeight.Medium
    style.contains("Light", true) -> FontWeight.Light
    else -> FontWeight.Normal
}

@Composable
private fun FontTab(ed: EditorController, st: TextStyle, apply: (TextStyle) -> Unit) {
    val fonts by produceState<List<String>>(emptyList()) { value = runCatching { ed.engine.command { fonts() } }.getOrDefault(listOf("Inter")) }
    var query by remember { mutableStateOf("") }
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
        Row(
            Modifier.fillMaxWidth().padding(vertical = 12.dp).height(44.dp).clip(CircleShape).border(1.dp, Fc.Divider, CircleShape).padding(horizontal = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            GlyphIcon(LucideIcons.Search.glyph(), Fc.Detail, size = 20.dp)
            Spacer(Modifier.width(8.dp))
            Box(Modifier.weight(1f)) {
                if (query.isEmpty()) Text("Search fonts", style = FcType.Label, color = Fc.Detail)
                BasicTextField(query, { query = it }, singleLine = true, textStyle = UiTextStyle(fontFamily = Inter, fontSize = 16.sp, color = Fc.Title), cursorBrush = SolidColor(Fc.Title), modifier = Modifier.fillMaxWidth())
            }
        }
        LazyColumn(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            items(fonts.filter { query.isBlank() || it.contains(query.trim(), ignoreCase = true) }) { f ->
                val selected = f == st.font
                Box(
                    Modifier
                        .fillMaxWidth()
                        .height(52.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(if (selected) Fc.PillButton else Fc.Raised)
                        .clickable(role = Role.RadioButton) { apply(st.copy(font = f, fontStyle = "Regular")) }
                        .padding(horizontal = 16.dp),
                    contentAlignment = Alignment.CenterStart,
                ) {
                    Text(f, style = UiTextStyle(fontFamily = familyFor(f), fontSize = 20.sp, color = if (selected) Fc.Title else Fc.Body), maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}

/** The colours offered first. */
private val SWATCHES = longArrayOf(0xFFFFFFFF, 0xFF000000, 0xFFFF3B30, 0xFFFF8A00, 0xFFFFD60A, 0xFF34C759, 0xFF32D7F0)

/** Colours the user saved, kept across projects. */
private fun savedColors(ctx: Context): MutableList<Long> =
    ctx.getSharedPreferences("text", Context.MODE_PRIVATE).getString("colors", "").orEmpty().split(',').mapNotNull { it.toLongOrNull() }.toMutableList()

private fun storeColors(ctx: Context, colors: List<Long>) =
    ctx.getSharedPreferences("text", Context.MODE_PRIVATE).edit().putString("colors", colors.joinToString(",")).apply()

@Composable
private fun ColorTab(st: TextStyle, apply: (TextStyle, Boolean) -> Unit) {
    val ctx = LocalContext.current
    var background by remember { mutableStateOf(false) }
    val saved = remember { mutableStateListOf<Long>().apply { addAll(savedColors(ctx)) } }
    var picker by remember { mutableStateOf(false) }
    val current: Long? = if (background) st.background?.toLong()?.and(0xFFFFFFFFL) else st.color.toLong() and 0xFFFFFFFFL
    fun pick(argb: Long?) {
        val s = if (background) st.copy(background = argb?.let { (it and 0xFFFFFFFFL).toUInt() }) else st.copy(color = ((argb ?: 0xFFFFFFFFL) and 0xFFFFFFFFL).toUInt())
        apply(s, false)
    }
    val clipboard = LocalClipboardManager.current
    Column(Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            SelectChip("Text", !background, { background = false }, tag = "text_style_color_target_chip_text")
            SelectChip("Background", background, { background = true }, tag = "text_style_color_target_chip_background")
        }
        Row(Modifier.horizontalScroll(rememberScrollState()).padding(start = 6.dp), horizontalArrangement = Arrangement.spacedBy(20.dp), verticalAlignment = Alignment.CenterVertically) {
            Swatch(null, false, glyphPicker = true) { picker = true }
            if (background) Swatch(null, current == null, none = true) { pick(null) }
            for (c in SWATCHES) Swatch(c, current == c) { pick(c) }
        }
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier.size(36.dp).clip(CircleShape).background(Fc.PillButton).clickable {
                    val c = current ?: return@clickable
                    if (c !in saved) {
                        saved.add(0, c)
                        storeColors(ctx, saved)
                    }
                }.semantics { contentDescription = "Save color" },
                contentAlignment = Alignment.Center,
            ) { GlyphIcon(LucideIcons.Plus.glyph(), Fc.Body, size = 20.dp) }
            for (c in saved) Swatch(c, current == c, onLongClick = { saved.remove(c); storeColors(ctx, saved) }) { pick(c) }
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            // plain icons, no pills
            FcIconButton(LucideIcons.Copy.glyph(), "Copy hex color", { current?.let { clipboard.setText(AnnotatedString(hex(it))) } }, size = 40.dp, iconSize = 20.dp)
            FcIconButton(LucideIcons.ClipboardPaste.glyph(), "Paste hex color", {
                parseHex(clipboard.getText()?.text.orEmpty())?.let { pick(it) }
            }, size = 40.dp, iconSize = 20.dp)
            Text("Hex", style = FcType.Label, color = Fc.Detail)
            Box(Modifier.border(1.dp, Fc.Divider, RoundedCornerShape(12.dp)).padding(horizontal = 14.dp, vertical = 10.dp)) {
                Text(current?.let { hex(it) } ?: "None", style = FcType.Label, color = Fc.Title)
            }
        }
    }
    if (picker) {
        ColorPickerDialog(current ?: 0xFFFFFFFFL, onDismiss = { picker = false }) { c ->
            picker = false
            pick(c)
        }
    }
}

private fun hex(argb: Long) = "#%06X".format(argb and 0xFFFFFF)

private fun parseHex(s: String): Long? {
    val t = s.trim().removePrefix("#")
    if (t.length != 6) return null
    return t.toLongOrNull(16)?.let { 0xFF000000L or it }
}

@Composable
private fun Swatch(color: Long?, selected: Boolean, glyphPicker: Boolean = false, none: Boolean = false, onLongClick: (() -> Unit)? = null, onClick: () -> Unit) {
    Box(
        Modifier
            .size(36.dp)
            .then(if (selected) Modifier.border(2.dp, Color.White, CircleShape) else Modifier)
            .padding(4.dp)
            .clip(CircleShape)
            .then(if (color != null) Modifier.background(Color(color)) else Modifier)
            .pointerInput(onClick, onLongClick) { detectTapGestures(onTap = { onClick() }, onLongPress = { onLongClick?.invoke() }) }
            .semantics { this.selected = selected },
        contentAlignment = Alignment.Center,
    ) {
        when {
            glyphPicker -> GlyphIcon(Glyphs.ColorWheel, Color.White, size = 28.dp)
            none -> GlyphIcon(LucideIcons.Ban.glyph(), Fc.Body, size = 22.dp)
        }
    }
}


/** A simple colour picker: hue along a bar, saturation and brightness in a square. */
@Composable
private fun ColorPickerDialog(initial: Long, onDismiss: () -> Unit, onPick: (Long) -> Unit) {
    val hsv = remember { FloatArray(3).also { android.graphics.Color.colorToHSV(initial.toInt(), it) } }
    var hue by remember { mutableFloatStateOf(hsv[0]) }
    var sat by remember { mutableFloatStateOf(hsv[1]) }
    var value by remember { mutableFloatStateOf(hsv[2]) }
    var version by remember { mutableIntStateOf(0) }
    val color = android.graphics.Color.HSVToColor(floatArrayOf(hue, sat, value)).toLong() and 0xFFFFFFFFL
    FcDialog("Colors", "Use", { onPick(color) }, onDismiss) {
        Canvas(
            Modifier
                .fillMaxWidth()
                .aspectRatio(1.6f)
                .clip(RoundedCornerShape(12.dp))
                .pointerInput(Unit) { detectTapGestures { o -> sat = (o.x / size.width).coerceIn(0f, 1f); value = 1f - (o.y / size.height).coerceIn(0f, 1f); version++ } }
                .pointerInput(Unit) { detectDragGestures { c, _ -> sat = (c.position.x / size.width).coerceIn(0f, 1f); value = 1f - (c.position.y / size.height).coerceIn(0f, 1f); version++ } },
        ) {
            val base = Color(android.graphics.Color.HSVToColor(floatArrayOf(hue, 1f, 1f)))
            drawRect(Brush.horizontalGradient(listOf(Color.White, base)))
            drawRect(Brush.verticalGradient(listOf(Color.Transparent, Color.Black)))
            drawCircle(Color.White, 9.dp.toPx(), Offset(sat * size.width, (1 - value) * size.height), style = androidx.compose.ui.graphics.drawscope.Stroke(2.dp.toPx()))
        }
        Spacer(Modifier.height(16.dp))
        FcSlider(fraction = hue / 360f, onChange = { hue = it * 360f }, description = "Hue")
        Spacer(Modifier.height(8.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(32.dp).clip(CircleShape).background(Color(color)))
            Spacer(Modifier.width(12.dp))
            Text(hex(color), style = FcType.Label, color = Fc.Title)
        }
    }
    @Suppress("UNUSED_EXPRESSION") version
}


@Composable
private fun LayoutTab(st: TextStyle, apply: (TextStyle, Boolean) -> Unit) {
    var width by remember(st.width) { mutableFloatStateOf(st.width.toFloat()) }
    Column(Modifier.fillMaxWidth().padding(vertical = 12.dp)) {
        Text("Text alignment", style = FcType.Label, color = Fc.Secondary, modifier = Modifier.padding(horizontal = FcSize.PanelPadding))
        Spacer(Modifier.height(22.dp))
        Row(Modifier.fillMaxWidth().padding(horizontal = FcSize.PanelPadding), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            for ((align, glyph, label) in listOf(
                Triple(TextAlign.LEFT, LucideIcons.AlignLeft, "Align text left"),
                Triple(TextAlign.CENTER, LucideIcons.AlignCenter, "Align text center"),
                Triple(TextAlign.RIGHT, LucideIcons.AlignRight, "Align text right"),
            )) {
                val selected = st.align == align
                Box(
                    Modifier
                        .weight(1f)
                        .height(48.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(if (selected) Fc.PillButton else Fc.Raised)
                        // the chosen one gets a white ring
                        .then(if (selected) Modifier.border(2.dp, Color.White, RoundedCornerShape(12.dp)) else Modifier)
                        .clickable(role = Role.RadioButton) { apply(st.copy(align = align), false) }
                        .semantics { contentDescription = label; this.selected = selected },
                    contentAlignment = Alignment.Center,
                ) { GlyphIcon(glyph.glyph(), if (selected) Fc.Title else Fc.Body) }
            }
        }
        Spacer(Modifier.height(32.dp))
        SliderRow("Text width", "") {
            Spacer(Modifier.height(8.dp))
            FcSlider(
                fraction = (width - 0.1f) / 0.9f,
                onChange = { f -> width = Math.round((0.1f + f * 0.9f) * 100) / 100f; apply(st.copy(width = width.toDouble()), true) },
                description = "Text width",
                tag = "text_style_layout_text_width_slider",
            )
        }
    }
}

@Suppress("unused")
private val unusedArgb = Color.White.toArgb()
@Suppress("unused")
private val unusedClip: ClipData? = null
