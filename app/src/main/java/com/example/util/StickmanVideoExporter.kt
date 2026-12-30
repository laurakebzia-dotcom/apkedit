package com.example.util

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Rect
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaFormat
import android.media.MediaMuxer
import android.os.Build
import android.util.Log
import androidx.core.content.FileProvider
import com.example.data.StagePreset
import com.example.data.StudioProject
import com.example.render.StickmanSceneRenderer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.coroutines.coroutineContext

/**
 * Hardware-accelerated on-device H.264/MP4 video exporter using MediaCodec + MediaMuxer.
 * Renders the exact 2.5D/3D stickman stage, vehicles, VFX, callouts, and bold outlined subtitles
 * frame-by-frame at the project's chosen FPS (24 / 30 / 60) and aspect ratio (9:16 / 16:9 / 1:1).
 */
object StickmanVideoExporter {

    private const val TAG = "StickmanVideoExporter"
    private const val MIME_TYPE = MediaFormat.MIMETYPE_VIDEO_AVC
    private const val TIMEOUT_US = 10_000L

    data class ExportResult(
        val fileName: String,
        val filePath: String,
        val frameCount: Int,
        val sizeKb: Long
    )

    suspend fun exportAndShareMp4(
        context: Context,
        project: StudioProject,
        maxDurationMs: Long = 15_000L,
        onProgress: (Float, String) -> Unit = { _, _ -> }
    ): Result<ExportResult> = withContext(Dispatchers.Default) {
        var encoder: MediaCodec? = null
        var muxer: MediaMuxer? = null
        var inputSurface: android.view.Surface? = null
        var muxerStarted = false

        try {
            val (width, height) = when (project.aspectRatio) {
                "9:16" -> 720 to 1280
                "1:1" -> 720 to 720
                else -> 1280 to 720
            }
            val fps = project.fps.toInt().coerceIn(24, 60)
            // Keep on-device preview renders snappy while respecting project duration up to cap
            val renderDurMs = project.durationMs.coerceIn(2000L, maxDurationMs)
            val totalFrames = ((renderDurMs / 1000.0) * fps).toInt().coerceAtLeast(fps)
            val bitRate = when (project.resolution) {
                "4K" -> 8_000_000
                "1080p" -> 5_000_000
                else -> 3_000_000
            }

            val stage = StagePreset.fromId(project.stageId)
            val stageBitmap: Bitmap? = stage.previewRes?.let { resId ->
                BitmapFactory.decodeResource(context.resources, resId)
            }

            val exportDir = File(context.cacheDir, "exports").apply { mkdirs() }
            val safeName = project.title.lowercase()
                .replace(Regex("[^a-z0-9]+"), "_")
                .trim('_')
                .take(24)
                .ifEmpty { "stickman_scene" }
            val outFile = File(exportDir, "zeroframe_${safeName}_${fps}fps.mp4")
            if (outFile.exists()) outFile.delete()

            val format = MediaFormat.createVideoFormat(MIME_TYPE, width, height).apply {
                setInteger(MediaFormat.KEY_COLOR_FORMAT, MediaCodecInfo.CodecCapabilities.COLOR_FormatSurface)
                setInteger(MediaFormat.KEY_BIT_RATE, bitRate)
                setInteger(MediaFormat.KEY_FRAME_RATE, fps)
                setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 1)
            }

            encoder = MediaCodec.createEncoderByType(MIME_TYPE)
            encoder.configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
            inputSurface = encoder.createInputSurface()
            encoder.start()

            muxer = MediaMuxer(outFile.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
            var trackIndex = -1
            val bufferInfo = MediaCodec.BufferInfo()

            fun drainEncoder(endOfStream: Boolean) {
                val enc = encoder ?: return
                val mx = muxer ?: return
                if (endOfStream) {
                    enc.signalEndOfInputStream()
                }
                while (true) {
                    val outIndex = enc.dequeueOutputBuffer(bufferInfo, TIMEOUT_US)
                    when {
                        outIndex == MediaCodec.INFO_TRY_AGAIN_LATER -> {
                            if (!endOfStream) break
                        }
                        outIndex == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                            if (muxerStarted) {
                                Log.w(TAG, "Output format changed twice; ignoring")
                            } else {
                                trackIndex = mx.addTrack(enc.outputFormat)
                                mx.start()
                                muxerStarted = true
                            }
                        }
                        outIndex >= 0 -> {
                            val encodedData = enc.getOutputBuffer(outIndex)
                            if (encodedData != null && bufferInfo.size > 0 && muxerStarted &&
                                (bufferInfo.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG) == 0
                            ) {
                                encodedData.position(bufferInfo.offset)
                                encodedData.limit(bufferInfo.offset + bufferInfo.size)
                                mx.writeSampleData(trackIndex, encodedData, bufferInfo)
                            }
                            enc.releaseOutputBuffer(outIndex, false)
                            if ((bufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) break
                        }
                    }
                }
            }

            val rect = Rect(0, 0, width, height)
            for (frameIdx in 0 until totalFrames) {
                coroutineContext.ensureActive()
                val tMs = (frameIdx.toDouble() / totalFrames.toDouble() * project.durationMs).toLong()
                    .coerceIn(0L, project.durationMs)

                drainEncoder(endOfStream = false)

                val canvas = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                    inputSurface.lockHardwareCanvas()
                } else {
                    inputSurface.lockCanvas(rect)
                }
                try {
                    StickmanSceneRenderer.renderFrame(
                        canvas = canvas,
                        width = width,
                        height = height,
                        project = project,
                        playheadMs = tMs,
                        isPlaying = true,
                        selectedActorId = null,
                        context = context,
                        showHud = false,
                        showAspectGuide = false,
                        stageBitmapOverride = stageBitmap
                    )
                } finally {
                    inputSurface.unlockCanvasAndPost(canvas)
                }

                if (frameIdx % 4 == 0 || frameIdx == totalFrames - 1) {
                    val pct = (frameIdx + 1).toFloat() / totalFrames.toFloat()
                    onProgress(pct, "Encoding frame ${frameIdx + 1}/$totalFrames (${fps}FPS)")
                }
            }

            drainEncoder(endOfStream = true)
            stageBitmap?.recycle()

            val sizeKb = (outFile.length() / 1024L).coerceAtLeast(1L)
            onProgress(1f, "Done! ${outFile.name} (${sizeKb} KB)")

            withContext(Dispatchers.Main) {
                val uri = FileProvider.getUriForFile(
                    context,
                    "${context.packageName}.fileprovider",
                    outFile
                )
                val shareIntent = Intent(Intent.ACTION_SEND).apply {
                    type = "video/mp4"
                    putExtra(Intent.EXTRA_STREAM, uri)
                    putExtra(Intent.EXTRA_TEXT, "ZeroFrame 2.5D Video — ${project.title} (${fps}FPS ${project.aspectRatio})")
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
                val chooser = Intent.createChooser(shareIntent, "Share / Save MP4 Video").apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                context.startActivity(chooser)
            }

            Result.success(ExportResult(outFile.name, outFile.absolutePath, totalFrames, sizeKb))
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "MP4 export failed", e)
            Result.failure(e)
        } finally {
            try { inputSurface?.release() } catch (_: Exception) {}
            try { encoder?.stop() } catch (_: Exception) {}
            try { encoder?.release() } catch (_: Exception) {}
            try { if (muxerStarted) muxer?.stop() } catch (_: Exception) {}
            try { muxer?.release() } catch (_: Exception) {}
        }
    }
}
