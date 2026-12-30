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

    fun observeFavorites(): Flow<List<FavoriteAsset>> = flow {
        val uid = requireUserId()
        val path = "users/$uid/favorites"
        emitAll(
            db.collection("users").document(uid).collection("favorites")
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        FavoriteAsset::class.java,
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

    suspend fun createProject(
        title: String,
        description: String,
        stagePreset: StagePreset,
        durationMs: Long = 60000L,
        seedStarterActors: Boolean = true
    ): Result<StudioProject> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/projects"
        return try {
            val uid = requireUserId()
            val safeTitle = title.trim().ifEmpty { "Untitled Cutaway" }.take(80)
            val safeDesc = description.trim().take(280)
            val safeDuration = durationMs.coerceIn(1000L, MAX_DURATION_MS)
            val docId = "proj_${UUID.randomUUID().toString().replace("-", "").take(12)}"
            val docRef = db.collection("users").document(uid).collection("projects").document(docId)
            docPath = docRef.path

            val starterActors = if (seedStarterActors) buildStarterActors(stagePreset, safeDuration) else emptyList()
            val starterCaptions = if (seedStarterActors) buildStarterCaptions(stagePreset, safeDuration) else emptyList()
            val defaultAspect = if (stagePreset == StagePreset.STICKMAN_VALLEY) "9:16" else "16:9"
            val defaultCallout = if (stagePreset == StagePreset.STICKMAN_VALLEY) "56\" vs 56½\"" else ""

            val payload = mapOf(
                "userId" to uid,
                "title" to safeTitle,
                "description" to safeDesc,
                "stageId" to stagePreset.id,
                "durationMs" to safeDuration,
                "fps" to 60L,
                "resolution" to "1080p",
                "aspectRatio" to defaultAspect,
                "lightingPreset" to stagePreset.defaultLighting,
                "cameraPreset" to stagePreset.defaultCamera,
                "actors" to starterActors.take(MAX_ACTORS_PER_SCENE).map { it.toMap() },
                "captions" to starterCaptions.take(MAX_CAPTIONS_PER_SCENE).map { it.toMap() },
                "calloutLabel" to defaultCallout.take(48),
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
                    stageId = stagePreset.id,
                    durationMs = safeDuration,
                    fps = 60L,
                    resolution = "1080p",
                    aspectRatio = defaultAspect,
                    lightingPreset = stagePreset.defaultLighting,
                    cameraPreset = stagePreset.defaultCamera,
                    actors = starterActors,
                    captions = starterCaptions,
                    calloutLabel = defaultCallout
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun saveProject(project: StudioProject): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/projects/${project.id}"
        return try {
            val uid = requireUserId()
            require(project.id.isNotBlank()) { "Project ID cannot be blank" }
            val docRef = db.collection("users").document(uid).collection("projects").document(project.id)
            docPath = docRef.path
            val safeDuration = project.durationMs.coerceIn(1000L, MAX_DURATION_MS)
            val safeFps = if (project.fps in FPS_OPTIONS) project.fps else 60L
            val safeRes = if (project.resolution in RESOLUTION_OPTIONS) project.resolution else "1080p"
            val safeAspect = if (project.aspectRatio in ASPECT_OPTIONS) project.aspectRatio else "9:16"

            val updates = mapOf(
                "title" to project.title.trim().ifEmpty { "Untitled Scene" }.take(80),
                "description" to project.description.trim().take(280),
                "stageId" to StagePreset.fromId(project.stageId).id,
                "durationMs" to safeDuration,
                "fps" to safeFps,
                "resolution" to safeRes,
                "aspectRatio" to safeAspect,
                "lightingPreset" to LightingPreset.fromId(project.lightingPreset).id,
                "cameraPreset" to CameraPreset.fromId(project.cameraPreset).id,
                "actors" to project.actors.take(MAX_ACTORS_PER_SCENE).map { it.toMap() },
                "captions" to project.captions.take(MAX_CAPTIONS_PER_SCENE).map { it.toMap() },
                "calloutLabel" to project.calloutLabel.trim().take(48),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            docRef.update(updates).await()
            Result.success(Unit)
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
            require(project.id.isNotBlank()) { "Select a saved project before cloud rendering." }
            val safeRes = if (resolution in RESOLUTION_OPTIONS) resolution else "1080p"
            val safeFps = if (fps in FPS_OPTIONS) fps else 60L
            val safeCodec = if (codec in CODEC_OPTIONS) codec else "H.265"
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

            val payload = mapOf(
                "userId" to uid,
                "projectId" to project.id,
                "projectTitle" to project.title.trim().ifEmpty { "Untitled Scene" }.take(80),
                "stageId" to StagePreset.fromId(project.stageId).id,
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

    suspend fun toggleFavorite(item: VaultItem, currentlyFavorite: Boolean): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/favorites/${item.id}"
        return try {
            val uid = requireUserId()
            val docRef = db.collection("users").document(uid).collection("favorites").document(item.id)
            docPath = docRef.path
            if (currentlyFavorite) {
                docRef.delete().await()
            } else {
                docRef.set(
                    mapOf(
                        "userId" to uid,
                        "assetId" to item.id,
                        "kind" to item.kind,
                        "category" to item.category.take(48),
                        "name" to item.name.take(80),
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, if (currentlyFavorite) OperationType.DELETE else OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    private fun buildStarterActors(stage: StagePreset, durationMs: Long): List<SceneActor> {
        val midEnd = durationMs.coerceAtLeast(15000L)
        return when (stage) {
            StagePreset.STICKMAN_VALLEY -> {
                val t = { frac: Double -> (midEnd * frac).toLong().coerceIn(0L, midEnd) }
                listOf(
                    SceneActor(
                        instanceId = "inst_${UUID.randomUUID().toString().take(8)}",
                        assetId = "stk_getaway_car",
                        name = "Getaway Truck",
                        category = "Locomotives & Rail",
                        kind = "ASSET",
                        colorHex = "#FBC02D",
                        x = 0.42, y = 0.68, z = 0.0, scale = 1.35, rotationDeg = 0.0,
                        startMs = 0L, endMs = midEnd, animClip = "DRIVE", trackIndex = 0L,
                        expression = "NEUTRAL", roleStyle = "GETAWAY_CAR"
                    ),
                    SceneActor(
                        instanceId = "inst_${UUID.randomUUID().toString().take(8)}",
                        assetId = "stk_outlaw",
                        name = "Outlaw Kid",
                        category = "Historical Icons",
                        kind = "CHARACTER",
                        colorHex = "#E53935",
                        x = 0.24, y = 0.72, z = 0.2, scale = 1.15, rotationDeg = 0.0,
                        startMs = 0L, endMs = midEnd, animClip = "WRENCH", trackIndex = 1L,
                        expression = "SMUG", roleStyle = "OUTLAW"
                    ),
                    SceneActor(
                        instanceId = "inst_${UUID.randomUUID().toString().take(8)}",
                        assetId = "stk_sheriff_car",
                        name = "Sheriff Cruiser",
                        category = "Locomotives & Rail",
                        kind = "ASSET",
                        colorHex = "#263238",
                        x = 0.74, y = 0.64, z = -0.1, scale = 1.12, rotationDeg = 0.0,
                        startMs = t(0.10), endMs = t(0.84), animClip = "DRIVE", trackIndex = 2L,
                        expression = "NEUTRAL", roleStyle = "SHERIFF_CAR"
                    ),
                    SceneActor(
                        instanceId = "inst_${UUID.randomUUID().toString().take(8)}",
                        assetId = "stk_sheriff",
                        name = "Sheriff",
                        category = "Historical Icons",
                        kind = "CHARACTER",
                        colorHex = "#D87A3C",
                        x = 0.78, y = 0.58, z = 0.15, scale = 1.05, rotationDeg = 0.0,
                        startMs = t(0.10), endMs = midEnd, animClip = "LAUGH", trackIndex = 3L,
                        expression = "LAUGH", roleStyle = "SHERIFF"
                    ),
                    SceneActor(
                        instanceId = "inst_${UUID.randomUUID().toString().take(8)}",
                        assetId = "stk_sparks",
                        name = "Rail Sparks",
                        category = "Lighting & VFX",
                        kind = "ASSET",
                        colorHex = "#FFD54F",
                        x = 0.44, y = 0.76, z = 0.3, scale = 1.15, rotationDeg = 0.0,
                        startMs = t(0.30), endMs = t(0.65), animClip = "SPARKS", trackIndex = 4L,
                        expression = "NEUTRAL", roleStyle = "SPARKS"
                    ),
                    SceneActor(
                        instanceId = "inst_${UUID.randomUUID().toString().take(8)}",
                        assetId = "stk_train",
                        name = "Midnight Express",
                        category = "Locomotives & Rail",
                        kind = "ASSET",
                        colorHex = "#1F2937",
                        x = 0.62, y = 0.52, z = -0.3, scale = 1.25, rotationDeg = 0.0,
                        startMs = t(0.62), endMs = midEnd, animClip = "DRIVE", trackIndex = 5L,
                        expression = "NEUTRAL", roleStyle = "TRAIN"
                    ),
                    SceneActor(
                        instanceId = "inst_${UUID.randomUUID().toString().take(8)}",
                        assetId = "stk_explosion",
                        name = "Impact Boom",
                        category = "Lighting & VFX",
                        kind = "ASSET",
                        colorHex = "#FF7043",
                        x = 0.68, y = 0.58, z = 0.4, scale = 1.35, rotationDeg = 0.0,
                        startMs = t(0.78), endMs = t(0.90), animClip = "EXPLODE", trackIndex = 6L,
                        expression = "NEUTRAL", roleStyle = "EXPLOSION"
                    )
                )
            }
            StagePreset.ORBITAL_DOCK -> listOf(
                SceneActor(
                    instanceId = "inst_${UUID.randomUUID().toString().take(8)}",
                    assetId = "chr_0601",
                    name = "Commander #01",
                    category = "Astronauts",
                    kind = "CHARACTER",
                    colorHex = "#00E5FF",
                    x = 0.36, y = 0.58, z = 0.1, scale = 1.05, rotationDeg = -10.0,
                    startMs = 0L, endMs = midEnd, animClip = "INSPECT", trackIndex = 0L,
                    roleStyle = "ASTRONAUT"
                ),
                SceneActor(
                    instanceId = "inst_${UUID.randomUUID().toString().take(8)}",
                    assetId = "ast_0601",
                    name = "Docking Ring 001",
                    category = "Spacecraft & Modules",
                    kind = "ASSET",
                    colorHex = "#FFB300",
                    x = 0.62, y = 0.44, z = -0.2, scale = 1.25, rotationDeg = 0.0,
                    startMs = 0L, endMs = midEnd, animClip = "ROTATE", trackIndex = 1L
                ),
                SceneActor(
                    instanceId = "inst_${UUID.randomUUID().toString().take(8)}",
                    assetId = "chr_1801",
                    name = "Survey Bot #01",
                    category = "Robotics & Drones",
                    kind = "CHARACTER",
                    colorHex = "#00E676",
                    x = 0.52, y = 0.34, z = 0.2, scale = 0.9, rotationDeg = 20.0,
                    startMs = 2000L, endMs = midEnd, animClip = "HOVER", trackIndex = 2L,
                    roleStyle = "ROBOT"
                )
            )
            StagePreset.SUBMARINE_BAY -> listOf(
                SceneActor(
                    instanceId = "inst_${UUID.randomUUID().toString().take(8)}",
                    assetId = "ast_1201",
                    name = "Bathyscaphe 001",
                    category = "Submersibles & Marine",
                    kind = "ASSET",
                    colorHex = "#00E5FF",
                    x = 0.52, y = 0.52, z = 0.0, scale = 1.3, rotationDeg = 0.0,
                    startMs = 0L, endMs = midEnd, animClip = "HOVER", trackIndex = 0L
                ),
                SceneActor(
                    instanceId = "inst_${UUID.randomUUID().toString().take(8)}",
                    assetId = "chr_0901",
                    name = "Aquanaut #01",
                    category = "Deep-Sea Divers",
                    kind = "CHARACTER",
                    colorHex = "#FFB300",
                    x = 0.30, y = 0.64, z = 0.2, scale = 1.0, rotationDeg = 12.0,
                    startMs = 0L, endMs = midEnd, animClip = "WALK", trackIndex = 1L,
                    roleStyle = "DIVER"
                )
            )
            else -> listOf(
                SceneActor(
                    instanceId = "inst_${UUID.randomUUID().toString().take(8)}",
                    assetId = "ast_0001",
                    name = "Bullet Nose 001",
                    category = "Locomotives & Rail",
                    kind = "ASSET",
                    colorHex = "#EDF2F7",
                    x = 0.54, y = 0.48, z = -0.1, scale = 1.35, rotationDeg = -8.0,
                    startMs = 0L, endMs = midEnd, animClip = "DRIVE", trackIndex = 0L,
                    roleStyle = "TRAIN"
                ),
                SceneActor(
                    instanceId = "inst_${UUID.randomUUID().toString().take(8)}",
                    assetId = "chr_0001",
                    name = "Rail Engineer #01",
                    category = "Rail Operators",
                    kind = "CHARACTER",
                    colorHex = "#00E5FF",
                    x = 0.34, y = 0.62, z = 0.25, scale = 1.05, rotationDeg = 14.0,
                    startMs = 0L, endMs = midEnd, animClip = "INSPECT", trackIndex = 1L,
                    roleStyle = "ENGINEER"
                ),
                SceneActor(
                    instanceId = "inst_${UUID.randomUUID().toString().take(8)}",
                    assetId = "ast_4202",
                    name = "Amber Beacon 002",
                    category = "Lighting & VFX",
                    kind = "ASSET",
                    colorHex = "#FFB300",
                    x = 0.72, y = 0.60, z = 0.15, scale = 0.9, rotationDeg = 0.0,
                    startMs = 1500L, endMs = midEnd, animClip = "PULSE", trackIndex = 2L
                )
            )
        }
    }

    private fun buildStarterCaptions(stage: StagePreset, durationMs: Long): List<CaptionCue> {
        val midEnd = durationMs.coerceAtLeast(15000L)
        if (stage != StagePreset.STICKMAN_VALLEY) return emptyList()
        val lines = listOf(
            "He pulls all four tires off his getaway car",
            "With the sheriff and deputies right behind him",
            "He rolls onto the railroad tracks and drops in",
            "Steel rims hug the 56½-inch rails — sparks flying!",
            "The sheriff follows on rubber — every tie kicks hard",
            "Then the rails start to hum... Midnight Express!",
            "The sheriff jumps — the river catches him!",
            "He blocked every road, never checked the timetable."
        )
        val step = (midEnd / lines.size).coerceAtLeast(1000L)
        return lines.mapIndexed { idx, text ->
            val start = idx * step
            val end = if (idx == lines.lastIndex) midEnd else (start + step).coerceAtMost(midEnd)
            CaptionCue(id = "cap_${idx + 1}", text = text, startMs = start, endMs = end)
        }
    }
}
