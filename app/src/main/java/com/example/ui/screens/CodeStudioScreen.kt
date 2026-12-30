package com.example.ui.screens

import android.annotation.SuppressLint
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.webkit.WebChromeClient
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.FastRewind
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Loop
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Save
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.example.data.ASPECT_OPTIONS
import com.example.data.CODEC_OPTIONS
import com.example.data.EngineMode
import com.example.data.FPS_OPTIONS
import com.example.data.RESOLUTION_OPTIONS
import com.example.data.StudioProject
import com.example.data.buildFfmpegCommand
import com.example.data.formatTimecode
import com.example.data.outputDimensions
import com.example.render.AnimationRuntimeHtml
import com.example.ui.theme.JetBrainsMonoFamily

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun CodeStudioScreen(
    project: StudioProject,
    selectedCodec: String,
    runRevision: Int,
    playheadMs: Long,
    isPlaying: Boolean,
    loopEnabled: Boolean,
    hasUnsavedChanges: Boolean,
    isSaving: Boolean,
    isExportingVideo: Boolean,
    videoExportProgress: Float,
    videoExportStatus: String,
    isExportingPng: Boolean,
    onSelectEngine: (EngineMode) -> Unit,
    onUpdateTitle: (String) -> Unit,
    onUpdateCode: (String) -> Unit,
    onUpdateConfig: (
        fps: Long?,
        resolution: String?,
        aspectRatio: String?,
        durationMs: Long?,
        ffmpegCrf: Long?,
        codec: String?
    ) -> Unit,
    onRunCode: () -> Unit,
    onClearCode: () -> Unit,
    onSave: () -> Unit,
    onRenderOnline: () -> Unit,
    onTogglePlayback: () -> Unit,
    onToggleLoop: () -> Unit,
    onSeek: (Long) -> Unit,
    onExportMp4: (Context, WebView?) -> Unit,
    onExportPng: (Context, WebView?) -> Unit,
    onShowToast: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val activeEngine = remember(project.engine) { EngineMode.fromId(project.engine) }
    val totalFrames = remember(project.durationMs, project.fps) {
        ((project.durationMs / 1000.0) * project.fps).toInt().coerceAtLeast(1)
    }
    val currentFrame = remember(playheadMs, project.fps, totalFrames) {
        ((playheadMs / 1000.0) * project.fps).toInt().coerceIn(0, totalFrames - 1)
    }
    val previewDims = remember(project.aspectRatio) {
        when (project.aspectRatio) {
            "9:16" -> 540 to 960
            "1:1" -> 640 to 640
            else -> 960 to 540
        }
    }
    val ffmpegCmd = remember(
        project.title, project.fps, project.aspectRatio,
        project.resolution, selectedCodec, project.ffmpegCrf, project.durationMs
    ) {
        buildFfmpegCommand(
            title = project.title,
            fps = project.fps,
            aspectRatio = project.aspectRatio,
            resolution = project.resolution,
            codec = selectedCodec,
            crf = project.ffmpegCrf,
            durationMs = project.durationMs
        )
    }
    val outDims = remember(project.aspectRatio, project.resolution) {
        outputDimensions(project.aspectRatio, project.resolution)
    }

    var webViewRef by remember { mutableStateOf<WebView?>(null) }
    var lastLoadedKey by remember { mutableStateOf("") }
    var pageReadyRevision by remember { mutableIntStateOf(0) }

    val loadKey = "$runRevision|${project.aspectRatio}|${previewDims.first}x${previewDims.second}"
    val lineCount = remember(project.code) { project.code.lines().size }

    LaunchedEffect(loadKey, webViewRef) {
        val wv = webViewRef ?: return@LaunchedEffect
        if (lastLoadedKey != loadKey) {
            lastLoadedKey = loadKey
            val html = AnimationRuntimeHtml.buildHtml(project.code, previewDims.first, previewDims.second)
            wv.loadDataWithBaseURL("https://zeroframe.local/", html, "text/html", "UTF-8", null)
        }
    }

    LaunchedEffect(currentFrame, totalFrames, project.fps, pageReadyRevision, webViewRef) {
        val wv = webViewRef ?: return@LaunchedEffect
        if (pageReadyRevision > 0) {
            wv.evaluateJavascript("window.__renderFrame($currentFrame, $totalFrames, ${project.fps});", null)
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            webViewRef?.stopLoading()
            webViewRef?.destroy()
            webViewRef = null
        }
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // 1. TOP: CODE INPUT SECTION
        item {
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
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Filled.Code,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = "1. INPUT KODE ANIMASI",
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = "$lineCount baris",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            IconButton(
                                onClick = onSave,
                                enabled = !isSaving,
                                modifier = Modifier.testTag("save_code_btn")
                            ) {
                                if (isSaving) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(16.dp),
                                        strokeWidth = 2.dp
                                    )
                                } else {
                                    Icon(
                                        imageVector = if (hasUnsavedChanges) Icons.Filled.Save else Icons.Filled.CloudDone,
                                        contentDescription = "Save to cloud",
                                        tint = if (hasUnsavedChanges) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.tertiary
                                    )
                                }
                            }
                        }
                    }

                    OutlinedTextField(
                        value = project.title,
                        onValueChange = onUpdateTitle,
                        label = { Text("Judul Komposisi") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("composition_title_input")
                    )

                    // Engine selector chips
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(EngineMode.entries) { engine ->
                            val selected = engine == activeEngine
                            Surface(
                                onClick = { onSelectEngine(engine) },
                                shape = RoundedCornerShape(10.dp),
                                color = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant,
                                border = BorderStroke(
                                    1.dp,
                                    if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline
                                ),
                                modifier = Modifier.testTag("engine_${engine.id.lowercase()}")
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Text(
                                        text = engine.badge,
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontFamily = JetBrainsMonoFamily,
                                            fontWeight = FontWeight.Bold
                                        ),
                                        color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.secondary
                                    )
                                    Text(
                                        text = engine.label,
                                        style = MaterialTheme.typography.labelMedium,
                                        color = if (selected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface
                                    )
                                }
                            }
                        }
                    }

                    // Pure code mode indicator + API hint (no preset templates)
                    val isHtmlMode = remember(project.code) { AnimationRuntimeHtml.isFullHtml(project.code) }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = if (isHtmlMode) {
                                "Mode: Full HTML / Three.js WebGL (CapsuleGeometry & Export MP4 aktif)"
                            } else {
                                "API JS: ctx, frame, fps, durationInFrames, progress, time, width, height, interpolate(), spring(), hypframe(), THREE3D, stickman"
                            },
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontFamily = JetBrainsMonoFamily,
                                fontSize = 10.sp,
                                lineHeight = 14.sp
                            ),
                            color = if (isHtmlMode) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.weight(1f)
                        )
                    }

                    // Monospace HTML/Three.js or JS Animation Code Editor
                    OutlinedTextField(
                        value = project.code,
                        onValueChange = onUpdateCode,
                        textStyle = TextStyle(
                            fontFamily = JetBrainsMonoFamily,
                            fontSize = 12.sp,
                            lineHeight = 18.sp,
                            color = MaterialTheme.colorScheme.onSurface
                        ),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedContainerColor = MaterialTheme.colorScheme.background,
                            unfocusedContainerColor = MaterialTheme.colorScheme.background,
                            focusedBorderColor = MaterialTheme.colorScheme.primary,
                            unfocusedBorderColor = MaterialTheme.colorScheme.outline
                        ),
                        minLines = 10,
                        maxLines = 18,
                        placeholder = {
                            Text(
                                text = "// Paste full <!doctype html> Three.js WebGL\n// atau tulis kode JS animasi langsung di sini...",
                                fontFamily = JetBrainsMonoFamily,
                                fontSize = 12.sp
                            )
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("code_editor_input")
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = onClearCode,
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("clear_code_btn")
                        ) {
                            Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Clear")
                        }
                        Button(
                            onClick = onRunCode,
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("run_code_btn"),
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Icon(Icons.Filled.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Run Preview")
                        }
                    }
                }
            }
        }

        // 2. MIDDLE: LIVE SANDBOXED PREVIEW + TIMELINE
        item {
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
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "2. LIVE PREVIEW (${activeEngine.badge})",
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = MaterialTheme.colorScheme.primaryContainer
                        ) {
                            Text(
                                text = "F${currentFrame.toString().padStart(3, '0')}/$totalFrames • ${project.fps}FPS",
                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFamily),
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                    }

                    val frameAspect = when (project.aspectRatio) {
                        "9:16" -> 9f / 16f
                        "1:1" -> 1f
                        else -> 16f / 9f
                    }
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(MaterialTheme.colorScheme.background),
                        contentAlignment = Alignment.Center
                    ) {
                        AndroidView(
                            factory = { ctx ->
                                WebView(ctx).apply {
                                    settings.javaScriptEnabled = true
                                    settings.allowFileAccess = false
                                    settings.allowContentAccess = false
                                    settings.domStorageEnabled = true
                                    settings.mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
                                    settings.loadWithOverviewMode = true
                                    settings.useWideViewPort = true
                                    setBackgroundColor(android.graphics.Color.parseColor("#070A10"))
                                    webChromeClient = WebChromeClient()
                                    webViewClient = object : WebViewClient() {
                                        override fun onPageFinished(view: WebView?, url: String?) {
                                            super.onPageFinished(view, url)
                                            pageReadyRevision++
                                        }
                                    }
                                    webViewRef = this
                                }
                            },
                            update = { wv ->
                                if (webViewRef == null) webViewRef = wv
                            },
                            modifier = Modifier
                                .fillMaxWidth(if (project.aspectRatio == "9:16") 0.66f else 1f)
                                .aspectRatio(frameAspect)
                                .testTag("live_preview_webview")
                        )
                    }

                    // Timeline scrub slider
                    Slider(
                        value = playheadMs.toFloat(),
                        onValueChange = { onSeek(it.toLong()) },
                        valueRange = 0f..project.durationMs.coerceAtLeast(1000L).toFloat(),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("timeline_slider")
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "${formatTimecode(playheadMs)} / ${formatTimecode(project.durationMs)}",
                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFamily),
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IconButton(
                                onClick = { onSeek(0L) },
                                modifier = Modifier.testTag("rewind_btn")
                            ) {
                                Icon(Icons.Filled.FastRewind, contentDescription = "Rewind")
                            }
                            IconButton(
                                onClick = onTogglePlayback,
                                modifier = Modifier.testTag("play_pause_btn")
                            ) {
                                Icon(
                                    imageVector = if (isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                                    contentDescription = if (isPlaying) "Pause preview" else "Play preview",
                                    tint = MaterialTheme.colorScheme.primary
                                )
                            }
                            IconButton(
                                onClick = onToggleLoop,
                                modifier = Modifier.testTag("loop_btn")
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Loop,
                                    contentDescription = "Toggle loop",
                                    tint = if (loopEnabled) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }

                    // Output specs chips
                    StudioChipRow("Aspect", ASPECT_OPTIONS, project.aspectRatio) {
                        onUpdateConfig(null, null, it, null, null, null)
                    }
                    StudioChipRow("Res", RESOLUTION_OPTIONS, project.resolution) {
                        onUpdateConfig(null, it, null, null, null, null)
                    }
                    StudioChipRow("FPS", FPS_OPTIONS.map { "$it" }, "${project.fps}") {
                        onUpdateConfig(it.toLongOrNull(), null, null, null, null, null)
                    }
                    StudioChipRow("Durasi", listOf("6s", "8s", "12s", "30s"), "${project.durationMs / 1000L}s") {
                        val secs = it.removeSuffix("s").toLongOrNull() ?: 10L
                        onUpdateConfig(null, null, null, secs * 1000L, null, null)
                    }
                    StudioChipRow("Codec", CODEC_OPTIONS, selectedCodec) {
                        onUpdateConfig(null, null, null, null, null, it)
                    }
                    StudioChipRow("CRF", listOf("14", "18", "23", "28"), "${project.ffmpegCrf}") {
                        onUpdateConfig(null, null, null, null, it.toLongOrNull(), null)
                    }
                }
            }
        }

        // 3. BOTTOM: RENDER ONLINE & EXPORT (FFmpeg CLI + Real MP4 / PNG)
        item {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "3. RENDER ONLINE & EXPORT",
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "Target: ${outDims.first}×${outDims.second} • ${project.fps} FPS • $selectedCodec (CRF ${project.ffmpegCrf}). Render Online menyimpan kode ke Cloud Queue Firestore (preview worker); Export MP4 membuat file video asli langsung di HP.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    Button(
                        onClick = onRenderOnline,
                        enabled = !isSaving,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.secondary,
                            contentColor = MaterialTheme.colorScheme.onSecondary
                        ),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                            .testTag("render_online_btn")
                    ) {
                        Icon(Icons.Filled.CloudUpload, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = if (isSaving) "Menyimpan ke Cloud..." else "Render Online (Cloud Queue)",
                            style = MaterialTheme.typography.labelLarge
                        )
                    }

                    // Live FFmpeg CLI command box
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.background,
                        border = BorderStroke(0.8.dp, MaterialTheme.colorScheme.outline),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(10.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "FFMPEG COMMAND",
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontFamily = JetBrainsMonoFamily,
                                        fontWeight = FontWeight.Bold
                                    ),
                                    color = MaterialTheme.colorScheme.primary
                                )
                                TextButton(
                                    onClick = {
                                        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                        cm.setPrimaryClip(ClipData.newPlainText("FFmpeg Command", ffmpegCmd))
                                        onShowToast("Perintah FFmpeg disalin")
                                    },
                                    modifier = Modifier.testTag("copy_ffmpeg_btn")
                                ) {
                                    Icon(Icons.Filled.ContentCopy, contentDescription = "Copy FFmpeg command", modifier = Modifier.size(15.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Copy")
                                }
                            }
                            Text(
                                text = ffmpegCmd,
                                style = MaterialTheme.typography.bodySmall.copy(
                                    fontFamily = JetBrainsMonoFamily,
                                    fontSize = 11.sp,
                                    lineHeight = 16.sp
                                ),
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }

                    if (isExportingVideo) {
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            LinearProgressIndicator(
                                progress = { videoExportProgress.coerceIn(0f, 1f) },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(8.dp)
                                    .clip(RoundedCornerShape(4.dp))
                            )
                            Text(
                                text = videoExportStatus,
                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFamily),
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = { onExportMp4(context, webViewRef) },
                            enabled = !isExportingVideo && !isExportingPng,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .weight(1.3f)
                                .height(50.dp)
                                .testTag("export_mp4_btn")
                        ) {
                            Icon(Icons.Filled.Movie, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(if (isExportingVideo) "Encoding..." else "Export MP4")
                        }
                        OutlinedButton(
                            onClick = { onExportPng(context, webViewRef) },
                            enabled = !isExportingVideo && !isExportingPng,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(50.dp)
                                .testTag("export_png_btn")
                        ) {
                            Icon(Icons.Filled.Image, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(if (isExportingPng) "Saving..." else "Export PNG")
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun StudioChipRow(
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
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.width(52.dp)
        )
        LazyRow(
            modifier = Modifier.weight(1f),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            items(options) { opt ->
                val active = opt == selected
                Surface(
                    onClick = { onSelect(opt) },
                    shape = RoundedCornerShape(8.dp),
                    color = if (active) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant,
                    border = BorderStroke(
                        1.dp,
                        if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline
                    )
                ) {
                    Text(
                        text = opt,
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontFamily = JetBrainsMonoFamily,
                            fontWeight = if (active) FontWeight.Bold else FontWeight.Normal
                        ),
                        color = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 12.dp)
                    )
                }
            }
        }
    }
}
