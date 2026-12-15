package com.rorn.editorpro.ui.startup

import android.app.Application
import android.content.pm.PackageManager
import android.media.MediaCodecList
import android.os.Build
import android.os.SystemClock
import android.provider.MediaStore
import com.rorn.editorpro.R
import com.rorn.editorpro.RornApplication
import com.rorn.editorpro.engine.Engine
import com.rorn.editorpro.engine.ProjectEntry
import com.rorn.editorpro.engine.Projects
import com.rorn.editorpro.engine.userMessage
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.supervisorScope
import kotlinx.coroutines.withContext

class StartupInitializer(
    private val app: Application,
    private val projects: Projects,
) {
    private val _progress = MutableStateFlow(StartupProgress())
    val progress: StateFlow<StartupProgress> = _progress.asStateFlow()

    suspend fun run(): StartupResult = withContext(Dispatchers.Default) {
        val resources = pacedStage(0f, 0.35f, "Checking resources...", 4_500L) {
            withContext(Dispatchers.IO) { inspectResources(app, projects) }
        }
        if (!resources.storageAvailable) {
            android.util.Log.w("RornStartup", "One or more app storage directories are unavailable.")
        }
        if (!resources.localMediaAvailable) {
            android.util.Log.w("RornStartup", "A saved project's local media directory is unavailable.")
        }
        if (!resources.hardwarePipelineAvailable) {
            android.util.Log.i("RornStartup", "Hardware codec/GPU support is limited; software fallback will be used.")
        }

        val localVersion = pacedStage(0.35f, 0.70f, "Checking for updates...", 4_500L) {
            withContext(Dispatchers.IO) { inspectLocalVersionAndManifests(app) }
        }
        android.util.Log.i(
            "RornStartup",
            "Checked app version ${localVersion.version}, latest ${localVersion.latestVersion ?: "unavailable"}, and ${localVersion.manifestCount} local manifests.",
        )

        // The optional public version lookup has strict timeouts and does not fail offline startup.
        data class EngineAndRecent(val engine: Result<Engine>, val projects: List<ProjectEntry>)
        val loaded = pacedStage(0.70f, 1f, "Loading engines...", 4_500L) {
            val engineResult = runCatching {
                System.loadLibrary("rorn_android")
                (app as RornApplication).engine.await().getOrThrow()
            }
            val recent = withContext(Dispatchers.IO) {
                indexRecentMedia(app)
                projects.list().also { projectList ->
                    projectList.take(6).forEach { project ->
                        if (project.poster.isFile) {
                            android.graphics.BitmapFactory.decodeFile(project.poster.absolutePath)?.recycle()
                        }
                    }
                }
            }
            EngineAndRecent(engineResult, recent)
        }

        val engineResult = loaded.engine
        update(1f, if (engineResult.isSuccess) "Ready" else "Engine unavailable")
        StartupResult(
            engine = engineResult.getOrNull(),
            projects = loaded.projects,
            engineError = engineResult.exceptionOrNull()?.userMessage,
        )
    }

    private suspend fun <T> pacedStage(
        start: Float,
        end: Float,
        label: String,
        minimumMillis: Long,
        work: suspend () -> T,
    ): T = supervisorScope {
        val started = SystemClock.elapsedRealtime()
        val task = async(Dispatchers.IO) { work() }
        while (true) {
            val elapsed = SystemClock.elapsedRealtime() - started
            val complete = task.isCompleted
            val fraction = (elapsed.toFloat() / minimumMillis).coerceIn(0f, 1f)
                .let { if (complete) it else it.coerceAtMost(0.96f) }
            update(start + (end - start) * fraction, label)
            if (complete && elapsed >= minimumMillis) break
            delay(if (elapsed >= minimumMillis) 50L else minOf(50L, minimumMillis - elapsed))
        }
        val result = task.await()
        update(end, label)
        result
    }

    private fun update(progress: Float, label: String) {
        _progress.value = StartupProgress(progress, label)
    }

    private data class ResourceStatus(
        val storageAvailable: Boolean,
        val localMediaAvailable: Boolean,
        val hardwarePipelineAvailable: Boolean,
    )

    private data class LocalVersionStatus(val version: String, val latestVersion: String?, val manifestCount: Int)

    private fun inspectResources(app: Application, projects: Projects): ResourceStatus {
        prepareWorkspace(app)
        val storageAvailable = listOf(app.filesDir, app.cacheDir, java.io.File(app.filesDir, "projects"))
            .all { it.isDirectory && it.canRead() && it.canWrite() }
        val localMediaAvailable = projects.list().all { project ->
            !project.mediaDir.exists() || project.mediaDir.isDirectory && project.mediaDir.canRead()
        }
        app.assets.list("").orEmpty()
        app.resources.getResourceName(R.drawable.ic_rorn_logo)
        app.resources.getResourceName(R.font.inter_regular)
        val hardwarePipelineAvailable = probeHardwareCodecs()
        return ResourceStatus(storageAvailable, localMediaAvailable, hardwarePipelineAvailable)
    }

    private fun inspectLocalVersionAndManifests(app: Application): LocalVersionStatus {
        val version = app.packageManager.getPackageInfo(app.packageName, 0).versionName.orEmpty()
        val assetManifests = findAssetManifests(app, "", 0)
        val modelDirectory = java.io.File(app.filesDir, "engine/models")
        val modelManifests = modelDirectory.listFiles()
            .orEmpty()
            .count { it.isFile && it.name.contains("manifest", ignoreCase = true) }
        val latestVersion = checkLatestVersion()
        return LocalVersionStatus(version, latestVersion, assetManifests.size + modelManifests)
    }

    private fun checkLatestVersion(): String? {
        val connection = try {
            URL("https://api.github.com/repos/kingror/Rnnoting/releases/latest").openConnection() as HttpURLConnection
        } catch (error: IOException) {
            android.util.Log.i("RornStartup", "Online version check unavailable: ${error.message}")
            return null
        }
        return try {
            connection.connectTimeout = 1_500
            connection.readTimeout = 1_500
            connection.requestMethod = "GET"
            connection.setRequestProperty("Accept", "application/vnd.github+json")
            connection.setRequestProperty("User-Agent", "RORN-Studio")
            if (connection.responseCode != HttpURLConnection.HTTP_OK) {
                null
            } else {
                org.json.JSONObject(connection.inputStream.bufferedReader().use { it.readText() })
                    .optString("tag_name", "")
                    .takeIf(String::isNotBlank)
            }
        } catch (error: IOException) {
            android.util.Log.i("RornStartup", "Online version check unavailable: ${error.message}")
            null
        } catch (error: org.json.JSONException) {
            android.util.Log.w("RornStartup", "Online version response was invalid.", error)
            null
        } finally {
            connection.disconnect()
        }
    }

    private fun findAssetManifests(app: Application, path: String, depth: Int): List<String> {
        if (depth > 2) return emptyList()
        return app.assets.list(path).orEmpty().flatMap { name ->
            val child = if (path.isEmpty()) name else "$path/$name"
            when {
                name.endsWith(".json", ignoreCase = true) && name.contains("manifest", ignoreCase = true) -> listOf(child)
                depth < 2 && app.assets.list(child).orEmpty().isNotEmpty() -> findAssetManifests(app, child, depth + 1)
                else -> emptyList()
            }
        }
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

    private fun prepareWorkspace(app: Application) {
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
    }

    private fun indexRecentMedia(app: Application) {
        val projections = arrayOf(MediaStore.MediaColumns._ID)
        val mediaPermission = if (Build.VERSION.SDK_INT >= 33) {
            android.Manifest.permission.READ_MEDIA_VIDEO
        } else {
            android.Manifest.permission.READ_EXTERNAL_STORAGE
        }
        if (app.checkSelfPermission(mediaPermission) == PackageManager.PERMISSION_GRANTED) {
            app.contentResolver.query(
                MediaStore.Video.Media.EXTERNAL_CONTENT_URI,
                projections,
                null,
                null,
                "${MediaStore.MediaColumns.DATE_ADDED} DESC",
            )?.use { it.moveToFirst() }
        }
        val imagePermission = if (Build.VERSION.SDK_INT >= 33) {
            android.Manifest.permission.READ_MEDIA_IMAGES
        } else {
            android.Manifest.permission.READ_EXTERNAL_STORAGE
        }
        if (app.checkSelfPermission(imagePermission) == PackageManager.PERMISSION_GRANTED) {
            app.contentResolver.query(
                MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
                projections,
                null,
                null,
                "${MediaStore.MediaColumns.DATE_ADDED} DESC",
            )?.use { it.moveToFirst() }
        }
    }

    data class StartupResult(
        val engine: Engine?,
        val projects: List<ProjectEntry>,
        val engineError: String?,
    )
}
