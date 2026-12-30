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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.data.SceneActor
import com.example.data.StagePreset
import com.example.data.StudioProject
import com.example.data.formatTimecode
import com.example.render.StickmanSceneRenderer
import kotlin.math.hypot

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
    val context = LocalContext.current
    val stage = remember(project.stageId) { StagePreset.fromId(project.stageId) }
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
        // Unified native Canvas drawing the exact 2.5D/3D stickman world exported to MP4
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
            drawIntoCanvas { canvas ->
                StickmanSceneRenderer.renderFrame(
                    canvas = canvas.nativeCanvas,
                    width = size.width.toInt().coerceAtLeast(1),
                    height = size.height.toInt().coerceAtLeast(1),
                    project = project,
                    playheadMs = playheadMs,
                    isPlaying = isPlaying,
                    selectedActorId = selectedActorId,
                    context = context,
                    showHud = false,
                    showAspectGuide = true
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
                        text = if (isPlaying) "PLAY 2.5D" else "EDIT • DRAG",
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
