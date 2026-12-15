package com.rorn.editorpro.ui

import android.app.Application
import android.content.ContentValues
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Environment
import android.provider.MediaStore
import androidx.core.content.FileProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.rorn.editorpro.RornApplication
import com.rorn.editorpro.core.ExportQuality
import com.rorn.editorpro.core.ExportSettings
import com.rorn.editorpro.core.DecoderMode
import com.rorn.editorpro.core.EditorSettings
import com.rorn.editorpro.core.SafeZonePreset
import com.rorn.editorpro.core.defaultEditorSettings
import com.rorn.editorpro.core.frameSizeFor
import com.rorn.editorpro.core.trimMemory
import com.rorn.editorpro.engine.Engine
import com.rorn.editorpro.engine.ProjectEntry
import com.rorn.editorpro.engine.Projects
import com.rorn.editorpro.engine.userMessage
import com.rorn.editorpro.ui.editor.EditorController
import com.rorn.editorpro.ui.editor.EditorHost
import com.rorn.editorpro.ui.editor.PickKind
import java.io.File
import java.io.FileOutputStream
import org.json.JSONArray
import org.json.JSONObject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import com.rorn.editorpro.ui.ThemeMode
import com.rorn.editorpro.ui.startup.StartupInitializer

/** The screens. */
enum class Screen { Home, Editor, Export, ExportHistory, Settings, About, Licences }

/** How a new project starts. */
enum class NewProject { PhotoLibrary, Files, Blank, ExtractAudio }

enum class ProxyMode { Balanced, Quality, Speed }

/** A request for the activity: show a picker and hand back what was chosen. */
data class PickRequest(val kind: PickKind, val onPicked: (List<Uri>) -> Unit)

/** An export's progress. */
sealed interface ExportPhase {
    data object Settings : ExportPhase
    data class Running(val progress: Float) : ExportPhase
    data class Done(val uri: Uri, val path: String) : ExportPhase
    data class Failed(val message: String) : ExportPhase
}

data class ExportHistoryItem(
    val id: String,
    val fileName: String,
    val path: String,
    val uri: String,
    val width: Int,
    val height: Int,
    val fps: Int,
    val durationMillis: Long,
    val fileSize: Long,
    val timestamp: Long,
)

/**
 * All of the app's state: the screen, the projects on Home, the open editor and the export. The
 * activity drains the request channels (pickers, permissions, shares) and shows the messages.
 */
class AppViewModel(app: Application) : AndroidViewModel(app), EditorHost {
    private val preferences = app.getSharedPreferences("rorn_preferences", android.content.Context.MODE_PRIVATE)
    var themeMode by mutableStateOf(
        runCatching { ThemeMode.valueOf(preferences.getString("theme_mode", ThemeMode.RORN.name) ?: ThemeMode.RORN.name) }.getOrDefault(ThemeMode.RORN)
    )
        private set
    var defaultExportResolution by mutableStateOf(preferences.getInt("default_export_resolution", 1080))
        private set
    var defaultExportFps by mutableStateOf(preferences.getInt("default_export_fps", 30).coerceIn(24, 60))
        private set
    var defaultCanvasRatio by mutableStateOf(preferences.getString("default_canvas_ratio", "16:9") ?: "16:9")
        private set
    var autoSaveDrafts by mutableStateOf(preferences.getBoolean("auto_save_drafts", true))
        private set
    var language by mutableStateOf(preferences.getString("language", "en") ?: "en")
        private set
    var proxyMode by mutableStateOf(
        runCatching { ProxyMode.valueOf(preferences.getString("proxy_mode", ProxyMode.Balanced.name) ?: ProxyMode.Balanced.name) }.getOrDefault(ProxyMode.Balanced)
    )
        private set
    var initializationProgress by mutableStateOf(0f)
        private set
    var initializationLabel by mutableStateOf("Loading RORN engine")
        private set

    var engine: Engine? by mutableStateOf(null)
        private set
    var engineProblem by mutableStateOf<String?>(null)
        private set
    var initializing by mutableStateOf(true)
        private set
    val projects = Projects(app)
    private val startupInitializer = StartupInitializer(app, projects)
    val startupProgress = startupInitializer.progress

    var screen by mutableStateOf(Screen.Home)
        private set
    var projectList by mutableStateOf<List<ProjectEntry>>(emptyList())
        private set
    var editor by mutableStateOf<EditorController?>(null)
        private set
    var opening by mutableStateOf(false)
        private set

    // home dialogs
    var renaming by mutableStateOf<ProjectEntry?>(null)
    var deleting by mutableStateOf<ProjectEntry?>(null)
    var blankCanvasChooser by mutableStateOf(false)

    // export
    var exportSettings by mutableStateOf(ExportSettings(defaultExportResolution.toUInt(), defaultExportFps.toUInt(), ExportQuality.HIGH))
    var exportPhase by mutableStateOf<ExportPhase>(ExportPhase.Settings)
        private set
    var exportSheet by mutableStateOf(false)
    private var exportJob: Job? = null
    private var exportEngineJob: ULong? = null
    var exportHistory by mutableStateOf<List<ExportHistoryItem>>(emptyList())
        private set
    var pendingExportDelete by mutableStateOf<ExportHistoryItem?>(null)

    val messages = Channel<String>(Channel.BUFFERED)
    val pickRequests = Channel<PickRequest>(Channel.BUFFERED)
    val micRequests = Channel<() -> Unit>(Channel.BUFFERED)
    val shareRequests = Channel<Uri>(Channel.BUFFERED)
    val openRequests = Channel<Uri>(Channel.BUFFERED)

    val appVersion: String = runCatching { app.packageManager.getPackageInfo(app.packageName, 0).versionName }.getOrNull() ?: ""

    init {
        exportHistory = loadExportHistory()
        viewModelScope.launch {
            startupProgress.collect {
                initializationProgress = it.progress
                initializationLabel = it.stageLabel
            }
        }
        viewModelScope.launch {
            val result = startupInitializer.run()
            engine = result.engine
            engineProblem = result.engineError
            projectList = result.projects
            initializing = false
        }
    }

    fun refreshProjects() {
        viewModelScope.launch { projectList = withContext(Dispatchers.IO) { projects.list() } }
    }

    fun setTheme(mode: ThemeMode) {
        themeMode = mode
        preferences.edit().putString("theme_mode", mode.name).apply()
    }

    fun toggleTheme() {
        val presets = listOf(ThemeMode.RORN, ThemeMode.DARK, ThemeMode.OCEAN, ThemeMode.NIGHT, ThemeMode.LIGHT, ThemeMode.SYSTEM)
        val current = presets.indexOf(themeMode).takeIf { it >= 0 } ?: 0
        setTheme(presets[(current + 1) % presets.size])
    }

    fun updateDefaultExportResolution(resolution: Int) {
        defaultExportResolution = resolution
        preferences.edit().putInt("default_export_resolution", resolution).apply()
        exportSettings = exportSettings.copy(shortSide = resolution.toUInt())
    }

    fun updateDefaultExportFps(fps: Int) {
        defaultExportFps = fps
        preferences.edit().putInt("default_export_fps", fps).apply()
        exportSettings = exportSettings.copy(fps = fps.toUInt())
    }

    fun updateDefaultCanvasRatio(ratio: String) {
        defaultCanvasRatio = ratio
        preferences.edit().putString("default_canvas_ratio", ratio).apply()
    }

    fun updateAutoSaveDrafts(enabled: Boolean) {
        autoSaveDrafts = enabled
        preferences.edit().putBoolean("auto_save_drafts", enabled).apply()
    }

    fun updateLanguage(code: String) {
        if (code !in listOf("en", "de", "ru", "fr", "pl", "ar")) return
        language = code
        preferences.edit().putString("language", code).apply()
    }

    fun updateProxyMode(mode: ProxyMode) {
        proxyMode = mode
        preferences.edit().putString("proxy_mode", mode.name).apply()
    }

    fun temporaryCacheSize(): Long {
        val ctx = getApplication<Application>()
        return sequenceOf(ctx.cacheDir, ctx.externalCacheDir).filterNotNull()
            .sumOf { dir -> dir.walkTopDown().filter { it.isFile }.sumOf { it.length() } }
    }

    fun clearTemporaryCache() {
        val ctx = getApplication<Application>()
        viewModelScope.launch(Dispatchers.IO) {
            val roots = sequenceOf(ctx.cacheDir, ctx.externalCacheDir).filterNotNull()
            roots.forEach { root ->
                root.listFiles()?.forEach { child ->
                    if (child.name != "projects" && child.name != "engine") {
                        runCatching { child.deleteRecursively() }
                    }
                }
            }
            tell("Temporary preview and render cache cleared.")
        }
    }

    // ---- EditorHost ----

    override fun tell(message: String) {
        messages.trySend(message)
    }

    override fun pick(kind: PickKind, onPicked: (List<Uri>) -> Unit) {
        pickRequests.trySend(PickRequest(kind, onPicked))
    }

    override fun close() = closeEditor()

    override fun export() {
        exportPhase = ExportPhase.Settings
        exportSettings = ExportSettings(
            defaultExportResolution.toUInt(),
            defaultExportFps.toUInt(),
            ExportQuality.HIGH,
        )
        screen = Screen.Export
    }

    override fun requestMicrophone(onGranted: () -> Unit) {
        micRequests.trySend(onGranted)
    }

    override fun autoSaveDrafts(): Boolean = autoSaveDrafts

    override fun editorSettings(): EditorSettings {
        val defaults = defaultEditorSettings()
        val decoderMode = when (preferences.getString("editor_decoder_mode", DecoderMode.V264.name)) {
            DecoderMode.V264V265.name -> DecoderMode.V264V265
            DecoderMode.V265.name -> DecoderMode.V265
            else -> DecoderMode.V264
        }
        val safeZonePreset = when (preferences.getString("editor_safe_zone_preset", SafeZonePreset.AUTO.name)) {
            SafeZonePreset.PORTRAIT9X16.name -> SafeZonePreset.PORTRAIT9X16
            SafeZonePreset.LANDSCAPE16X9.name -> SafeZonePreset.LANDSCAPE16X9
            SafeZonePreset.SQUARE.name -> SafeZonePreset.SQUARE
            else -> SafeZonePreset.AUTO
        }
        return defaults.copy(
            decoderMode = decoderMode,
            cleanSlate = preferences.getBoolean("editor_clean_slate", false),
            onionSkin = preferences.getBoolean("editor_onion_skin", false),
            safeZones = preferences.getBoolean("editor_safe_zones", false),
            safeZonePreset = safeZonePreset,
        )
    }

    override fun saveEditorSettings(settings: EditorSettings) {
        preferences.edit()
            .putString("editor_decoder_mode", settings.decoderMode.name)
            .putBoolean("editor_clean_slate", settings.cleanSlate)
            .putBoolean("editor_onion_skin", settings.onionSkin)
            .putBoolean("editor_safe_zones", settings.safeZones)
            .putString("editor_safe_zone_preset", settings.safeZonePreset.name)
            .apply()
    }

    // ---- navigation ----

    fun show(s: Screen) {
        screen = s
    }

    fun back() {
        screen = when (screen) {
            Screen.About -> Screen.Settings
            Screen.Licences -> Screen.About
            Screen.Settings -> Screen.Home
            Screen.ExportHistory -> Screen.Home
            Screen.Export -> if (editor != null) Screen.Editor else Screen.Home
            else -> Screen.Home
        }
    }

    // ---- projects ----

    /** Start a project the way a Home tile (or the + button) says. */
    fun newProject(how: NewProject) {
        val e = engine ?: return tell(engineProblem ?: "The editor is still starting.")
        when (how) {
            NewProject.Blank -> newBlank(defaultCanvasRatio)
            NewProject.PhotoLibrary, NewProject.Files -> pick(if (how == NewProject.PhotoLibrary) PickKind.PhotosAndVideos else PickKind.FilesVisual) { uris ->
                if (uris.isEmpty()) return@pick
                viewModelScope.launch {
                    val (w, h) = withContext(Dispatchers.IO) { frameFor(uris.first()) }
                    val p = withContext(Dispatchers.IO) { projects.create(projects.todaysName(), w, h) }
                    open(e, p, fresh = true)
                    editor?.importAndAdd(uris, audio = false, first = true)
                }
            }
            NewProject.ExtractAudio -> pick(PickKind.ExtractAudioVideo) { uris ->
                val u = uris.firstOrNull() ?: return@pick
                viewModelScope.launch {
                    val p = withContext(Dispatchers.IO) { projects.create(projects.todaysName(), 1080, 1920) }
                    open(e, p, fresh = true)
                    editor?.importAndAdd(listOf(u), audio = true, first = true)
                }
            }
        }
    }

    fun newBlank(ratio: String) {
        val e = engine ?: return tell(engineProblem ?: "The editor is still starting.")
        viewModelScope.launch {
            val (w, h) = when (ratio) {
                "9:16" -> 1080 to 1920
                "1:1" -> 1080 to 1080
                else -> 1920 to 1080
            }
            val p = withContext(Dispatchers.IO) { projects.create(projects.todaysName(), w, h) }
            open(e, p, fresh = true)
        }
    }

    /**
     * The frame for a project made from [uri]: the standard 1080-based size nearest the media's
     * shape (9:16, 2:3, 3:4, 4:5, 1:1, 5:4, 4:3, 16:9).
     */
    private fun frameFor(uri: Uri): Pair<Int, Int> {
        val ctx = getApplication<Application>()
        var w = 0
        var h = 0
        val type = ctx.contentResolver.getType(uri).orEmpty()
        runCatching {
            if (type.startsWith("image/")) {
                val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                ctx.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, o) }
                w = o.outWidth
                h = o.outHeight
                // pictures turned by their orientation tag swap sides
                ctx.contentResolver.openInputStream(uri)?.use {
                    val rot = androidx.exifinterface.media.ExifInterface(it).rotationDegrees
                    if (rot == 90 || rot == 270) w = h.also { h = w }
                }
            } else {
                MediaMetadataRetriever().use { r ->
                    r.setDataSource(ctx, uri)
                    w = r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)?.toIntOrNull() ?: 0
                    h = r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)?.toIntOrNull() ?: 0
                    val rot = r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION)?.toIntOrNull() ?: 0
                    if (rot == 90 || rot == 270) w = h.also { h = w }
                }
            }
        }
        if (w <= 0 || h <= 0) return 1080 to 1920
        val shapes = listOf(9 to 16, 2 to 3, 3 to 4, 4 to 5, 1 to 1, 5 to 4, 4 to 3, 16 to 9)
        val ratio = w.toDouble() / h
        val (n, d) = shapes.minBy { (a, b) -> kotlin.math.abs(kotlin.math.ln(ratio / (a.toDouble() / b))) }
        val size = frameSizeFor(n.toUInt(), d.toUInt())
        return size[0].toInt() to size[1].toInt()
    }

    fun openProject(p: ProjectEntry) {
        val e = engine ?: return tell(engineProblem ?: "The editor is still starting.")
        viewModelScope.launch { open(e, p, fresh = false) }
    }

    private suspend fun open(e: Engine, p: ProjectEntry, fresh: Boolean) {
        opening = true
        try {
            val entry = withContext(Dispatchers.IO) { projects.touch(p) }
            val ed = EditorController(e, entry, projects, viewModelScope, this)
            ed.load(fresh)
            editor = ed
            screen = Screen.Editor
        } catch (ex: Exception) {
            tell(ex.userMessage)
        } finally {
            opening = false
        }
        refreshProjects()
    }

    fun closeEditor() {
        val ed = editor ?: run { screen = Screen.Home; return }
        screen = Screen.Home
        viewModelScope.launch {
            ed.close()
            editor = null
            refreshProjects()
        }
    }

    fun rename(p: ProjectEntry, name: String) {
        renaming = null
        viewModelScope.launch {
            withContext(Dispatchers.IO) { projects.rename(p, name) }
            refreshProjects()
        }
    }

    fun duplicate(p: ProjectEntry) {
        viewModelScope.launch {
            runCatching { withContext(Dispatchers.IO) { projects.duplicate(p) } }.onFailure { tell(it.userMessage) }
            refreshProjects()
        }
    }

    fun delete(p: ProjectEntry) {
        deleting = null
        viewModelScope.launch {
            withContext(Dispatchers.IO) { projects.delete(p) }
            refreshProjects()
        }
    }

    // ---- export ----

    fun exportPlan() = runCatching { editor?.engine?.session?.exportPlan(exportSettings) }.getOrNull()

    fun startExport() {
        val ed = editor ?: return
        val plan = exportPlan()
        val ctx = getApplication<Application>()
        val dir = File(ctx.cacheDir, "export").apply { mkdirs() }
        dir.listFiles()?.forEach { it.delete() }
        if (plan != null && dir.usableSpace < plan.estimatedBytes.toLong() * 3 / 2 + 50L * 1024 * 1024) {
            tell("There isn't enough space on the phone for this video. Free some space or lower the resolution or quality.")
            return
        }
        // the project's name, with only the characters a file name can't hold replaced
        val name = ed.project.name.replace(Regex("[\\\\/:*?\"<>|\\p{Cntrl}]"), "_").trim().take(100).ifBlank { "RORN" }
        val out = File(dir, "$name.mp4")
        exportPhase = ExportPhase.Running(0f)
        exportJob = viewModelScope.launch {
            try {
                ed.save()
                val job = ed.engine.command { startExport(out.absolutePath, exportSettings) }
                exportEngineJob = job
                while (isActive) {
                    val st = ed.engine.command { exportStatus(job) }
                    if (st.finished) {
                        if (st.error != null) {
                            out.delete()
                            exportPhase = if (st.error == "cancelled") ExportPhase.Settings else ExportPhase.Failed(st.error ?: "The export failed.")
                        } else {
                            val uri = withContext(Dispatchers.IO) { saveToMovies(out, name) }
                            val durationMillis = ed.timeline?.let { t ->
                                if (t.rateNum <= 0L) 0L else (t.duration * 1000L * t.rateDen) / t.rateNum
                            } ?: 0L
                            val plan = plan
                            recordExport(
                                ExportHistoryItem(
                                    id = "export_${System.currentTimeMillis()}",
                                    fileName = "$name.mp4",
                                    path = out.absolutePath,
                                    uri = uri.toString(),
                                    width = plan?.width?.toInt() ?: 0,
                                    height = plan?.height?.toInt() ?: 0,
                                    fps = exportSettings.fps.toInt(),
                                    durationMillis = durationMillis,
                                    fileSize = out.length(),
                                    timestamp = System.currentTimeMillis(),
                                )
                            )
                            exportPhase = ExportPhase.Done(uri, out.absolutePath)
                        }
                        break
                    }
                    // keep the last stretch for saving to the gallery
                    exportPhase = ExportPhase.Running((st.progress * 0.95).toFloat())
                    delay(250)
                }
            } catch (e: Exception) {
                out.delete()
                exportPhase = ExportPhase.Failed(e.userMessage)
            } finally {
                exportEngineJob = null
                // the export's frame buffers are kept for another export; give them back now
                viewModelScope.launch(Dispatchers.IO) { runCatching { trimMemory() } }
            }
        }
    }

    fun cancelExport() {
        val ed = editor
        val job = exportEngineJob
        if (ed != null && job != null) viewModelScope.launch { runCatching { ed.engine.command { cancelExport(job) } } }
        exportJob?.cancel()
        exportPhase = ExportPhase.Settings
    }

    /** Copy the finished video into the phone's Movies folder; returns its address there. */
    private fun saveToMovies(file: File, name: String): Uri {
        val resolver = getApplication<Application>().contentResolver
        val values = ContentValues().apply {
            put(MediaStore.Video.Media.DISPLAY_NAME, "$name.mp4")
            put(MediaStore.Video.Media.MIME_TYPE, "video/mp4")
            put(MediaStore.Video.Media.RELATIVE_PATH, Environment.DIRECTORY_MOVIES)
            put(MediaStore.Video.Media.IS_PENDING, 1)
        }
        val uri = resolver.insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, values) ?: throw java.io.IOException("The video couldn't be saved to the phone.")
        try {
            resolver.openOutputStream(uri)?.use { o -> file.inputStream().use { it.copyTo(o) } } ?: throw java.io.IOException("The video couldn't be saved to the phone.")
            resolver.update(uri, ContentValues().apply { put(MediaStore.Video.Media.IS_PENDING, 0) }, null, null)
        } catch (e: Exception) {
            resolver.delete(uri, null, null)
            throw e
        }
        return uri
    }

    /** Files another app opened or shared with RORN: into the open project, else a new one. */
    fun openShared(uris: List<Uri>) {
        val ed = editor
        if (ed != null && screen == Screen.Editor) {
            ed.importAndAdd(uris, audio = false)
            return
        }
        viewModelScope.launch {
            val e = getApplication<RornApplication>().engine.await().getOrNull() ?: return@launch tell(engineProblem ?: "The editor couldn't start.")
            val (w, h) = withContext(Dispatchers.IO) { frameFor(uris.first()) }
            val p = withContext(Dispatchers.IO) { projects.create(projects.todaysName(), w, h) }
            open(e, p, fresh = true)
            editor?.importAndAdd(uris, audio = false, first = true)
        }
    }

    fun share(uri: Uri) {
        val ctx = getApplication<Application>()
        viewModelScope.launch(Dispatchers.IO) {
            val shareDir = File(ctx.cacheDir, "share").apply { mkdirs() }
            shareDir.listFiles()?.forEach { it.delete() }
            val file = File(shareDir, "RORN_${System.currentTimeMillis()}.mp4")
            val copied = runCatching {
                if (uri.scheme == "content") {
                    ctx.contentResolver.openInputStream(uri)?.use { input ->
                        FileOutputStream(file).use { output -> input.copyTo(output) }
                    } ?: throw java.io.IOException("The exported video is unavailable.")
                } else {
                    val source = if (uri.scheme == "file") Uri.parse(uri.toString()).path?.let(::File) else File(uri.toString())
                    val resolved = source ?: throw java.io.IOException("The exported video is unavailable.")
                    if (!resolved.isFile) throw java.io.IOException("The exported video is unavailable.")
                    resolved.copyTo(file, overwrite = true)
                }
                file
            }.getOrElse {
                tell(it.message ?: "The exported video is unavailable.")
                return@launch
            }
            val shareUri = FileProvider.getUriForFile(ctx, "${ctx.packageName}.files", copied)
            withContext(Dispatchers.Main) { shareRequests.trySend(shareUri) }
        }
    }

    fun shareExportPath(path: String) {
        val file = File(path)
        if (file.isFile) share(Uri.fromFile(file)) else tell("This export is missing or has moved.")
    }

    fun shareExportItem(item: ExportHistoryItem) {
        val file = File(item.path)
        if (file.isFile) {
            share(Uri.fromFile(file))
        } else if (item.uri.startsWith("content://")) {
            share(Uri.parse(item.uri))
        } else {
            tell("This export is missing or has moved.")
        }
    }

    fun openExportHistory() {
        screen = Screen.ExportHistory
    }

    fun openExport(item: ExportHistoryItem) {
        val uri = runCatching { Uri.parse(item.uri) }.getOrNull()
        val file = File(item.path)
        if (uri != null && item.uri.startsWith("content://")) {
            openRequests.trySend(uri)
        } else if (file.isFile) {
            val ctx = getApplication<Application>()
            val cache = File(ctx.cacheDir, "share").apply { mkdirs() }
            val copy = File(cache, "open_${file.name}")
            runCatching { file.copyTo(copy, overwrite = true) }.onSuccess {
                openRequests.trySend(FileProvider.getUriForFile(ctx, "${ctx.packageName}.files", copy))
            }.onFailure { tell("This export is missing or has moved.") }
        } else {
            tell("This export is missing or has moved.")
        }
    }

    fun deleteExportHistory(item: ExportHistoryItem, deleteFile: Boolean) {
        pendingExportDelete = null
        exportHistory = exportHistory.filterNot { it.id == item.id }
        saveExportHistory()
        if (deleteFile) {
            runCatching {
                val file = File(item.path)
                if (file.isFile) file.delete()
                if (item.uri.startsWith("content://")) {
                    getApplication<Application>().contentResolver.delete(Uri.parse(item.uri), null, null)
                }
            }.onFailure { tell("The history entry was removed, but the file could not be deleted.") }
        }
    }

    private fun recordExport(item: ExportHistoryItem) {
        exportHistory = listOf(item) + exportHistory.filterNot { it.id == item.id }.take(99)
        saveExportHistory()
    }

    private fun loadExportHistory(): List<ExportHistoryItem> {
        val raw = preferences.getString("export_history", "[]") ?: "[]"
        return runCatching {
            val array = JSONArray(raw)
            (0 until array.length()).mapNotNull { i ->
                val o = array.optJSONObject(i) ?: return@mapNotNull null
                ExportHistoryItem(
                    o.optString("id"), o.optString("fileName"), o.optString("path"), o.optString("uri"),
                    o.optInt("width"), o.optInt("height"), o.optInt("fps"),
                    o.optLong("durationMillis"), o.optLong("fileSize"), o.optLong("timestamp"),
                )
            }
        }.getOrDefault(emptyList())
    }

    private fun saveExportHistory() {
        val array = JSONArray()
        exportHistory.forEach { item ->
            array.put(JSONObject().apply {
                put("id", item.id)
                put("fileName", item.fileName)
                put("path", item.path)
                put("uri", item.uri)
                put("width", item.width)
                put("height", item.height)
                put("fps", item.fps)
                put("durationMillis", item.durationMillis)
                put("fileSize", item.fileSize)
                put("timestamp", item.timestamp)
            })
        }
        preferences.edit().putString("export_history", array.toString()).apply()
    }

    fun finishExport() {
        exportPhase = ExportPhase.Settings
        screen = if (editor != null) Screen.Editor else Screen.Home
    }
}
