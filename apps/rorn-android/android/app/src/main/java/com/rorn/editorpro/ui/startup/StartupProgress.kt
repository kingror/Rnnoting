package com.rorn.editorpro.ui.startup

data class StartupProgress(
    val progress: Float = 0f,
    val stageLabel: String = "Loading RORN engine",
) {
    val percentage: Int
        get() = (progress.coerceIn(0f, 1f) * 100f).toInt()
}
