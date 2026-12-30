package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CloudQueue
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.MovieCreation
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.ViewInAr
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.data.AssetCatalog
import com.example.data.StagePreset
import com.example.data.StudioProject
import com.example.data.UiState
import com.example.data.formatTimecode

@Composable
fun ProjectsScreen(
    projectsState: UiState<List<StudioProject>>,
    activeRenderCount: Int,
    onOpenProject: (StudioProject) -> Unit,
    onCreateProject: (title: String, desc: String, stage: StagePreset, durationMs: Long) -> Unit,
    onDeleteProject: (String) -> Unit,
    onOpenVault: () -> Unit,
    onOpenRender: () -> Unit,
    modifier: Modifier = Modifier
) {
    var showCreateDialog by remember { mutableStateOf(false) }
    var presetForDialog by remember { mutableStateOf(StagePreset.RAIL_BRIDGE) }
    var projectPendingDelete by remember { mutableStateOf<StudioProject?>(null) }

    Box(modifier = modifier.fillMaxSize()) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 96.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Studio metrics strip
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    MetricTile(
                        value = "${AssetCatalog.TOTAL_CHARACTERS}",
                        label = "Characters",
                        accent = MaterialTheme.colorScheme.primary,
                        modifier = Modifier
                            .weight(1f)
                            .clickable(onClick = onOpenVault)
                    )
                    MetricTile(
                        value = "${AssetCatalog.TOTAL_ASSETS}",
                        label = "3D Assets",
                        accent = MaterialTheme.colorScheme.secondary,
                        modifier = Modifier
                            .weight(1f)
                            .clickable(onClick = onOpenVault)
                    )
                    MetricTile(
                        value = if (activeRenderCount > 0) "$activeRenderCount LIVE" else "01:30",
                        label = if (activeRenderCount > 0) "Cloud Jobs" else "Max Length",
                        accent = if (activeRenderCount > 0) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier
                            .weight(1f)
                            .clickable(onClick = onOpenRender)
                    )
                }
            }

            // Stage templates carousel
            item {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Start From 3D Stage",
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                        Text(
                            text = "1-TAP CUTAWAY",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.secondary
                        )
                    }
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        items(StagePreset.entries.filter { it == StagePreset.STICKMAN_VALLEY || it.previewRes != null }) { preset ->
                            StageTemplateCard(
                                preset = preset,
                                onClick = {
                                    presetForDialog = preset
                                    showCreateDialog = true
                                }
                            )
                        }
                    }
                }
            }

            // Cloud projects header
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Your Cloud Scenes",
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    if (projectsState is UiState.Success) {
                        Text(
                            text = "${projectsState.data.size} synced",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }

            when (projectsState) {
                is UiState.Loading -> {
                    item {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(160.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                        }
                    }
                }
                is UiState.Error -> {
                    item {
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = MaterialTheme.colorScheme.errorContainer,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = projectsState.message,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onErrorContainer,
                                modifier = Modifier.padding(16.dp)
                            )
                        }
                    }
                }
                is UiState.Success -> {
                    if (projectsState.data.isEmpty()) {
                        item {
                            EmptyProjectsCard(
                                onCreateStarter = {
                                    onCreateProject(
                                        "Getaway Car On Train Tracks",
                                        "2.5D stickman story with outlaw, sheriff, sparks & Midnight Express.",
                                        StagePreset.STICKMAN_VALLEY,
                                        30000L
                                    )
                                }
                            )
                        }
                    } else {
                        items(projectsState.data, key = { it.id }) { project ->
                            ProjectCard(
                                project = project,
                                onOpen = { onOpenProject(project) },
                                onDelete = { projectPendingDelete = project }
                            )
                        }
                    }
                }
            }
        }

        FloatingActionButton(
            onClick = {
                presetForDialog = StagePreset.STICKMAN_VALLEY
                showCreateDialog = true
            },
            containerColor = MaterialTheme.colorScheme.primary,
            contentColor = MaterialTheme.colorScheme.onPrimary,
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(16.dp)
                .testTag("new_project_fab")
        ) {
            Icon(Icons.Filled.Add, contentDescription = "Create new 3D animation project")
        }
    }

    if (showCreateDialog) {
        CreateProjectDialog(
            initialStage = presetForDialog,
            onDismiss = { showCreateDialog = false },
            onConfirm = { title, desc, stage, durationMs ->
                showCreateDialog = false
                onCreateProject(title, desc, stage, durationMs)
            }
        )
    }

    projectPendingDelete?.let { target ->
        AlertDialog(
            onDismissRequest = { projectPendingDelete = null },
            title = { Text("Delete scene?") },
            text = { Text("\"${target.title}\" will be permanently removed from your cloud studio.") },
            confirmButton = {
                Button(onClick = {
                    onDeleteProject(target.id)
                    projectPendingDelete = null
                }) {
                    Text("Delete")
                }
            },
            dismissButton = {
                TextButton(onClick = { projectPendingDelete = null }) {
                    Text("Cancel")
                }
            }
        )
    }
}

@Composable
private fun MetricTile(
    value: String,
    label: String,
    accent: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
    ) {
        Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 12.dp)) {
            Text(
                text = value,
                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                color = accent,
                maxLines = 1
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun StageTemplateCard(
    preset: StagePreset,
    onClick: () -> Unit
) {
    val previewPainter = if (LocalInspectionMode.current && preset.previewRes != null) {
        painterResource(preset.previewRes)
    } else null

    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        modifier = Modifier
            .width(236.dp)
            .testTag("template_${preset.id}")
    ) {
        Column {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(16f / 9f)
            ) {
                if (preset.previewRes != null) {
                    AsyncImage(
                        model = preset.previewRes,
                        contentDescription = preset.title,
                        placeholder = previewPainter,
                        error = previewPainter,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    androidx.compose.foundation.Canvas(modifier = Modifier.fillMaxSize()) {
                        drawIntoCanvas { c ->
                            com.example.render.StickmanSceneRenderer.renderFrame(
                                canvas = c.nativeCanvas,
                                width = size.width.toInt().coerceAtLeast(1),
                                height = size.height.toInt().coerceAtLeast(1),
                                project = StudioProject(
                                    stageId = preset.id,
                                    durationMs = 30000L,
                                    aspectRatio = "16:9",
                                    lightingPreset = preset.defaultLighting,
                                    cameraPreset = preset.defaultCamera,
                                    actors = listOf(
                                        com.example.data.SceneActor(
                                            kind = "ASSET", roleStyle = "GETAWAY_CAR",
                                            x = 0.45, y = 0.72, scale = 1.18, colorHex = "#FBC02D",
                                            startMs = 0L, endMs = 30000L
                                        ),
                                        com.example.data.SceneActor(
                                            kind = "CHARACTER", roleStyle = "OUTLAW",
                                            x = 0.24, y = 0.76, scale = 1.05, animClip = "WRENCH",
                                            expression = "SMUG", colorHex = "#E53935",
                                            startMs = 0L, endMs = 30000L
                                        ),
                                        com.example.data.SceneActor(
                                            kind = "CHARACTER", roleStyle = "SHERIFF",
                                            x = 0.78, y = 0.72, scale = 1.02, animClip = "LAUGH",
                                            expression = "LAUGH", colorHex = "#D87A3C",
                                            startMs = 0L, endMs = 30000L
                                        )
                                    )
                                ),
                                playheadMs = 4000L,
                                isPlaying = true
                            )
                        }
                    }
                }
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                listOf(Color.Transparent, Color(0xCC0B0E14))
                            )
                        )
                )
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = if (preset == StagePreset.STICKMAN_VALLEY) {
                        MaterialTheme.colorScheme.secondary
                    } else {
                        MaterialTheme.colorScheme.primary.copy(alpha = 0.9f)
                    },
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(8.dp)
                ) {
                    Text(
                        text = if (preset == StagePreset.STICKMAN_VALLEY) "2.5D • 60FPS" else "HD 3D",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (preset == StagePreset.STICKMAN_VALLEY) Color.Black else MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                }
            }
            Column(modifier = Modifier.padding(12.dp)) {
                Text(
                    text = preset.title,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1
                )
                Text(
                    text = preset.subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun ProjectCard(
    project: StudioProject,
    onOpen: () -> Unit,
    onDelete: () -> Unit
) {
    val stage = StagePreset.fromId(project.stageId)
    val previewPainter = if (LocalInspectionMode.current && stage.previewRes != null) {
        painterResource(stage.previewRes)
    } else null

    Surface(
        onClick = onOpen,
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("project_card_${project.id}")
    ) {
        Row(
            modifier = Modifier.padding(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .width(104.dp)
                    .aspectRatio(16f / 10f)
                    .clip(RoundedCornerShape(10.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant)
            ) {
                if (stage.previewRes != null) {
                    AsyncImage(
                        model = stage.previewRes,
                        contentDescription = project.title,
                        placeholder = previewPainter,
                        error = previewPainter,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                } else if (stage == StagePreset.STICKMAN_VALLEY) {
                    androidx.compose.foundation.Canvas(modifier = Modifier.fillMaxSize()) {
                        drawIntoCanvas { c ->
                            com.example.render.StickmanSceneRenderer.renderFrame(
                                canvas = c.nativeCanvas,
                                width = size.width.toInt().coerceAtLeast(1),
                                height = size.height.toInt().coerceAtLeast(1),
                                project = project.copy(captions = emptyList(), calloutLabel = ""),
                                playheadMs = 2000L,
                                isPlaying = false
                            )
                        }
                    }
                } else {
                    Icon(
                        imageVector = Icons.Filled.ViewInAr,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.align(Alignment.Center)
                    )
                }
            }

            Spacer(Modifier.width(12.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = project.title,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = "${stage.title} • ${project.actors.size} actors",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1
                )
                Spacer(Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    SmallSpecBadge(formatTimecode(project.durationMs).substringBefore('.'), MaterialTheme.colorScheme.secondary)
                    SmallSpecBadge("${project.resolution} ${project.fps}", MaterialTheme.colorScheme.primary)
                }
            }

            IconButton(
                onClick = onDelete,
                modifier = Modifier.testTag("delete_project_${project.id}")
            ) {
                Icon(
                    imageVector = Icons.Filled.DeleteOutline,
                    contentDescription = "Delete project",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun SmallSpecBadge(text: String, color: Color) {
    Surface(
        shape = RoundedCornerShape(6.dp),
        color = color.copy(alpha = 0.14f)
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            color = color,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
        )
    }
}

@Composable
private fun EmptyProjectsCard(onCreateStarter: () -> Unit) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.primaryContainer
            ) {
                Icon(
                    imageVector = Icons.Filled.MovieCreation,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier
                        .padding(14.dp)
                        .size(28.dp)
                )
            }
            Spacer(Modifier.height(12.dp))
            Text(
                text = "Create 2.5D Stickman Videos",
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = "Start with our alpine rail valley story pack — expressive stickman rigs, vintage getaway truck, Midnight Express, sparks VFX, bold subtitles, and 60 FPS MP4 export.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(16.dp))
            Button(
                onClick = onCreateStarter,
                modifier = Modifier.testTag("create_starter_project_btn")
            ) {
                Icon(Icons.Filled.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("Launch Getaway Tracks (2.5D)")
            }
        }
    }
}

@Composable
private fun CreateProjectDialog(
    initialStage: StagePreset,
    onDismiss: () -> Unit,
    onConfirm: (title: String, desc: String, stage: StagePreset, durationMs: Long) -> Unit
) {
    var title by remember { mutableStateOf("${initialStage.title} Episode") }
    var description by remember { mutableStateOf("Stylized 3D engineering documentary cutaway.") }
    var selectedStage by remember { mutableStateOf(initialStage) }
    var durationSeconds by remember { mutableFloatStateOf(60f) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("New 3D Scene") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = title,
                    onValueChange = { if (it.length <= 80) title = it },
                    label = { Text("Scene Title") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("new_project_title_input")
                )
                OutlinedTextField(
                    value = description,
                    onValueChange = { if (it.length <= 280) description = it },
                    label = { Text("Director Notes") },
                    maxLines = 2,
                    modifier = Modifier.fillMaxWidth()
                )
                Text(
                    text = "Stage Preset",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurface
                )
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(StagePreset.entries) { preset ->
                        val active = preset == selectedStage
                        Surface(
                            onClick = { selectedStage = preset },
                            shape = RoundedCornerShape(8.dp),
                            color = if (active) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant,
                            border = if (active) BorderStroke(1.dp, MaterialTheme.colorScheme.primary) else null
                        ) {
                            Text(
                                text = preset.title,
                                style = MaterialTheme.typography.labelSmall,
                                color = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 12.dp)
                            )
                        }
                    }
                }
                Column {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "Timeline Duration",
                            style = MaterialTheme.typography.labelLarge
                        )
                        Text(
                            text = "${durationSeconds.toInt()}s / 90s max",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.secondary
                        )
                    }
                    Slider(
                        value = durationSeconds,
                        onValueChange = { durationSeconds = it },
                        valueRange = 15f..90f,
                        steps = 14
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onConfirm(
                        title.ifBlank { "Untitled Cutaway" },
                        description,
                        selectedStage,
                        (durationSeconds.toLong() * 1000L).coerceIn(1000L, 90000L)
                    )
                },
                modifier = Modifier.testTag("confirm_create_project_btn")
            ) {
                Text("Open Stage")
            }
        },
        dismissButton = {
            OutlinedButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}
