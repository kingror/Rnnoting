package com.rorn.editorpro.ui.editor

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.rorn.editorpro.ui.Fc
import com.rorn.editorpro.ui.FcType
import com.rorn.editorpro.ui.ToolPanel

@Composable
fun LutBrowserPanel(ed: EditorController, close: () -> Unit, modifier: Modifier = Modifier) {
    ToolPanel("LUT browser", close, modifier, tag = "lut_browser_panel") {
        Column(Modifier.fillMaxWidth().padding(12.dp)) {
            LutAction("Import .cube / .3dl") {
                ed.pickLut { reference -> ed.setLumetriLook(reference) }
            }
            Spacer(Modifier.height(8.dp))
            LutAction("None") { ed.setLumetriLook("") }
        }
    }
}

@Composable
private fun LutAction(label: String, onClick: () -> Unit) {
    Box(
        Modifier.fillMaxWidth().height(44.dp).clip(RoundedCornerShape(12.dp))
            .background(Fc.Raised).clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 12.dp),
        contentAlignment = Alignment.CenterStart,
    ) {
        Text(label, style = FcType.Label, color = Fc.Body)
    }
}
