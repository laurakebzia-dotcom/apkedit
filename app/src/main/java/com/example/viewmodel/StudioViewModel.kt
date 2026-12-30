package com.example.viewmodel

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.AssetCatalog
import com.example.data.CaptionCue
import com.example.data.FavoriteAsset
import com.example.data.MAX_ACTORS_PER_SCENE
import com.example.data.MAX_CAPTIONS_PER_SCENE
import com.example.data.MAX_DURATION_MS
import com.example.data.RenderJob
import com.example.data.SceneActor
import com.example.data.StagePreset
import com.example.data.StudioProject
import com.example.data.StudioRepository
import com.example.data.UiState
import com.example.data.VaultItem
import com.example.util.FrameExporter
import com.example.util.StickmanVideoExporter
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
import java.util.UUID

enum class StudioTab(val label: String) {
    PROJECTS("Projects"),
    STAGE("Stage"),
    VAULT("Vault"),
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
            emit(UiState.Error(root.message ?: "Failed to load studio projects"))
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UiState.Loading)

    val renderJobsState: StateFlow<UiState<List<RenderJob>>> = repository.observeRenderJobs()
        .map<List<RenderJob>, UiState<List<RenderJob>>> { UiState.Success(it) }
        .catch { error ->
            val root = error.unwrapFirestoreOrRethrow()
            emit(UiState.Error(root.message ?: "Failed to load cloud render queue"))
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UiState.Loading)

    val favoritesState: StateFlow<UiState<List<FavoriteAsset>>> = repository.observeFavorites()
        .map<List<FavoriteAsset>, UiState<List<FavoriteAsset>>> { UiState.Success(it) }
        .catch { error ->
            val root = error.unwrapFirestoreOrRethrow()
            emit(UiState.Error(root.message ?: "Failed to load saved assets"))
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UiState.Loading)

    private val _activeTab = MutableStateFlow(StudioTab.PROJECTS)
    val activeTab: StateFlow<StudioTab> = _activeTab.asStateFlow()

    private val _editorProject = MutableStateFlow<StudioProject?>(null)
    val editorProject: StateFlow<StudioProject?> = _editorProject.asStateFlow()

    private val _selectedActorId = MutableStateFlow<String?>(null)
    val selectedActorId: StateFlow<String?> = _selectedActorId.asStateFlow()

    private val _hasUnsavedChanges = MutableStateFlow(false)
    val hasUnsavedChanges: StateFlow<Boolean> = _hasUnsavedChanges.asStateFlow()

    private val _isSaving = MutableStateFlow(false)
    val isSaving: StateFlow<Boolean> = _isSaving.asStateFlow()

    private val _isExporting = MutableStateFlow(false)
    val isExporting: StateFlow<Boolean> = _isExporting.asStateFlow()

    private val _isExportingVideo = MutableStateFlow(false)
    val isExportingVideo: StateFlow<Boolean> = _isExportingVideo.asStateFlow()

    private val _videoExportProgress = MutableStateFlow(0f)
    val videoExportProgress: StateFlow<Float> = _videoExportProgress.asStateFlow()

    private val _videoExportStatus = MutableStateFlow("")
    val videoExportStatus: StateFlow<String> = _videoExportStatus.asStateFlow()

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

    fun selectTab(tab: StudioTab) {
        if (tab != StudioTab.STAGE && _isPlaying.value) {
            togglePlayback()
        }
        _activeTab.value = tab
    }

    fun clearToast() {
        _toastMessage.value = null
    }

    fun showToast(msg: String) {
        _toastMessage.value = msg
    }

    fun openProjectInStage(project: StudioProject) {
        _editorProject.value = project
        _selectedActorId.value = project.actors.firstOrNull()?.instanceId
        _playheadMs.value = 0L
        _isPlaying.value = false
        _hasUnsavedChanges.value = false
        _activeTab.value = StudioTab.STAGE
    }

    fun createProject(
        title: String,
        description: String,
        stagePreset: StagePreset,
        durationMs: Long = 60000L,
        openImmediately: Boolean = true
    ) {
        viewModelScope.launch {
            _isSaving.value = true
            val result = repository.createProject(title, description, stagePreset, durationMs)
            _isSaving.value = false
            result.onSuccess { created ->
                _toastMessage.value = "Created \"${created.title}\""
                if (openImmediately) {
                    openProjectInStage(created)
                }
            }.onFailure { e ->
                _toastMessage.value = e.localizedMessage ?: "Could not create project"
            }
        }
    }

    fun deleteProject(projectId: String) {
        viewModelScope.launch {
            val result = repository.deleteProject(projectId)
            result.onSuccess {
                if (_editorProject.value?.id == projectId) {
                    _editorProject.value = null
                    _selectedActorId.value = null
                    _hasUnsavedChanges.value = false
                }
                _toastMessage.value = "Project deleted"
            }.onFailure { e ->
                _toastMessage.value = e.localizedMessage ?: "Delete failed"
            }
        }
    }

    fun saveActiveProject(onSaved: (() -> Unit)? = null) {
        val current = _editorProject.value ?: return
        viewModelScope.launch {
            _isSaving.value = true
            val result = repository.saveProject(current)
            _isSaving.value = false
            result.onSuccess {
                _hasUnsavedChanges.value = false
                _toastMessage.value = "Synced to cloud"
                onSaved?.invoke()
            }.onFailure { e ->
                _toastMessage.value = e.localizedMessage ?: "Failed to save scene"
            }
        }
    }

    fun updateProjectMeta(
        title: String? = null,
        stageId: String? = null,
        durationMs: Long? = null,
        fps: Long? = null,
        resolution: String? = null,
        aspectRatio: String? = null,
        lightingPreset: String? = null,
        cameraPreset: String? = null
    ) {
        _editorProject.update { current ->
            current ?: return@update null
            val safeDuration = (durationMs ?: current.durationMs).coerceIn(5000L, MAX_DURATION_MS)
            if (_playheadMs.value > safeDuration) {
                _playheadMs.value = safeDuration
            }
            _hasUnsavedChanges.value = true
            current.copy(
                title = title ?: current.title,
                stageId = stageId ?: current.stageId,
                durationMs = safeDuration,
                fps = fps ?: current.fps,
                resolution = resolution ?: current.resolution,
                aspectRatio = aspectRatio ?: current.aspectRatio,
                lightingPreset = lightingPreset ?: current.lightingPreset,
                cameraPreset = cameraPreset ?: current.cameraPreset
            )
        }
    }

    fun selectActor(instanceId: String?) {
        _selectedActorId.value = instanceId
    }

    fun addVaultItemToStage(
        item: VaultItem,
        dropX: Double = 0.5,
        dropY: Double = 0.54,
        switchToStage: Boolean = false
    ) {
        val current = _editorProject.value
        if (current == null) {
            // Auto-create a fresh starter project and place the asset inside it
            viewModelScope.launch {
                val res = repository.createProject(
                    title = "${item.name.take(24)} Scene",
                    description = "Started from Asset Vault",
                    stagePreset = StagePreset.RAIL_BRIDGE,
                    durationMs = 60000L,
                    seedStarterActors = false
                )
                res.onSuccess { created ->
                    _editorProject.value = created
                    placeActorOnActiveProject(item, dropX, dropY)
                    if (switchToStage) _activeTab.value = StudioTab.STAGE
                }.onFailure { e ->
                    _toastMessage.value = e.localizedMessage ?: "Create a project first"
                }
            }
            return
        }
        placeActorOnActiveProject(item, dropX, dropY)
        if (switchToStage) {
            _activeTab.value = StudioTab.STAGE
        }
    }

    private fun placeActorOnActiveProject(item: VaultItem, dropX: Double, dropY: Double) {
        val current = _editorProject.value ?: return
        if (current.actors.size >= MAX_ACTORS_PER_SCENE) {
            _toastMessage.value = "Scene limit reached ($MAX_ACTORS_PER_SCENE actors max)"
            return
        }
        val instanceId = "inst_${UUID.randomUUID().toString().take(8)}"
        val start = _playheadMs.value.coerceIn(0L, (current.durationMs - 2000L).coerceAtLeast(0L))
        val end = (start + 20000L).coerceAtMost(current.durationMs)
        val jitterX = if (dropX == 0.5) ((current.actors.size % 5) - 2) * 0.11 else 0.0
        val newActor = SceneActor(
            instanceId = instanceId,
            assetId = item.id,
            name = item.name,
            category = item.category,
            kind = item.kind,
            colorHex = item.colorHex,
            x = (dropX + jitterX).coerceIn(0.10, 0.90),
            y = dropY.coerceIn(0.20, 0.85),
            z = ((current.actors.size % 3) - 1) * 0.15,
            scale = if (item.kind == "ASSET") 1.15 else 1.0,
            rotationDeg = 0.0,
            startMs = start,
            endMs = end.coerceAtLeast(start + 1000L),
            animClip = item.defaultClip,
            trackIndex = (current.actors.size % 6).toLong(),
            expression = when (item.roleStyle) {
                "OUTLAW" -> "SMUG"
                "SHERIFF" -> "LAUGH"
                "POLICE", "CONDUCTOR" -> "HAPPY"
                else -> "NEUTRAL"
            },
            roleStyle = item.roleStyle
        )
        _editorProject.value = current.copy(actors = current.actors + newActor)
        _selectedActorId.value = instanceId
        _hasUnsavedChanges.value = true
        _toastMessage.value = "Dropped ${item.name} onto stage"
    }

    fun moveActor(instanceId: String, newX: Double, newY: Double) {
        _editorProject.update { current ->
            current ?: return@update null
            val updated = current.actors.map { actor ->
                if (actor.instanceId == instanceId) {
                    actor.copy(
                        x = newX.coerceIn(0.06, 0.94),
                        y = newY.coerceIn(0.16, 0.88)
                    )
                } else actor
            }
            _hasUnsavedChanges.value = true
            current.copy(actors = updated)
        }
    }

    fun updateSelectedActor(transform: (SceneActor) -> SceneActor) {
        val targetId = _selectedActorId.value ?: return
        _editorProject.update { current ->
            current ?: return@update null
            val maxDur = current.durationMs
            val updated = current.actors.map { actor ->
                if (actor.instanceId == targetId) {
                    val next = transform(actor)
                    val safeStart = next.startMs.coerceIn(0L, (maxDur - 500L).coerceAtLeast(0L))
                    val safeEnd = next.endMs.coerceIn(safeStart + 500L, maxDur)
                    next.copy(
                        scale = next.scale.coerceIn(0.45, 2.2),
                        rotationDeg = next.rotationDeg.coerceIn(-180.0, 180.0),
                        startMs = safeStart,
                        endMs = safeEnd
                    )
                } else actor
            }
            _hasUnsavedChanges.value = true
            current.copy(actors = updated)
        }
    }

    fun duplicateSelectedActor() {
        val targetId = _selectedActorId.value ?: return
        val current = _editorProject.value ?: return
        if (current.actors.size >= MAX_ACTORS_PER_SCENE) {
            _toastMessage.value = "Scene limit reached ($MAX_ACTORS_PER_SCENE actors max)"
            return
        }
        val source = current.actors.firstOrNull { it.instanceId == targetId } ?: return
        val copyId = "inst_${UUID.randomUUID().toString().take(8)}"
        val clone = source.copy(
            instanceId = copyId,
            x = (source.x + 0.08).coerceAtMost(0.90),
            y = (source.y + 0.04).coerceAtMost(0.86),
            trackIndex = (source.trackIndex + 1L) % 6L
        )
        _editorProject.value = current.copy(actors = current.actors + clone)
        _selectedActorId.value = copyId
        _hasUnsavedChanges.value = true
    }

    fun deleteSelectedActor() {
        val targetId = _selectedActorId.value ?: return
        _editorProject.update { current ->
            current ?: return@update null
            val remaining = current.actors.filterNot { it.instanceId == targetId }
            _selectedActorId.value = remaining.firstOrNull()?.instanceId
            _hasUnsavedChanges.value = true
            current.copy(actors = remaining)
        }
    }

    fun seekTo(ms: Long) {
        val max = _editorProject.value?.durationMs ?: MAX_DURATION_MS
        _playheadMs.value = ms.coerceIn(0L, max)
    }

    fun toggleLoop() {
        _loopEnabled.update { !it }
    }

    fun togglePlayback() {
        if (_isPlaying.value) {
            playbackJob?.cancel()
            playbackJob = null
            _isPlaying.value = false
            return
        }
        val maxDur = _editorProject.value?.durationMs ?: MAX_DURATION_MS
        if (_playheadMs.value >= maxDur) {
            _playheadMs.value = 0L
        }
        _isPlaying.value = true
        playbackJob = viewModelScope.launch {
            while (_isPlaying.value) {
                delay(33L) // ~30Hz smooth UI clock
                val next = _playheadMs.value + 33L
                val dur = _editorProject.value?.durationMs ?: MAX_DURATION_MS
                if (next >= dur) {
                    if (_loopEnabled.value) {
                        _playheadMs.value = 0L
                    } else {
                        _playheadMs.value = dur
                        _isPlaying.value = false
                    }
                } else {
                    _playheadMs.value = next
                }
            }
        }
    }

    fun exportFrame(context: Context) {
        val project = _editorProject.value ?: run {
            _toastMessage.value = "Open a project on Stage to export an HD frame"
            return
        }
        viewModelScope.launch {
            _isExporting.value = true
            val result = FrameExporter.exportAndShareFrame(context, project, _playheadMs.value)
            _isExporting.value = false
            result.onSuccess { fileName ->
                _toastMessage.value = "Exported HD frame: $fileName"
            }.onFailure { e ->
                _toastMessage.value = e.localizedMessage ?: "Export failed"
            }
        }
    }

    fun exportVideoMp4(context: Context) {
        val project = _editorProject.value ?: run {
            _toastMessage.value = "Open a project on Stage to export MP4 video"
            return
        }
        if (_isExportingVideo.value) return
        if (_isPlaying.value) togglePlayback()
        viewModelScope.launch {
            _isExportingVideo.value = true
            _videoExportProgress.value = 0.02f
            _videoExportStatus.value = "Preparing ${project.fps}FPS ${project.aspectRatio} encoder..."
            val result = StickmanVideoExporter.exportAndShareMp4(
                context = context,
                project = project,
                maxDurationMs = project.durationMs.coerceAtMost(20_000L),
                onProgress = { pct, status ->
                    _videoExportProgress.value = pct
                    _videoExportStatus.value = status
                }
            )
            _isExportingVideo.value = false
            result.onSuccess { out ->
                _toastMessage.value = "MP4 ready: ${out.fileName} (${out.frameCount} frames, ${out.sizeKb} KB)"
            }.onFailure { e ->
                _toastMessage.value = "Video export failed: ${e.localizedMessage ?: "Codec error"}"
            }
        }
    }

    fun updateCalloutLabel(label: String) {
        _editorProject.update { current ->
            current ?: return@update null
            _hasUnsavedChanges.value = true
            current.copy(calloutLabel = label.take(48))
        }
    }

    fun addCaptionCue(text: String) {
        val clean = text.trim()
        if (clean.isEmpty()) return
        _editorProject.update { current ->
            current ?: return@update null
            if (current.captions.size >= MAX_CAPTIONS_PER_SCENE) return@update current
            val start = _playheadMs.value.coerceIn(0L, (current.durationMs - 1000L).coerceAtLeast(0L))
            val end = (start + 4000L).coerceAtMost(current.durationMs)
            val cue = CaptionCue(
                id = "cap_${UUID.randomUUID().toString().take(8)}",
                text = clean.take(120),
                startMs = start,
                endMs = end
            )
            _hasUnsavedChanges.value = true
            current.copy(captions = (current.captions + cue).sortedBy { it.startMs })
        }
    }

    fun updateCaptionCue(id: String, text: String) {
        _editorProject.update { current ->
            current ?: return@update null
            _hasUnsavedChanges.value = true
            current.copy(captions = current.captions.map {
                if (it.id == id) it.copy(text = text.take(120)) else it
            })
        }
    }

    fun deleteCaptionCue(id: String) {
        _editorProject.update { current ->
            current ?: return@update null
            _hasUnsavedChanges.value = true
            current.copy(captions = current.captions.filterNot { it.id == id })
        }
    }

    fun toggleFavorite(item: VaultItem, currentlyFavorite: Boolean) {
        viewModelScope.launch {
            val result = repository.toggleFavorite(item, currentlyFavorite)
            result.onFailure { e ->
                _toastMessage.value = e.localizedMessage ?: "Could not update saved asset"
            }
        }
    }

    fun queueCloudRender(
        project: StudioProject,
        resolution: String,
        fps: Long,
        codec: String
    ) {
        viewModelScope.launch {
            // Ensure latest scene edits are saved first if this is the active project
            if (_editorProject.value?.id == project.id && _hasUnsavedChanges.value) {
                repository.saveProject(_editorProject.value!!)
                _hasUnsavedChanges.value = false
            }
            val result = repository.enqueueRenderJob(project, resolution, fps, codec)
            result.onSuccess { jobId ->
                _toastMessage.value = "Queued ${project.title} ($resolution ${fps}fps $codec)"
                _activeTab.value = StudioTab.RENDER
                startPreviewCloudWorker(jobId, project.durationMs, resolution, fps)
            }.onFailure { e ->
                _toastMessage.value = e.localizedMessage ?: "Failed to queue render job"
            }
        }
    }

    /**
     * Advances a queued render job through QUEUED -> RENDERING -> COMPLETED in Firestore
     * so users can monitor real-time cloud job telemetry synced across devices.
     */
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
        } * (fps / 30.0)).toLong().coerceAtLeast(12L)

        workerJobs[jobId] = viewModelScope.launch {
            delay(1200L)
            val steps = listOf(18L, 36L, 54L, 72L, 88L, 100L)
            for (pct in steps) {
                val nextStatus = if (pct >= 100L) "COMPLETED" else "RENDERING"
                val sizeMb = if (pct >= 100L) estMb else (estMb * pct / 100L)
                val res = repository.updateRenderJobStatus(jobId, nextStatus, pct, sizeMb)
                if (res.isFailure) break
                if (pct < 100L) delay(1600L)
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

    fun findVaultItem(id: String): VaultItem? = AssetCatalog.findById(id)

    override fun onCleared() {
        playbackJob?.cancel()
        workerJobs.values.forEach { it.cancel() }
        workerJobs.clear()
        super.onCleared()
    }
}
