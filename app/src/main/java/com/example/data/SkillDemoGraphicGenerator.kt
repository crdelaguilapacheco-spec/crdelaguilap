package com.example.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.net.Uri
import com.example.model.GeminiSkillInfo
import com.example.model.VideoAspectRatio
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream

object SkillDemoGraphicGenerator {

    suspend fun generateGraphicCard(
        context: Context,
        skill: GeminiSkillInfo,
        aspectRatio: VideoAspectRatio = VideoAspectRatio.LANDSCAPE_16_9
    ): Pair<Uri, String> = withContext(Dispatchers.IO) {
        val (width, height) = if (aspectRatio == VideoAspectRatio.PORTRAIT_9_16) {
            720 to 1280
        } else {
            1280 to 720
        }

        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)

        // Background dark gradient
        val bgPaint = Paint().apply {
            shader = LinearGradient(
                0f, 0f, width.toFloat(), height.toFloat(),
                intArrayOf(
                    Color.rgb(7, 10, 18),
                    Color.rgb(11, 20, 38),
                    Color.rgb(6, 9, 16)
                ),
                floatArrayOf(0f, 0.55f, 1f),
                Shader.TileMode.CLAMP
            )
        }
        canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), bgPaint)

        // Subtle tech grid lines
        val gridPaint = Paint().apply {
            color = Color.argb(22, 56, 189, 248)
            strokeWidth = 1f
        }
        val gridSize = 48f
        var gx = 0f
        while (gx < width) {
            canvas.drawLine(gx, 0f, gx, height.toFloat(), gridPaint)
            gx += gridSize
        }
        var gy = 0f
        while (gy < height) {
            canvas.drawLine(0f, gy, width.toFloat(), gy, gridPaint)
            gy += gridSize
        }

        // Corner accents
        val accentPaint = Paint().apply {
            color = Color.rgb(45, 212, 191)
            strokeWidth = 3f
            style = Paint.Style.STROKE
        }
        val cornerLen = 28f
        val margin = 20f
        // Top-left
        canvas.drawLine(margin, margin, margin + cornerLen, margin, accentPaint)
        canvas.drawLine(margin, margin, margin, margin + cornerLen, accentPaint)
        // Top-right
        canvas.drawLine(width - margin, margin, width - margin - cornerLen, margin, accentPaint)
        canvas.drawLine(width - margin, margin, width - margin, margin + cornerLen, accentPaint)
        // Bottom-left
        canvas.drawLine(margin, height - margin, margin + cornerLen, height - margin, accentPaint)
        canvas.drawLine(margin, height - margin, margin, height - margin - cornerLen, accentPaint)
        // Bottom-right
        canvas.drawLine(width - margin, height - margin, width - margin - cornerLen, height - margin, accentPaint)
        canvas.drawLine(width - margin, height - margin, width - margin, height - margin - cornerLen, accentPaint)

        // Top Kicker & Badge
        val kickerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(45, 212, 191)
            textSize = 20f
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
        }
        canvas.drawText("SKILLFORGE PRO • DEMOSTRACIÓN DE HABILIDAD", 44f, 60f, kickerPaint)

        val statusDotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(16, 185, 129)
        }
        canvas.drawCircle(width - 240f, 54f, 6f, statusDotPaint)

        val statusTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(203, 213, 225)
            textSize = 15f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        canvas.drawText("DEMOSTRACIÓN ACTIVA", width - 224f, 59f, statusTextPaint)

        // Title
        val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = if (aspectRatio == VideoAspectRatio.PORTRAIT_9_16) 42f else 54f
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
        }
        canvas.drawText(skill.title, 44f, 130f, titlePaint)

        // Badge pill
        val badgeBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(180, 15, 23, 42)
            style = Paint.Style.FILL
        }
        val badgeBorderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(120, 56, 189, 248)
            strokeWidth = 2f
            style = Paint.Style.STROKE
        }
        val badgeRect = RectF(44f, 150f, 44f + 320f, 192f)
        canvas.drawRoundRect(badgeRect, 10f, 10f, badgeBgPaint)
        canvas.drawRoundRect(badgeRect, 10f, 10f, badgeBorderPaint)

        val badgeTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(56, 189, 248)
            textSize = 18f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        canvas.drawText(skill.badge.uppercase(), 60f, 178f, badgeTextPaint)

        // Terminal Box
        val termTop = 216f
        val termBottom = if (aspectRatio == VideoAspectRatio.PORTRAIT_9_16) height - 160f else height - 100f
        val termLeft = 44f
        val termRight = width - 44f
        val termRect = RectF(termLeft, termTop, termRight, termBottom)

        val termBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(3, 5, 10)
            style = Paint.Style.FILL
        }
        val termBorderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(140, 51, 65, 85)
            strokeWidth = 2f
            style = Paint.Style.STROKE
        }
        canvas.drawRoundRect(termRect, 16f, 16f, termBgPaint)
        canvas.drawRoundRect(termRect, 16f, 16f, termBorderPaint)

        // Terminal window header bar
        val barPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(15, 23, 42)
            style = Paint.Style.FILL
        }
        val barRect = RectF(termLeft, termTop, termRight, termTop + 44f)
        canvas.drawRoundRect(barRect, 16f, 16f, barPaint)
        canvas.drawRect(termLeft, termTop + 24f, termRight, termTop + 44f, barPaint)

        // Terminal traffic lights
        val dotClose = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(239, 68, 68) }
        val dotMin = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(245, 158, 11) }
        val dotMax = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(16, 185, 129) }
        canvas.drawCircle(termLeft + 24f, termTop + 22f, 7f, dotClose)
        canvas.drawCircle(termLeft + 48f, termTop + 22f, 7f, dotMin)
        canvas.drawCircle(termLeft + 72f, termTop + 22f, 7f, dotMax)

        val termTitlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(148, 163, 184)
            textSize = 16f
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.NORMAL)
        }
        canvas.drawText("bash - gemini-skills@cloud", termLeft + 104f, termTop + 28f, termTitlePaint)

        // Terminal Body Content
        val promptPromptPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(56, 189, 248)
            textSize = 21f
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
        }
        val cmdPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(226, 232, 240)
            textSize = 21f
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.NORMAL)
        }
        val greenTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(52, 211, 153)
            textSize = 19f
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.NORMAL)
        }
        val dimTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(148, 163, 184)
            textSize = 17f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
        }

        var ty = termTop + 84f
        canvas.drawText("$", termLeft + 24f, ty, promptPromptPaint)
        canvas.drawText(" ${skill.installCommand}", termLeft + 48f, ty, cmdPaint)

        ty += 40f
        canvas.drawText("[✓] Habilidad vinculada y verificada en el entorno", termLeft + 24f, ty, greenTextPaint)

        ty += 44f
        canvas.drawText("$", termLeft + 24f, ty, promptPromptPaint)
        val shortCmd = if (skill.sampleCliCommand.length > 56) {
            skill.sampleCliCommand.take(54) + "…"
        } else {
            skill.sampleCliCommand
        }
        canvas.drawText(" $shortCmd", termLeft + 48f, ty, cmdPaint)

        ty += 50f
        val linePaint = Paint().apply {
            color = Color.argb(80, 51, 65, 85)
            strokeWidth = 1f
        }
        canvas.drawLine(termLeft + 20f, ty, termRight - 20f, ty, linePaint)

        ty += 34f
        val capPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(241, 245, 249)
            textSize = 18f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        canvas.drawText("Capacidades clave para animación de demostración:", termLeft + 24f, ty, capPaint)

        skill.highlights.take(if (aspectRatio == VideoAspectRatio.PORTRAIT_9_16) 4 else 3).forEach { bullet ->
            ty += 34f
            canvas.drawText("• $bullet", termLeft + 36f, ty, dimTextPaint)
        }

        // Footer tags
        val footerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(100, 116, 139)
            textSize = 16f
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.NORMAL)
        }
        val ratioTag = if (aspectRatio == VideoAspectRatio.LANDSCAPE_16_9) "16:9 HD" else "9:16 Vertical"
        canvas.drawText(
            "Google Gemini AI • Interactions API • SkillForge Studio • $ratioTag",
            44f,
            height - 36f,
            footerPaint
        )

        // Save to cache file
        val outDir = File(context.cacheDir, "skill_cards").apply { mkdirs() }
        val outFile = File(outDir, "skill_card_${skill.id}_${aspectRatio.apiValue.replace(':', 'x')}.jpg")
        FileOutputStream(outFile).use { fos ->
            bitmap.compress(Bitmap.CompressFormat.JPEG, 95, fos)
        }
        bitmap.recycle()

        Pair(Uri.fromFile(outFile), "${width} x ${height} px")
    }
}
