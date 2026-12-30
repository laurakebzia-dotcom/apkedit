package com.example.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.CloudQueue
import androidx.compose.material.icons.filled.FolderCopy
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.MovieCreation
import androidx.compose.material.icons.filled.ViewInAr
import androidx.compose.material.icons.outlined.CloudQueue
import androidx.compose.material.icons.outlined.FolderCopy
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material.icons.outlined.ViewInAr
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.credentials.CredentialManager
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.auth.signOut
import com.example.data.StagePreset
import com.example.data.StudioRepository
import com.example.data.UiState
import com.example.ui.screens.AssetVaultScreen
import com.example.ui.screens.CloudRenderScreen
import com.example.ui.screens.ProjectsScreen
import com.example.ui.screens.StageEditorScreen
import com.example.viewmodel.StudioTab
import com.example.viewmodel.StudioViewModel

@Composable
fun StudioAppShell(
    currentUserId: String,
    userEmail: String?
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    val viewModel: StudioViewModel = viewModel(
        key = currentUserId,
        factory = viewModelFactory {
            initializer {
                StudioViewModel(
                    repository = StudioRepository(context.applicationContext),
                    userId = currentUserId
                )
            }
        }
    )

    val activeTab by viewModel.activeTab.collectAsStateWithLifecycle()
    val projectsState by viewModel.projectsState.collectAsStateWithLifecycle()
    val renderJobsState by viewModel.renderJobsState.collectAsStateWithLifecycle()
    val favoritesState by viewModel.favoritesState.collectAsStateWithLifecycle()
    val editorProject by viewModel.editorProject.collectAsStateWithLifecycle()
    val selectedActorId by viewModel.selectedActorId.collectAsStateWithLifecycle()
    val hasUnsavedChanges by viewModel.hasUnsavedChanges.collectAsStateWithLifecycle()
    val isSaving by viewModel.isSaving.collectAsStateWithLifecycle()
    val isExporting by viewModel.isExporting.collectAsStateWithLifecycle()
    val isExportingVideo by viewModel.isExportingVideo.collectAsStateWithLifecycle()
    val videoExportProgress by viewModel.videoExportProgress.collectAsStateWithLifecycle()
    val videoExportStatus by viewModel.videoExportStatus.collectAsStateWithLifecycle()
    val playheadMs by viewModel.playheadMs.collectAsStateWithLifecycle()
    val isPlaying by viewModel.isPlaying.collectAsStateWithLifecycle()
    val loopEnabled by viewModel.loopEnabled.collectAsStateWithLifecycle()
    val toastMessage by viewModel.toastMessage.collectAsStateWithLifecycle()

    val snackbarHostState = remember { SnackbarHostState() }
    var showSignOutDialog by remember { mutableStateOf(false) }

    LaunchedEffect(toastMessage) {
        toastMessage?.let { msg ->
            snackbarHostState.showSnackbar(msg)
            viewModel.clearToast()
        }
    }

    // Back press from secondary tabs returns to Projects hub
    BackHandler(enabled = activeTab != StudioTab.PROJECTS) {
        viewModel.selectTab(StudioTab.PROJECTS)
    }

    val activeRenderCount = remember(renderJobsState) {
        when (renderJobsState) {
            is UiState.Success -> (renderJobsState as UiState.Success).data.count { it.active }
            else -> 0
        }
    }

    val navItems = remember {
        listOf(
            NavItem(StudioTab.PROJECTS, Icons.Filled.FolderCopy, Icons.Outlined.FolderCopy),
            NavItem(StudioTab.STAGE, Icons.Filled.ViewInAr, Icons.Outlined.ViewInAr),
            NavItem(StudioTab.VAULT, Icons.Filled.GridView, Icons.Outlined.GridView),
            NavItem(StudioTab.RENDER, Icons.Filled.CloudQueue, Icons.Outlined.CloudQueue)
        )
    }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        val useRail = maxWidth >= 600.dp

        Scaffold(
            modifier = Modifier.fillMaxSize(),
            containerColor = MaterialTheme.colorScheme.background,
            contentWindowInsets = WindowInsets.safeDrawing,
            snackbarHost = { SnackbarHost(snackbarHostState) },
            topBar = {
                StudioTopBar(
                    activeTab = activeTab,
                    userEmail = userEmail,
                    onSignOutClick = { showSignOutDialog = true }
                )
            },
            bottomBar = {
                if (!useRail) {
                    NavigationBar(
                        containerColor = MaterialTheme.colorScheme.surface,
                        tonalElevation = 0.dp
                    ) {
                        navItems.forEach { nav ->
                            val selected = activeTab == nav.tab
                            NavigationBarItem(
                                selected = selected,
                                onClick = { viewModel.selectTab(nav.tab) },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) nav.selectedIcon else nav.unselectedIcon,
                                        contentDescription = nav.tab.label
                                    )
                                },
                                label = { Text(nav.tab.label, style = MaterialTheme.typography.labelSmall) },
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = MaterialTheme.colorScheme.onPrimary,
                                    selectedTextColor = MaterialTheme.colorScheme.primary,
                                    indicatorColor = MaterialTheme.colorScheme.primary,
                                    unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                    unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
                                ),
                                modifier = Modifier.testTag("nav_${nav.tab.name.lowercase()}")
                            )
                        }
                    }
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (useRail) {
                    NavigationRail(
                        containerColor = MaterialTheme.colorScheme.surface,
                        modifier = Modifier.fillMaxHeight()
                    ) {
                        Spacer(Modifier.size(12.dp))
                        navItems.forEach { nav ->
                            val selected = activeTab == nav.tab
                            NavigationRailItem(
                                selected = selected,
                                onClick = { viewModel.selectTab(nav.tab) },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) nav.selectedIcon else nav.unselectedIcon,
                                        contentDescription = nav.tab.label
                                    )
                                },
                                label = { Text(nav.tab.label, style = MaterialTheme.typography.labelSmall) },
                                colors = NavigationRailItemDefaults.colors(
                                    selectedIconColor = MaterialTheme.colorScheme.onPrimary,
                                    selectedTextColor = MaterialTheme.colorScheme.primary,
                                    indicatorColor = MaterialTheme.colorScheme.primary,
                                    unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                    unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
                                ),
                                modifier = Modifier.testTag("rail_${nav.tab.name.lowercase()}")
                            )
                        }
                    }
                }

                Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
                    when (activeTab) {
                        StudioTab.PROJECTS -> ProjectsScreen(
                            projectsState = projectsState,
                            activeRenderCount = activeRenderCount,
                            onOpenProject = viewModel::openProjectInStage,
                            onCreateProject = { title, desc, stage, duration ->
                                viewModel.createProject(title, desc, stage, duration, openImmediately = true)
                            },
                            onDeleteProject = viewModel::deleteProject,
                            onOpenVault = { viewModel.selectTab(StudioTab.VAULT) },
                            onOpenRender = { viewModel.selectTab(StudioTab.RENDER) }
                        )

                        StudioTab.STAGE -> StageEditorScreen(
                            project = editorProject,
                            selectedActorId = selectedActorId,
                            playheadMs = playheadMs,
                            isPlaying = isPlaying,
                            loopEnabled = loopEnabled,
                            hasUnsavedChanges = hasUnsavedChanges,
                            isSaving = isSaving,
                            isExporting = isExporting,
                            isExportingVideo = isExportingVideo,
                            videoExportProgress = videoExportProgress,
                            videoExportStatus = videoExportStatus,
                            onCreateStarterProject = {
                                viewModel.createProject(
                                    "Getaway Car On Train Tracks",
                                    "2.5D stickman story with outlaw, sheriff, sparks & Midnight Express.",
                                    StagePreset.STICKMAN_VALLEY,
                                    30000L
                                )
                            },
                            onSelectActor = viewModel::selectActor,
                            onMoveActor = viewModel::moveActor,
                            onDropQuickItem = { item -> viewModel.addVaultItemToStage(item, switchToStage = false) },
                            onUpdateActor = viewModel::updateSelectedActor,
                            onDuplicateActor = viewModel::duplicateSelectedActor,
                            onDeleteActor = viewModel::deleteSelectedActor,
                            onUpdateMeta = { stageId, dur, fps, light, cam, aspect ->
                                viewModel.updateProjectMeta(
                                    stageId = stageId,
                                    durationMs = dur,
                                    fps = fps,
                                    lightingPreset = light,
                                    cameraPreset = cam,
                                    aspectRatio = aspect
                                )
                            },
                            onUpdateCallout = viewModel::updateCalloutLabel,
                            onAddCaption = viewModel::addCaptionCue,
                            onUpdateCaption = viewModel::updateCaptionCue,
                            onDeleteCaption = viewModel::deleteCaptionCue,
                            onTogglePlayback = viewModel::togglePlayback,
                            onToggleLoop = viewModel::toggleLoop,
                            onSeek = viewModel::seekTo,
                            onSave = { viewModel.saveActiveProject() },
                            onExportFrame = viewModel::exportFrame,
                            onExportVideo = viewModel::exportVideoMp4,
                            onSendToCloudRender = { proj ->
                                viewModel.queueCloudRender(proj, proj.resolution, proj.fps, "H.265")
                            },
                            onOpenVault = { viewModel.selectTab(StudioTab.VAULT) }
                        )

                        StudioTab.VAULT -> AssetVaultScreen(
                            favoritesState = favoritesState,
                            onToggleFavorite = viewModel::toggleFavorite,
                            onAddItemToStage = { item ->
                                viewModel.addVaultItemToStage(item, switchToStage = true)
                            }
                        )

                        StudioTab.RENDER -> CloudRenderScreen(
                            projectsState = projectsState,
                            renderJobsState = renderJobsState,
                            activeProject = editorProject,
                            onQueueRender = viewModel::queueCloudRender,
                            onCancelJob = viewModel::cancelRenderJob,
                            onDeleteJob = viewModel::deleteRenderJob,
                            onCreateStarterProject = {
                                viewModel.createProject(
                                    "Orbital Dock Cutaway",
                                    "Ready for HD cloud rendering.",
                                    StagePreset.ORBITAL_DOCK,
                                    60000L
                                )
                            }
                        )
                    }
                }
            }
        }
    }

    if (showSignOutDialog) {
        AlertDialog(
            onDismissRequest = { showSignOutDialog = false },
            title = { Text("Sign out of ZeroFrame?") },
            text = { Text("Signed in as ${userEmail ?: "Google Creator"}. Unsaved stage edits should be synced before signing out.") },
            confirmButton = {
                Button(onClick = {
                    showSignOutDialog = false
                    signOut(credentialManager, scope)
                }) {
                    Text("Sign Out")
                }
            },
            dismissButton = {
                TextButton(onClick = { showSignOutDialog = false }) {
                    Text("Cancel")
                }
            }
        )
    }
}

@Composable
private fun StudioTopBar(
    activeTab: StudioTab,
    userEmail: String?,
    onSignOutClick: () -> Unit
) {
    Surface(
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outline)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .windowInsetsPadding(WindowInsets(0))
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = MaterialTheme.colorScheme.primaryContainer
                ) {
                    Icon(
                        imageVector = Icons.Filled.MovieCreation,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier
                            .padding(6.dp)
                            .size(18.dp)
                    )
                }
                Spacer(Modifier.width(10.dp))
                Column {
                    Text(
                        text = "ZEROFRAME",
                        style = MaterialTheme.typography.titleSmall.copy(
                            letterSpacing = 1.2.sp,
                            fontWeight = FontWeight.Bold
                        ),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = activeTab.label.uppercase() + (if (!userEmail.isNullOrBlank()) " • ${userEmail.substringBefore('@')}" else ""),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }
            IconButton(
                onClick = onSignOutClick,
                modifier = Modifier.testTag("sign_out_btn")
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.Logout,
                    contentDescription = "Sign out",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

private data class NavItem(
    val tab: StudioTab,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector
)
