package com.example.data

import androidx.annotation.DrawableRes
import androidx.annotation.Keep
import com.example.R
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}

@Keep
@IgnoreExtraProperties
data class CaptionCue(
    val id: String = "",
    val text: String = "",
    val startMs: Long = 0L,
    val endMs: Long = 3000L
) {
    fun toMap(): Map<String, Any> = mapOf(
        "id" to id.take(40),
        "text" to text.trim().take(120),
        "startMs" to startMs.coerceIn(0L, MAX_DURATION_MS - 300L),
        "endMs" to endMs.coerceIn(300L, MAX_DURATION_MS)
    )
}

@Keep
@IgnoreExtraProperties
data class SceneActor(
    val instanceId: String = "",
    val assetId: String = "",
    val name: String = "",
    val category: String = "",
    val kind: String = "CHARACTER",
    val colorHex: String = "#00E5FF",
    val x: Double = 0.5,
    val y: Double = 0.55,
    val z: Double = 0.0,
    val scale: Double = 1.0,
    val rotationDeg: Double = 0.0,
    val startMs: Long = 0L,
    val endMs: Long = 30000L,
    val animClip: String = "IDLE",
    val trackIndex: Long = 0L,
    val expression: String = "NEUTRAL",
    val roleStyle: String = "AUTO"
) {
    fun toMap(): Map<String, Any> = mapOf(
        "instanceId" to instanceId,
        "assetId" to assetId,
        "name" to name.take(80),
        "category" to category.take(48),
        "kind" to if (kind == "ASSET") "ASSET" else "CHARACTER",
        "colorHex" to colorHex,
        "x" to x.coerceIn(0.05, 0.95),
        "y" to y.coerceIn(0.12, 0.90),
        "z" to z.coerceIn(-1.0, 1.0),
        "scale" to scale.coerceIn(0.45, 2.2),
        "rotationDeg" to rotationDeg.coerceIn(-180.0, 180.0),
        "startMs" to startMs.coerceIn(0L, MAX_DURATION_MS - 500L),
        "endMs" to endMs.coerceIn(500L, MAX_DURATION_MS),
        "animClip" to animClip,
        "trackIndex" to trackIndex.coerceIn(0L, 12L),
        "expression" to expression,
        "roleStyle" to roleStyle
    )
}

@Keep
@IgnoreExtraProperties
data class StudioProject(
    @DocumentId val id: String = "",
    val userId: String = "",
    val title: String = "",
    val description: String = "",
    val stageId: String = "stickman_valley",
    val durationMs: Long = 30000L,
    val fps: Long = 60L,
    val resolution: String = "1080p",
    val aspectRatio: String = "9:16",
    val lightingPreset: String = "VOLUMETRIC_SUN",
    val cameraPreset: String = "TRACK_RIGHT",
    val actors: List<SceneActor> = emptyList(),
    val captions: List<CaptionCue> = emptyList(),
    val calloutLabel: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class RenderJob(
    @DocumentId val id: String = "",
    val userId: String = "",
    val projectId: String = "",
    val projectTitle: String = "",
    val stageId: String = "rail_bridge",
    val resolution: String = "1080p",
    val fps: Long = 60L,
    val codec: String = "H.265",
    val durationMs: Long = 60000L,
    val status: String = "QUEUED",
    val progress: Long = 0L,
    val estimatedSeconds: Long = 45L,
    val outputSizeMb: Long = 0L,
    val cloudNodeRegion: String = "asia-southeast1",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val active: Boolean
        get() = status == "QUEUED" || status == "RENDERING"

    val totalFrames: Long
        get() = ((durationMs / 1000.0) * fps).toLong().coerceAtLeast(1L)
}

@Keep
@IgnoreExtraProperties
data class FavoriteAsset(
    @DocumentId val id: String = "",
    val userId: String = "",
    val assetId: String = "",
    val kind: String = "CHARACTER",
    val category: String = "",
    val name: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null
)

const val MAX_DURATION_MS: Long = 90_000L // 1.5 minutes max
const val MAX_ACTORS_PER_SCENE: Int = 24
const val MAX_CAPTIONS_PER_SCENE: Int = 30

enum class StagePreset(
    val id: String,
    val title: String,
    val subtitle: String,
    val defaultLighting: String,
    val defaultCamera: String,
    @DrawableRes val previewRes: Int?
) {
    STICKMAN_VALLEY(
        id = "stickman_valley",
        title = "Stickman Valley",
        subtitle = "2.5D alpine rail • Trestle, tunnel & river",
        defaultLighting = "VOLUMETRIC_SUN",
        defaultCamera = "TRACK_RIGHT",
        previewRes = null
    ),
    RAIL_BRIDGE(
        id = "rail_bridge",
        title = "Viaduct Bridge",
        subtitle = "Misty ravine steel truss • Documentary",
        defaultLighting = "BLUE_HOUR",
        defaultCamera = "DOLLY_IN",
        previewRes = R.drawable.img_stage_rail_bridge_1798639002266
    ),
    ORBITAL_DOCK(
        id = "orbital_dock",
        title = "Orbital Dock",
        subtitle = "Cutaway bay • Zero-G lighting",
        defaultLighting = "VOLUMETRIC_SUN",
        defaultCamera = "ORBIT_SLOW",
        previewRes = R.drawable.img_stage_orbital_dock_1798639002365
    ),
    SUBMARINE_BAY(
        id = "submarine_bay",
        title = "Deep-Sea Bay",
        subtitle = "Titanium hangar • Caustic light",
        defaultLighting = "NOIR_CYAN",
        defaultCamera = "CRANE_UP",
        previewRes = R.drawable.img_stage_submarine_bay_1798639002527
    ),
    CYBER_GRID(
        id = "cyber_grid",
        title = "Blueprint Grid",
        subtitle = "CAD isometric floor • Technical",
        defaultLighting = "STUDIO_WHITE",
        defaultCamera = "ORBIT_SLOW",
        previewRes = null
    ),
    DESERT_MONOLITH(
        id = "desert_monolith",
        title = "Alert Hangar",
        subtitle = "High-contrast amber test chamber",
        defaultLighting = "AMBER_ALERT",
        defaultCamera = "TRACK_RIGHT",
        previewRes = null
    );

    companion object {
        fun fromId(id: String): StagePreset =
            entries.firstOrNull { it.id == id } ?: STICKMAN_VALLEY
    }
}

enum class LightingPreset(val id: String, val label: String) {
    BLUE_HOUR("BLUE_HOUR", "Blue Hour"),
    VOLUMETRIC_SUN("VOLUMETRIC_SUN", "Sun Shaft"),
    AMBER_ALERT("AMBER_ALERT", "Amber Alert"),
    NOIR_CYAN("NOIR_CYAN", "Noir Cyan"),
    STUDIO_WHITE("STUDIO_WHITE", "CAD Neutral");

    companion object {
        fun fromId(id: String): LightingPreset =
            entries.firstOrNull { it.id == id } ?: BLUE_HOUR
    }
}

enum class CameraPreset(val id: String, val label: String) {
    STATIC("STATIC", "Locked"),
    ORBIT_SLOW("ORBIT_SLOW", "Slow Orbit"),
    DOLLY_IN("DOLLY_IN", "Dolly In"),
    CRANE_UP("CRANE_UP", "Crane Up"),
    TRACK_RIGHT("TRACK_RIGHT", "Pan Track");

    companion object {
        fun fromId(id: String): CameraPreset =
            entries.firstOrNull { it.id == id } ?: ORBIT_SLOW
    }
}

val ANIM_CLIPS = listOf(
    "IDLE", "WALK", "RUN", "DRIVE", "WRENCH", "WAVE",
    "LAUGH", "JUMP", "INSPECT", "HOVER", "ROTATE", "PULSE",
    "SPARKS", "SPLASH", "EXPLODE"
)
val CHARACTER_EXPRESSIONS = listOf("NEUTRAL", "SMUG", "LAUGH", "ANGRY", "SHOCKED", "HAPPY")
val STICKMAN_ROLE_STYLES = listOf(
    "AUTO", "OUTLAW", "SHERIFF", "POLICE", "CONDUCTOR",
    "ENGINEER", "ASTRONAUT", "DIVER", "ROBOT",
    "GETAWAY_CAR", "SHERIFF_CAR", "TRAIN",
    "SPARKS", "SPLASH", "EXPLOSION", "GAUGE_CALLOUT"
)
val RESOLUTION_OPTIONS = listOf("720p", "1080p", "4K")
val FPS_OPTIONS = listOf(24L, 30L, 60L)
val CODEC_OPTIONS = listOf("H.264", "H.265", "ProRes")
val ASPECT_OPTIONS = listOf("9:16", "16:9", "1:1")

fun formatTimecode(ms: Long): String {
    val clamped = ms.coerceIn(0L, MAX_DURATION_MS)
    val totalSeconds = clamped / 1000L
    val minutes = totalSeconds / 60L
    val seconds = totalSeconds % 60L
    val hundredths = (clamped % 1000L) / 10L
    return "%02d:%02d.%02d".format(minutes, seconds, hundredths)
}
