package com.rorn.editorpro.ui.editor

import android.media.MediaPlayer
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.compose.ui.graphics.Color
import com.rorn.editorpro.ui.Fc
import com.rorn.editorpro.ui.FcType
import com.rorn.editorpro.ui.GlyphIcon
import com.rorn.editorpro.ui.LucideIcons
import com.rorn.editorpro.ui.ToolPanel
import com.rorn.editorpro.ui.glyph

@Composable
fun AudioPickerSheet(ed: EditorController, close: () -> Unit, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val repository = remember(context) { DeviceAudioRepository(context) }
    var tracks by remember { mutableStateOf(repository.query()) }
    var previewUri by remember { mutableStateOf<Uri?>(null) }
    var previewPlaying by remember { mutableStateOf(false) }
    var player by remember { mutableStateOf<MediaPlayer?>(null) }

    DisposableEffect(Unit) {
        onDispose {
            player?.release()
        }
    }

    fun togglePreview(uri: Uri) {
        if (previewUri == uri && previewPlaying) {
            player?.pause()
            previewPlaying = false
            return
        }
        player?.release()
        val next = runCatching {
            MediaPlayer().apply {
                setDataSource(context, uri)
                setOnPreparedListener { start(); previewPlaying = true }
                setOnCompletionListener { previewPlaying = false }
                prepareAsync()
            }
        }.getOrNull()
        player = next
        previewUri = uri
    }

    ToolPanel("Add audio", close, modifier, tag = "audio_picker_sheet") {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Box(
                Modifier.weight(1f).height(44.dp).clip(RoundedCornerShape(12.dp))
                    .background(Fc.Accent.copy(alpha = 0.12f))
                    .clickable(role = Role.Button) {
                        ed.hostPickForAudio()
                    },
                contentAlignment = Alignment.Center,
            ) {
                Text("Browse files", style = FcType.Label, color = Fc.AccentLight)
            }
        }
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            AudioAction("Voiceover", Modifier.weight(1f)) { ed.panel = Panel.Voiceover }
            AudioAction("Text to speech", Modifier.weight(1f)) { ed.panel = Panel.Speech(null) }
            AudioAction("Extract audio", Modifier.weight(1f)) {
                close()
                ed.extractAudioFromFile()
            }
        }
        LazyColumn(
            Modifier.fillMaxWidth().heightIn(max = 320.dp).padding(horizontal = 12.dp),
        ) {
            items(tracks, key = { it.uri.toString() }) { track ->
                val playing = previewUri == track.uri && previewPlaying
                Row(
                    Modifier.fillMaxWidth().padding(vertical = 5.dp)
                        .clip(RoundedCornerShape(12.dp)).background(Fc.Raised)
                        .padding(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        Modifier.size(38.dp).clip(RoundedCornerShape(10.dp))
                            .background(Fc.Accent.copy(alpha = 0.12f))
                            .clickable(role = Role.Button) { togglePreview(track.uri) },
                        contentAlignment = Alignment.Center,
                    ) {
                        GlyphIcon(
                            (if (playing) LucideIcons.VolumeX else LucideIcons.AudioLines).glyph(),
                            Fc.AccentLight,
                            size = 20.dp,
                        )
                    }
                    Column(Modifier.weight(1f).padding(horizontal = 10.dp)) {
                        Text(track.title, style = FcType.Label, color = Fc.Title)
                        Text(track.artist, style = FcType.Caption, color = Fc.Secondary)
                    }
                    Box(
                        Modifier.height(36.dp).clip(RoundedCornerShape(10.dp))
                            .background(Fc.Accent)
                            .clickable(role = Role.Button) {
                                player?.stop(); player?.release(); player = null
                                ed.importAndAdd(listOf(track.uri), audio = true)
                                close()
                            }.padding(horizontal = 12.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text("Insert", style = FcType.Caption, color = Color.White)
                    }
                }
            }
        }
        Spacer(Modifier.height(12.dp))
    }
}

@Composable
private fun AudioAction(label: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Box(
        modifier.height(44.dp).clip(RoundedCornerShape(12.dp))
            .background(Fc.Raised)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 6.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(label, style = FcType.Caption, color = Fc.Body, maxLines = 2)
    }
}
