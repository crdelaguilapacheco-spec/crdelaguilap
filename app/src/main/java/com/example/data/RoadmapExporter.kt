package com.example.data

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.OpenableColumns
import androidx.core.content.FileProvider
import com.example.viewmodel.RoadmapLevel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.text.Normalizer
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class RoadmapExportResult(
    val fileName: String,
    val savedLocationLabel: String,
    val mediaUri: Uri,
    val shareUri: Uri,
    val sizeBytes: Long
)

object RoadmapExporter {

    fun buildSuggestedFileName(
        topic: String,
        level: RoadmapLevel,
        extension: String = "md"
    ): String {
        val normalized = Normalizer.normalize(topic.trim(), Normalizer.Form.NFD)
            .replace(Regex("\\p{InCombiningDiacriticalMarks}+"), "")
            .lowercase(Locale.US)
            .replace(Regex("[^a-z0-9]+"), "_")
            .trim('_')
            .take(36)
            .ifBlank { "habilidad" }
        val levelSlug = level.name.lowercase(Locale.US)
        val ext = extension.trimStart('.').ifBlank { "md" }
        return "SkillForge_Ruta_${normalized}_${levelSlug}.$ext"
    }

    fun buildDocumentContent(
        topic: String,
        level: RoadmapLevel,
        markdown: String,
        modelUsed: String
    ): String {
        val cleanTopic = topic.trim().ifBlank { "Ruta Educativa" }
        val dateLabel = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault()).format(Date())
        return buildString {
            appendLine("# Ruta Educativa: $cleanTopic")
            appendLine()
            appendLine("- **Nivel:** ${level.label}")
            appendLine("- **Modelo:** $modelUsed")
            appendLine("- **Generado:** $dateLabel")
            appendLine()
            appendLine("---")
            appendLine()
            appendLine(markdown.trim())
        }
    }

    suspend fun exportToDownloads(
        context: Context,
        topic: String,
        level: RoadmapLevel,
        markdown: String,
        modelUsed: String
    ): RoadmapExportResult = withContext(Dispatchers.IO) {
        val fileName = buildSuggestedFileName(topic, level)
        val content = buildDocumentContent(topic, level, markdown, modelUsed)
        val stagingDir = File(context.cacheDir, "roadmap_shares").apply { mkdirs() }
        pruneOldFiles(stagingDir)
        val stagedFile = File(stagingDir, fileName)
        stagedFile.writeText(content, Charsets.UTF_8)

        val saved = DeviceFileDownloader.saveFileToPublicDownloads(
            context = context,
            sourceFile = stagedFile,
            fileName = fileName,
            mimeType = "text/markdown",
            subfolder = "SkillForge"
        )

        RoadmapExportResult(
            fileName = fileName,
            savedLocationLabel = saved.locationLabel,
            mediaUri = saved.mediaUri,
            shareUri = saved.shareUri,
            sizeBytes = stagedFile.length()
        )
    }

    suspend fun exportToUri(
        context: Context,
        destinationUri: Uri,
        topic: String,
        level: RoadmapLevel,
        markdown: String,
        modelUsed: String
    ): RoadmapExportResult = withContext(Dispatchers.IO) {
        val content = buildDocumentContent(topic, level, markdown, modelUsed)
        val bytes = content.toByteArray(Charsets.UTF_8)
        context.contentResolver.openOutputStream(destinationUri, "w")?.use { output ->
            output.write(bytes)
            output.flush()
        } ?: throw IllegalStateException("No se pudo abrir la ubicación seleccionada para guardar la ruta.")

        val resolvedName = resolveDisplayName(context, destinationUri)
            ?: buildSuggestedFileName(topic, level)

        RoadmapExportResult(
            fileName = resolvedName,
            savedLocationLabel = "Carpeta elegida",
            mediaUri = destinationUri,
            shareUri = destinationUri,
            sizeBytes = bytes.size.toLong()
        )
    }

    suspend fun prepareShareFileUri(
        context: Context,
        topic: String,
        level: RoadmapLevel,
        markdown: String,
        modelUsed: String
    ): Pair<String, Uri> = withContext(Dispatchers.IO) {
        val fileName = buildSuggestedFileName(topic, level)
        val content = buildDocumentContent(topic, level, markdown, modelUsed)
        val stagingDir = File(context.cacheDir, "roadmap_shares").apply { mkdirs() }
        pruneOldFiles(stagingDir)
        val shareFile = File(stagingDir, fileName)
        shareFile.writeText(content, Charsets.UTF_8)
        val shareUri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            shareFile
        )
        fileName to shareUri
    }

    fun launchShareChooser(
        context: Context,
        topic: String,
        level: RoadmapLevel,
        markdown: String,
        modelUsed: String,
        fileName: String,
        shareUri: Uri?
    ): Boolean {
        val title = topic.trim().ifBlank { "Ruta Educativa SkillForge" }
        val textBody = buildDocumentContent(topic, level, markdown, modelUsed)
        if (shareUri != null) {
            val fileShare = Intent(Intent.ACTION_SEND).apply {
                type = "text/markdown"
                putExtra(Intent.EXTRA_SUBJECT, "Ruta Educativa: $title")
                putExtra(Intent.EXTRA_TITLE, fileName)
                putExtra(Intent.EXTRA_TEXT, textBody)
                putExtra(Intent.EXTRA_STREAM, shareUri)
                clipData = ClipData.newUri(context.contentResolver, fileName, shareUri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            val chooser = Intent.createChooser(fileShare, "Compartir ruta educativa").apply {
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            if (runCatching { context.startActivity(chooser) }.isSuccess) {
                return true
            }
        }

        val textShare = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, "Ruta Educativa: $title")
            putExtra(Intent.EXTRA_TEXT, textBody)
        }
        val fallbackChooser = Intent.createChooser(textShare, "Compartir ruta educativa").apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return runCatching { context.startActivity(fallbackChooser) }.isSuccess
    }

    private fun resolveDisplayName(context: Context, uri: Uri): String? = runCatching {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
            ?.use { cursor ->
                if (cursor.moveToFirst()) cursor.getString(0)?.takeIf { it.isNotBlank() } else null
            }
    }.getOrNull()

    private fun pruneOldFiles(dir: File, keepCount: Int = 8) {
        runCatching {
            val files = dir.listFiles()?.sortedByDescending { it.lastModified() } ?: return
            files.drop(keepCount).forEach { it.delete() }
        }
    }
}
