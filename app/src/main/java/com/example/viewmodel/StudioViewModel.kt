package com.example.viewmodel

import android.content.Context
import android.webkit.WebView
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.EngineMode
import com.example.data.MAX_CODE_CHARS
import com.example.data.MAX_DURATION_MS
import com.example.data.RenderJob
import com.example.data.StudioProject
import com.example.data.StudioRepository
import com.example.data.UiState
import com.example.util.WebCanvasVideoExporter
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class StudioTab(val label: String) {
    STUDIO("Studio"),
    LIBRARY("Library"),
    RENDER("Render")
}

class StudioViewModel(
    private val repository: StudioRepository,
    val userId: String
) : ViewModel() {

    private fun Throwable.unwrapFirestoreOrRethrow(): Throwable {
        val firestoreError = generateSequence(this) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (firestoreError == null && this is CancellationException) throw this
        return firestoreError ?: this
    }

    val projectsState: StateFlow<UiState<List<StudioProject>>> = repository.observeProjects()
        .map<List<StudioProject>, UiState<List<StudioProject>>> { UiState.Success(it) }
        .catch { error ->
            val root = error.unwrapFirestoreOrRethrow()
            emit(UiState.Error(root.message ?: "Failed to load saved compositions"))
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UiState.Loading)

    val renderJobsState: StateFlow<UiState<List<RenderJob>>> = repository.observeRenderJobs()
        .map<List<RenderJob>, UiState<List<RenderJob>>> { UiState.Success(it) }
        .catch { error ->
            val root = error.unwrapFirestoreOrRethrow()
            emit(UiState.Error(root.message ?: "Failed to load cloud render queue"))
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UiState.Loading)

    private val _activeTab = MutableStateFlow(StudioTab.STUDIO)
    val activeTab: StateFlow<StudioTab> = _activeTab.asStateFlow()

    private val _draftProject = MutableStateFlow(createBlankDraft())
    val draftProject: StateFlow<StudioProject> = _draftProject.asStateFlow()

    private val _selectedCodec = MutableStateFlow("H.264")
    val selectedCodec: StateFlow<String> = _selectedCodec.asStateFlow()

    private val _runRevision = MutableStateFlow(1)
    val runRevision: StateFlow<Int> = _runRevision.asStateFlow()

    private val _hasUnsavedChanges = MutableStateFlow(false)
    val hasUnsavedChanges: StateFlow<Boolean> = _hasUnsavedChanges.asStateFlow()

    private val _isSaving = MutableStateFlow(false)
    val isSaving: StateFlow<Boolean> = _isSaving.asStateFlow()

    private val _isExportingVideo = MutableStateFlow(false)
    val isExportingVideo: StateFlow<Boolean> = _isExportingVideo.asStateFlow()

    private val _videoExportProgress = MutableStateFlow(0f)
    val videoExportProgress: StateFlow<Float> = _videoExportProgress.asStateFlow()

    private val _videoExportStatus = MutableStateFlow("")
    val videoExportStatus: StateFlow<String> = _videoExportStatus.asStateFlow()

    private val _isExportingPng = MutableStateFlow(false)
    val isExportingPng: StateFlow<Boolean> = _isExportingPng.asStateFlow()

    private val _playheadMs = MutableStateFlow(0L)
    val playheadMs: StateFlow<Long> = _playheadMs.asStateFlow()

    private val _isPlaying = MutableStateFlow(false)
    val isPlaying: StateFlow<Boolean> = _isPlaying.asStateFlow()

    private val _loopEnabled = MutableStateFlow(true)
    val loopEnabled: StateFlow<Boolean> = _loopEnabled.asStateFlow()

    private val _toastMessage = MutableStateFlow<String?>(null)
    val toastMessage: StateFlow<String?> = _toastMessage.asStateFlow()

    private var playbackJob: Job? = null
    private val workerJobs = mutableMapOf<String, Job>()

    private fun createBlankDraft(
        title: String = "Untitled Video",
        description: String = "",
        engine: EngineMode = EngineMode.THREEJS,
        aspectRatio: String = "9:16",
        durationMs: Long = 10_000L,
        fps: Long = 60L
    ): StudioProject = StudioProject(
        id = "",
        userId = userId,
        title = title,
        description = description,
        stageId = "code_canvas",
        durationMs = durationMs.coerceIn(2_000L, MAX_DURATION_MS),
        fps = fps,
        resolution = "1080p",
        aspectRatio = aspectRatio,
        lightingPreset = "VOLUMETRIC_SUN",
        cameraPreset = "STATIC",
        engine = engine.id,
        code = "",
        ffmpegCrf = 18L
    )

    fun selectTab(tab: StudioTab) {
        if (tab != StudioTab.STUDIO && _isPlaying.value) {
            stopPlayback()
        }
        _activeTab.value = tab
    }

    fun clearToast() {
        _toastMessage.value = null
    }

    fun showToast(message: String) {
        _toastMessage.value = message
    }

    fun selectEngine(engine: EngineMode) {
        _draftProject.update { it.copy(engine = engine.id) }
        _hasUnsavedChanges.value = true
    }

    fun startNewBlankVideo(switchToStudio: Boolean = true) {
        _draftProject.value = createBlankDraft()
        _playheadMs.value = 0L
        stopPlayback()
        _hasUnsavedChanges.value = false
        _runRevision.update { it + 1 }
        if (switchToStudio) _activeTab.value = StudioTab.STUDIO
    }

    fun clearCode() {
        _draftProject.update { it.copy(code = "") }
        _playheadMs.value = 0L
        stopPlayback()
        _hasUnsavedChanges.value = true
        _runRevision.update { it + 1 }
        _toastMessage.value = "Editor kode dikosongkan"
    }

    fun updateTitle(title: String) {
        _draftProject.update { it.copy(title = title.take(80)) }
        _hasUnsavedChanges.value = true
    }

    fun updateCode(code: String) {
        _draftProject.update { it.copy(code = code.take(MAX_CODE_CHARS)) }
        _hasUnsavedChanges.value = true
    }

    fun updateConfig(
        fps: Long? = null,
        resolution: String? = null,
        aspectRatio: String? = null,
        durationMs: Long? = null,
        ffmpegCrf: Long? = null,
        codec: String? = null
    ) {
        if (codec != null) _selectedCodec.value = codec
        _draftProject.update { cur ->
            val safeDur = (durationMs ?: cur.durationMs).coerceIn(2_000L, MAX_DURATION_MS)
            if (_playheadMs.value > safeDur) _playheadMs.value = 0L
            cur.copy(
                fps = fps ?: cur.fps,
                resolution = resolution ?: cur.resolution,
                aspectRatio = aspectRatio ?: cur.aspectRatio,
                durationMs = safeDur,
                ffmpegCrf = (ffmpegCrf ?: cur.ffmpegCrf).coerceIn(10L, 38L)
            )
        }
        _hasUnsavedChanges.value = true
    }

    fun runCode() {
        if (_draftProject.value.code.isBlank()) {
            _toastMessage.value = "Tulis kode animasi terlebih dahulu"
            return
        }
        _playheadMs.value = 0L
        _runRevision.update { it + 1 }
        startPlaybackClock()
        _toastMessage.value = "Menjalankan live preview"
    }

    fun openProject(project: StudioProject) {
        _draftProject.value = project
        _playheadMs.value = 0L
        _hasUnsavedChanges.value = false
        _runRevision.update { it + 1 }
        _activeTab.value = StudioTab.STUDIO
        if (project.code.isNotBlank()) {
            startPlaybackClock()
        } else {
            stopPlayback()
        }
    }

    fun createBlankProject(
        title: String,
        description: String,
        engine: EngineMode,
        aspectRatio: String,
        durationMs: Long
    ) {
        viewModelScope.launch {
            _isSaving.value = true
            val result = repository.createCodeProject(
                title = title.ifBlank { "Untitled Video" },
                description = description,
                engine = engine,
                code = "",
                durationMs = durationMs,
                fps = 60L,
                resolution = "1080p",
                aspectRatio = aspectRatio,
                ffmpegCrf = 18L
            )
            _isSaving.value = false
            result.onSuccess { created ->
                openProject(created)
                _toastMessage.value = "Dibuat \"${created.title}\" — siap tulis kode"
            }.onFailure { e ->
                _toastMessage.value = e.localizedMessage ?: "Gagal membuat video baru"
            }
        }
    }

    fun saveDraftProject(onSaved: ((StudioProject) -> Unit)? = null) {
        val snapshot = _draftProject.value
        viewModelScope.launch {
            _isSaving.value = true
            val res = repository.saveProject(snapshot)
            _isSaving.value = false
            res.onSuccess { saved ->
                _draftProject.value = saved
                _hasUnsavedChanges.value = false
                _toastMessage.value = "Tersimpan ke cloud"
                onSaved?.invoke(saved)
            }.onFailure { e ->
                _toastMessage.value = e.localizedMessage ?: "Gagal menyimpan kode"
            }
        }
    }

    fun deleteProject(projectId: String) {
        viewModelScope.launch {
            repository.deleteProject(projectId)
                .onSuccess {
                    if (_draftProject.value.id == projectId) {
                        _draftProject.update { it.copy(id = "") }
                        _hasUnsavedChanges.value = true
                    }
                    _toastMessage.value = "Komposisi dihapus"
                }
                .onFailure { e ->
                    _toastMessage.value = e.localizedMessage ?: "Gagal menghapus"
                }
        }
    }

    fun renderOnline(codecOverride: String? = null) {
        if (_draftProject.value.code.isBlank()) {
            _toastMessage.value = "Tulis kode animasi sebelum Render Online"
            return
        }
        val codec = codecOverride ?: _selectedCodec.value
        val snapshot = _draftProject.value
        viewModelScope.launch {
            _isSaving.value = true
            val saveRes = repository.saveProject(snapshot)
            _isSaving.value = false
            val saved = saveRes.getOrElse { e ->
                _toastMessage.value = e.localizedMessage ?: "Gagal sinkron kode ke cloud"
                return@launch
            }
            _draftProject.value = saved
            _hasUnsavedChanges.value = false

            val queueRes = repository.enqueueRenderJob(saved, saved.resolution, saved.fps, codec)
            queueRes.onSuccess { jobId ->
                _toastMessage.value = "Antre render online (${saved.resolution} ${saved.fps}FPS $codec)"
                _activeTab.value = StudioTab.RENDER
                startPreviewCloudWorker(jobId, saved.durationMs, saved.resolution, saved.fps)
            }.onFailure { e ->
                _toastMessage.value = e.localizedMessage ?: "Gagal mengirim ke antrean render"
            }
        }
    }

    fun queueCloudRender(
        project: StudioProject,
        resolution: String,
        fps: Long,
        codec: String
    ) {
        if (project.code.isBlank()) {
            _toastMessage.value = "Kode video masih kosong"
            return
        }
        viewModelScope.launch {
            val saved = if (project.id.isBlank()) {
                repository.saveProject(project).getOrElse { e ->
                    _toastMessage.value = e.localizedMessage ?: "Gagal menyimpan"
                    return@launch
                }
            } else {
                project
            }
            repository.enqueueRenderJob(saved, resolution, fps, codec)
                .onSuccess { jobId ->
                    _toastMessage.value = "Queued ${saved.title} ($resolution ${fps}fps $codec)"
                    _activeTab.value = StudioTab.RENDER
                    startPreviewCloudWorker(jobId, saved.durationMs, resolution, fps)
                }
                .onFailure { e ->
                    _toastMessage.value = e.localizedMessage ?: "Failed to queue render job"
                }
        }
    }

    private fun startPreviewCloudWorker(
        jobId: String,
        durationMs: Long,
        resolution: String,
        fps: Long
    ) {
        workerJobs[jobId]?.cancel()
        val estMb = ((durationMs / 1000.0) * when (resolution) {
            "4K" -> 5.8
            "1080p" -> 2.1
            else -> 0.9
        } * (fps / 30.0)).toLong().coerceAtLeast(8L)

        workerJobs[jobId] = viewModelScope.launch {
            delay(1000L)
            val steps = listOf(18L, 38L, 58L, 76L, 90L, 100L)
            for (pct in steps) {
                val status = if (pct >= 100L) "COMPLETED" else "RENDERING"
                val sizeMb = if (pct >= 100L) estMb else (estMb * pct / 100L)
                val res = repository.updateRenderJobStatus(jobId, status, pct, sizeMb)
                if (res.isFailure) break
                if (pct < 100L) delay(1500L)
            }
            workerJobs.remove(jobId)
        }
    }

    fun cancelRenderJob(jobId: String) {
        workerJobs[jobId]?.cancel()
        workerJobs.remove(jobId)
        viewModelScope.launch {
            repository.updateRenderJobStatus(jobId, "CANCELLED", 0L, 0L)
                .onSuccess { _toastMessage.value = "Render job cancelled" }
                .onFailure { e -> _toastMessage.value = e.localizedMessage ?: "Could not cancel job" }
        }
    }

    fun deleteRenderJob(jobId: String) {
        workerJobs[jobId]?.cancel()
        workerJobs.remove(jobId)
        viewModelScope.launch {
            repository.deleteRenderJob(jobId)
                .onFailure { e -> _toastMessage.value = e.localizedMessage ?: "Could not delete job" }
        }
    }

    fun seekTo(ms: Long) {
        _playheadMs.value = ms.coerceIn(0L, _draftProject.value.durationMs)
    }

    fun toggleLoop() {
        _loopEnabled.update { !it }
    }

    fun togglePlayback() {
        if (_isPlaying.value) {
            stopPlayback()
        } else if (_draftProject.value.code.isBlank()) {
            _toastMessage.value = "Tulis kode animasi terlebih dahulu"
        } else {
            startPlaybackClock()
        }
    }

    private fun stopPlayback() {
        playbackJob?.cancel()
        playbackJob = null
        _isPlaying.value = false
    }

    private fun startPlaybackClock() {
        playbackJob?.cancel()
        val dur = _draftProject.value.durationMs
        if (_playheadMs.value >= dur) _playheadMs.value = 0L
        _isPlaying.value = true
        playbackJob = viewModelScope.launch {
            while (_isPlaying.value) {
                delay(33L)
                val maxDur = _draftProject.value.durationMs
                val next = _playheadMs.value + 33L
                if (next >= maxDur) {
                    if (_loopEnabled.value) {
                        _playheadMs.value = 0L
                    } else {
                        _playheadMs.value = maxDur
                        _isPlaying.value = false
                    }
                } else {
                    _playheadMs.value = next
                }
            }
        }
    }

    fun exportMp4(context: Context, webView: WebView?) {
        if (_draftProject.value.code.isBlank()) {
            _toastMessage.value = "Tulis kode animasi sebelum Export MP4"
            return
        }
        if (webView == null) {
            _toastMessage.value = "Preview belum siap. Tekan Run dulu."
            return
        }
        if (_isExportingVideo.value) return
        stopPlayback()
        val project = _draftProject.value
        viewModelScope.launch {
            _isExportingVideo.value = true
            _videoExportProgress.value = 0.02f
            _videoExportStatus.value = "Menyiapkan encoder MP4..."
            val result = WebCanvasVideoExporter.exportAndShareMp4(
                context = context,
                webView = webView,
                project = project,
                maxDurationMs = project.durationMs.coerceAtMost(MAX_DURATION_MS),
                onProgress = { pct, msg ->
                    _videoExportProgress.value = pct
                    _videoExportStatus.value = msg
                }
            )
            _isExportingVideo.value = false
            result.onSuccess { out ->
                _toastMessage.value = "MP4 siap: ${out.fileName} (${out.frameCount} frame, ${out.sizeKb} KB)"
            }.onFailure { e ->
                _toastMessage.value = "Export MP4 gagal: ${e.localizedMessage ?: "Codec error"}"
            }
        }
    }

    fun exportPng(context: Context, webView: WebView?) {
        if (_draftProject.value.code.isBlank()) {
            _toastMessage.value = "Tulis kode animasi sebelum Export PNG"
            return
        }
        if (webView == null) {
            _toastMessage.value = "Preview belum siap. Tekan Run dulu."
            return
        }
        if (_isExportingPng.value) return
        val project = _draftProject.value
        viewModelScope.launch {
            _isExportingPng.value = true
            val result = WebCanvasVideoExporter.exportPngFrame(
                context = context,
                webView = webView,
                project = project,
                playheadMs = _playheadMs.value
            )
            _isExportingPng.value = false
            result.onSuccess { fileName ->
                _toastMessage.value = "PNG exported: $fileName"
            }.onFailure { e ->
                _toastMessage.value = "Export PNG gagal: ${e.localizedMessage ?: "Error"}"
            }
        }
    }

    override fun onCleared() {
        playbackJob?.cancel()
        workerJobs.values.forEach { it.cancel() }
        workerJobs.clear()
        super.onCleared()
    }
}
