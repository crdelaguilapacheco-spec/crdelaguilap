package com.example.data

import android.app.Activity
import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.content.FileProvider
import com.example.model.GeneratedVideoClip
import com.example.model.GroundedResult
import com.example.model.VideoExportFormat
import java.io.File

object ShareIntentHelper {

    fun buildSearchResultShareText(
        result: GroundedResult,
        query: String? = null
    ): String = buildString {
        val cleanQuery = query?.trim().orEmpty()
        if (cleanQuery.isNotBlank()) {
            append("Consulta: ")
            append(cleanQuery)
            append("\n\n")
        }
        append(result.text.trim())

        if (result.sources.isNotEmpty()) {
            append("\n\nFuentes verificadas:\n")
            result.sources.take(5).forEach { source ->
                append("- ")
                append(source.title.ifBlank { source.uri })
                append(": ")
                append(source.uri)
                append('\n')
            }
        }

        if (result.searchQueries.isNotEmpty()) {
            append("\nBúsquedas relacionadas: ")
            append(result.searchQueries.joinToString(", "))
            append('\n')
        }

        if (result.modelUsed.isNotBlank()) {
            append("\nGenerado con SkillForge (")
            append(result.modelUsed)
            append(')')
        }
    }.trim()

    fun createSearchResultShareIntent(
        result: GroundedResult,
        query: String? = null
    ): Intent {
        val cleanQuery = query?.trim().orEmpty()
        val subject = if (cleanQuery.isNotBlank()) {
            "Búsqueda SkillForge: ${cleanQuery.take(64)}"
        } else {
            "Resultado de búsqueda • SkillForge"
        }
        val body = buildSearchResultShareText(result = result, query = cleanQuery)
        return Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, subject)
            putExtra(Intent.EXTRA_TITLE, subject)
            putExtra(Intent.EXTRA_TEXT, body)
        }
    }

    fun shareSearchResult(
        context: Context,
        result: GroundedResult,
        query: String? = null,
        onError: (String) -> Unit = {}
    ): Boolean = runCatching {
        val shareIntent = createSearchResultShareIntent(result = result, query = query)
        val chooser = Intent.createChooser(shareIntent, "Compartir resultado de búsqueda").apply {
            if (context !is Activity) {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
        }
        context.startActivity(chooser)
        true
    }.getOrElse { error ->
        onError(error.localizedMessage ?: "No se encontró ninguna aplicación compatible para compartir el resultado.")
        false
    }

    fun resolveShareableVideoUri(
        context: Context,
        clip: GeneratedVideoClip,
        savedMediaUri: Uri? = null
    ): Uri {
        if (savedMediaUri != null) {
            return savedMediaUri
        }
        val file = File(clip.localFilePath)
        if (!file.exists() || file.length() <= 0L) {
            throw IllegalStateException("El archivo del video aún no está disponible localmente.")
        }
        val authority = "${context.packageName}.fileprovider"
        return runCatching {
            FileProvider.getUriForFile(context, authority, file)
        }.getOrElse {
            val cacheCopy = File(context.cacheDir, file.name)
            if (cacheCopy.absolutePath != file.absolutePath) {
                file.copyTo(cacheCopy, overwrite = true)
            }
            FileProvider.getUriForFile(context, authority, cacheCopy)
        }
    }

    fun createVideoShareIntent(
        context: Context,
        clip: GeneratedVideoClip,
        savedMediaUri: Uri? = null,
        savedFormat: VideoExportFormat? = null
    ): Intent {
        val targetUri = resolveShareableVideoUri(
            context = context,
            clip = clip,
            savedMediaUri = savedMediaUri
        )
        val mime = savedFormat?.mimeType ?: "video/mp4"
        val promptPreview = clip.prompt.trim().take(120)
        val caption = if (promptPreview.isNotBlank()) {
            "Video animado con SkillForge: \"$promptPreview\""
        } else {
            "Video animado generado con SkillForge"
        }
        val title = File(clip.localFilePath).name.ifBlank { "SkillForge_${clip.id}.mp4" }

        return Intent(Intent.ACTION_SEND).apply {
            type = mime
            putExtra(Intent.EXTRA_STREAM, targetUri)
            putExtra(Intent.EXTRA_TITLE, title)
            putExtra(Intent.EXTRA_SUBJECT, "Video animado con SkillForge")
            putExtra(Intent.EXTRA_TEXT, caption)
            clipData = ClipData.newUri(context.contentResolver, title, targetUri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
    }

    fun shareGeneratedVideo(
        context: Context,
        clip: GeneratedVideoClip,
        savedMediaUri: Uri? = null,
        savedFormat: VideoExportFormat? = null,
        onError: (String) -> Unit = {}
    ): Boolean = runCatching {
        val shareIntent = createVideoShareIntent(
            context = context,
            clip = clip,
            savedMediaUri = savedMediaUri,
            savedFormat = savedFormat
        )
        val chooser = Intent.createChooser(shareIntent, "Compartir video").apply {
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            if (context !is Activity) {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
        }
        context.startActivity(chooser)
        true
    }.getOrElse { error ->
        onError(error.localizedMessage ?: "No se encontró ninguna aplicación compatible para compartir el video.")
        false
    }
}
