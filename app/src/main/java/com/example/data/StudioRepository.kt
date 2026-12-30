package com.example.data

import android.content.Context
import com.example.R
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import java.util.UUID

class StudioRepository(private val db: FirebaseFirestore) {

    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private val auth = Firebase.auth

    private fun requireUserId(): String {
        val uid = auth.currentUser?.uid
        if (uid.isNullOrBlank()) {
            throw IllegalStateException("Please sign in with Google to access ZeroFrame cloud studio.")
        }
        return uid
    }

    fun observeProjects(): Flow<List<StudioProject>> = flow {
        val uid = requireUserId()
        val path = "users/$uid/projects"
        emitAll(
            db.collection("users").document(uid).collection("projects")
                .orderBy("updatedAt", Query.Direction.DESCENDING)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        StudioProject::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val toLog = firestoreError ?: (error as? Exception)
                    if (toLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(toLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    fun observeRenderJobs(): Flow<List<RenderJob>> = flow {
        val uid = requireUserId()
        val path = "users/$uid/renderJobs"
        emitAll(
            db.collection("users").document(uid).collection("renderJobs")
                .orderBy("createdAt", Query.Direction.DESCENDING)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        RenderJob::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val toLog = firestoreError ?: (error as? Exception)
                    if (toLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(toLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    suspend fun createCodeProject(
        title: String,
        description: String,
        engine: EngineMode,
        code: String,
        durationMs: Long = 10_000L,
        fps: Long = 60L,
        resolution: String = "1080p",
        aspectRatio: String = "9:16",
        ffmpegCrf: Long = 18L
    ): Result<StudioProject> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/projects"
        return try {
            val uid = requireUserId()
            val safeTitle = title.trim().ifEmpty { "Untitled Composition" }.take(80)
            val safeDesc = description.trim().take(280)
            val safeDuration = durationMs.coerceIn(1000L, MAX_DURATION_MS)
            val safeFps = if (fps in FPS_OPTIONS) fps else 60L
            val safeRes = if (resolution in RESOLUTION_OPTIONS) resolution else "1080p"
            val safeAspect = if (aspectRatio in ASPECT_OPTIONS) aspectRatio else "9:16"
            val safeCrf = ffmpegCrf.coerceIn(10L, 38L)
            val safeCode = code.take(MAX_CODE_CHARS)

            val docId = "proj_${UUID.randomUUID().toString().replace("-", "").take(12)}"
            val docRef = db.collection("users").document(uid).collection("projects").document(docId)
            docPath = docRef.path

            val payload = mapOf(
                "userId" to uid,
                "title" to safeTitle,
                "description" to safeDesc,
                "stageId" to "code_canvas",
                "durationMs" to safeDuration,
                "fps" to safeFps,
                "resolution" to safeRes,
                "aspectRatio" to safeAspect,
                "lightingPreset" to "VOLUMETRIC_SUN",
                "cameraPreset" to "STATIC",
                "actors" to emptyList<Map<String, Any>>(),
                "captions" to emptyList<Map<String, Any>>(),
                "calloutLabel" to "",
                "engine" to engine.id,
                "code" to safeCode,
                "ffmpegCrf" to safeCrf,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            docRef.set(payload).await()

            Result.success(
                StudioProject(
                    id = docId,
                    userId = uid,
                    title = safeTitle,
                    description = safeDesc,
                    stageId = "code_canvas",
                    durationMs = safeDuration,
                    fps = safeFps,
                    resolution = safeRes,
                    aspectRatio = safeAspect,
                    lightingPreset = "VOLUMETRIC_SUN",
                    cameraPreset = "STATIC",
                    actors = emptyList(),
                    captions = emptyList(),
                    calloutLabel = "",
                    engine = engine.id,
                    code = safeCode,
                    ffmpegCrf = safeCrf
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun saveProject(project: StudioProject): Result<StudioProject> {
        if (project.id.isBlank()) {
            return createCodeProject(
                title = project.title,
                description = project.description,
                engine = EngineMode.fromId(project.engine),
                code = project.code,
                durationMs = project.durationMs,
                fps = project.fps,
                resolution = project.resolution,
                aspectRatio = project.aspectRatio,
                ffmpegCrf = project.ffmpegCrf
            )
        }
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/projects/${project.id}"
        return try {
            val uid = requireUserId()
            val docRef = db.collection("users").document(uid).collection("projects").document(project.id)
            docPath = docRef.path
            val safeDuration = project.durationMs.coerceIn(1000L, MAX_DURATION_MS)
            val safeFps = if (project.fps in FPS_OPTIONS) project.fps else 60L
            val safeRes = if (project.resolution in RESOLUTION_OPTIONS) project.resolution else "1080p"
            val safeAspect = if (project.aspectRatio in ASPECT_OPTIONS) project.aspectRatio else "9:16"
            val safeCrf = project.ffmpegCrf.coerceIn(10L, 38L)
            val safeEngine = EngineMode.fromId(project.engine).id
            val safeCode = project.code.take(MAX_CODE_CHARS)
            val safeTitle = project.title.trim().ifEmpty { "Untitled Composition" }.take(80)

            val updates = mapOf(
                "title" to safeTitle,
                "description" to project.description.trim().take(280),
                "stageId" to "code_canvas",
                "durationMs" to safeDuration,
                "fps" to safeFps,
                "resolution" to safeRes,
                "aspectRatio" to safeAspect,
                "lightingPreset" to "VOLUMETRIC_SUN",
                "cameraPreset" to "STATIC",
                "actors" to emptyList<Map<String, Any>>(),
                "captions" to emptyList<Map<String, Any>>(),
                "calloutLabel" to "",
                "engine" to safeEngine,
                "code" to safeCode,
                "ffmpegCrf" to safeCrf,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            docRef.update(updates).await()
            Result.success(
                project.copy(
                    title = safeTitle,
                    stageId = "code_canvas",
                    durationMs = safeDuration,
                    fps = safeFps,
                    resolution = safeRes,
                    aspectRatio = safeAspect,
                    engine = safeEngine,
                    code = safeCode,
                    ffmpegCrf = safeCrf
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteProject(projectId: String): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/projects/$projectId"
        return try {
            val uid = requireUserId()
            val docRef = db.collection("users").document(uid).collection("projects").document(projectId)
            docPath = docRef.path
            docRef.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    suspend fun enqueueRenderJob(
        project: StudioProject,
        resolution: String,
        fps: Long,
        codec: String
    ): Result<String> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/renderJobs"
        return try {
            val uid = requireUserId()
            require(project.id.isNotBlank()) { "Save composition before cloud rendering." }
            val safeRes = if (resolution in RESOLUTION_OPTIONS) resolution else "1080p"
            val safeFps = if (fps in FPS_OPTIONS) fps else 60L
            val safeCodec = if (codec in CODEC_OPTIONS) codec else "H.264"
            val safeDuration = project.durationMs.coerceIn(1000L, MAX_DURATION_MS)
            val resFactor = when (safeRes) {
                "4K" -> 2.4
                "1080p" -> 1.2
                else -> 0.7
            }
            val estSeconds = ((safeDuration / 1000.0) * (safeFps / 30.0) * resFactor * 0.45)
                .toLong().coerceIn(8L, 600L)

            val jobId = "job_${UUID.randomUUID().toString().replace("-", "").take(12)}"
            val docRef = db.collection("users").document(uid).collection("renderJobs").document(jobId)
            docPath = docRef.path

            val safeStage = if (project.stageId in setOf(
                    "stickman_valley", "rail_bridge", "orbital_dock",
                    "submarine_bay", "cyber_grid", "desert_monolith", "code_canvas"
                )
            ) project.stageId else "code_canvas"

            val payload = mapOf(
                "userId" to uid,
                "projectId" to project.id,
                "projectTitle" to project.title.trim().ifEmpty { "Untitled Composition" }.take(80),
                "stageId" to safeStage,
                "resolution" to safeRes,
                "fps" to safeFps,
                "codec" to safeCodec,
                "durationMs" to safeDuration,
                "status" to "QUEUED",
                "progress" to 0L,
                "estimatedSeconds" to estSeconds,
                "outputSizeMb" to 0L,
                "cloudNodeRegion" to "asia-southeast1",
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            docRef.set(payload).await()
            Result.success(jobId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun updateRenderJobStatus(
        jobId: String,
        status: String,
        progress: Long,
        outputSizeMb: Long = 0L
    ): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/renderJobs/$jobId"
        return try {
            val uid = requireUserId()
            val docRef = db.collection("users").document(uid).collection("renderJobs").document(jobId)
            docPath = docRef.path
            docRef.update(
                mapOf(
                    "status" to status,
                    "progress" to progress.coerceIn(0L, 100L),
                    "outputSizeMb" to outputSizeMb.coerceIn(0L, 10000L),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteRenderJob(jobId: String): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/renderJobs/$jobId"
        return try {
            val uid = requireUserId()
            val docRef = db.collection("users").document(uid).collection("renderJobs").document(jobId)
            docPath = docRef.path
            docRef.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }
}
