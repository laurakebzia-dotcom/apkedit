package com.example.data

import androidx.annotation.Keep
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
data class StudioProject(
    @DocumentId val id: String = "",
    val userId: String = "",
    val title: String = "",
    val description: String = "",
    val stageId: String = "stickman_valley",
    val durationMs: Long = 10000L,
    val fps: Long = 60L,
    val resolution: String = "1080p",
    val aspectRatio: String = "9:16",
    val lightingPreset: String = "VOLUMETRIC_SUN",
    val cameraPreset: String = "TRACK_RIGHT",
    val actors: List<SceneActor> = emptyList(),
    val captions: List<CaptionCue> = emptyList(),
    val calloutLabel: String = "",
    val engine: String = "THREEJS",
    val code: String = "",
    val ffmpegCrf: Long = 18L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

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
data class RenderJob(
    @DocumentId val id: String = "",
    val userId: String = "",
    val projectId: String = "",
    val projectTitle: String = "",
    val stageId: String = "stickman_valley",
    val resolution: String = "1080p",
    val fps: Long = 60L,
    val codec: String = "H.264",
    val durationMs: Long = 10000L,
    val status: String = "QUEUED",
    val progress: Long = 0L,
    val estimatedSeconds: Long = 30L,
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

const val MAX_DURATION_MS: Long = 90_000L
const val MAX_CODE_CHARS: Int = 16_000

enum class EngineMode(val id: String, val label: String, val badge: String) {
    THREEJS("THREEJS", "Three.js 3D", "3D"),
    REMOTION("REMOTION", "Remotion", "FX"),
    HYPFRAME("HYPFRAME", "Hypframe", "KF"),
    FFMPEG("FFMPEG", "FFmpeg", "MP4");

    companion object {
        fun fromId(id: String): EngineMode =
            entries.firstOrNull { it.id == id } ?: THREEJS
    }
}

val RESOLUTION_OPTIONS = listOf("720p", "1080p", "4K")
val FPS_OPTIONS = listOf(24L, 30L, 60L)
val CODEC_OPTIONS = listOf("H.264", "H.265", "ProRes")
val ASPECT_OPTIONS = listOf("9:16", "16:9", "1:1")

fun outputDimensions(aspectRatio: String, resolution: String): Pair<Int, Int> {
    val base = when (resolution) {
        "4K" -> 1440
        "1080p" -> 1080
        else -> 720
    }
    return when (aspectRatio) {
        "9:16" -> base to (base * 16 / 9)
        "1:1" -> base to base
        else -> (base * 16 / 9) to base
    }
}

fun buildFfmpegCommand(
    title: String,
    fps: Long,
    aspectRatio: String,
    resolution: String,
    codec: String,
    crf: Long = 18L,
    durationMs: Long = 10000L
): String {
    val (w, h) = outputDimensions(aspectRatio, resolution)
    val safeName = title.lowercase().replace(Regex("[^a-z0-9]+"), "_").trim('_').take(24).ifEmpty { "render" }
    val vCodec = when (codec) {
        "H.265" -> "libx265"
        "ProRes" -> "prores_ks -profile:v 3"
        else -> "libx264"
    }
    val secs = (durationMs / 1000.0)
    return "ffmpeg -y -framerate $fps -i frame_%05d.png -t ${String.format("%.1f", secs)} " +
        "-vf \"scale=${w}:${h}:flags=lanczos\" -c:v $vCodec -crf $crf -pix_fmt yuv420p " +
        "-movflags +faststart ${safeName}_${fps}fps.mp4"
}

fun formatTimecode(ms: Long): String {
    val clamped = ms.coerceIn(0L, MAX_DURATION_MS)
    val totalSeconds = clamped / 1000L
    val minutes = totalSeconds / 60L
    val seconds = totalSeconds % 60L
    val hundredths = (clamped % 1000L) / 10L
    return "%02d:%02d.%02d".format(minutes, seconds, hundredths)
}
