package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.data.AssetCatalog
import com.example.data.CameraPreset
import com.example.data.LightingPreset
import com.example.data.SceneActor
import com.example.data.StagePreset
import com.example.data.StudioProject
import com.example.data.formatTimecode
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

@Composable
fun StudioStageCanvas(
    project: StudioProject,
    selectedActorId: String?,
    playheadMs: Long,
    isPlaying: Boolean,
    onSelectActor: (String?) -> Unit,
    onMoveActor: (String, Double, Double) -> Unit,
    modifier: Modifier = Modifier
) {
    val stage = remember(project.stageId) { StagePreset.fromId(project.stageId) }
    val lighting = remember(project.lightingPreset) { LightingPreset.fromId(project.lightingPreset) }
    val camera = remember(project.cameraPreset) { CameraPreset.fromId(project.cameraPreset) }

    val progress = if (project.durationMs > 0) (playheadMs.toFloat() / project.durationMs).coerceIn(0f, 1f) else 0f
    val camScale = when (camera) {
        CameraPreset.DOLLY_IN -> 1.0f + progress * 0.14f
        CameraPreset.ORBIT_SLOW -> 1.06f
        CameraPreset.CRANE_UP -> 1.08f - progress * 0.06f
        CameraPreset.TRACK_RIGHT -> 1.08f
        CameraPreset.STATIC -> 1.0f
    }
    val camTx = when (camera) {
        CameraPreset.ORBIT_SLOW -> sin(progress * 2f * PI.toFloat()) * 16f
        CameraPreset.TRACK_RIGHT -> (progress - 0.5f) * -28f
        else -> 0f
    }
    val camTy = when (camera) {
        CameraPreset.CRANE_UP -> (progress - 0.5f) * 20f
        else -> 0f
    }

    var draggingActorId by remember { mutableStateOf<String?>(null) }

    val primary = MaterialTheme.colorScheme.primary
    val secondary = MaterialTheme.colorScheme.secondary

    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(Color(0xFF070A10))
            .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(18.dp))
            .testTag("studio_stage_canvas")
    ) {
        val previewPainter = if (LocalInspectionMode.current && stage.previewRes != null) {
            painterResource(stage.previewRes)
        } else null

        // Background 3D cutaway stage image or procedural blueprint chamber
        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    scaleX = camScale
                    scaleY = camScale
                    translationX = camTx
                    translationY = camTy
                }
        ) {
            if (stage.previewRes != null) {
                AsyncImage(
                    model = stage.previewRes,
                    contentDescription = stage.title,
                    placeholder = previewPainter,
                    error = previewPainter,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                val bgColors = if (stage == StagePreset.DESERT_MONOLITH) {
                    listOf(Color(0xFF2B1805), Color(0xFF140D08), Color(0xFF0B0E14))
                } else {
                    listOf(Color(0xFF0D2136), Color(0xFF0A1422), Color(0xFF070A10))
                }
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Brush.verticalGradient(bgColors))
                )
            }
        }

        // Lighting grade & volumetric beam overlay
        val lightingOverlay = when (lighting) {
            LightingPreset.BLUE_HOUR -> Color(0x280078D4)
            LightingPreset.VOLUMETRIC_SUN -> Color(0x24FFB300)
            LightingPreset.AMBER_ALERT -> Color(0x36FF6F00)
            LightingPreset.NOIR_CYAN -> Color(0x3200E5FF)
            LightingPreset.STUDIO_WHITE -> Color(0x1EE2E8F0)
        }
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(lightingOverlay)
        )

        // Interactive Canvas: isometric floor grid + draggable 3D actors + cinema guides
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(project.actors, playheadMs) {
                    detectTapGestures { offset ->
                        val w = size.width.toFloat().coerceAtLeast(1f)
                        val h = size.height.toFloat().coerceAtLeast(1f)
                        val hit = findHitActor(project.actors, offset.x, offset.y, w, h, playheadMs)
                        onSelectActor(hit?.instanceId)
                    }
                }
                .pointerInput(project.actors, playheadMs) {
                    detectDragGestures(
                        onDragStart = { start ->
                            val w = size.width.toFloat().coerceAtLeast(1f)
                            val h = size.height.toFloat().coerceAtLeast(1f)
                            val hit = findHitActor(project.actors, start.x, start.y, w, h, playheadMs)
                            draggingActorId = hit?.instanceId ?: selectedActorId
                            if (hit != null) {
                                onSelectActor(hit.instanceId)
                            }
                        },
                        onDragEnd = { draggingActorId = null },
                        onDragCancel = { draggingActorId = null },
                        onDrag = { change, dragAmount ->
                            val id = draggingActorId ?: return@detectDragGestures
                            val actor = project.actors.firstOrNull { it.instanceId == id } ?: return@detectDragGestures
                            change.consume()
                            val w = size.width.toFloat().coerceAtLeast(1f)
                            val h = size.height.toFloat().coerceAtLeast(1f)
                            val nextX = actor.x + (dragAmount.x / w)
                            val nextY = actor.y + (dragAmount.y / h)
                            onMoveActor(id, nextX, nextY)
                        }
                    )
                }
        ) {
            val w = size.width
            val h = size.height

            // Volumetric sunlight shaft
            if (lighting == LightingPreset.VOLUMETRIC_SUN || lighting == LightingPreset.AMBER_ALERT) {
                val beamColor = if (lighting == LightingPreset.AMBER_ALERT) secondary else Color(0xFFFFE082)
                drawRect(
                    brush = Brush.linearGradient(
                        colors = listOf(beamColor.copy(alpha = 0.24f), Color.Transparent),
                        start = Offset(w * 0.72f, 0f),
                        end = Offset(w * 0.30f, h * 0.85f)
                    ),
                    size = size
                )
            }

            // Isometric perspective ground grid
            val gridColor = primary.copy(alpha = if (stage == StagePreset.CYBER_GRID) 0.35f else 0.20f)
            val horizonY = h * 0.40f
            for (i in 0..7) {
                val t = i / 7f
                val y = horizonY + (h - horizonY) * (t * t)
                drawLine(gridColor, Offset(0f, y), Offset(w, y), strokeWidth = 1.2f)
            }
            for (i in -5..5) {
                drawLine(
                    gridColor,
                    Offset(w / 2f + i * (w * 0.035f), horizonY),
                    Offset(w / 2f + i * (w * 0.16f), h),
                    strokeWidth = 1.2f
                )
            }

            // Render actors sorted back-to-front by Y depth
            val tSec = playheadMs / 1000f
            project.actors.sortedBy { it.y }.forEach { actor ->
                val isVisibleNow = playheadMs in actor.startMs..actor.endMs
                val isSelected = actor.instanceId == selectedActorId
                if (!isVisibleNow && !isSelected) return@forEach

                val alpha = if (isVisibleNow) 1f else 0.34f
                val animOffsetY = when (actor.animClip) {
                    "HOVER" -> sin(tSec * 2.8f + actor.x.toFloat() * 5f) * 8f
                    "WALK" -> if (isPlaying) kotlin.math.abs(sin(tSec * 7f)) * -5f else 0f
                    "WAVE" -> if (isPlaying) sin(tSec * 4f) * -3f else 0f
                    else -> 0f
                }
                val animOffsetX = when (actor.animClip) {
                    "DRIVE" -> if (isPlaying) sin(tSec * 1.1f) * 18f else 0f
                    else -> 0f
                }
                val animRot = when (actor.animClip) {
                    "ROTATE" -> if (isPlaying) (tSec * 36f) % 360f else 0f
                    else -> 0f
                }

                val cx = (actor.x.toFloat() * w) + animOffsetX
                val cy = (actor.y.toFloat() * h) + animOffsetY
                val depthFactor = (0.72f + actor.y.toFloat() * 0.56f)
                val s = (actor.scale.toFloat() * depthFactor) * (minOf(w, h) * 0.135f)
                val accent = parseSafeColor(actor.colorHex, primary).copy(alpha = alpha)
                val shapeCode = AssetCatalog.findById(actor.assetId)?.shapeCode ?: 0

                // Drop shadow
                drawOval(
                    color = Color.Black.copy(alpha = 0.52f * alpha),
                    topLeft = Offset(cx - s * 0.65f, cy - s * 0.16f + (if (actor.animClip == "HOVER") 8f else 0f)),
                    size = Size(s * 1.3f, s * 0.32f)
                )

                // Selection HUD reticle
                if (isSelected) {
                    drawOval(
                        color = primary,
                        topLeft = Offset(cx - s * 0.92f, cy - s * 0.30f),
                        size = Size(s * 1.84f, s * 0.60f),
                        style = Stroke(
                            width = 3f,
                            pathEffect = PathEffect.dashPathEffect(floatArrayOf(12f, 8f), tSec * 25f)
                        )
                    )
                    drawLine(
                        color = secondary.copy(alpha = 0.8f),
                        start = Offset(cx, cy - s * 1.75f),
                        end = Offset(cx, cy + s * 0.35f),
                        strokeWidth = 1.6f,
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 6f), 0f)
                    )
                }

                translate(left = cx, top = cy) {
                    rotate(degrees = actor.rotationDeg.toFloat() + animRot, pivot = Offset(0f, -s * 0.65f)) {
                        if (actor.kind == "CHARACTER") {
                            drawStylizedCharacter(0f, 0f, s, accent, shapeCode)
                        } else {
                            drawStylizedAsset(0f, 0f, s, accent, shapeCode)
                        }
                    }
                }
            }

            // Cinema aspect ratio guide frame
            if (project.aspectRatio == "9:16" || project.aspectRatio == "1:1") {
                val frameW = if (project.aspectRatio == "9:16") h * (9f / 16f) else h * 0.92f
                val left = ((w - frameW) / 2f).coerceAtLeast(0f)
                drawRect(Color.Black.copy(alpha = 0.50f), Offset.Zero, Size(left, h))
                drawRect(Color.Black.copy(alpha = 0.50f), Offset(left + frameW, 0f), Size(w - (left + frameW), h))
                drawRect(
                    color = primary.copy(alpha = 0.7f),
                    topLeft = Offset(left, 2f),
                    size = Size(frameW.coerceAtMost(w), h - 4f),
                    style = Stroke(width = 2f)
                )
            }
        }

        // Top HUD telemetry bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.TopCenter)
                .padding(horizontal = 12.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = Color(0xCC0B0E14)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(7.dp)
                            .clip(CircleShape)
                            .background(if (isPlaying) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.tertiary)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = if (isPlaying) "PLAY" else "EDIT • DRAG",
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White
                    )
                }
            }
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = Color(0xCC0B0E14)
            ) {
                Text(
                    text = "${project.resolution} • ${project.fps}FPS • ${project.aspectRatio}",
                    style = MaterialTheme.typography.labelSmall,
                    color = primary,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                )
            }
        }

        // Bottom HUD timecode + actor count
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.BottomCenter)
                .padding(horizontal = 12.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(
                shape = RoundedCornerShape(6.dp),
                color = Color(0xCC0B0E14)
            ) {
                Text(
                    text = "${stage.title} • ${project.actors.size} actors",
                    style = MaterialTheme.typography.labelSmall,
                    color = Color.White.copy(alpha = 0.88f),
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                )
            }
            Surface(
                shape = RoundedCornerShape(6.dp),
                color = Color(0xCC0B0E14)
            ) {
                Text(
                    text = "${formatTimecode(playheadMs)} / ${formatTimecode(project.durationMs)}",
                    style = MaterialTheme.typography.labelSmall,
                    color = secondary,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                )
            }
        }
    }
}

private fun findHitActor(
    actors: List<SceneActor>,
    touchX: Float,
    touchY: Float,
    width: Float,
    height: Float,
    playheadMs: Long
): SceneActor? {
    val visible = actors.filter { playheadMs in it.startMs..it.endMs }
        .sortedByDescending { it.y }
    val hitRadius = minOf(width, height) * 0.16f
    return visible.firstOrNull { actor ->
        val cx = actor.x.toFloat() * width
        val cy = actor.y.toFloat() * height - (hitRadius * 0.35f)
        hypot(touchX - cx, touchY - cy) <= hitRadius
    }
}
