package com.rorn.editorpro.ui.editor

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.rorn.editorpro.ui.Fc
import com.rorn.editorpro.ui.FcType

@Composable
fun ProxyIndicator(enabled: Boolean, modifier: Modifier = Modifier) {
    if (!enabled) return
    Box(
        modifier.clip(RoundedCornerShape(10.dp)).background(Fc.Accent.copy(alpha = 0.16f)).padding(horizontal = 8.dp, vertical = 4.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text("PROXY", style = FcType.Badge, color = Fc.AccentLight)
    }
}
