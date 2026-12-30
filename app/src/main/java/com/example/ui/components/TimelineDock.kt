package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Forward5
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.example.data.StudioProject
import com.example.data.formatTimecode
import kotlin.math.roundToInt

@Composable
fun TimelineDock(
    project: StudioProject,
    selectedActorId: String?,
    playheadMs: Long,
    isPlaying: Boolean,
    loopEnabled: Boolean,
    onTogglePlayback: () -> Unit,
    onToggleLoop: () -> Unit,
    onSeek: (Long) -> Unit,
    onSelectActor: (String) -> Unit,
    onDurationChange: (Long) -> Unit,
    modifier: Modifier = Modifier
) {
    val maxMs = project.durationMs.coerceAtLeast(1000L)
    val durationPresets = listOf(15000L, 30000L, 60000L, 90000L)

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
    ) {
        Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)) {
            // Transport controls row
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = { onSeek(0L) },
                        modifier = Modifier.testTag("timeline_rewind_btn")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.SkipPrevious,
                            contentDescription = "Rewind to start",
                            tint = MaterialTheme.colorScheme.onSurface
                        )
                    }
                    Surface(
                        onClick = onTogglePlayback,
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.testTag("timeline_play_btn")
                    ) {
                        Box(
                            modifier = Modifier.size(48.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = if (isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                                contentDescription = if (isPlaying) "Pause timeline" else "Play timeline",
                                tint = MaterialTheme.colorScheme.onPrimary,
                                modifier = Modifier.size(24.dp)
                            )
                        }
                    }
                    IconButton(
                        onClick = { onSeek((playheadMs + 5000L).coerceAtMost(maxMs)) },
                        modifier = Modifier.testTag("timeline_forward_btn")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Forward5,
                            contentDescription = "Jump forward 5 seconds",
                            tint = MaterialTheme.colorScheme.onSurface
                        )
                    }
                    IconButton(
                        onClick = onToggleLoop,
                        modifier = Modifier.testTag("timeline_loop_btn")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Repeat,
                            contentDescription = "Toggle loop playback",
                            tint = if (loopEnabled) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                // Duration cap pill selector (max 90s / 1.5 min)
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    durationPresets.forEach { presetMs ->
                        val active = project.durationMs == presetMs
                        Surface(
                            onClick = { onDurationChange(presetMs) },
                            shape = RoundedCornerShape(8.dp),
                            color = if (active) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surfaceVariant,
                            border = if (active) BorderStroke(1.dp, MaterialTheme.colorScheme.secondary) else null,
                            modifier = Modifier.testTag("duration_${presetMs / 1000}s")
                        ) {
                            Text(
                                text = "${presetMs / 1000}s",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (active) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 12.dp)
                            )
                        }
                    }
                }
            }

            Spacer(Modifier.height(6.dp))

            // Timecode ruler + scrubber track
            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(26.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(MaterialTheme.colorScheme.background)
                    .pointerInput(maxMs) {
                        detectTapGestures { offset ->
                            val frac = (offset.x / size.width.toFloat().coerceAtLeast(1f)).coerceIn(0f, 1f)
                            onSeek((frac * maxMs).toLong())
                        }
                    }
                    .pointerInput(maxMs) {
                        detectHorizontalDragGestures { change, _ ->
                            change.consume()
                            val frac = (change.position.x / size.width.toFloat().coerceAtLeast(1f)).coerceIn(0f, 1f)
                            onSeek((frac * maxMs).toLong())
                        }
                    }
                    .testTag("timeline_scrubber")
            ) {
                val trackW = constraints.maxWidth.toFloat().coerceAtLeast(1f)
                val progress = (playheadMs.toFloat() / maxMs.toFloat()).coerceIn(0f, 1f)

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 6.dp, vertical = 5.dp),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    val ticks = 4
                    for (i in 0..ticks) {
                        val msLabel = (maxMs * i / ticks) / 1000L
                        Text(
                            text = "${msLabel}s",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f)
                        )
                    }
                }

                // Active progress tint
                Box(
                    modifier = Modifier
                        .fillMaxHeight()
                        .fillMaxWidth(progress)
                        .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.16f))
                )

                // Playhead vertical needle
                Box(
                    modifier = Modifier
                        .offset { IntOffset((progress * (trackW - 6f)).roundToInt(), 0) }
                        .width(3.dp)
                        .fillMaxHeight()
                        .background(MaterialTheme.colorScheme.secondary)
                )
            }

            Spacer(Modifier.height(6.dp))

            // Multi-track actor clips
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(92.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                if (project.actors.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(64.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "Drop characters or 3D assets to populate timeline tracks",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                } else {
                    project.actors.forEach { actor ->
                        val isSelected = actor.instanceId == selectedActorId
                        val accent = parseSafeColor(actor.colorHex, MaterialTheme.colorScheme.primary)
                        val startFrac = (actor.startMs.toFloat() / maxMs.toFloat()).coerceIn(0f, 0.96f)
                        val endFrac = (actor.endMs.toFloat() / maxMs.toFloat()).coerceIn(startFrac + 0.04f, 1f)

                        BoxWithConstraints(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(26.dp)
                                .clip(RoundedCornerShape(6.dp))
                                .background(
                                    if (isSelected) MaterialTheme.colorScheme.surfaceContainerHigh
                                    else MaterialTheme.colorScheme.background.copy(alpha = 0.7f)
                                )
                                .clickable { onSelectActor(actor.instanceId) }
                        ) {
                            val totalPx = constraints.maxWidth.toFloat()
                            val barLeft = (startFrac * totalPx).roundToInt()
                            val barWidthDp = (maxWidth * (endFrac - startFrac)).coerceAtLeast(36.dp)

                            Surface(
                                modifier = Modifier
                                    .offset { IntOffset(barLeft, 2) }
                                    .width(barWidthDp)
                                    .height(22.dp),
                                shape = RoundedCornerShape(5.dp),
                                color = accent.copy(alpha = if (isSelected) 0.36f else 0.22f),
                                border = BorderStroke(
                                    if (isSelected) 1.5.dp else 1.dp,
                                    if (isSelected) Color.White else accent.copy(alpha = 0.75f)
                                )
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "${actor.name} • ${actor.animClip}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = Color.White,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                }
            }
            Text(
                text = "MAX 01:30.00 • ${formatTimecode(playheadMs)}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier
                    .align(Alignment.End)
                    .padding(top = 4.dp)
            )
        }
    }
}
