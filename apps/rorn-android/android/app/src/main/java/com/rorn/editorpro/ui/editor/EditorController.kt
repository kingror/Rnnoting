package com.rorn.editorpro.ui.editor

import android.graphics.Bitmap
import android.net.Uri
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import com.rorn.editorpro.core.CaptionInfo
import com.rorn.editorpro.core.CaptionLook
import com.rorn.editorpro.core.CaptionStatus
import com.rorn.editorpro.core.BatchAction
import com.rorn.editorpro.core.ClipInfo
import com.rorn.editorpro.core.ClipKind
import com.rorn.editorpro.core.DecoderMode
import com.rorn.editorpro.core.EditorSettings
import com.rorn.editorpro.core.LaneKind
import com.rorn.editorpro.core.MobileSession
import com.rorn.editorpro.core.Renderer
import com.rorn.editorpro.core.SafeZonePreset
import com.rorn.editorpro.core.SessionStatus
import com.rorn.editorpro.core.SpeechAudio
import com.rorn.editorpro.core.SpeechSettings
import com.rorn.editorpro.core.TextStyle
import com.rorn.editorpro.core.TimelineInfo
import com.rorn.editorpro.core.TransitionInfo
import com.rorn.editorpro.core.ghostFramePair
import com.rorn.editorpro.core.suggestAudioPeakMarkers
import com.rorn.editorpro.core.decoderModeSupportsCodec
import com.rorn.editorpro.engine.Engine
import com.rorn.editorpro.engine.ProjectEntry
import com.rorn.editorpro.engine.Projects
import com.rorn.editorpro.engine.intoBitmap
import com.rorn.editorpro.engine.userMessage
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** A tool's panel. */
sealed interface Panel {
    data object Speed : Panel
    data object SpeedRamp : Panel
    data object Trim : Panel
    data object Volume : Panel
    data object Fade : Panel
    data object Opacity : Panel
    data object Filters : Panel
    data object Effects : Panel
    /** The transition between [from] and [to] (either empty at the ends). */
    data class Transitions(val track: ULong, val from: ULong?, val to: ULong?) : Panel
    /** Typing text: a new clip ([clip] empty), editing one, or a caption's words ([caption]). */
    data class TextInput(val clip: ULong?, val caption: ULong? = null) : Panel
    data object TextStyle : Panel
    data object Watermark : Panel
    data object AspectRatio : Panel
    data object Voiceover : Panel
    /** Captions: make them, and their look. */
    data object Captions : Panel
    /** Text to speech: new speech ([clip] empty) or saying a speech clip again. */
    data class Speech(val clip: ULong?) : Panel
    /** Device audio picker with preview before insertion. */
    data object AudioPicker : Panel
    data object LayerManager : Panel
    data object BlendMode : Panel
    data object Keyframes : Panel
    data object BezierEditor : Panel
    data object ChromaKey : Panel
    data object Masking : Panel
    data object ColorWheels : Panel
    data object ColorCurves : Panel
    data object LutBrowser : Panel
    data object ColorGrading : Panel
    data object ScopeOverlay : Panel
    data object Proxy : Panel
    data object AudioDucking : Panel
    data object EditorSettings : Panel
}

/** The tool bar's submenus. */
enum class Submenu { None, Retime, ClipAudio, AddAudio, Files }

/** What the editor needs from the rest of the app. */
interface EditorHost {
    fun tell(message: String)
    fun autoSaveDrafts(): Boolean
    /** Ask the user for media: [kind] picks the picker; [onPicked] gets what they chose. */
    fun pick(kind: PickKind, onPicked: (List<Uri>) -> Unit)
    fun close()
    fun export()
    /** Ask for the microphone; [onGranted] runs once it may be used. */
    fun requestMicrophone(onGranted: () -> Unit)
    fun editorSettings(): EditorSettings
    fun saveEditorSettings(settings: EditorSettings)
}

enum class PickKind { PhotosAndVideos, FilesVisual, FilesAudio, ReplaceVisual, ExtractAudioVideo, LutFile }

/**
 * The open project in the editor: the timeline as the engine last reported it, the playhead,
 * the picture at it, playback, the selection and the open tool. Every edit goes through [edit],
 * which runs it on the engine's command thread, re-reads the timeline and saves the project.
 */
@Stable
class EditorController(
    val engine: Engine,
    project: ProjectEntry,
    private val projects: Projects,
    private val scope: CoroutineScope,
    private val host: EditorHost,
) {
    private val session: MobileSession get() = engine.session

    var project by mutableStateOf(project)
        private set
    var timeline by mutableStateOf<TimelineInfo?>(null)
        private set
    var status by mutableStateOf<SessionStatus?>(null)
        private set
    var picture by mutableStateOf<ImageBitmap?>(null)
        private set
    var playhead by mutableLongStateOf(0L)
        private set
    var playing by mutableStateOf(false)
        private set
    var panel by mutableStateOf<Panel?>(null)
    var submenu by mutableStateOf(Submenu.None)
    /** Timeline zoom; 0 until the timeline knows its width. */
    var pxPerSecond by mutableFloatStateOf(0f)
    /** The player's height (px) when the user has resized it, else 0 (55 % of the room). */
    var playerHeight by mutableFloatStateOf(0f)
    /** The player's height (px) last laid out without a panel: kept while one is open. */
    var basePlayerPx = 0f
    /** The side-by-side layout's player width fraction. */
    var sideFraction by mutableFloatStateOf(0f)
    /** Busy with something the user waits for (importing media). */
    var busy by mutableStateOf<String?>(null)
        private set
    /** Text being typed for a new text clip (shown on the preview until it is added). */
    var typing by mutableStateOf("")
    /** A clip is being dragged or trimmed: tools wait. */
    var gesture by mutableStateOf(false)
    /** Clips selected for a single atomic batch edit. */
    var batchSelection by mutableStateOf<Set<ULong>>(emptySet())
    var batchMode by mutableStateOf(false)
    var proxyEnabledState by mutableStateOf(false)
        private set
    var settings by mutableStateOf(host.editorSettings())
        private set
    var ghostPicture by mutableStateOf<ImageBitmap?>(null)
        private set
    var suggestedAudioMarkers by mutableStateOf<List<Long>>(emptyList())
        private set

    val media = MediaCache(engine, scope)
    private var renderer: Renderer? = null
    private var lastGhostFrameTime: Long? = null
    private val player = Player()
    private var playJob: Job? = null
    private var saveJob: Job? = null
    private var lastSaved = -1L

    /** The preview's longest side in pixels (set by the preview from its size). */
    var previewSide = 720
        set(v) {
            field = v.coerceIn(160, 1280)
        }

    private data class FrameRequest(val time: Long, val draft: Boolean, val seq: Long)
    private val frameRequests = MutableStateFlow<FrameRequest?>(null)
    private var requestSeq = 0L
    private val bitmaps = arrayOfNulls<Bitmap>(2)
    private var nextBitmap = 0

    init {
        scope.launch { renderFrames() }
    }

    // ---- reading ----

    val rateNum: Long get() = timeline?.rateNum ?: 30L
    val rateDen: Long get() = timeline?.rateDen ?: 1L
    val duration: Long get() = timeline?.duration ?: 0L
    val frameTicks: Long get() = TimelineMath.tickOfFrame(1, rateNum, rateDen)

    val selectedClip: ClipInfo?
        get() {
            val id = timeline?.selected ?: return null
            return timeline?.lanes?.firstNotNullOfOrNull { l -> l.clips.firstOrNull { it.id == id } }
        }

    val selectedCodecUnsupported: Boolean
        get() = selectedClip?.takeIf { it.kind == ClipKind.VIDEO }?.let {
            !decoderModeSupportsCodec(settings.decoderMode, it.videoCodec)
        } ?: false

    /** The selected caption (picked here, not in the engine: captions aren't clips). */
    var selectedCaption by mutableStateOf<ULong?>(null)

    val selectedCaptionInfo: CaptionInfo?
        get() {
            val id = selectedCaption ?: return null
            return timeline?.captions?.firstOrNull { it.id == id }
        }

    val selectedTransition: TransitionInfo?
        get() {
            val id = timeline?.selectedTransition ?: return null
            return timeline?.transitions?.firstOrNull { it.id == id }
        }

    fun laneOf(clip: ULong): com.rorn.editorpro.core.LaneInfo? = timeline?.lanes?.firstOrNull { l -> l.clips.any { it.id == clip } }

    val selectedLane: com.rorn.editorpro.core.LaneInfo?
        get() = selectedClip?.let { laneOf(it.id) }

    fun isMain(clip: ULong): Boolean = laneOf(clip)?.kind == LaneKind.MAIN

    val mainClips: List<ClipInfo> get() = timeline?.lanes?.firstOrNull { it.kind == LaneKind.MAIN }?.clips.orEmpty()

    // ---- loading and saving ----

    /** Open the project: load or create its engine project, then show it. */
    suspend fun load(fresh: Boolean) {
        val t = engine.command {
            if (fresh || !project.projectFile.isFile) newProject(project.name, project.width.toUInt(), project.height.toUInt(), 30u)
            else openProject(project.projectFile.absolutePath)
        }
        timeline = t
        playhead = t.playhead
        refreshStatus()
        newRenderer()
        if (fresh) save()
        lastSaved = t.revision.toLong()
        requestFrame(playhead, draft = false)
    }

    private suspend fun refreshStatus() {
        status = engine.command { poll() }
    }

    private suspend fun newRenderer() {
        val r = runCatching { engine.command { rendererWithMode(settings.decoderMode) } }
            .getOrElse {
                host.tell(it.userMessage)
                return
            }
        renderer = r
        lastGhostFrameTime = null
        media.renderer = r
    }

    fun updateSettings(updated: EditorSettings) {
        val decoderChanged = settings.decoderMode != updated.decoderMode
        settings = updated
        host.saveEditorSettings(updated)
        lastGhostFrameTime = null
        scope.launch {
            if (decoderChanged) newRenderer()
            requestFrame(playhead, draft = false)
        }
    }

    fun toggleCleanSlate() = updateSettings(settings.copy(cleanSlate = !settings.cleanSlate))

    fun setDecoderMode(mode: DecoderMode) = updateSettings(settings.copy(decoderMode = mode))

    fun setOnionSkin(enabled: Boolean) = updateSettings(settings.copy(onionSkin = enabled))

    fun setSafeZones(enabled: Boolean) = updateSettings(settings.copy(safeZones = enabled))

    fun setSafeZonePreset(preset: SafeZonePreset) = updateSettings(settings.copy(safeZonePreset = preset))

    fun suggestAudioDropMarkers() {
        val clip = selectedClip ?: return
        if (!clip.hasAudio || clip.mediaDuration <= 0L || clip.duration <= 0L) return
        val r = renderer ?: return
        scope.launch {
            try {
                val sourceStart = clip.sourceIn.coerceIn(0L, clip.mediaDuration)
                val sourceSpan = if (clip.speedRampSourceDuration > 0L) {
                    clip.speedRampSourceDuration
                } else {
                    (clip.duration.toDouble() * clip.speed.coerceIn(0.1, 10.0)).toLong().coerceAtLeast(1L)
                }
                val sourceEnd = sourceStart + sourceSpan.coerceAtMost(clip.mediaDuration - sourceStart)
                if (sourceEnd <= sourceStart) {
                    host.tell("This clip has no readable audio range.")
                    return@launch
                }
                val peaks = withContext(engine.thumbnails) {
                    r.peaks(clip.item, sourceStart, sourceEnd, 4_000u)
                }
                val offsets = engine.command {
                    suggestAudioPeakMarkers(peaks.toList(), clip.duration, TimelineMath.tickOfFrame(12, rateNum, rateDen).coerceAtLeast(1L), 0.72f)
                }
                suggestedAudioMarkers = offsets.map { offset -> (clip.start + offset).coerceAtMost(duration) }.distinct().sorted()
                if (suggestedAudioMarkers.isEmpty()) host.tell("No prominent audio peaks were found.")
            } catch (e: Exception) {
                host.tell(e.userMessage)
            }
        }
    }

    fun applySuggestedAudioMarkers() {
        val markers = suggestedAudioMarkers
        if (markers.isEmpty()) return
        edit { addMarkers(markers, "Audio drop") }
        suggestedAudioMarkers = emptyList()
    }

    /** Re-read the timeline after an edit; a new revision gets a new renderer and a save. */
    suspend fun refresh() {
        val t = runCatching { engine.command { timeline() } }.getOrNull() ?: return
        val changed = t.revision != timeline?.revision
        timeline = t
        // an edit that shortens the video past the playhead brings it back to the end
        playhead = if (t.playhead > t.duration) engine.command { setPlayhead(t.duration) } else t.playhead
        refreshStatus()
        if (changed) {
            newRenderer()
            scheduleSave()
        }
        requestFrame(playhead, draft = false)
    }

    private fun scheduleSave() {
        saveJob?.cancel()
        if (!host.autoSaveDrafts()) return
        saveJob = scope.launch {
            delay(400)
            save()
        }
    }

    /** Save the project file and its listing now. */
    suspend fun save() {
        val t = timeline ?: return
        if (t.revision.toLong() == lastSaved) return
        val path = project.projectFile.absolutePath
        runCatching { engine.command { saveProject(path) } }.onFailure { host.tell(it.userMessage) }.onSuccess {
            lastSaved = t.revision.toLong()
            val p = project.copy(duration = t.duration, width = t.width.toInt(), height = t.height.toInt(), opened = System.currentTimeMillis())
            project = p
            withContext(Dispatchers.IO) { projects.write(p) }
            val now = System.currentTimeMillis()
            if (now - lastPoster > 20_000 || !p.poster.isFile) {
                lastPoster = now
                savePoster()
            }
        }
    }

    private var lastPoster = 0L

    /** The first frame, small, for the project's card on Home. */
    private suspend fun savePoster() {
        val r = renderer ?: return
        val bmp = withContext(engine.thumbnails) { runCatching { r.frame(0, 360u, false, null).intoBitmap(null) }.getOrNull() } ?: return
        withContext(Dispatchers.IO) { projects.savePoster(project, bmp) }
    }

    /** Save and make the poster for Home (the first frame). */
    suspend fun close() {
        stop()
        captionJob?.let { job -> runCatching { engine.command { cancelCaptions(job) } } }
        saveJob?.cancel()
        save()
        savePoster()
        media.release()
        // the natural voices' model and export buffers aren't needed on Home
        withContext(Dispatchers.IO) { runCatching { com.rorn.editorpro.core.trimMemory() } }
    }

    // ---- editing ----

    /**
     * Run an edit on the engine's command thread; then show the result. Playback stops first.
     * Errors become a message.
     */
    fun edit(block: MobileSession.() -> Unit) {
        stop()
        scope.launch {
            try {
                engine.command { block() }
            } catch (e: Exception) {
                host.tell(e.userMessage)
            }
            refresh()
        }
    }

    /** An edit that runs in the background without stopping playback or saving (slider drags). */
    fun quickEdit(block: MobileSession.() -> Unit) {
        scope.launch {
            try {
                engine.command { block() }
            } catch (e: Exception) {
                host.tell(e.userMessage)
            }
            refresh()
        }
    }

    fun undo() = edit { undo() }
    fun redo() = edit { redo() }

    fun select(clip: ULong?) {
        submenu = Submenu.None
        if (panel !is Panel.TextInput) panel = null
        selectedCaption = null
        quickEdit { select(clip) }
    }

    fun toggleBatchMode() {
        batchMode = !batchMode
        if (!batchMode) batchSelection = emptySet()
    }

    fun toggleBatchClip(id: ULong) {
        batchSelection = if (id in batchSelection) batchSelection - id else batchSelection + id
    }

    fun clearBatchSelection() {
        batchSelection = emptySet()
    }

    fun batch(action: BatchAction, value: Double = 1.0) {
        val clips = batchSelection.toList()
        if (clips.isEmpty()) return
        edit { batchClips(clips, action, value) }
        batchSelection = emptySet()
    }

    fun selectCaption(id: ULong) {
        submenu = Submenu.None
        if (panel !is Panel.TextInput && panel != Panel.Captions) panel = null
        selectedCaption = id
        if (timeline?.selected != null || timeline?.selectedTransition != null) quickEdit { select(null) }
    }

    fun selectTransition(t: TransitionInfo) {
        submenu = Submenu.None
        quickEdit { selectTransition(t.id) }
    }

    // ---- playhead and playback ----

    /** Move the playhead (the timeline scrolls under it); [draft] while the finger moves. */
    fun seek(t: Long, draft: Boolean = true) {
        if (playing) stop()
        val c = t.coerceIn(0L, duration.coerceAtLeast(0L))
        playhead = c
        requestFrame(c, draft)
        scope.launch { engine.command { setPlayhead(c) } }
    }

    /** The finger left the timeline: draw the frame at full quality. */
    fun settle() {
        requestFrame(playhead, draft = false)
    }

    fun step(frames: Int) {
        val f = TimelineMath.frames(playhead, rateNum, rateDen) + frames
        seek(TimelineMath.tickOfFrame(f.coerceAtLeast(0), rateNum, rateDen), draft = false)
    }

    fun togglePlay() = if (playing) stop() else play()

    fun play() {
        val end = duration
        if (end <= 0) return
        if (playhead >= end - frameTicks) playhead = 0
        playRange(playhead, end, back = null)
    }

    /** Play from [from] to [to], then stop there, or go back to [back] if given. */
    private fun playRange(from: Long, to: Long, back: Long?) {
        val r = renderer ?: return
        stop()
        val end = to.coerceIn(0L, duration)
        val start = from.coerceIn(0L, end)
        if (end - start < frameTicks) return
        playhead = start
        playing = true
        player.start(r, start, end)
        // the UI thread's dispatcher brings the display's frame clock (the view model's scope has none)
        playJob = scope.launch(androidx.compose.ui.platform.AndroidUiDispatcher.Main) {
            while (isActive && playing) {
                withFrameNanos { }
                val t = player.position().coerceAtMost(end)
                playhead = t
                requestFrame(t, draft = true)
                if (t >= end) break
            }
            if (playing) {
                playing = false
                player.stop()
                if (back != null) playhead = back.coerceIn(0L, duration)
                engine.command { setPlayhead(playhead) }
                requestFrame(playhead, draft = false)
            }
        }
    }

    /** Play the transition between [from] and [to], start to end; the playhead stays at its end. */
    private fun previewTransition(track: ULong, from: ULong?, to: ULong?) {
        val tr = timeline?.transitions?.firstOrNull { it.track == track && it.from == from && it.to == to } ?: return
        playRange(tr.start, tr.start + tr.duration, back = null)
    }

    fun stop() {
        if (!playing) return
        playing = false
        playJob?.cancel()
        playJob = null
        player.stop()
        val t = playhead
        scope.launch {
            engine.command { setPlayhead(t) }
            requestFrame(t, draft = false)
        }
    }

    private fun requestFrame(t: Long, draft: Boolean) {
        frameRequests.value = FrameRequest(t, draft, ++requestSeq)
    }

    private suspend fun renderFrames() {
        frameRequests.filterNotNull().collect { req ->
            val r = renderer ?: return@collect
            val side = if (req.draft && playing) (previewSide * 3 / 4).coerceAtLeast(160) else previewSide
            val frame = withContext(engine.preview) {
                runCatching {
                    if (settings.cleanSlate) r.frameCleanSlate(req.time, side.toUInt(), req.draft, null) else r.frame(req.time, side.toUInt(), req.draft, null)
                }.getOrNull()
            } ?: return@collect
            val bmp = frame.intoBitmap(bitmaps[nextBitmap]) ?: return@collect
            bitmaps[nextBitmap] = bmp
            nextBitmap = 1 - nextBitmap
            picture = bmp.asImageBitmap()
            renderGhostFrame(r, req.time)
            // a draft that is still the newest wish is redrawn properly once things settle
            if (req.draft && !playing && frameRequests.value?.seq == req.seq) {
                delay(120)
                if (frameRequests.value?.seq == req.seq && !playing) requestFrame(req.time, draft = false)
            }
        }
    }

    private suspend fun renderGhostFrame(r: Renderer, time: Long) {
        if (!settings.onionSkin || settings.cleanSlate) {
            ghostPicture = null
            lastGhostFrameTime = null
            return
        }
        val cuts = mainClips.flatMap { listOf(it.start, it.start + it.duration) }
        val cut = cuts.minByOrNull { cutTime -> kotlin.math.abs(cutTime - time) }
        val tolerance = (frameTicks * 2L).coerceAtLeast(1L)
        if (cut == null || kotlin.math.abs(cut - time) > tolerance) {
            ghostPicture = null
            lastGhostFrameTime = null
            return
        }
        val pair = runCatching { ghostFramePair(cut, frameTicks, duration) }.getOrNull() ?: return
        val sample = if (time < cut) pair.afterTime else pair.beforeTime
        if (sample == null || sample == lastGhostFrameTime) return
        val side = previewSide.coerceIn(160, 1280).toUInt()
        val frame = withContext(engine.preview) {
            runCatching {
                r.frame(sample, side, true, null)
            }.getOrNull()
        } ?: return
        lastGhostFrameTime = sample
        ghostPicture = frame.intoBitmap(null)?.asImageBitmap()
    }

    // ---- adding media ----

    /** Add pictures and videos from the phone's gallery, files, or sounds from files. */
    fun addMedia(kind: PickKind) {
        submenu = Submenu.None
        host.pick(kind) { uris -> if (uris.isNotEmpty()) importAndAdd(uris, audio = kind == PickKind.FilesAudio) }
    }

    fun openAudioPicker() {
        submenu = Submenu.None
        panel = Panel.AudioPicker
    }

    fun hostPickForAudio() {
        host.pick(PickKind.FilesAudio) { uris ->
            if (uris.isNotEmpty()) importAndAdd(uris, audio = true)
        }
    }

    /** Add picked pictures and videos on an overlay track. */
    fun addOverlayMedia() {
        host.pick(PickKind.PhotosAndVideos) { uris ->
            if (uris.isNotEmpty()) importAndAdd(uris, audio = false, overlay = true)
        }
    }

    /** Add picked media; [first] is a new project's starting media, which can't be undone away. */
    fun importAndAdd(uris: List<Uri>, audio: Boolean, first: Boolean = false, overlay: Boolean = false) {
        stop()
        scope.launch {
            busy = "Adding media…"
            try {
                val paths = withContext(Dispatchers.IO) { uris.mapNotNull { u -> runCatching { projects.importUri(project, u).absolutePath }.getOrNull() } }
                if (paths.isEmpty()) {
                    host.tell("That file can't be added.")
                } else {
                    engine.command {
                        when {
                            audio -> addAudio(paths)
                            overlay -> addOverlayMedia(paths)
                            else -> addMedia(paths)
                        }
                        if (first) forgetHistory()
                    }
                    if (paths.size < uris.size) host.tell("Some files couldn't be added.")
                }
            } catch (e: Exception) {
                host.tell(e.userMessage)
            } finally {
                busy = null
            }
            refresh()
        }
    }

    fun replaceSelected() {
        val c = selectedClip ?: return
        host.pick(PickKind.ReplaceVisual) { uris ->
            val u = uris.firstOrNull() ?: return@pick
            scope.launch {
                busy = "Replacing…"
                try {
                    val path = withContext(Dispatchers.IO) { projects.importUri(project, u).absolutePath }
                    engine.command { replace(c.id, path) }
                } catch (e: Exception) {
                    host.tell(e.userMessage)
                } finally {
                    busy = null
                }
                refresh()
            }
        }
    }

    /** Extract the sound of a video the user picks, onto an audio lane at the playhead. */
    fun extractAudioFromFile() {
        submenu = Submenu.None
        host.pick(PickKind.ExtractAudioVideo) { uris -> if (uris.isNotEmpty()) importAndAdd(uris, audio = true) }
    }

    // ---- clip tools ----

    private inline fun withSelected(block: (ClipInfo) -> Unit) {
        selectedClip?.let(block)
    }

    fun split() = withSelected { c -> edit { split(c.id) } }
    fun delete() = withSelected { c -> panel = null; submenu = Submenu.None; edit { deleteClip(c.id) } }
    fun duplicate() = withSelected { c -> edit { duplicate(c.id) } }
    fun freeze() = withSelected { c -> submenu = Submenu.None; edit { freeze(c.id) } }
    fun extractAudio() = withSelected { c -> submenu = Submenu.None; edit { extractAudio(c.id) } }
    fun toggleMirror() = withSelected { c -> edit { setFlip(c.id, true, !c.mirrored) } }
    fun toggleFlip() = withSelected { c -> edit { setFlip(c.id, false, !c.flipped) } }
    fun addBlank() = edit { addBlank() }

    fun setSpeed(speed: Double, done: Boolean) = withSelected { c ->
        if (done) edit { setSpeed(c.id, speed) }
    }
    fun toggleReverse() = withSelected { c ->
        if (c.kind == ClipKind.VIDEO) edit { setReverse(c.id, !c.isReversed) }
    }
    fun setSpeedRamp(points: List<com.rorn.editorpro.core.SpeedRampKnot>) = withSelected { c ->
        edit { setSpeedRamp(c.id, points) }
    }

    fun setVolume(v: Double) = withSelected { c -> quickEdit { setVolume(c.id, v, true) } }
    fun setMuted(m: Boolean) = withSelected { c -> edit { setMuted(c.id, m) } }
    fun setTrackMuted(track: ULong, muted: Boolean) = edit { setTrackMuted(track, muted) }
    fun setTrackLocked(track: ULong, locked: Boolean) = edit { setTrackLocked(track, locked) }
    fun setTrackVisible(track: ULong, visible: Boolean) = edit { setTrackVisible(track, visible) }
    fun setTrackOpacity(track: ULong, opacity: Double) = quickEdit { setTrackOpacity(track, opacity) }
    fun setTrackBlend(track: ULong, mode: String) = edit { setTrackBlend(track, mode) }
    fun setTrackOrder(track: ULong, zIndex: Int) = edit { setTrackOrder(track, zIndex) }
    fun addKeyframe(property: com.rorn.editorpro.core.KeyframeProperty, value: Double) {
        val c = selectedClip ?: return
        edit { addKeyframe(c.id, property, playhead, value, com.rorn.editorpro.core.KeyframeCurve.CUBIC_BEZIER) }
    }
    fun deleteKeyframe(property: com.rorn.editorpro.core.KeyframeProperty) {
        val c = selectedClip ?: return
        edit { deleteKeyframe(c.id, property, playhead) }
    }
    fun setKeyframeCurve(property: com.rorn.editorpro.core.KeyframeProperty, curve: com.rorn.editorpro.core.KeyframeCurve) {
        val c = selectedClip ?: return
        edit { setKeyframeCurve(c.id, property, playhead, curve) }
    }
    suspend fun evaluateKeyframe(property: com.rorn.editorpro.core.KeyframeProperty): Double =
        selectedClip?.let { c -> runCatching { engine.command { evaluateKeyframe(c.id, property, playhead) } }.getOrDefault(0.0) } ?: 0.0
    fun applyChromaKey() = selectedClip?.let { c -> edit { applyChromaKey(c.id) } }
    fun setChromaColor(red: Double, green: Double, blue: Double) =
        selectedClip?.let { c -> quickEdit { setChromaKeyColor(c.id, red, green, blue) } }
    fun setChromaParam(param: String, value: Double) =
        selectedClip?.let { c -> quickEdit { setChromaKeyParam(c.id, param, value) } }
    fun addMask(shape: com.rorn.editorpro.core.MaskShape, invert: Boolean = false, feather: Double = 0.0) =
        selectedClip?.let { c -> edit { addMask(c.id, shape, invert, feather) } }
    fun setMask(mask: ULong, invert: Boolean, feather: Double, expansion: Double) =
        selectedClip?.let { c -> edit { setMask(c.id, mask, invert, feather, expansion) } }
    fun applyLumetri() = selectedClip?.let { c -> edit { applyLumetri(c.id) } }
    fun setLumetriParam(param: String, value: Double) =
        selectedClip?.let { c -> quickEdit { setLumetriParam(c.id, param, value) } }
    fun setLumetriWheel(wheel: String, red: Double, green: Double, blue: Double) =
        selectedClip?.let { c -> quickEdit { setLumetriWheel(c.id, wheel, red, green, blue) } }
    fun pickLut(onImported: (String) -> Unit) {
        host.pick(PickKind.LutFile) { uris ->
            val uri = uris.firstOrNull() ?: return@pick
            scope.launch {
                busy = "Importing LUT…"
                try {
                    val file = withContext(Dispatchers.IO) { projects.importUri(project, uri) }
                    val reference = engine.command { importLut(file.absolutePath) }
                    onImported(reference)
                } catch (e: Exception) {
                    host.tell(e.userMessage)
                } finally {
                    busy = null
                }
            }
        }
    }
    fun setLumetriLook(lut: String) =
        selectedClip?.let { c -> edit { setLumetriLook(c.id, lut) } }
    suspend fun scopeJson(): String =
        runCatching { engine.command { readScopes() } }.getOrDefault("{}")
    fun setProxiesEnabled(enabled: Boolean) {
        scope.launch {
            runCatching { engine.command { setProxiesEnabled(enabled) } }
                .onSuccess { proxyEnabledState = it }
                .onFailure { host.tell(it.userMessage) }
        }
    }
    fun createProxies(preset: String) {
        val items = timeline?.lanes.orEmpty().flatMap { lane -> lane.clips.map { it.item } }.distinct()
        if (items.isEmpty()) return
        scope.launch {
            runCatching { engine.command { createProxies(items, preset) } }
                .onFailure { host.tell(it.userMessage) }
        }
    }
    fun detachSelectedProxies() {
        val items = selectedClip?.let { c -> listOf(c.item) } ?: emptyList()
        if (items.isEmpty()) return
        edit { detachProxies(items) }
    }
    suspend fun proxyStatus(): String =
        runCatching { engine.command { proxyStatus() } }.getOrDefault("[]")
    fun cleanupProxyCache() {
        scope.launch {
            val count = runCatching {
                engine.command { cleanupProxyCache(java.io.File(project.mediaDir, "Proxies").absolutePath) }
            }.getOrDefault(0u)
            if (count > 0uL) host.tell("$count temporary proxy file${if (count == 1uL) "" else "s"} cleaned.")
        }
    }
    fun generateAudioDucking() {
        selectedClip?.let { c -> edit { generateAudioDucking(c.id) } }
    }
    fun setSelectedAudioType(kind: String) {
        selectedClip?.let { c -> edit { setAudioType(c.id, kind) } }
    }
    suspend fun snapGrid(): List<Long> =
        runCatching { engine.command { snapGrid(rateNum, rateDen).map { it } } }.getOrDefault(emptyList())
    fun setFades(fadeIn: Long, fadeOut: Long) = withSelected { c -> edit { setFades(c.id, fadeIn, fadeOut) } }
    fun setOpacity(v: Double, all: Boolean = false) = withSelected { c -> quickEdit { setOpacity(c.id, v, !all, all) } }
    fun setFilter(id: String, amount: Double, merge: Boolean, all: Boolean = false) = withSelected { c -> quickEdit { setFilter(c.id, id, amount, merge, all) } }
    fun setEffect(id: String, amount: Double, merge: Boolean, all: Boolean = false) = withSelected { c -> quickEdit { setEffect(c.id, id, amount, merge, all) } }

    /** Put a transition on a cut (none for a blank [preset]) and play it. */
    fun setTransition(track: ULong, from: ULong?, to: ULong?, preset: String, seconds: Double, all: Boolean = false) {
        stop()
        scope.launch {
            try {
                engine.command { setTrackTransition(track, from, to, preset, seconds, all) }
            } catch (e: Exception) {
                host.tell(e.userMessage)
            }
            refresh()
            if (preset.isNotEmpty()) previewTransition(track, from, to)
        }
    }

    fun setTransitionDuration(id: ULong, seconds: Double) {
        stop()
        scope.launch {
            try {
                engine.command { setTransitionDuration(id, seconds) }
            } catch (e: Exception) {
                host.tell(e.userMessage)
            }
            refresh()
            val tr = timeline?.transitions?.firstOrNull { it.id == id } ?: return@launch
            previewTransition(tr.track, tr.from, tr.to)
        }
    }

    suspend fun maxTransition(track: ULong, from: ULong?, to: ULong?): Double =
        runCatching { engine.command { maxTrackTransition(track, from, to) } }.getOrDefault(5.0)

    fun trim(clip: ULong, head: Boolean, delta: Long) = edit { trim(clip, head, delta) }
    fun reorder(clip: ULong, index: Int) = edit { reorder(clip, index.toUInt()) }
    fun move(clip: ULong, lane: Int, start: Long) = edit { moveClip(clip, lane, start) }

    fun setAspect(num: Int, den: Int) = edit { setAspect(num.toUInt(), den.toUInt()) }

    fun setFraming(mode: String) {
        val c = selectedClip ?: return
        scope.launch {
            val current = placementOf(c.id) ?: return@launch
            val scale = when (mode) {
                "Fill" -> current.scale * 1.25
                "Crop" -> current.scale * 1.15
                else -> 1.0
            }
            setPlacement(c.id, com.rorn.editorpro.core.Placement(current.x, current.y, current.width, current.height, scale, current.rotation), false)
        }
    }

    // ---- text ----

    fun addText(text: String) = edit { addText(text) }
    fun setText(clip: ULong, text: String) = edit { setText(clip, text) }

    var watermarkTextId by mutableStateOf<ULong?>(null)
        private set
    var watermarkImageId by mutableStateOf<ULong?>(null)
        private set

    fun addTextWatermark(text: String, style: TextStyle, placement: com.rorn.editorpro.core.Placement? = null) {
        scope.launch {
            try {
                val id = engine.command { addText(text) } ?: return@launch
                engine.command { setTextStyle(id, style, false, false) }
                watermarkTextId = id
                if (placement != null) engine.command { setPlacement(id, placement.x, placement.y, placement.scale, placement.rotation, false) }
                refresh()
            } catch (e: Exception) {
                host.tell(e.userMessage)
            }
        }
    }

    fun pickWatermarkImage(onPicked: (Uri) -> Unit) {
        host.pick(PickKind.ReplaceVisual) { uris ->
            uris.firstOrNull()?.let(onPicked)
        }
    }

    fun addImageWatermark(uri: Uri, scale: Double, opacity: Double, x: Double, y: Double) {
        scope.launch {
            busy = "Adding watermark…"
            try {
                val path = withContext(Dispatchers.IO) { projects.importUri(project, uri).absolutePath }
                val ids = engine.command { addOverlayMedia(listOf(path)) }
                val id = ids.firstOrNull()
                if (id != null) {
                    engine.command {
                        setOpacity(id, opacity, false, false)
                        val p = placement(id)
                        setPlacement(id, x, y, p.scale * scale, p.rotation, false)
                    }
                    watermarkImageId = id
                }
            } catch (e: Exception) {
                host.tell(e.userMessage)
            } finally {
                busy = null
                refresh()
            }
        }
    }

    fun clearWatermarks() {
        val ids = listOfNotNull(watermarkTextId, watermarkImageId)
        if (ids.isEmpty()) return
        edit {
            ids.forEach { deleteClip(it) }
        }
        watermarkTextId = null
        watermarkImageId = null
    }

    suspend fun textStyle(clip: ULong): TextStyle? = runCatching { engine.command { textStyle(clip) } }.getOrNull()

    fun setTextStyle(clip: ULong, style: TextStyle, merge: Boolean, all: Boolean = false) = quickEdit { setTextStyle(clip, style, merge, all) }

    // ---- speech ----

    /** Speech of [st] to hear before adding it (null when it can't be made; the user is told). */
    suspend fun previewSpeech(st: SpeechSettings): SpeechAudio? =
        runCatching { engine.command { previewSpeech(st) } }.onFailure { host.tell(it.userMessage) }.getOrNull()

    suspend fun speechSettings(clip: ULong): SpeechSettings? = runCatching { engine.command { speechSettings(clip) } }.getOrNull()

    /** Add speech at the playhead, or say speech clip [clip] again. */
    fun saySpeech(clip: ULong?, st: SpeechSettings) {
        stop()
        scope.launch {
            busy = "Making speech…"
            try {
                val dir = project.mediaDir.apply { mkdirs() }.absolutePath
                engine.command { if (clip == null) addSpeech(st, dir) else editSpeech(clip, st, dir) }
            } catch (e: Exception) {
                host.tell(e.userMessage)
            } finally {
                busy = null
            }
            refresh()
        }
    }

    // ---- captions ----

    /** Captions being made: how far along (null when nothing is running). */
    var captionProgress by mutableStateOf<CaptionStatus?>(null)
        private set
    private var captionJob: ULong? = null

    /** Make captions from what is said, with speech model [model] in [language] ("auto" detects it). */
    fun makeCaptions(model: String, language: String) {
        if (captionProgress != null) return
        stop()
        captionProgress = CaptionStatus(0.0, "Getting ready…", false, null, 0u)
        scope.launch {
            try {
                val job = engine.command { startCaptions(model, language) }
                captionJob = job
                while (true) {
                    val st = engine.command { captionStatus(job) }
                    captionProgress = st
                    if (st.finished) {
                        when {
                            st.error == "cancelled" -> {}
                            st.error != null -> host.tell(st.error ?: "")
                            st.captions == 0u -> host.tell("No speech was heard, so there are no captions.")
                        }
                        break
                    }
                    delay(300)
                }
            } catch (e: Exception) {
                host.tell(e.userMessage)
            } finally {
                captionJob = null
                captionProgress = null
            }
            refresh()
        }
    }

    fun cancelCaptions() {
        val job = captionJob ?: return
        scope.launch { runCatching { engine.command { cancelCaptions(job) } } }
    }

    suspend fun captionLook(): CaptionLook? = runCatching { engine.command { captionLook() } }.getOrNull()

    fun setCaptionLook(look: CaptionLook, merge: Boolean) = quickEdit { setCaptionLook(look, merge) }

    fun setCaptionText(id: ULong, text: String) = edit { setCaptionText(id, text) }

    fun deleteCaption(id: ULong) {
        selectedCaption = null
        edit { deleteCaption(id) }
    }

    fun deleteCaptions() {
        selectedCaption = null
        edit { deleteCaptions() }
    }

    // ---- placement on the frame ----

    suspend fun placementOf(clip: ULong): com.rorn.editorpro.core.Placement? =
        runCatching { engine.command { placement(clip) } }.getOrNull()

    /** Move/scale/turn a clip while a finger does it: one undo step per gesture. */
    fun setPlacement(clip: ULong, p: com.rorn.editorpro.core.Placement, merge: Boolean) {
        placementJob = scope.launch {
            runCatching { engine.command { setPlacement(clip, p.x, p.y, p.scale, p.rotation, merge) } }
            refreshSoon()
        }
    }

    private var placementJob: Job? = null
    private var refreshJob: Job? = null

    /** Re-read the timeline once things calm down (a gesture sends many edits). */
    private fun refreshSoon() {
        refreshJob?.cancel()
        refreshJob = scope.launch {
            delay(60)
            refresh()
        }
    }

    // ---- voice-over ----

    private var voiceStart = 0L

    fun requestMicrophone(onGranted: () -> Unit) = host.requestMicrophone(onGranted)

    fun tellUser(message: String) = host.tell(message)

    /** A recorder for a new take at the playhead, writing "Voiceover N.wav" into the project. */
    fun newVoiceRecorder(): VoiceRecorder? {
        stop()
        voiceStart = playhead
        val dir = project.mediaDir.apply { mkdirs() }
        var n = 1
        while (java.io.File(dir, "Voiceover $n.wav").exists()) n++
        return VoiceRecorder(java.io.File(dir, "Voiceover $n.wav"))
    }

    /** Put a finished take on an audio lane where it started. */
    fun finishVoiceover(r: VoiceRecorder, onAdded: (ULong) -> Unit) {
        val path = r.file.absolutePath
        val at = voiceStart
        scope.launch {
            try {
                if (r.frames < r.rate / 10) {
                    java.io.File(path).delete()
                } else {
                    val ids = engine.command {
                        setPlayhead(at)
                        addAudio(listOf(path))
                    }
                    ids.firstOrNull()?.let(onAdded)
                }
            } catch (e: Exception) {
                host.tell(e.userMessage)
            }
            refresh()
        }
    }

    fun discardTakes(ids: List<ULong>) = edit { ids.forEach { runCatching { deleteClip(it) } } }

    fun closeEditor() = host.close()

    // ---- export ----

    fun export() {
        stop()
        val d = duration
        if (d < frameTicks * 5) {
            host.tell("Add at least a few frames to the timeline to export.")
            return
        }
        host.export()
    }

    fun clipKindHasPicture(c: ClipInfo) = c.kind != ClipKind.AUDIO && c.kind != ClipKind.TEXT
}
