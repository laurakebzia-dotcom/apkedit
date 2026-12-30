package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddBox
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.IosShare
import androidx.compose.material.icons.filled.MovieCreation
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.ViewInAr
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.ANIM_CLIPS
import com.example.data.ASPECT_OPTIONS
import com.example.data.AssetCatalog
import com.example.data.CameraPreset
import com.example.data.LightingPreset
import com.example.data.SceneActor
import com.example.data.StagePreset
import com.example.data.StudioProject
import com.example.data.VaultItem
import com.example.data.formatTimecode
import com.example.ui.components.StudioStageCanvas
import com.example.ui.components.TimelineDock
import com.example.ui.components.VaultArtworkThumbnail

@Composable
fun StageEditorScreen(
    project: StudioProject?,
    selectedActorId: String?,
    playheadMs: Long,
    isPlaying: Boolean,
    loopEnabled: Boolean,
    hasUnsavedChanges: Boolean,
    isSaving: Boolean,
    isExporting: Boolean,
    onCreateStarterProject: () -> Unit,
    onSelectActor: (String?) -> Unit,
    onMoveActor: (String, Double, Double) -> Unit,
    onDropQuickItem: (VaultItem) -> Unit,
    onUpdateActor: ((SceneActor) -> SceneActor) -> Unit,
    onDuplicateActor: () -> Unit,
    onDeleteActor: () -> Unit,
    onUpdateMeta: (
        stageId: String?,
        durationMs: Long?,
        lighting: String?,
        camera: String?,
        aspect: String?
    ) -> Unit,
    onTogglePlayback: () -> Unit,
    onToggleLoop: () -> Unit,
    onSeek: (Long) -> Unit,
    onSave: () -> Unit,
    onExportFrame: (android.content.Context) -> Unit,
    onSendToCloudRender: (StudioProject) -> Unit,
    onOpenVault: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var inspectorTab by remember { mutableIntStateOf(0) } // 0=Actor, 1=Stage, 2=Light/Cam

    if (project == null) {
        Box(
            modifier = modifier
                .fillMaxSize()
                .padding(24.dp),
            contentAlignment = Alignment.Center
        ) {
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
            ) {
                Column(
                    modifier = Modifier.padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Icon(
                        imageVector = Icons.Filled.ViewInAr,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(40.dp)
                    )
                    Spacer(Modifier.height(12.dp))
                    Text(
                        text = "No Active Scene Loaded",
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = "Open a project or launch a ready-made 3D viaduct stage to start dragging characters and assets.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(16.dp))
                    Button(
                        onClick = onCreateStarterProject,
                        modifier = Modifier.testTag("stage_create_starter_btn")
                    ) {
                        Icon(Icons.Filled.MovieCreation, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Create Starter Scene")
                    }
                }
            }
        }
        return
    }

    val selectedActor = project.actors.firstOrNull { it.instanceId == selectedActorId }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // Scene action bar
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = project.title,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onBackground,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = if (hasUnsavedChanges) "Unsaved edits • Drag actors to position" else "Cloud synced • Ready to render",
                    style = MaterialTheme.typography.labelSmall,
                    color = if (hasUnsavedChanges) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.tertiary
                )
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(
                    onClick = onSave,
                    enabled = !isSaving,
                    modifier = Modifier.testTag("stage_save_btn")
                ) {
                    if (isSaving) {
                        CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                    } else {
                        Icon(
                            imageVector = Icons.Filled.Save,
                            contentDescription = "Save scene to cloud",
                            tint = if (hasUnsavedChanges) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.primary
                        )
                    }
                }
                IconButton(
                    onClick = { onExportFrame(context) },
                    enabled = !isExporting,
                    modifier = Modifier.testTag("stage_export_frame_btn")
                ) {
                    if (isExporting) {
                        CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                    } else {
                        Icon(
                            imageVector = Icons.Filled.IosShare,
                            contentDescription = "Export HD frame PNG",
                            tint = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
                IconButton(
                    onClick = { onSendToCloudRender(project) },
                    modifier = Modifier.testTag("stage_cloud_render_btn")
                ) {
                    Icon(
                        imageVector = Icons.Filled.CloudUpload,
                        contentDescription = "Send to cloud render queue",
                        tint = MaterialTheme.colorScheme.primary
                    )
                }
            }
        }

        // Interactive 3D Isometric Stage Viewport
        StudioStageCanvas(
            project = project,
            selectedActorId = selectedActorId,
            playheadMs = playheadMs,
            isPlaying = isPlaying,
            onSelectActor = onSelectActor,
            onMoveActor = onMoveActor,
            modifier = Modifier.aspectRatio(16f / 9.5f)
        )

        // Quick Drag-and-Drop / Tap-to-Place Asset Tray
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Quick Drop Tray (7,200+ in Vault)",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurface
            )
            OutlinedButton(
                onClick = onOpenVault,
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                modifier = Modifier.testTag("stage_open_vault_btn")
            ) {
                Icon(Icons.Filled.AddBox, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text("Browse All", style = MaterialTheme.typography.labelSmall)
            }
        }

        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(AssetCatalog.quickDockItems, key = { it.id }) { item ->
                Surface(
                    onClick = { onDropQuickItem(item) },
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    modifier = Modifier
                        .width(96.dp)
                        .testTag("quick_drop_${item.id}")
                ) {
                    Column(modifier = Modifier.padding(6.dp)) {
                        VaultArtworkThumbnail(
                            kind = item.kind,
                            shapeCode = item.shapeCode,
                            colorHex = item.colorHex,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .clip(RoundedCornerShape(8.dp))
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = item.name,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }

        // 90s Multi-Track Timeline
        TimelineDock(
            project = project,
            selectedActorId = selectedActorId,
            playheadMs = playheadMs,
            isPlaying = isPlaying,
            loopEnabled = loopEnabled,
            onTogglePlayback = onTogglePlayback,
            onToggleLoop = onToggleLoop,
            onSeek = onSeek,
            onSelectActor = onSelectActor,
            onDurationChange = { newDur -> onUpdateMeta(null, newDur, null, null, null) }
        )

        // Inspector Card
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Filled.Tune,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp)
                    )
                    listOf("Actor Rig", "Stage Set", "Cam & Light").forEachIndexed { idx, label ->
                        val active = inspectorTab == idx
                        Surface(
                            onClick = { inspectorTab = idx },
                            shape = RoundedCornerShape(8.dp),
                            color = if (active) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant,
                            border = if (active) BorderStroke(1.dp, MaterialTheme.colorScheme.primary) else null,
                            modifier = Modifier.testTag("inspector_tab_$idx")
                        ) {
                            Text(
                                text = label,
                                style = MaterialTheme.typography.labelSmall,
                                color = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 12.dp)
                            )
                        }
                    }
                }

                when (inspectorTab) {
                    0 -> {
                        if (selectedActor == null) {
                            Text(
                                text = "Tap any character or 3D asset on the stage to edit scale, rotation, animation clip, and timing.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        } else {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = selectedActor.name,
                                        style = MaterialTheme.typography.titleSmall,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = "POS (${String.format("%.2f", selectedActor.x)}, ${String.format("%.2f", selectedActor.y)}) • ${formatTimecode(selectedActor.startMs)}–${formatTimecode(selectedActor.endMs)}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                                Row {
                                    IconButton(
                                        onClick = onDuplicateActor,
                                        modifier = Modifier.testTag("duplicate_actor_btn")
                                    ) {
                                        Icon(Icons.Filled.ContentCopy, contentDescription = "Duplicate actor", tint = MaterialTheme.colorScheme.onSurface)
                                    }
                                    IconButton(
                                        onClick = onDeleteActor,
                                        modifier = Modifier.testTag("delete_actor_btn")
                                    ) {
                                        Icon(Icons.Filled.DeleteOutline, contentDescription = "Remove actor", tint = MaterialTheme.colorScheme.error)
                                    }
                                }
                            }

                            // Animation clip chips
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                items(ANIM_CLIPS) { clip ->
                                    val active = selectedActor.animClip == clip
                                    Surface(
                                        onClick = { onUpdateActor { it.copy(animClip = clip) } },
                                        shape = RoundedCornerShape(8.dp),
                                        color = if (active) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surfaceVariant,
                                        border = if (active) BorderStroke(1.dp, MaterialTheme.colorScheme.secondary) else null
                                    ) {
                                        Text(
                                            text = clip,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = if (active) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.onSurface,
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp)
                                        )
                                    }
                                }
                            }

                            // Scale & Rotation sliders
                            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("Scale ${String.format("%.2fx", selectedActor.scale)}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    Slider(
                                        value = selectedActor.scale.toFloat(),
                                        onValueChange = { v -> onUpdateActor { it.copy(scale = v.toDouble()) } },
                                        valueRange = 0.5f..2.0f
                                    )
                                }
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("Tilt ${selectedActor.rotationDeg.toInt()}°", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    Slider(
                                        value = selectedActor.rotationDeg.toFloat(),
                                        onValueChange = { v -> onUpdateActor { it.copy(rotationDeg = v.toDouble()) } },
                                        valueRange = -90f..90f
                                    )
                                }
                            }
                        }
                    }

                    1 -> {
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(StagePreset.entries) { preset ->
                                val active = project.stageId == preset.id
                                Surface(
                                    onClick = { onUpdateMeta(preset.id, null, preset.defaultLighting, preset.defaultCamera, null) },
                                    shape = RoundedCornerShape(10.dp),
                                    color = if (active) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant,
                                    border = if (active) BorderStroke(1.dp, MaterialTheme.colorScheme.primary) else null
                                ) {
                                    Text(
                                        text = preset.title,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 12.dp)
                                    )
                                }
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            ASPECT_OPTIONS.forEach { aspect ->
                                val active = project.aspectRatio == aspect
                                Surface(
                                    onClick = { onUpdateMeta(null, null, null, null, aspect) },
                                    shape = RoundedCornerShape(8.dp),
                                    color = if (active) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surfaceVariant,
                                    border = if (active) BorderStroke(1.dp, MaterialTheme.colorScheme.secondary) else null
                                ) {
                                    Text(
                                        text = aspect,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (active) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.onSurface,
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
                                    )
                                }
                            }
                        }
                    }

                    else -> {
                        Text("Lighting Grade", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            items(LightingPreset.entries) { lp ->
                                val active = project.lightingPreset == lp.id
                                Surface(
                                    onClick = { onUpdateMeta(null, null, lp.id, null, null) },
                                    shape = RoundedCornerShape(8.dp),
                                    color = if (active) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surfaceVariant,
                                    border = if (active) BorderStroke(1.dp, MaterialTheme.colorScheme.secondary) else null
                                ) {
                                    Text(
                                        text = lp.label,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (active) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.onSurface,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp)
                                    )
                                }
                            }
                        }
                        Text("Camera Rig", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            items(CameraPreset.entries) { cp ->
                                val active = project.cameraPreset == cp.id
                                Surface(
                                    onClick = { onUpdateMeta(null, null, null, cp.id, null) },
                                    shape = RoundedCornerShape(8.dp),
                                    color = if (active) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant,
                                    border = if (active) BorderStroke(1.dp, MaterialTheme.colorScheme.primary) else null
                                ) {
                                    Text(
                                        text = cp.label,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        Spacer(Modifier.height(16.dp))
    }
}
