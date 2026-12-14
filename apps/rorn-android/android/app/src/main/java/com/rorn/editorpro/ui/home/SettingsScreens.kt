package com.rorn.editorpro.ui.home

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.rorn.editorpro.core.ModelPackage
import com.rorn.editorpro.core.engineVersion
import com.rorn.editorpro.core.speechModels
import com.rorn.editorpro.core.voicePackage
import com.rorn.editorpro.engine.ModelDownloads
import com.rorn.editorpro.engine.megabytes
import com.rorn.editorpro.ui.DialogButton
import com.rorn.editorpro.ui.FcDialog
import java.io.File
import com.rorn.editorpro.ui.AppViewModel
import com.rorn.editorpro.ui.Fc
import com.rorn.editorpro.ui.FcIconButton
import com.rorn.editorpro.ui.FcType
import com.rorn.editorpro.ui.GlyphIcon
import com.rorn.editorpro.ui.LucideIcons
import com.rorn.editorpro.ui.Screen
import com.rorn.editorpro.ui.ThemeMode
import com.rorn.editorpro.ui.ProxyMode
import com.rorn.editorpro.ui.glyph
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private const val SOURCE_URL = "https://github.com/kingror/Rnnoting"

@Composable
private fun Page(title: String, onClose: () -> Unit, tag: String, content: @Composable () -> Unit) {
    BackHandler(onBack = onClose)
    Column(Modifier.fillMaxSize().background(Fc.Black).statusBarsPadding().navigationBarsPadding().testTag(tag)) {
        Row(Modifier.fillMaxWidth().height(56.dp).padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            FcIconButton(LucideIcons.X.glyph(), "Close", onClose)
        }
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp)) {
            Text(title, style = FcType.PanelTitle.copy(fontSize = FcType.PanelTitle.fontSize * 1.3f), color = Fc.Title)
            Spacer(Modifier.height(24.dp))
            content()
            Spacer(Modifier.height(24.dp))
        }
    }
}

@Composable
private fun Row48(label: String, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 48.dp).clip(RoundedCornerShape(12.dp)).clickable(role = Role.Button, onClick = onClick).padding(horizontal = 12.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, style = FcType.Body, color = Fc.Body, modifier = Modifier.weight(1f))
        GlyphIcon(LucideIcons.ChevronRight.glyph(), Fc.Detail, size = 20.dp)
    }
}

/** What a downloaded package is for, in the user's words. */
private fun packageLabel(id: String) = when (id) {
    "whisper-tiny" -> "Captions: faster speech model"
    "whisper-base" -> "Captions: more accurate speech model"
    else -> "Natural voices"
}

/** Bytes a package's folder holds now (finished and partly downloaded files). */
private fun bytesOnDisk(p: ModelPackage): Long = File(p.dir).listFiles()?.sumOf { if (it.isFile) it.length() else 0L } ?: 0L

@Composable
fun SettingsScreen(vm: AppViewModel) {
    var refresh by remember { mutableIntStateOf(0) }
    var asking by remember { mutableStateOf<ModelPackage?>(null) }
    var cacheRefresh by remember { mutableIntStateOf(0) }
    val cacheSize by produceState(0L, cacheRefresh) {
        value = withContext(Dispatchers.IO) { vm.temporaryCacheSize() }
    }
    val downloading = ModelDownloads.state?.id
    val stored by produceState(emptyList<Pair<ModelPackage, Long>>(), refresh, downloading) {
        value = withContext(Dispatchers.IO) {
            runCatching { (speechModels() + voicePackage()).map { it to bytesOnDisk(it) }.filter { it.second > 0 } }.getOrDefault(emptyList())
        }
    }
    Page("Settings", { vm.back() }, "screen_settings") {
        Text("Appearance", style = FcType.Label, color = Fc.Secondary)
        Spacer(Modifier.height(8.dp))
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), verticalAlignment = Alignment.CenterVertically) {
            listOf(ThemeMode.RORN, ThemeMode.DARK, ThemeMode.OCEAN, ThemeMode.NIGHT, ThemeMode.LIGHT, ThemeMode.SYSTEM).forEach { mode ->
                val selected = vm.themeMode == mode
                Box(
                    Modifier.padding(horizontal = 3.dp).size(width = 68.dp, height = 44.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(if (selected) Fc.Accent else Fc.Raised)
                        .clickable(role = Role.Button) { vm.setTheme(mode) },
                    contentAlignment = Alignment.Center,
                ) {
                    Text(mode.name.lowercase().replaceFirstChar { it.uppercase() }, style = FcType.Caption, color = if (selected) Fc.Black else Fc.Body)
                }
            }
        }
        Spacer(Modifier.height(20.dp))
        Text("Default export", style = FcType.Label, color = Fc.Secondary)
        Spacer(Modifier.height(8.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(8.dp)) {
            listOf(720, 1080, 2160).forEach { resolution ->
                val label = if (resolution == 2160) "4K" else "${resolution}p"
                Box(
                    Modifier.weight(1f).height(40.dp).clip(RoundedCornerShape(10.dp))
                        .background(if (vm.defaultExportResolution == resolution) Fc.Accent else Fc.Raised)
                        .clickable(role = Role.Button) { vm.updateDefaultExportResolution(resolution) },
                    contentAlignment = Alignment.Center,
                ) { Text(label, style = FcType.Caption, color = if (vm.defaultExportResolution == resolution) Fc.Black else Fc.Body) }
            }
        }
        Spacer(Modifier.height(8.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(8.dp)) {
            listOf(30, 60).forEach { fps ->
                Box(
                    Modifier.weight(1f).height(40.dp).clip(RoundedCornerShape(10.dp))
                        .background(if (vm.defaultExportFps == fps) Fc.Accent else Fc.Raised)
                        .clickable(role = Role.Button) { vm.updateDefaultExportFps(fps) },
                    contentAlignment = Alignment.Center,
                ) { Text("${fps} FPS", style = FcType.Caption, color = if (vm.defaultExportFps == fps) Fc.Black else Fc.Body) }
            }
        }
        Spacer(Modifier.height(20.dp))
        Text("Default canvas", style = FcType.Label, color = Fc.Secondary)
        Spacer(Modifier.height(8.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(8.dp)) {
            listOf("16:9", "9:16", "1:1").forEach { ratio ->
                Box(
                    Modifier.weight(1f).height(40.dp).clip(RoundedCornerShape(10.dp))
                        .background(if (vm.defaultCanvasRatio == ratio) Fc.Accent else Fc.Raised)
                        .clickable(role = Role.Button) { vm.updateDefaultCanvasRatio(ratio) },
                    contentAlignment = Alignment.Center,
                ) { Text(ratio, style = FcType.Caption, color = if (vm.defaultCanvasRatio == ratio) Fc.Black else Fc.Body) }
            }
        }
        Spacer(Modifier.height(20.dp))
        Row(Modifier.fillMaxWidth().heightIn(min = 56.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Auto-save drafts", style = FcType.Body, color = Fc.Body)
                Text("Save project changes while editing", style = FcType.BodySmall, color = Fc.Detail)
            }
            Switch(
                checked = vm.autoSaveDrafts,
                onCheckedChange = vm::updateAutoSaveDrafts,
                colors = SwitchDefaults.colors(checkedThumbColor = Fc.Black, checkedTrackColor = Fc.Accent),
            )
        }
        Text("Language", style = FcType.Label, color = Fc.Secondary)
        Spacer(Modifier.height(8.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(6.dp)) {
            listOf("en", "de", "ru", "fr", "pl", "ar").forEach { code ->
                Box(
                    Modifier.weight(1f).height(36.dp).clip(RoundedCornerShape(9.dp))
                        .background(if (vm.language == code) Fc.Accent else Fc.Raised)
                        .clickable(role = Role.Button) { vm.updateLanguage(code) },
                    contentAlignment = Alignment.Center,
                ) { Text(code, style = FcType.Caption, color = if (vm.language == code) Fc.Black else Fc.Body) }
            }
        }
        Spacer(Modifier.height(20.dp))
        Text("Proxy / Preview", style = FcType.Label, color = Fc.Secondary)
        Spacer(Modifier.height(8.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(8.dp)) {
            ProxyMode.entries.forEach { mode ->
                Box(
                    Modifier.weight(1f).height(40.dp).clip(RoundedCornerShape(10.dp))
                        .background(if (vm.proxyMode == mode) Fc.Accent else Fc.Raised)
                        .clickable(role = Role.Button) { vm.updateProxyMode(mode) },
                    contentAlignment = Alignment.Center,
                ) { Text(mode.name, style = FcType.Caption, color = if (vm.proxyMode == mode) Fc.Black else Fc.Body) }
            }
        }
        Spacer(Modifier.height(20.dp))
        Row48("Clear cache · ${android.text.format.Formatter.formatShortFileSize(androidx.compose.ui.platform.LocalContext.current, cacheSize)}") {
            vm.clearTemporaryCache()
            cacheRefresh++
        }
        Row48("About RORN") { vm.show(Screen.About) }
        if (stored.isNotEmpty()) {
            Spacer(Modifier.height(24.dp))
            Text("Downloaded for captions and speech", style = FcType.Label, color = Fc.Secondary, modifier = Modifier.padding(horizontal = 12.dp))
            Spacer(Modifier.height(8.dp))
            for ((p, bytes) in stored) {
                Row(Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(horizontal = 12.dp).testTag("settings_model_${p.id}"), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(packageLabel(p.id), style = FcType.Body, color = Fc.Body)
                        Text(megabytes(bytes), style = FcType.BodySmall, color = Fc.Detail)
                    }
                    if (downloading != p.id) DialogButton("Delete", { asking = p }, filled = false)
                }
            }
        }
    }
    asking?.let { p ->
        FcDialog(
            "Delete ${packageLabel(p.id).lowercase().replaceFirstChar { it.uppercase() }}?",
            "Delete",
            onConfirm = {
                asking = null
                File(p.dir).deleteRecursively()
                refresh++
            },
            onDismiss = { asking = null },
            destructive = true,
        ) {
            Text("It's downloaded again the next time it's needed.", style = FcType.Body, color = Fc.Body)
        }
    }
}

@Composable
fun AboutScreen(vm: AppViewModel) {
    val ctx = LocalContext.current
    Page("About RORN", { vm.back() }, "screen_about") {
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Fc.Layer1).padding(16.dp)) {
            Text("RORN", style = FcType.PanelTitle, color = Fc.Title)
            Spacer(Modifier.height(12.dp))
            Text("RORN for Android", style = FcType.Header, color = Fc.Title)
            Text("Version ${vm.appVersion} (engine ${engineVersion()})", style = FcType.BodySmall, color = Fc.Detail)
            Spacer(Modifier.height(12.dp))
            Text(
                "RORN inc Professional Editor is powered by the RORN native Rust engine. Copyright RORN inc.",
                style = FcType.BodySmall,
                color = Fc.Body,
            )
            Spacer(Modifier.height(12.dp))
            HorizontalDivider(color = Fc.Hairline, thickness = 1.dp)
            Row48("Source code") { runCatching { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(SOURCE_URL))) } }
            Row48("Ownership and licence") { vm.show(Screen.Licences) }
        }
    }
}

@Composable
fun LicencesScreen(vm: AppViewModel) {
    Page("Ownership and licence", { vm.back() }, "screen_licences") {
        val parts = listOf(
            "RORN inc" to "Copyright RORN inc. All rights reserved.",
            "RORN software" to "Proprietary commercial software of RORN inc.",
            "Native engine" to "RORN inc engineering and distribution.",
        )
        for ((name, licence) in parts) {
            Text(name, style = FcType.Label, color = Fc.Title)
            Text(licence, style = FcType.BodySmall, color = Fc.Detail)
            Spacer(Modifier.height(12.dp))
        }
    }
}
