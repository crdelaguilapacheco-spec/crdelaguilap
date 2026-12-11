package com.example.data

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.Shader
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaFormat
import android.media.MediaMuxer
import android.util.Log
import com.example.model.VideoAspectRatio
import com.example.model.VideoResolution
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import java.io.File
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin

private const val TAG = "VideoFrameSynthesizer"
private const val VIDEO_FPS = 24

data class ChoreographyPlan(
    val motionStyle: String = "zoom_in",
    val startZoom: Float = 1.02f,
    val endZoom: Float = 1.22f,
    val panXStart: Float = -0.04f,
    val panXEnd: Float = 0.04f,
    val panYStart: Float = 0.02f,
    val panYEnd: Float = -0.02f,
    val rotationDeg: Float = 1.2f,
    val warmth: Float = 0.06f,
    val saturation: Float = 1.06f,
    val contrast: Float = 1.04f,
    val vignetteStrength: Float = 0.35f,
    val overlayMood: String = "light_leak",
    val easingCurve: String = "smooth",
    val sceneCaption: String = ""
) {
    fun clamped(): ChoreographyPlan = copy(
        startZoom = startZoom.coerceIn(1.0f, 1.45f),
        endZoom = endZoom.coerceIn(1.0f, 1.45f),
        panXStart = panXStart.coerceIn(-0.20f, 0.20f),
        panXEnd = panXEnd.coerceIn(-0.20f, 0.20f),
        panYStart = panYStart.coerceIn(-0.20f, 0.20f),
        panYEnd = panYEnd.coerceIn(-0.20f, 0.20f),
        rotationDeg = rotationDeg.coerceIn(-5.0f, 5.0f),
        warmth = warmth.coerceIn(-0.25f, 0.25f),
        saturation = saturation.coerceIn(0.60f, 1.45f),
        contrast = contrast.coerceIn(0.85f, 1.25f),
        vignetteStrength = vignetteStrength.coerceIn(0f, 0.75f)
    )
}

object VideoFrameSynthesizer {

    suspend fun synthesizeMp4FromPhoto(
        sourceBitmap: Bitmap,
        plan: ChoreographyPlan,
        aspectRatio: VideoAspectRatio,
        durationSeconds: Int,
        resolution: VideoResolution,
        outputFile: File,
        targetKeyframeBitmap: Bitmap? = null,
        onProgress: (Float) -> Unit
    ) {
        val safePlan = plan.clamped()
        val clampedDuration = durationSeconds.coerceIn(3, 20)
        val candidates = candidateDimensions(aspectRatio, resolution)

        var lastError: Throwable? = null
        for ((width, height) in candidates) {
            currentCoroutineContext().ensureActive()
            if (outputFile.exists()) {
                outputFile.delete()
            }
            try {
                encodeAtDimensions(
                    sourceBitmap = sourceBitmap,
                    targetKeyframeBitmap = targetKeyframeBitmap,
                    plan = safePlan,
                    width = width,
                    height = height,
                    durationSeconds = clampedDuration,
                    outputFile = outputFile,
                    onProgress = onProgress
                )
                if (outputFile.exists() && outputFile.length() > 0L) {
                    return
                }
            } catch (t: Throwable) {
                if (t is CancellationException) throw t
                Log.w(TAG, "Encoder failed at ${width}x${height}: ${t.message}")
                lastError = t
            }
        }
        throw IllegalStateException(
            lastError?.localizedMessage ?: "No se pudo codificar el video MP4 en este dispositivo.",
            lastError
        )
    }

    private fun candidateDimensions(
        aspectRatio: VideoAspectRatio,
        resolution: VideoResolution
    ): List<Pair<Int, Int>> = when (aspectRatio) {
        VideoAspectRatio.LANDSCAPE_16_9 -> when (resolution) {
            VideoResolution.RES_360P -> listOf(640 to 360, 640 to 368)
            VideoResolution.RES_720P -> listOf(1280 to 720, 640 to 360)
            VideoResolution.RES_1080P -> listOf(1920 to 1080, 1280 to 720, 640 to 360)
            VideoResolution.RES_4K -> listOf(3840 to 2160, 1920 to 1080, 1280 to 720, 640 to 360)
        }
        VideoAspectRatio.PORTRAIT_9_16 -> when (resolution) {
            VideoResolution.RES_360P -> listOf(360 to 640, 368 to 640)
            VideoResolution.RES_720P -> listOf(720 to 1280, 360 to 640)
            VideoResolution.RES_1080P -> listOf(1080 to 1920, 720 to 1280, 360 to 640)
            VideoResolution.RES_4K -> listOf(2160 to 3840, 1080 to 1920, 720 to 1280, 360 to 640)
        }
    }

    private fun bitRateForSize(width: Int, height: Int): Int {
        val pixels = width.toLong() * height.toLong()
        return when {
            pixels >= 3840L * 2160L -> 14_000_000
            pixels >= 1920L * 1080L -> 7_500_000
            pixels >= 1280L * 720L -> 4_000_000
            else -> 1_800_000
        }
    }

    private suspend fun encodeAtDimensions(
        sourceBitmap: Bitmap,
        targetKeyframeBitmap: Bitmap?,
        plan: ChoreographyPlan,
        width: Int,
        height: Int,
        durationSeconds: Int,
        outputFile: File,
        onProgress: (Float) -> Unit
    ) {
        val maxWorkEdge = (max(width, height) * 1.35f).roundToInt().coerceAtLeast(720)
        val workingBitmap = prepareWorkingBitmap(sourceBitmap, maxWorkEdge)
        val ownsWorkingBitmap = workingBitmap !== sourceBitmap

        val workingTargetBitmap = targetKeyframeBitmap?.let { prepareWorkingBitmap(it, maxWorkEdge) }
        val ownsTargetBitmap = workingTargetBitmap != null && workingTargetBitmap !== targetKeyframeBitmap

        val format = MediaFormat.createVideoFormat(MediaFormat.MIMETYPE_VIDEO_AVC, width, height).apply {
            setInteger(
                MediaFormat.KEY_COLOR_FORMAT,
                MediaCodecInfo.CodecCapabilities.COLOR_FormatSurface
            )
            setInteger(MediaFormat.KEY_BIT_RATE, bitRateForSize(width, height))
            setInteger(MediaFormat.KEY_FRAME_RATE, VIDEO_FPS)
            setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 1)
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.Q) {
                setInteger(MediaFormat.KEY_MAX_B_FRAMES, 0)
            }
        }

        val codec = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_VIDEO_AVC)
        codec.configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
        val inputSurface = codec.createInputSurface()
        codec.start()

        val muxer = MediaMuxer(outputFile.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
        var muxerStarted = false
        var trackIndex = -1
        var encodedFrameIndex = 0L
        val frameDurationUs = 1_000_000L / VIDEO_FPS
        val bufferInfo = MediaCodec.BufferInfo()

        val encodeContext = currentCoroutineContext()

        fun drainEncoder(endOfStream: Boolean) {
            if (endOfStream) {
                runCatching { codec.signalEndOfInputStream() }
            }
            val timeoutUs = if (endOfStream) 10_000L else 0L
            var eosTryAgainCount = 0
            var nonEosIterations = 0
            val maxEosTryAgain = 250 // ~2.5s max wait if software MediaCodec stalls on EOS
            val maxNonEosIterations = 64

            while (true) {
                encodeContext.ensureActive()
                val outputBufferId = codec.dequeueOutputBuffer(bufferInfo, timeoutUs)
                when {
                    outputBufferId == MediaCodec.INFO_TRY_AGAIN_LATER -> {
                        if (!endOfStream) break
                        eosTryAgainCount++
                        if (eosTryAgainCount >= maxEosTryAgain) {
                            Log.w(TAG, "EOS drain timed out after $eosTryAgainCount tries; finalizing MP4.")
                            break
                        }
                    }
                    outputBufferId == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                        if (!muxerStarted) {
                            val newFormat = codec.outputFormat
                            trackIndex = muxer.addTrack(newFormat)
                            muxer.start()
                            muxerStarted = true
                        }
                    }
                    outputBufferId >= 0 -> {
                        eosTryAgainCount = 0
                        val encodedData = codec.getOutputBuffer(outputBufferId)
                            ?: throw IllegalStateException("Buffer de salida nulo en MediaCodec.")
                        if ((bufferInfo.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG) != 0) {
                            bufferInfo.size = 0
                        }
                        if (bufferInfo.size > 0 && muxerStarted) {
                            bufferInfo.presentationTimeUs = encodedFrameIndex * frameDurationUs
                            encodedFrameIndex++
                            encodedData.position(bufferInfo.offset)
                            encodedData.limit(bufferInfo.offset + bufferInfo.size)
                            muxer.writeSampleData(trackIndex, encodedData, bufferInfo)
                        }
                        codec.releaseOutputBuffer(outputBufferId, false)
                        if ((bufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                            break
                        }
                        if (!endOfStream) {
                            nonEosIterations++
                            if (nonEosIterations >= maxNonEosIterations) break
                        }
                    }
                }
            }
        }

        try {
            val totalFrames = (durationSeconds * VIDEO_FPS).coerceAtLeast(VIDEO_FPS)
            val gradingFilter = buildGradingFilter(plan)
            val bitmapPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
                colorFilter = gradingFilter
            }
            val morphPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
                colorFilter = gradingFilter
            }

            val vignettePaint = if (plan.vignetteStrength > 0.02f) {
                Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    val edgeAlpha = (plan.vignetteStrength * 210f).roundToInt().coerceIn(0, 220)
                    shader = RadialGradient(
                        width * 0.5f,
                        height * 0.5f,
                        max(width, height) * 0.72f,
                        intArrayOf(
                            Color.TRANSPARENT,
                            Color.argb((edgeAlpha * 0.35f).roundToInt(), 0, 0, 0),
                            Color.argb(edgeAlpha, 0, 0, 0)
                        ),
                        floatArrayOf(0.45f, 0.78f, 1f),
                        Shader.TileMode.CLAMP
                    )
                }
            } else {
                null
            }

            val overlayPaint = Paint(Paint.ANTI_ALIAS_FLAG)
            val drawMatrix = Matrix()
            val targetMatrix = Matrix()

            val baseScale = max(
                width.toFloat() / workingBitmap.width.toFloat(),
                height.toFloat() / workingBitmap.height.toFloat()
            ) * 1.07f

            val targetBaseScale = if (workingTargetBitmap != null) {
                max(
                    width.toFloat() / workingTargetBitmap.width.toFloat(),
                    height.toFloat() / workingTargetBitmap.height.toFloat()
                ) * 1.07f
            } else {
                baseScale
            }

            for (frameIdx in 0 until totalFrames) {
                currentCoroutineContext().ensureActive()

                val t = if (totalFrames <= 1) 0f else frameIdx.toFloat() / (totalFrames - 1).toFloat()
                val eased = applyEasing(plan.easingCurve, t)

                val zoom = lerp(plan.startZoom, plan.endZoom, eased) + when (plan.motionStyle) {
                    "breathing" -> 0.04f * sin(2.0 * PI * t).toFloat()
                    "dolly_zoom" -> 0.08f * sin(PI * t).toFloat()
                    else -> 0f
                }

                val panX = lerp(plan.panXStart, plan.panXEnd, eased) + when (plan.motionStyle) {
                    "orbit" -> 0.035f * sin(2.0 * PI * t).toFloat()
                    "handheld_drift" -> 0.014f * sin(4.0 * PI * t).toFloat()
                    else -> 0f
                }

                val panY = lerp(plan.panYStart, plan.panYEnd, eased) + when (plan.motionStyle) {
                    "orbit" -> 0.024f * cos(2.0 * PI * t).toFloat()
                    "handheld_drift" -> 0.011f * cos(3.0 * PI * t).toFloat()
                    "tilt_reveal" -> -0.055f * (eased - 0.5f)
                    else -> 0f
                }

                val rotation = plan.rotationDeg * (eased - 0.5f) + if (plan.motionStyle == "handheld_drift") {
                    0.85f * sin(3.0 * PI * t).toFloat()
                } else {
                    0f
                }

                val canvas: Canvas = inputSurface.lockCanvas(null)
                try {
                    canvas.drawColor(Color.BLACK)

                    drawMatrix.reset()
                    drawMatrix.postTranslate(-workingBitmap.width * 0.5f, -workingBitmap.height * 0.5f)
                    val totalScale = baseScale * zoom
                    drawMatrix.postScale(totalScale, totalScale)
                    drawMatrix.postRotate(rotation)
                    drawMatrix.postTranslate(
                        width * (0.5f + panX),
                        height * (0.5f + panY)
                    )
                    canvas.drawBitmap(workingBitmap, drawMatrix, bitmapPaint)

                    if (workingTargetBitmap != null) {
                        // Smooth morph cross-dissolve from reference photo (0 -> 1) with gentle hold
                        val morphProgress = ((t - 0.12f) / 0.76f).coerceIn(0f, 1f)
                        val morphAlpha = ((0.5f - 0.5f * cos(PI * morphProgress)).toFloat() * 255f)
                            .roundToInt()
                            .coerceIn(0, 255)
                        if (morphAlpha > 0) {
                            targetMatrix.reset()
                            targetMatrix.postTranslate(
                                -workingTargetBitmap.width * 0.5f,
                                -workingTargetBitmap.height * 0.5f
                            )
                            val targetScale = targetBaseScale * zoom
                            targetMatrix.postScale(targetScale, targetScale)
                            targetMatrix.postRotate(rotation)
                            targetMatrix.postTranslate(
                                width * (0.5f + panX),
                                height * (0.5f + panY)
                            )
                            morphPaint.alpha = morphAlpha
                            canvas.drawBitmap(workingTargetBitmap, targetMatrix, morphPaint)
                        }
                    }

                    drawMoodOverlay(
                        canvas = canvas,
                        mood = plan.overlayMood,
                        t = t,
                        width = width.toFloat(),
                        height = height.toFloat(),
                        paint = overlayPaint
                    )

                    if (vignettePaint != null) {
                        canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), vignettePaint)
                    }
                } finally {
                    inputSurface.unlockCanvasAndPost(canvas)
                }

                drainEncoder(endOfStream = false)

                if (frameIdx % 4 == 0 || frameIdx == totalFrames - 1) {
                    onProgress((frameIdx + 1).toFloat() / totalFrames.toFloat())
                }
            }

            drainEncoder(endOfStream = true)
        } finally {
            runCatching { codec.stop() }
            runCatching { codec.release() }
            runCatching { inputSurface.release() }
            if (muxerStarted) {
                runCatching { muxer.stop() }
            }
            runCatching { muxer.release() }
            if (ownsWorkingBitmap && !workingBitmap.isRecycled) {
                workingBitmap.recycle()
            }
            if (ownsTargetBitmap) {
                workingTargetBitmap?.let { if (!it.isRecycled) it.recycle() }
            }
        }
    }

    private fun applyEasing(curve: String, t: Float): Float = when (curve) {
        "ease_out_punch" -> 1f - (1f - t).pow(2.4f)
        "linear_drift" -> t
        "pulse_wave" -> ((0.5f - 0.5f * cos(PI * t)).toFloat() * 0.85f + 0.15f * sin(2.0 * PI * t).toFloat())
            .coerceIn(0f, 1f)
        else -> (0.5f - 0.5f * cos(PI * t)).toFloat()
    }

    private fun buildGradingFilter(plan: ChoreographyPlan): ColorMatrixColorFilter? {
        val hasWarmth = kotlin.math.abs(plan.warmth) > 0.01f
        val hasSat = kotlin.math.abs(plan.saturation - 1f) > 0.02f
        val hasContrast = kotlin.math.abs(plan.contrast - 1f) > 0.02f
        if (!hasWarmth && !hasSat && !hasContrast) return null

        val combined = ColorMatrix()
        if (hasSat) {
            val satMatrix = ColorMatrix().apply { setSaturation(plan.saturation) }
            combined.postConcat(satMatrix)
        }
        if (hasContrast) {
            val c = plan.contrast
            val translate = (-0.5f * c + 0.5f) * 255f
            combined.postConcat(
                ColorMatrix(
                    floatArrayOf(
                        c, 0f, 0f, 0f, translate,
                        0f, c, 0f, 0f, translate,
                        0f, 0f, c, 0f, translate,
                        0f, 0f, 0f, 1f, 0f
                    )
                )
            )
        }
        if (hasWarmth) {
            val w = plan.warmth
            combined.postConcat(
                ColorMatrix(
                    floatArrayOf(
                        1f + w * 0.45f, 0f, 0f, 0f, w * 14f,
                        0f, 1f + w * 0.12f, 0f, 0f, w * 5f,
                        0f, 0f, 1f - w * 0.35f, 0f, -w * 10f,
                        0f, 0f, 0f, 1f, 0f
                    )
                )
            )
        }
        return ColorMatrixColorFilter(combined)
    }

    private fun prepareWorkingBitmap(source: Bitmap, maxEdge: Int): Bitmap {
        val currentMax = max(source.width, source.height)
        if (currentMax <= maxEdge) {
            return if (source.config == Bitmap.Config.ARGB_8888) {
                source
            } else {
                source.copy(Bitmap.Config.ARGB_8888, false)
            }
        }
        val scale = maxEdge.toFloat() / currentMax.toFloat()
        val targetW = (source.width * scale).roundToInt().coerceAtLeast(1)
        val targetH = (source.height * scale).roundToInt().coerceAtLeast(1)
        return Bitmap.createScaledBitmap(source, targetW, targetH, true)
    }

    private fun drawMoodOverlay(
        canvas: Canvas,
        mood: String,
        t: Float,
        width: Float,
        height: Float,
        paint: Paint
    ) {
        when (mood) {
            "dust_particles" -> {
                for (i in 0 until 20) {
                    val seed = i * 0.6180339f
                    val px = ((seed * 3.1f + t * (0.12f + (i % 3) * 0.04f)) % 1.0f) * width
                    val py = ((1.15f - ((seed * 1.9f + t * 0.25f) % 1.15f))) * height
                    val pulse = 0.45f + 0.55f * sin(2.0 * PI * (t * 2f + seed)).toFloat()
                    val radius = (min(width, height) * (0.004f + (i % 4) * 0.002f)) * (0.8f + 0.35f * pulse)
                    paint.shader = null
                    paint.color = Color.argb((74 * pulse).roundToInt().coerceIn(12, 95), 255, 244, 214)
                    canvas.drawCircle(px, py, radius, paint)
                }
            }
            "bokeh_orb" -> {
                for (i in 0 until 10) {
                    val seed = i * 0.732f
                    val px = ((seed * 1.7f + 0.08f * sin(2.0 * PI * (t + seed)).toFloat()) % 1.0f) * width
                    val py = ((seed * 2.3f + t * 0.14f) % 1.0f) * height
                    val radius = min(width, height) * (0.032f + (i % 3) * 0.018f)
                    val alpha = (26 + 24 * sin(2.0 * PI * (t + seed)).toFloat()).roundToInt().coerceIn(14, 54)
                    paint.shader = RadialGradient(
                        px,
                        py,
                        radius,
                        intArrayOf(
                            Color.argb(alpha, 255, 224, 165),
                            Color.argb(alpha / 3, 120, 235, 220),
                            Color.TRANSPARENT
                        ),
                        floatArrayOf(0f, 0.7f, 1f),
                        Shader.TileMode.CLAMP
                    )
                    canvas.drawCircle(px, py, radius, paint)
                }
                paint.shader = null
            }
            "rain_streaks" -> {
                paint.shader = null
                paint.strokeWidth = max(1.5f, min(width, height) * 0.0022f)
                paint.strokeCap = Paint.Cap.ROUND
                for (i in 0 until 26) {
                    val seed = i * 0.417f
                    val startX = ((seed * 3.7f + t * 0.18f) % 1.1f) * width - width * 0.05f
                    val startY = ((seed * 2.9f + t * 2.1f) % 1.15f) * height - height * 0.08f
                    val len = height * (0.045f + (i % 3) * 0.02f)
                    paint.color = Color.argb(58 + (i % 4) * 14, 195, 228, 255)
                    canvas.drawLine(startX, startY, startX - len * 0.16f, startY + len, paint)
                }
            }
            "neon_sweep" -> {
                val offset = (t * 1.4f - 0.2f)
                paint.shader = LinearGradient(
                    width * offset,
                    0f,
                    width * (offset + 0.45f),
                    height,
                    intArrayOf(
                        Color.TRANSPARENT,
                        Color.argb(54, 45, 212, 191),
                        Color.argb(46, 236, 72, 153),
                        Color.TRANSPARENT
                    ),
                    floatArrayOf(0f, 0.35f, 0.65f, 1f),
                    Shader.TileMode.CLAMP
                )
                canvas.drawRect(0f, 0f, width, height, paint)
                paint.shader = null
            }
            "film_grain" -> {
                val barHeight = height * 0.045f
                paint.shader = null
                paint.color = Color.argb(190, 5, 7, 11)
                canvas.drawRect(0f, 0f, width, barHeight, paint)
                canvas.drawRect(0f, height - barHeight, width, height, paint)
                for (i in 0 until 24) {
                    val x = (((i * 37 + (t * 97).roundToInt()) % 100) / 100f) * width
                    val y = (((i * 53 + (t * 71).roundToInt()) % 100) / 100f) * height
                    paint.color = Color.argb(28, 255, 255, 255)
                    canvas.drawCircle(x, y, max(1.2f, min(width, height) * 0.002f), paint)
                }
            }
            "light_leak" -> {
                val cx = width * (0.15f + 0.70f * t)
                val cy = height * (0.22f + 0.12f * sin(PI * t).toFloat())
                val radius = max(width, height) * 0.55f
                paint.shader = RadialGradient(
                    cx,
                    cy,
                    radius,
                    intArrayOf(
                        Color.argb(64, 255, 196, 120),
                        Color.argb(26, 180, 140, 255),
                        Color.TRANSPARENT
                    ),
                    floatArrayOf(0f, 0.45f, 1f),
                    Shader.TileMode.CLAMP
                )
                canvas.drawRect(0f, 0f, width, height, paint)
                paint.shader = null
            }
            "pulse_glow" -> {
                val pulse = 0.5f + 0.5f * sin(2.0 * PI * t * 1.5f).toFloat()
                val radius = max(width, height) * (0.42f + 0.14f * pulse)
                paint.shader = RadialGradient(
                    width * 0.5f,
                    height * 0.48f,
                    radius,
                    intArrayOf(
                        Color.argb((42 + 28 * pulse).roundToInt(), 160, 225, 255),
                        Color.TRANSPARENT
                    ),
                    floatArrayOf(0f, 1f),
                    Shader.TileMode.CLAMP
                )
                canvas.drawRect(0f, 0f, width, height, paint)
                paint.shader = null
            }
            "cinematic_bars" -> {
                val barHeight = height * 0.065f
                paint.shader = null
                paint.color = Color.argb(220, 6, 9, 15)
                canvas.drawRect(0f, 0f, width, barHeight, paint)
                canvas.drawRect(0f, height - barHeight, width, height, paint)
            }
            "terminal_scan" -> {
                // Subtle CRT scanlines
                paint.shader = null
                paint.color = Color.argb(18, 16, 185, 129)
                paint.strokeWidth = 1.2f
                var sy = 0f
                while (sy < height) {
                    canvas.drawLine(0f, sy, width, sy, paint)
                    sy += 4.5f
                }
                // Moving vertical phosphor beam sweep
                val beamY = ((t * 1.35f) % 1.1f) * height
                paint.shader = LinearGradient(
                    0f, beamY - height * 0.08f,
                    0f, beamY + height * 0.08f,
                    intArrayOf(
                        Color.TRANSPARENT,
                        Color.argb(48, 52, 211, 153),
                        Color.argb(72, 45, 212, 191),
                        Color.TRANSPARENT
                    ),
                    floatArrayOf(0f, 0.45f, 0.55f, 1f),
                    Shader.TileMode.CLAMP
                )
                canvas.drawRect(0f, beamY - height * 0.08f, width, beamY + height * 0.08f, paint)
                paint.shader = null
            }
            "data_stream" -> {
                // Vertical data telemetry streaming bars
                paint.shader = null
                paint.strokeCap = Paint.Cap.ROUND
                for (i in 0 until 18) {
                    val seed = i * 0.582f
                    val colX = ((seed * 4.1f) % 1.0f) * width
                    val colY = ((seed * 2.3f + t * 1.8f) % 1.2f) * height - height * 0.1f
                    val barLen = height * (0.05f + (i % 4) * 0.025f)
                    paint.strokeWidth = max(2.0f, min(width, height) * 0.0035f)
                    paint.color = Color.argb(45 + (i % 3) * 20, 56, 189, 248)
                    canvas.drawLine(colX, colY, colX, colY + barLen, paint)
                }
            }
            "omni_pulse" -> {
                // Concentric multimodal audio/video omni waves
                val wavePhase = (t * 2.2f) % 1.0f
                val cx = width * 0.5f
                val cy = height * 0.5f
                paint.style = Paint.Style.STROKE
                paint.shader = null
                for (w in 0..2) {
                    val ringT = (wavePhase + w * 0.33f) % 1.0f
                    val radius = max(width, height) * 0.65f * ringT
                    val alpha = ((1f - ringT) * 75f).roundToInt().coerceIn(0, 75)
                    paint.strokeWidth = max(2.5f, 8f * (1f - ringT))
                    paint.color = Color.argb(alpha, 192, 132, 252) // purple neon
                    canvas.drawCircle(cx, cy, radius, paint)
                }
                paint.style = Paint.Style.FILL
            }
            else -> Unit
        }
    }

    private fun lerp(a: Float, b: Float, t: Float): Float = a + (b - a) * t
}
