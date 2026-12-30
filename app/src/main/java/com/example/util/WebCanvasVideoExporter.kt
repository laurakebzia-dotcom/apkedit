package com.example.util

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.Rect
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaFormat
import android.media.MediaMuxer
import android.util.Base64
import android.webkit.WebView
import androidx.core.content.FileProvider
import com.example.data.StudioProject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import kotlin.coroutines.resume

data class VideoExportResult(
    val fileName: String,
    val frameCount: Int,
    val sizeKb: Long
)

object WebCanvasVideoExporter {

    private fun exportDimensions(aspectRatio: String): Pair<Int, Int> {
        return when (aspectRatio) {
            "9:16" -> 720 to 1280
            "1:1" -> 720 to 720
            else -> 1280 to 720
        }
    }

    private suspend fun captureFrameBitmap(
        webView: WebView,
        frame: Int,
        totalFrames: Int,
        fps: Int
    ): Bitmap? = withContext(Dispatchers.Main) {
        val dataUrl = suspendCancellableCoroutine<String?> { cont ->
            val script = "window.__capturePng ? window.__capturePng($frame, $totalFrames, $fps) : ''"
            webView.evaluateJavascript(script) { raw ->
                if (!cont.isActive) return@evaluateJavascript
                if (raw.isNullOrBlank() || raw == "null") {
                    cont.resume(null)
                } else {
                    val cleaned = raw.trim().removeSurrounding("\"").replace("\\u003d", "=")
                    cont.resume(cleaned)
                }
            }
        } ?: return@withContext null

        val prefixIndex = dataUrl.indexOf("base64,")
        if (prefixIndex < 0) return@withContext null
        val b64 = dataUrl.substring(prefixIndex + 7).replace("\\/", "/")
        val bytes = try {
            Base64.decode(b64, Base64.DEFAULT)
        } catch (_: IllegalArgumentException) {
            return@withContext null
        }
        withContext(Dispatchers.Default) {
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
        }
    }

    suspend fun exportPngFrame(
        context: Context,
        webView: WebView,
        project: StudioProject,
        playheadMs: Long
    ): Result<String> {
        return try {
            val fps = project.fps.toInt().coerceIn(24, 60)
            val totalFrames = ((project.durationMs / 1000.0) * fps).toInt().coerceAtLeast(1)
            val currentFrame = ((playheadMs / 1000.0) * fps).toInt().coerceIn(0, totalFrames - 1)
            val bitmap = captureFrameBitmap(webView, currentFrame, totalFrames, fps)
                ?: return Result.failure(IllegalStateException("Canvas belum siap. Tekan Run dulu."))

            val exportDir = File(context.cacheDir, "exports").apply { mkdirs() }
            val safeName = project.title.lowercase()
                .replace(Regex("[^a-z0-9]+"), "_")
                .trim('_')
                .take(24)
                .ifEmpty { "zeroframe" }
            val outFile = File(exportDir, "${safeName}_f${currentFrame}.png")

            withContext(Dispatchers.IO) {
                FileOutputStream(outFile).use { stream ->
                    bitmap.compress(Bitmap.CompressFormat.PNG, 100, stream)
                }
            }
            bitmap.recycle()

            shareFile(context, outFile, "image/png", "Share ZeroFrame PNG")
            Result.success(outFile.name)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun exportAndShareMp4(
        context: Context,
        webView: WebView,
        project: StudioProject,
        maxDurationMs: Long = 10_000L,
        onProgress: (Float, String) -> Unit
    ): Result<VideoExportResult> = withContext(Dispatchers.Default) {
        val (outW, outH) = exportDimensions(project.aspectRatio)
        val fps = project.fps.toInt().let { if (it >= 60) 30 else it.coerceIn(24, 30) }
        val durationMs = project.durationMs.coerceIn(2_000L, maxDurationMs)
        val totalFrames = ((durationMs / 1000.0) * fps).toInt().coerceAtLeast(24)

        val exportDir = File(context.cacheDir, "exports").apply { mkdirs() }
        val safeName = project.title.lowercase()
            .replace(Regex("[^a-z0-9]+"), "_")
            .trim('_')
            .take(24)
            .ifEmpty { "zeroframe" }
        val outFile = File(exportDir, "${safeName}_${fps}fps.mp4")
        if (outFile.exists()) outFile.delete()

        var encoder: MediaCodec? = null
        var muxer: MediaMuxer? = null
        var inputSurface: android.view.Surface? = null
        var muxerStarted = false

        try {
            val bitrate = when {
                project.ffmpegCrf <= 16 -> 6_500_000
                project.ffmpegCrf <= 22 -> 4_200_000
                else -> 2_600_000
            }
            val format = MediaFormat.createVideoFormat(MediaFormat.MIMETYPE_VIDEO_AVC, outW, outH).apply {
                setInteger(
                    MediaFormat.KEY_COLOR_FORMAT,
                    MediaCodecInfo.CodecCapabilities.COLOR_FormatSurface
                )
                setInteger(MediaFormat.KEY_BIT_RATE, bitrate)
                setInteger(MediaFormat.KEY_FRAME_RATE, fps)
                setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 1)
            }

            encoder = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_VIDEO_AVC)
            encoder.configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
            inputSurface = encoder.createInputSurface()
            encoder.start()

            muxer = MediaMuxer(outFile.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
            var trackIndex = -1
            val bufferInfo = MediaCodec.BufferInfo()
            val dstRect = Rect(0, 0, outW, outH)

            val activeEncoder = encoder
            val activeMuxer = muxer

            fun drainEncoder(endOfStream: Boolean) {
                if (endOfStream) {
                    activeEncoder.signalEndOfInputStream()
                }
                while (true) {
                    val outIndex = activeEncoder.dequeueOutputBuffer(bufferInfo, 10_000L)
                    when {
                        outIndex == MediaCodec.INFO_TRY_AGAIN_LATER -> {
                            if (!endOfStream) break
                        }
                        outIndex == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                            if (muxerStarted) throw IllegalStateException("Muxer format changed twice")
                            trackIndex = activeMuxer.addTrack(activeEncoder.outputFormat)
                            activeMuxer.start()
                            muxerStarted = true
                        }
                        outIndex >= 0 -> {
                            val encodedData = activeEncoder.getOutputBuffer(outIndex)
                                ?: throw IllegalStateException("Encoder output buffer was null")
                            if ((bufferInfo.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG) != 0) {
                                bufferInfo.size = 0
                            }
                            if (bufferInfo.size != 0 && muxerStarted) {
                                encodedData.position(bufferInfo.offset)
                                encodedData.limit(bufferInfo.offset + bufferInfo.size)
                                activeMuxer.writeSampleData(trackIndex, encodedData, bufferInfo)
                            }
                            activeEncoder.releaseOutputBuffer(outIndex, false)
                            if ((bufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                                break
                            }
                        }
                    }
                }
            }

            for (i in 0 until totalFrames) {
                val bmp = captureFrameBitmap(webView, i, totalFrames, fps)
                val canvas = inputSurface.lockCanvas(null)
                canvas.drawColor(Color.parseColor("#070A10"))
                if (bmp != null) {
                    val srcAspect = bmp.width.toFloat() / bmp.height.coerceAtLeast(1)
                    val dstAspect = outW.toFloat() / outH
                    if (srcAspect > dstAspect) {
                        val h = (outW / srcAspect).toInt()
                        val top = (outH - h) / 2
                        dstRect.set(0, top, outW, top + h)
                    } else {
                        val w = (outH * srcAspect).toInt()
                        val left = (outW - w) / 2
                        dstRect.set(left, 0, left + w, outH)
                    }
                    canvas.drawBitmap(bmp, null, dstRect, null)
                    bmp.recycle()
                }
                inputSurface.unlockCanvasAndPost(canvas)
                drainEncoder(false)

                if (i % 4 == 0 || i == totalFrames - 1) {
                    val pct = (i + 1).toFloat() / totalFrames
                    withContext(Dispatchers.Main) {
                        onProgress(pct, "Encoding frame ${i + 1} / $totalFrames ($fps FPS)...")
                    }
                }
            }

            withContext(Dispatchers.Main) {
                onProgress(0.98f, "Finalizing MP4 container...")
            }
            drainEncoder(true)

            if (muxerStarted) {
                muxer.stop()
            }
            muxer.release()
            muxer = null

            encoder.stop()
            encoder.release()
            encoder = null
            inputSurface.release()
            inputSurface = null

            val sizeKb = (outFile.length() / 1024L).coerceAtLeast(1L)
            withContext(Dispatchers.Main) {
                onProgress(1f, "Ready: ${outFile.name} ($sizeKb KB)")
                shareFile(context, outFile, "video/mp4", "Share ZeroFrame MP4")
            }

            Result.success(VideoExportResult(outFile.name, totalFrames, sizeKb))
        } catch (e: Exception) {
            try {
                if (muxerStarted) muxer?.stop()
            } catch (_: Exception) {
            }
            try {
                muxer?.release()
            } catch (_: Exception) {
            }
            try {
                encoder?.stop()
            } catch (_: Exception) {
            }
            try {
                encoder?.release()
            } catch (_: Exception) {
            }
            try {
                inputSurface?.release()
            } catch (_: Exception) {
            }
            Result.failure(e)
        }
    }

    private fun shareFile(context: Context, file: File, mimeType: String, title: String) {
        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            file
        )
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = mimeType
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        val chooser = Intent.createChooser(intent, title).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(chooser)
    }
}
