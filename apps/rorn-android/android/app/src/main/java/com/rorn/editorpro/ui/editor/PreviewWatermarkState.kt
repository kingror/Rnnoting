package com.rorn.editorpro.ui.editor

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

object PreviewWatermarkState {
    const val DEFAULT_TEXT = "RORN STUDIO"
    private const val PREFERENCES = "rorn_preview_watermark"
    private const val TEXT_KEY = "text"

    var text by mutableStateOf(DEFAULT_TEXT)
        private set

    fun load(context: Context) {
        text = context.getSharedPreferences(PREFERENCES, Context.MODE_PRIVATE)
            .getString(TEXT_KEY, DEFAULT_TEXT) ?: DEFAULT_TEXT
    }

    fun set(context: Context, value: String) {
        text = value.trim().take(32)
        context.getSharedPreferences(PREFERENCES, Context.MODE_PRIVATE)
            .edit().putString(TEXT_KEY, text).apply()
    }
}
