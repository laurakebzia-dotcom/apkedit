package com.example.ui.screens

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Cancel
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CloudQueue
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Dns
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.CODEC_OPTIONS
import com.example.data.FPS_OPTIONS
import com.example.data.RESOLUTION_OPTIONS
import com.example.data.RenderJob
import com.example.data.StudioProject
import com.example.data.UiState
import com.example.data.formatTimecode

@Composable
fun CloudRenderScreen(
    projectsState: UiState<List<StudioProject>>,
    renderJobsState: UiState<List<RenderJob>>,
    activeProject: StudioProject?,
    onQueueRender: (project: StudioProject, resolution: String, fps: Long, codec: String) -> Unit,
    onCancelJob: (String) -> Unit,
    onDeleteJob: (String) -> Unit,
    onCreateStarterProject: () -> Unit,
    modifier: Modifier = Modifier
) {
    val projects = (projectsState as? UiState.Success)?.data.orEmpty()
    var selectedProjectId by remember(activeProject?.id, projects.size) {
        mutableStateOf(activeProject?.id ?: projects.firstOrNull()?.id.orEmpty())
    }
    val selectedProject = projects.firstOrNull { it.id == selectedProjectId } ?: activeProject ?: projects.firstOrNull()

    var selectedRes by remember { mutableStateOf("1080p") }
    var selectedFps by remember { mutableLongStateOf(60L) }
    var selectedCodec by remember { mutableStateOf("H.265") }

    val jobs = (renderJobsState as? UiState.Success)?.data.orEmpty()
    val activeCount = jobs.count { it.active }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Cloud Node telemetry banner
        item {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Filled.Dns,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = "CLOUD RENDER QUEUE",
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = MaterialTheme.colorScheme.tertiaryContainer
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(6.dp)
                                        .clip(CircleShape)
                                        .background(MaterialTheme.colorScheme.tertiary)
                                )
                                Spacer(Modifier.width(5.dp))
                                Text(
                                    text = "asia-southeast1",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.tertiary
                                )
                            }
                        }
                    }

                    Text(
                        text = "Jobs persist live in Firestore. Preview worker advances progress telemetry in real time so you can monitor multi-device queue status; final video encoding requires an attached GPU farm worker.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        StatusChip(Icons.Filled.CloudQueue, "$activeCount Active", MaterialTheme.colorScheme.primary)
                        StatusChip(Icons.Filled.CheckCircle, "${jobs.count { it.status == "COMPLETED" }} Done", MaterialTheme.colorScheme.tertiary)
                        StatusChip(Icons.Filled.Speed, "Preview Worker", MaterialTheme.colorScheme.secondary)
                    }
                }
            }
        }

        // Composer card
        item {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "Submit New Render Job",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )

                    if (selectedProject == null) {
                        Text(
                            text = "Create or save a 3D scene before submitting a cloud render job.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Button(onClick = onCreateStarterProject) {
                            Text("Create Starter Scene")
                        }
                    } else {
                        // Project selector chips
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            items(projects, key = { it.id }) { proj ->
                                val active = proj.id == selectedProject.id
                                Surface(
                                    onClick = { selectedProjectId = proj.id },
                                    shape = RoundedCornerShape(8.dp),
                                    color = if (active) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant,
                                    border = if (active) BorderStroke(1.dp, MaterialTheme.colorScheme.primary) else null
                                ) {
                                    Text(
                                        text = proj.title,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 12.dp),
                                        maxLines = 1
                                    )
                                }
                            }
                        }

                        // Resolution / FPS / Codec selectors
                        RenderOptionRow("Resolution", RESOLUTION_OPTIONS, selectedRes) { selectedRes = it }
                        RenderOptionRow("Frame Rate", FPS_OPTIONS.map { "${it} FPS" }, "$selectedFps FPS") { label ->
                            selectedFps = label.substringBefore(" ").toLongOrNull() ?: 60L
                        }
                        RenderOptionRow("Codec", CODEC_OPTIONS, selectedCodec) { selectedCodec = it }

                        val totalFrames = ((selectedProject.durationMs / 1000.0) * selectedFps).toLong()
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "Output: ${formatTimecode(selectedProject.durationMs)} • $totalFrames frames",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = "$selectedRes $selectedCodec",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.secondary
                            )
                        }

                        Button(
                            onClick = { onQueueRender(selectedProject, selectedRes, selectedFps, selectedCodec) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(50.dp)
                                .testTag("submit_render_job_btn"),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Icon(Icons.Filled.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("Queue Cloud Render", style = MaterialTheme.typography.labelLarge)
                        }
                    }
                }
            }
        }

        // Queue history header
        item {
            Text(
                text = "Render History",
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onBackground
            )
        }

        when (renderJobsState) {
            is UiState.Loading -> {
                item {
                    Box(modifier = Modifier.fillMaxWidth().height(120.dp), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                    }
                }
            }
            is UiState.Error -> {
                item {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.errorContainer,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = renderJobsState.message,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier.padding(14.dp)
                        )
                    }
                }
            }
            is UiState.Success -> {
                if (renderJobsState.data.isEmpty()) {
                    item {
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = MaterialTheme.colorScheme.surface,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = "No render jobs queued yet. Pick a scene above and click Queue Cloud Render.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(20.dp)
                            )
                        }
                    }
                } else {
                    items(renderJobsState.data, key = { it.id }) { job ->
                        RenderJobCard(
                            job = job,
                            onCancel = { onCancelJob(job.id) },
                            onDelete = { onDeleteJob(job.id) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun RenderOptionRow(
    label: String,
    options: List<String>,
    selected: String,
    onSelect: (String) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            options.forEach { option ->
                val active = option == selected
                Surface(
                    onClick = { onSelect(option) },
                    shape = RoundedCornerShape(8.dp),
                    color = if (active) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surfaceVariant,
                    border = if (active) BorderStroke(1.dp, MaterialTheme.colorScheme.secondary) else null
                ) {
                    Text(
                        text = option,
                        style = MaterialTheme.typography.labelSmall,
                        color = if (active) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun StatusChip(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    color: Color
) {
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = color.copy(alpha = 0.14f)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(icon, contentDescription = null, tint = color, modifier = Modifier.size(13.dp))
            Spacer(Modifier.width(5.dp))
            Text(text = label, style = MaterialTheme.typography.labelSmall, color = color)
        }
    }
}

@Composable
private fun RenderJobCard(
    job: RenderJob,
    onCancel: () -> Unit,
    onDelete: () -> Unit
) {
    val animatedProgress by animateFloatAsState(
        targetValue = (job.progress.toFloat() / 100f).coerceIn(0f, 1f),
        label = "render_progress"
    )
    val statusColor = when (job.status) {
        "COMPLETED" -> MaterialTheme.colorScheme.tertiary
        "RENDERING" -> MaterialTheme.colorScheme.primary
        "QUEUED" -> MaterialTheme.colorScheme.secondary
        else -> MaterialTheme.colorScheme.error
    }

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, if (job.active) statusColor.copy(alpha = 0.55f) else MaterialTheme.colorScheme.outline),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("render_job_${job.id}")
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = job.projectTitle,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    val stageLabel = when (job.stageId) {
                        "code_canvas" -> "Code Studio"
                        "stickman_valley" -> "Stickman Valley"
                        "rail_bridge" -> "Rail Bridge"
                        "orbital_dock" -> "Orbital Dock"
                        "submarine_bay" -> "Submarine Bay"
                        "cyber_grid" -> "Cyber Grid"
                        else -> "Canvas"
                    }
                    Text(
                        text = "$stageLabel • ${job.resolution} ${job.fps}FPS • ${job.codec}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = statusColor.copy(alpha = 0.16f)
                ) {
                    Text(
                        text = "${job.status} ${job.progress}%",
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                        color = statusColor,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }

            LinearProgressIndicator(
                progress = { animatedProgress },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(6.dp)
                    .clip(RoundedCornerShape(3.dp)),
                color = statusColor,
                trackColor = MaterialTheme.colorScheme.surfaceVariant
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "${job.totalFrames} frames • ~${job.outputSizeMb} MB • ${job.cloudNodeRegion}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row {
                    if (job.active) {
                        IconButton(onClick = onCancel, modifier = Modifier.testTag("cancel_job_${job.id}")) {
                            Icon(Icons.Filled.Cancel, contentDescription = "Cancel render job", tint = MaterialTheme.colorScheme.secondary)
                        }
                    } else {
                        IconButton(onClick = onDelete, modifier = Modifier.testTag("delete_job_${job.id}")) {
                            Icon(Icons.Filled.DeleteOutline, contentDescription = "Delete render record", tint = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
        }
    }
}
