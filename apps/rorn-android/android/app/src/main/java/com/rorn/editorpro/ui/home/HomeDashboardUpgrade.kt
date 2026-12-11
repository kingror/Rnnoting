package com.rorn.editorpro.ui.home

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
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.rorn.editorpro.ui.AppViewModel
import com.rorn.editorpro.ui.Fc
import com.rorn.editorpro.ui.FcType
import com.rorn.editorpro.ui.Glyph
import com.rorn.editorpro.ui.GlyphIcon
import com.rorn.editorpro.ui.LucideIcons
import com.rorn.editorpro.ui.NewProject
import com.rorn.editorpro.ui.glyph

@Composable
fun HomeDashboardUpgrade(vm: AppViewModel) {
    Column(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        HeroActionCard(
            glyph = LucideIcons.Images.glyph(),
            title = "From Gallery",
            subtitle = "Video & photo",
            tag = "from_your_photo_library",
            modifier = Modifier.fillMaxWidth(),
        ) { vm.newProject(NewProject.PhotoLibrary) }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            HeroActionCard(
                glyph = LucideIcons.SquarePlus.glyph(),
                title = "Blank canvas",
                subtitle = "Choose aspect",
                tag = "new_blank_project",
                modifier = Modifier.weight(1f),
            ) { vm.newProject(NewProject.Blank) }
            HeroActionCard(
                glyph = LucideIcons.AudioLines.glyph(),
                title = "Extract Audio",
                subtitle = "Create audio-only",
                tag = "extract_audio_button",
                modifier = Modifier.weight(1f),
            ) { vm.newProject(NewProject.ExtractAudio) }
        }
    }
}

@Composable
private fun HeroActionCard(
    glyph: Glyph,
    title: String,
    subtitle: String,
    tag: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    Box(
        modifier
            .height(112.dp)
            .clip(RoundedCornerShape(18.dp))
            .background(Fc.Layer1)
            .border(1.dp, Fc.Accent.copy(alpha = 0.38f), RoundedCornerShape(18.dp))
            .clickable(role = Role.Button, onClick = onClick)
            .padding(14.dp)
            .semantics { contentDescription = title },
    ) {
        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Box(
                Modifier.size(36.dp).clip(RoundedCornerShape(10.dp)).background(Fc.Accent.copy(alpha = 0.12f)),
                contentAlignment = Alignment.Center,
            ) {
                GlyphIcon(glyph, Fc.AccentLight, size = 22.dp)
            }
            Text(title, style = FcType.Label, color = Fc.Title)
            Text(subtitle, style = FcType.Caption, color = Fc.Secondary)
        }
    }
}
