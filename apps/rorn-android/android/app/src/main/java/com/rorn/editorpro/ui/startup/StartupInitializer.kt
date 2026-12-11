package com.rorn.editorpro.ui.startup

import android.app.Application
import android.content.Context
import android.content.pm.PackageManager
import android.media.MediaCodecList
import android.os.Build
import android.provider.MediaStore
import com.rorn.editorpro.RornApplication
import com.rorn.editorpro.engine.Engine
import com.rorn.editorpro.engine.ProjectEntry
import com.rorn.editorpro.engine.Projects
import com.rorn.editorpro.engine.userMessage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext

class StartupInitializer(
    private val app: Application,
    private val projects: Projects,
) {
    private val _progress = MutableStateFlow(StartupProgress())
    val progress: StateFlow<StartupProgress> = _progress.asStateFlow()

    suspend fun run(): StartupResult = withContext(Dispatchers.Default) {
        update(0f, "Loading native RORN engine")

        val nativeResult = runCatching {
            System.loadLibrary("rorn_android")
            app.getSharedPreferences("startup", Context.MODE_PRIVATE)
        }
        if (nativeResult.isFailure) {
            update(0.25f, "Native engine unavailable")
            return@withContext StartupResult(null, emptyList(), nativeResult.exceptionOrNull()?.userMessage)
        }

        update(0.12f, "Starting native engine session")
        val engineResult = app as RornApplication
        val engine = engineResult.engine.await()
        update(0.25f, "Native engine ready")

        engine.onFailure {
            update(0.25f, "Native engine failed")
        }

        update(0.32f, "Checking hardware codecs")
        val codecsReady = probeHardwareCodecs()
        update(0.50f, if (codecsReady) "Hardware codecs and GPU ready" else "Software codec fallback ready")

        update(0.58f, "Preparing workspace")
        val projectList = withContext(Dispatchers.IO) {
            prepareWorkspace(app, projects)
        }
        update(0.80f, "Indexing saved projects")

        val recent = withContext(Dispatchers.IO) {
            indexRecentMedia(app)
            projectList.take(6).forEach { project ->
                runCatching {
                    if (project.poster.isFile) android.graphics.BitmapFactory.decodeFile(project.poster.absolutePath)?.recycle()
                }
            }
            projectList
        }

        update(1f, "Ready")
        StartupResult(
            engine = engine.getOrNull(),
            projects = recent,
            engineError = engine.exceptionOrNull()?.userMessage,
        )
    }

    private fun update(progress: Float, label: String) {
        _progress.value = StartupProgress(progress, label)
    }

    private fun probeHardwareCodecs(): Boolean {
        val mediaReady = runCatching {
            MediaCodecList(MediaCodecList.ALL_CODECS).codecInfos.isNotEmpty()
        }.getOrDefault(false)
        val gpuReady = runCatching {
            app.packageManager.hasSystemFeature(PackageManager.FEATURE_VULKAN_HARDWARE_LEVEL)
                || app.packageManager.hasSystemFeature(PackageManager.FEATURE_VULKAN_HARDWARE_COMPUTE)
                || Build.VERSION.SDK_INT < 24
        }.getOrDefault(false)
        return mediaReady && gpuReady
    }

    private fun prepareWorkspace(app: Application, projects: Projects): List<ProjectEntry> {
        val tempNames = listOf("export", "thumbnails", "speech")
        tempNames.forEach { name ->
            val dir = java.io.File(app.cacheDir, name)
            if (dir.isDirectory) {
                dir.listFiles()?.forEach { file ->
                    if (file.name.endsWith(".tmp") || file.name.endsWith(".partial")) file.deleteRecursively()
                }
            }
        }
        java.io.File(app.cacheDir, "startup").mkdirs()
        return projects.list()
    }

    private fun indexRecentMedia(app: Application) {
        val projections = arrayOf(MediaStore.MediaColumns._ID)
        app.contentResolver.query(
            MediaStore.Video.Media.EXTERNAL_CONTENT_URI,
            projections,
            null,
            null,
            "${MediaStore.MediaColumns.DATE_ADDED} DESC",
        )?.use { it.moveToFirst() }
        app.contentResolver.query(
            MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
            projections,
            null,
            null,
            "${MediaStore.MediaColumns.DATE_ADDED} DESC",
        )?.use { it.moveToFirst() }
    }

    data class StartupResult(
        val engine: Engine?,
        val projects: List<ProjectEntry>,
        val engineError: String?,
    )
}
