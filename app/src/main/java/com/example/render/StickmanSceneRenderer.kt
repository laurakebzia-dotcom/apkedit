package com.example.render

import android.content.Context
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
import com.example.data.CameraPreset
import com.example.data.LightingPreset
import com.example.data.StagePreset
import com.example.data.StudioProject
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.min
import kotlin.math.sin

/**
 * Unified 2.5D/3D parallax scene renderer.
 * Draws Alpine Rail Valley (trestle bridge, stone tunnel, pine forest, snowy peaks, river),
 * image-backed documentary stages, animated stickman actors, glowing callouts, and bold
 * black-outlined word-by-word subtitles — identically on screen and inside exported MP4 videos.
 */
object StickmanSceneRenderer {

    private val stageBitmapCache = mutableMapOf<Int, Bitmap>()

    fun renderFrame(
        canvas: Canvas,
        width: Int,
        height: Int,
        project: StudioProject,
        playheadMs: Long,
        isPlaying: Boolean,
        selectedActorId: String? = null,
        context: Context? = null,
        showHud: Boolean = false,
        showAspectGuide: Boolean = false,
        stageBitmapOverride: Bitmap? = null
    ) {
        val w = width.toFloat()
        val h = height.toFloat()
        val tSec = playheadMs / 1000f
        val progress = if (project.durationMs > 0) (playheadMs.toFloat() / project.durationMs).coerceIn(0f, 1f) else 0f

        val stage = StagePreset.fromId(project.stageId)
        val lighting = LightingPreset.fromId(project.lightingPreset)
        val camera = CameraPreset.fromId(project.cameraPreset)

        // Camera rig transform
        val camScale = when (camera) {
            CameraPreset.DOLLY_IN -> 1.0f + progress * 0.14f
            CameraPreset.ORBIT_SLOW -> 1.05f
            CameraPreset.CRANE_UP -> 1.08f - progress * 0.06f
            CameraPreset.TRACK_RIGHT -> 1.06f
            CameraPreset.STATIC -> 1.0f
        }
        val camTx = when (camera) {
            CameraPreset.ORBIT_SLOW -> sin(progress * 2f * PI.toFloat()) * w * 0.03f
            CameraPreset.TRACK_RIGHT -> (progress - 0.5f) * -w * 0.06f
            else -> 0f
        }
        val camTy = when (camera) {
            CameraPreset.CRANE_UP -> (progress - 0.5f) * h * 0.04f
            else -> 0f
        }

        canvas.save()
        canvas.translate(w / 2f + camTx, h / 2f + camTy)
        canvas.scale(camScale, camScale)
        canvas.translate(-w / 2f, -h / 2f)

        if (stage == StagePreset.STICKMAN_VALLEY) {
            drawAlpineStickmanValley(canvas, w, h, tSec, progress)
        } else {
            val bmp = stageBitmapOverride ?: (stage.previewRes?.let { resId ->
                context?.let { ctx ->
                    stageBitmapCache.getOrPut(resId) {
                        BitmapFactory.decodeResource(ctx.resources, resId)
                    }
                }
            })
            if (bmp != null) {
                val scale = maxOf(w / bmp.width, h / bmp.height)
                val dstW = bmp.width * scale
                val dstH = bmp.height * scale
                val left = (w - dstW) / 2f
                val top = (h - dstH) / 2f
                canvas.drawBitmap(bmp, null, RectF(left, top, left + dstW, top + dstH), Paint(Paint.FILTER_BITMAP_FLAG))
            } else {
                val topCol = if (stage == StagePreset.DESERT_MONOLITH) Color.parseColor("#2B1805") else Color.parseColor("#0D2136")
                val bg = Paint().apply {
                    shader = LinearGradient(0f, 0f, 0f, h, topCol, Color.parseColor("#070A10"), Shader.TileMode.CLAMP)
                }
                canvas.drawRect(0f, 0f, w, h, bg)
            }
            // Perspective grid for non-valley technical stages
            val gridPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.argb(if (stage == StagePreset.CYBER_GRID) 95 else 52, 0, 229, 255)
                strokeWidth = 1.4f
            }
            val horizonY = h * 0.42f
            for (i in 0..7) {
                val t = i / 7f
                val y = horizonY + (h - horizonY) * (t * t)
                canvas.drawLine(0f, y, w, y, gridPaint)
            }
            for (i in -5..5) {
                canvas.drawLine(w / 2f + i * (w * 0.035f), horizonY, w / 2f + i * (w * 0.16f), h, gridPaint)
            }
        }
        canvas.restore()

        // Lighting grade wash
        val tint = when (lighting) {
            LightingPreset.BLUE_HOUR -> Color.argb(38, 0, 110, 200)
            LightingPreset.VOLUMETRIC_SUN -> Color.argb(22, 255, 198, 70)
            LightingPreset.AMBER_ALERT -> Color.argb(52, 255, 111, 0)
            LightingPreset.NOIR_CYAN -> Color.argb(46, 0, 229, 255)
            LightingPreset.STUDIO_WHITE -> Color.argb(18, 226, 232, 240)
        }
        canvas.drawColor(tint)

        // Volumetric sun ray shaft
        if (lighting == LightingPreset.VOLUMETRIC_SUN || lighting == LightingPreset.AMBER_ALERT) {
            val rayPaint = Paint().apply {
                shader = LinearGradient(
                    w * 0.78f, 0f, w * 0.30f, h * 0.85f,
                    Color.argb(52, 255, 224, 130), Color.TRANSPARENT, Shader.TileMode.CLAMP
                )
            }
            canvas.drawRect(0f, 0f, w, h, rayPaint)
        }

        // Actors depth-sorted back-to-front by Y
        val minDim = min(w, h)
        project.actors.sortedBy { it.y }.forEach { actor ->
            val visibleNow = playheadMs in actor.startMs..actor.endMs
            val selected = actor.instanceId == selectedActorId
            if (!visibleNow && !selected) return@forEach

            val alpha = if (visibleNow) 1f else 0.34f
            val animOffsetX = when (actor.animClip) {
                "DRIVE" -> if (isPlaying) sin(tSec * 1.15f + actor.trackIndex) * w * 0.045f else 0f
                else -> 0f
            }
            val animOffsetY = when (actor.animClip) {
                "HOVER" -> sin(tSec * 2.8f + actor.x.toFloat() * 5f) * h * 0.015f
                else -> 0f
            }
            val cx = (actor.x.toFloat() * w) + animOffsetX
            val cy = (actor.y.toFloat() * h) + animOffsetY
            val depthFactor = 0.70f + actor.y.toFloat() * 0.56f
            val s = actor.scale.toFloat() * depthFactor * (minDim * 0.125f)

            StickmanCharacterPainter.drawActor(
                canvas = canvas,
                actor = actor,
                cx = cx,
                cy = cy,
                s = s,
                tSec = tSec,
                alpha = alpha,
                isSelected = selected,
                isPlaying = isPlaying
            )
        }

        // Engineering callout overlay (e.g. "56\" vs 56½\"")
        if (project.calloutLabel.isNotBlank() && stage == StagePreset.STICKMAN_VALLEY && progress in 0.28f..0.58f) {
            drawCalloutBanner(canvas, w, h, project.calloutLabel)
        }

        // Bold white-with-black-outline story subtitles synced to playhead
        val activeCaption = project.captions.firstOrNull { playheadMs in it.startMs..it.endMs }
        if (activeCaption != null && activeCaption.text.isNotBlank()) {
            val cueDur = (activeCaption.endMs - activeCaption.startMs).coerceAtLeast(1L)
            val cueFrac = ((playheadMs - activeCaption.startMs).toFloat() / cueDur).coerceIn(0f, 1f)
            drawStorySubtitle(canvas, w, h, activeCaption.text, cueFrac)
        }

        // Optional aspect ratio frame guide in Stage editor
        if (showAspectGuide && (project.aspectRatio == "9:16" || project.aspectRatio == "1:1")) {
            val frameW = if (project.aspectRatio == "9:16") h * (9f / 16f) else h * 0.92f
            val left = ((w - frameW) / 2f).coerceAtLeast(0f)
            val maskPaint = Paint().apply { color = Color.argb(128, 0, 0, 0) }
            canvas.drawRect(0f, 0f, left, h, maskPaint)
            canvas.drawRect(left + frameW, 0f, w, h, maskPaint)
            val guidePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.argb(185, 0, 229, 255)
                style = Paint.Style.STROKE
                strokeWidth = 2.5f
            }
            canvas.drawRect(left, 2f, (left + frameW).coerceAtMost(w), h - 2f, guidePaint)
        }

        if (showHud) {
            val bar = Paint().apply { color = Color.argb(175, 11, 14, 20) }
            canvas.drawRect(0f, h - 38f, w, h, bar)
            val txt = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#00E5FF")
                textSize = (minDim * 0.025f).coerceAtLeast(14f)
                typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
            }
            canvas.drawText("ZEROFRAME 2.5D • ${project.title.take(26)}", 18f, h - 13f, txt)
        }
    }

    private fun drawAlpineStickmanValley(
        canvas: Canvas,
        w: Float,
        h: Float,
        tSec: Float,
        progress: Float
    ) {
        val ink = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#182032")
            style = Paint.Style.STROKE
            strokeWidth = (min(w, h) * 0.0045f).coerceAtLeast(1.8f)
        }

        // Sky gradient (crisp alpine daylight blue)
        canvas.drawRect(
            0f, 0f, w, h,
            Paint().apply {
                shader = LinearGradient(
                    0f, 0f, 0f, h * 0.6f,
                    Color.parseColor("#2A4C9E"), Color.parseColor("#7CA8E6"), Shader.TileMode.CLAMP
                )
            }
        )

        // Drifting clouds
        val cloudPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(190, 240, 247, 255) }
        for (i in 0..3) {
            val cx = ((i * w * 0.34f + tSec * 14f) % (w * 1.25f)) - w * 0.12f
            val cy = h * (0.12f + (i % 2) * 0.06f)
            canvas.drawOval(RectF(cx - w * 0.10f, cy - h * 0.022f, cx + w * 0.10f, cy + h * 0.022f), cloudPaint)
            canvas.drawOval(RectF(cx - w * 0.05f, cy - h * 0.042f, cx + w * 0.06f, cy + h * 0.01f), cloudPaint)
        }

        // Distant snowy mountain peaks (parallax slow)
        val mShift = -progress * w * 0.04f
        val peaks = Path().apply {
            moveTo(-w * 0.1f + mShift, h * 0.56f)
            lineTo(w * 0.12f + mShift, h * 0.25f)
            lineTo(w * 0.30f + mShift, h * 0.36f)
            lineTo(w * 0.50f + mShift, h * 0.19f)
            lineTo(w * 0.72f + mShift, h * 0.33f)
            lineTo(w * 0.92f + mShift, h * 0.22f)
            lineTo(w * 1.18f + mShift, h * 0.56f)
            close()
        }
        canvas.drawPath(peaks, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(0f, h * 0.19f, 0f, h * 0.56f, Color.parseColor("#E8EEF7"), Color.parseColor("#7D8FB3"), Shader.TileMode.CLAMP)
        })
        canvas.drawPath(peaks, ink)

        // Pine forest valley hill
        val hill = Path().apply {
            moveTo(-w * 0.1f, h * 0.62f)
            quadTo(w * 0.24f, h * 0.38f, w * 0.52f, h * 0.48f)
            quadTo(w * 0.80f, h * 0.36f, w * 1.12f, h * 0.60f)
            lineTo(w * 1.12f, h)
            lineTo(-w * 0.1f, h)
            close()
        }
        canvas.drawPath(hill, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(0f, h * 0.36f, 0f, h * 0.72f, Color.parseColor("#4B6B4F"), Color.parseColor("#2A4230"), Shader.TileMode.CLAMP)
        })
        canvas.drawPath(hill, ink)

        // Cartoon pine trees across hillside
        val pinePositions = listOf(0.06f, 0.14f, 0.22f, 0.31f, 0.42f, 0.72f, 0.82f, 0.91f, 0.97f)
        pinePositions.forEachIndexed { idx, fx ->
            val tx = fx * w - progress * w * 0.03f
            val ty = h * (0.49f + (idx % 3) * 0.035f)
            val th = h * (0.11f + (idx % 2) * 0.04f)
            drawPineTree(canvas, tx, ty, th, ink)
        }

        // Stone railroad tunnel portal ("1904")
        val tunnelCx = w * 0.62f
        val tunnelBaseY = h * 0.53f
        val tw = w * 0.26f
        val th = h * 0.18f
        val portal = RectF(tunnelCx - tw / 2f, tunnelBaseY - th, tunnelCx + tw / 2f, tunnelBaseY)
        canvas.drawRoundRect(portal, 16f, 16f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#9AA3B0") })
        canvas.drawRoundRect(portal, 16f, 16f, ink)
        val arch = Path().apply {
            moveTo(tunnelCx - tw * 0.30f, tunnelBaseY)
            lineTo(tunnelCx - tw * 0.30f, tunnelBaseY - th * 0.48f)
            arcTo(RectF(tunnelCx - tw * 0.30f, tunnelBaseY - th * 0.82f, tunnelCx + tw * 0.30f, tunnelBaseY - th * 0.14f), 180f, 180f, false)
            lineTo(tunnelCx + tw * 0.30f, tunnelBaseY)
            close()
        }
        canvas.drawPath(arch, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#0A0D14") })
        val yearPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#212938")
            textSize = (min(w, h) * 0.025f).coerceAtLeast(11f)
            typeface = Typeface.create(Typeface.SERIF, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        }
        canvas.drawText("1904", tunnelCx, tunnelBaseY - th * 0.85f, yearPaint)

        // Shimmering alpine river at bottom right
        val riverTop = h * 0.78f
        canvas.drawRect(
            0f, riverTop, w, h,
            Paint().apply {
                shader = LinearGradient(0f, riverTop, 0f, h, Color.parseColor("#1D5CA8"), Color.parseColor("#0D3366"), Shader.TileMode.CLAMP)
            }
        )
        val ripplePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(95, 190, 232, 255)
            strokeWidth = 2.5f
            strokeCap = Paint.Cap.ROUND
        }
        for (r in 0..7) {
            val ry = riverTop + (r + 0.5f) * (h - riverTop) / 8f
            val rx = ((r * 130f + tSec * 36f) % w)
            canvas.drawLine(rx - 30f, ry, rx + 30f, ry, ripplePaint)
        }

        // Foreground dirt/gravel track bed + wooden trestle bridge
        val deckY = h * 0.66f
        val deckH = h * 0.14f
        canvas.drawRect(0f, deckY, w, deckY + deckH, Paint().apply {
            shader = LinearGradient(0f, deckY, 0f, deckY + deckH, Color.parseColor("#A4835E"), Color.parseColor("#61442B"), Shader.TileMode.CLAMP)
        })
        // Trestle timber supports into river
        val timberPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#5C3D24") }
        for (i in 0..5) {
            val tx = w * (0.08f + i * 0.17f)
            canvas.drawRect(tx - 6f, deckY + deckH, tx + 6f, h * 0.90f, timberPaint)
            canvas.drawLine(tx, deckY + deckH, tx + w * 0.15f, h * 0.88f, ink)
        }

        // Wooden railroad ties
        val tieColor = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#4E342E") }
        val scroll = (tSec * 22f) % 44f
        var tx = -44f - scroll
        while (tx < w + 44f) {
            canvas.drawRect(tx, deckY + deckH * 0.25f, tx + 18f, deckY + deckH * 0.88f, tieColor)
            canvas.drawRect(tx, deckY + deckH * 0.25f, tx + 18f, deckY + deckH * 0.88f, ink)
            tx += 44f
        }

        // Two steel rails with specular highlight
        val rail1Y = deckY + deckH * 0.36f
        val rail2Y = deckY + deckH * 0.72f
        val railPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#B0BEC5"); strokeWidth = (min(w, h) * 0.012f).coerceAtLeast(4f) }
        val railGlow = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#ECEFF1"); strokeWidth = 2f }
        listOf(rail1Y, rail2Y).forEach { ry ->
            canvas.drawLine(0f, ry, w, ry, railPaint)
            canvas.drawLine(0f, ry - 1.5f, w, ry - 1.5f, railGlow)
        }
    }

    private fun drawCalloutBanner(canvas: Canvas, w: Float, h: Float, text: String) {
        val bw = (w * 0.42f).coerceAtMost(290f)
        val bh = (h * 0.075f).coerceAtLeast(40f)
        val cx = w / 2f
        val top = h * 0.14f
        val rect = RectF(cx - bw / 2f, top, cx + bw / 2f, top + bh)
        canvas.drawRoundRect(rect, 14f, 14f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(225, 11, 14, 20) })
        canvas.drawRoundRect(rect, 14f, 14f, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#FFD54F"); style = Paint.Style.STROKE; strokeWidth = 3f
        })
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#FFD54F")
            textSize = (bh * 0.48f).coerceAtLeast(16f)
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        }
        canvas.drawText(text, cx, top + bh * 0.67f, p)
    }

    private fun drawStorySubtitle(canvas: Canvas, w: Float, h: Float, text: String, progress: Float) {
        val words = text.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
        if (words.isEmpty()) return
        // Show compact punchy phrase chunks (up to 4 words like short-form viral stickman videos)
        val chunkSize = 4
        val chunks = words.chunked(chunkSize)
        val chunkIdx = ((progress * chunks.size).toInt()).coerceIn(0, chunks.lastIndex)
        val line = chunks[chunkIdx].joinToString(" ")

        val fontSize = (min(w, h) * 0.068f).coerceIn(22f, 58f)
        val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = fontSize
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        }
        val outline = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.BLACK
            style = Paint.Style.STROKE
            strokeWidth = (fontSize * 0.22f).coerceAtLeast(5f)
            strokeJoin = Paint.Join.ROUND
            strokeCap = Paint.Cap.ROUND
            textSize = fontSize
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        }
        val y = h * 0.855f
        canvas.drawText(line, w / 2f, y, outline)
        canvas.drawText(line, w / 2f, y, fill)
    }

    private fun drawPineTree(canvas: Canvas, cx: Float, baseY: Float, height: Float, ink: Paint) {
        val trunk = RectF(cx - height * 0.07f, baseY - height * 0.25f, cx + height * 0.07f, baseY + height * 0.08f)
        canvas.drawRect(trunk, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#4E342E") })
        for (tier in 0..2) {
            val tierW = height * (0.42f - tier * 0.08f)
            val tierBase = baseY - height * (0.16f + tier * 0.24f)
            val tierTop = tierBase - height * 0.36f
            val p = Path().apply {
                moveTo(cx, tierTop)
                lineTo(cx - tierW, tierBase)
                lineTo(cx + tierW, tierBase)
                close()
            }
            val color = when (tier) {
                0 -> Color.parseColor("#244A34")
                1 -> Color.parseColor("#2E5E42")
                else -> Color.parseColor("#397352")
            }
            canvas.drawPath(p, Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = color })
            canvas.drawPath(p, ink)
        }
    }
}
