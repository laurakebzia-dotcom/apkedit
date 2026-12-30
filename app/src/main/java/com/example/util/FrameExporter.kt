package com.example.util

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.core.content.FileProvider
import com.example.data.StudioProject
import com.example.data.formatTimecode
import com.example.render.StickmanSceneRenderer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream

object FrameExporter {

    suspend fun exportAndShareFrame(
        context: Context,
        project: StudioProject,
        playheadMs: Long
    ): Result<String> = withContext(Dispatchers.IO) {
        try {
            val (width, height) = when (project.aspectRatio) {
                "9:16" -> 720 to 1280
                "1:1" -> 960 to 960
                else -> 1280 to 720
            }
            val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bitmap)

            StickmanSceneRenderer.renderFrame(
                canvas = canvas,
                width = width,
                height = height,
                project = project,
                playheadMs = playheadMs,
                isPlaying = false,
                selectedActorId = null,
                context = context,
                showHud = true,
                showAspectGuide = false
            )

            val exportDir = File(context.cacheDir, "exports").apply { mkdirs() }
            val safeName = project.title.lowercase().replace(Regex("[^a-z0-9]+"), "_").take(24).ifEmpty { "scene" }
            val outFile = File(exportDir, "zeroframe_${safeName}_${playheadMs / 1000}s.png")
            FileOutputStream(outFile).use { stream ->
                bitmap.compress(Bitmap.CompressFormat.PNG, 95, stream)
            }
            bitmap.recycle()

            val uri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                outFile
            )
            val shareIntent = Intent(Intent.ACTION_SEND).apply {
                type = "image/png"
                putExtra(Intent.EXTRA_STREAM, uri)
                putExtra(Intent.EXTRA_TEXT, "ZeroFrame 2.5D Frame — ${project.title} (${formatTimecode(playheadMs)})")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            val chooser = Intent.createChooser(shareIntent, "Share HD Studio Frame").apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(chooser)

            Result.success(outFile.name)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
}
