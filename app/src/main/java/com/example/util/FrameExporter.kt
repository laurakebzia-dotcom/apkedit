package com.example.util

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import androidx.core.content.FileProvider
import com.example.data.LightingPreset
import com.example.data.StagePreset
import com.example.data.StudioProject
import com.example.data.formatTimecode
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
            val width = 1280
            val height = 720
            val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bitmap)

            val stage = StagePreset.fromId(project.stageId)
            val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG)

            // Draw stage background artwork or procedural blueprint grid
            val stageRes = stage.previewRes
            if (stageRes != null) {
                val src = BitmapFactory.decodeResource(context.resources, stageRes)
                if (src != null) {
                    val scale = maxOf(width.toFloat() / src.width, height.toFloat() / src.height)
                    val dstW = (src.width * scale).toInt()
                    val dstH = (src.height * scale).toInt()
                    val left = (width - dstW) / 2
                    val top = (height - dstH) / 2
                    canvas.drawBitmap(src, null, Rect(left, top, left + dstW, top + dstH), bgPaint)
                    src.recycle()
                } else {
                    canvas.drawColor(Color.parseColor("#0B0E14"))
                }
            } else {
                val grad = LinearGradient(
                    0f, 0f, 0f, height.toFloat(),
                    if (stage == StagePreset.DESERT_MONOLITH) Color.parseColor("#2A1806") else Color.parseColor("#0D1B2A"),
                    Color.parseColor("#0B0E14"),
                    Shader.TileMode.CLAMP
                )
                bgPaint.shader = grad
                canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), bgPaint)
                bgPaint.shader = null
            }

            // Lighting grade overlay
            val lightingTint = when (LightingPreset.fromId(project.lightingPreset)) {
                LightingPreset.BLUE_HOUR -> Color.argb(46, 0, 120, 212)
                LightingPreset.VOLUMETRIC_SUN -> Color.argb(40, 255, 193, 7)
                LightingPreset.AMBER_ALERT -> Color.argb(60, 255, 111, 0)
                LightingPreset.NOIR_CYAN -> Color.argb(56, 0, 229, 255)
                LightingPreset.STUDIO_WHITE -> Color.argb(28, 224, 242, 254)
            }
            canvas.drawColor(lightingTint)

            // Isometric perspective ground grid
            val gridPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.argb(58, 0, 229, 255)
                strokeWidth = 1.5f
            }
            val horizonY = height * 0.42f
            for (i in 0..8) {
                val t = i / 8f
                val y = horizonY + (height - horizonY) * (t * t)
                canvas.drawLine(0f, y, width.toFloat(), y, gridPaint)
            }
            for (i in -6..6) {
                canvas.drawLine(width / 2f + i * 38f, horizonY, width / 2f + i * 195f, height.toFloat(), gridPaint)
            }

            // Placed actors active at playhead
            val activeActors = project.actors
                .filter { playheadMs in it.startMs..it.endMs }
                .sortedBy { it.y }

            val actorPaint = Paint(Paint.ANTI_ALIAS_FLAG)
            val shadowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.argb(145, 0, 0, 0)
            }
            val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.WHITE
                textSize = 18f
                typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
                textAlign = Paint.Align.CENTER
            }

            activeActors.forEach { actor ->
                val cx = (actor.x.toFloat() * width)
                val cy = (actor.y.toFloat() * height)
                val s = (actor.scale.toFloat() * (0.75f + actor.y.toFloat() * 0.6f)) * 42f
                val accent = try {
                    Color.parseColor(actor.colorHex)
                } catch (_: Exception) {
                    Color.parseColor("#00E5FF")
                }

                // Ground shadow
                canvas.drawOval(RectF(cx - s * 0.7f, cy - s * 0.18f, cx + s * 0.7f, cy + s * 0.22f), shadowPaint)

                actorPaint.color = accent
                actorPaint.style = Paint.Style.FILL
                if (actor.kind == "CHARACTER") {
                    // Stylized 3D character mannequin silhouette
                    canvas.drawRoundRect(RectF(cx - s * 0.28f, cy - s * 1.1f, cx + s * 0.28f, cy - s * 0.1f), s * 0.14f, s * 0.14f, actorPaint)
                    canvas.drawCircle(cx, cy - s * 1.4f, s * 0.26f, actorPaint)
                } else {
                    // Isometric 3D asset prism
                    val p = Path().apply {
                        moveTo(cx, cy - s * 1.15f)
                        lineTo(cx + s * 0.7f, cy - s * 0.7f)
                        lineTo(cx + s * 0.7f, cy - s * 0.1f)
                        lineTo(cx, cy + s * 0.2f)
                        lineTo(cx - s * 0.7f, cy - s * 0.1f)
                        lineTo(cx - s * 0.7f, cy - s * 0.7f)
                        close()
                    }
                    canvas.drawPath(p, actorPaint)
                }

                canvas.drawText(actor.name.take(18), cx, cy - s * 1.85f, labelPaint)
            }

            // Cinema HUD bottom telemetry bar
            val hudPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.argb(190, 11, 14, 20)
            }
            canvas.drawRect(0f, height - 56f, width.toFloat(), height.toFloat(), hudPaint)
            val hudText = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#00E5FF")
                textSize = 20f
                typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
            }
            canvas.drawText(
                "ZEROFRAME • ${project.title.uppercase().take(28)} • ${project.resolution} ${project.fps}FPS",
                28f,
                height - 22f,
                hudText
            )
            hudText.textAlign = Paint.Align.RIGHT
            hudText.color = Color.parseColor("#FFB300")
            canvas.drawText(
                "${formatTimecode(playheadMs)} / ${formatTimecode(project.durationMs)}",
                width - 28f,
                height - 22f,
                hudText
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
                putExtra(Intent.EXTRA_TEXT, "ZeroFrame HD Frame — ${project.title} (${formatTimecode(playheadMs)})")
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
