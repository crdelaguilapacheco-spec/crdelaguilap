package com.example.data

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.content.FileProvider
import com.example.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream

data class SavedApkResult(
    val fileName: String,
    val locationLabel: String,
    val shareUri: Uri,
    val fileSizeBytes: Long,
    val savedMediaUri: Uri = shareUri,
    val displayPath: String = "$locationLabel/$fileName"
)

object ApkInstallerExporter {

    suspend fun saveApkToDownloads(context: Context): SavedApkResult = withContext(Dispatchers.IO) {
        val apkSourcePath = context.applicationInfo.sourceDir
        val sourceFile = File(apkSourcePath)
        if (!sourceFile.exists() || sourceFile.length() <= 0L) {
            throw IllegalStateException("No se pudo localizar el paquete APK instalado en el dispositivo.")
        }

        val version = BuildConfig.VERSION_NAME.ifBlank { "1.2.0" }
        val fileName = "SkillForge_v$version.apk"
        val fileSize = sourceFile.length()

        // 1. Stage in cacheDir for guaranteed FileProvider read access
        val cacheDir = File(context.cacheDir, "apk_exports").apply { mkdirs() }
        val stagedFile = File(cacheDir, fileName)
        copyFile(sourceFile, stagedFile)

        val shareUri = runCatching {
            FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                stagedFile
            )
        }.getOrElse { Uri.fromFile(stagedFile) }

        // 2. Save directly to public Downloads folder with resilient emulator fallbacks
        val saved = DeviceFileDownloader.saveFileToPublicDownloads(
            context = context,
            sourceFile = stagedFile,
            fileName = fileName,
            mimeType = "application/vnd.android.package-archive",
            subfolder = "SkillForge"
        )

        val resolvedPath = saved.displayPath.ifBlank {
            DeviceFileDownloader.resolvePublicDisplayPath(
                context = context,
                mediaUri = saved.mediaUri,
                locationLabel = saved.locationLabel,
                fileName = fileName
            )
        }

        SavedApkResult(
            fileName = fileName,
            locationLabel = saved.locationLabel,
            shareUri = shareUri,
            fileSizeBytes = fileSize,
            savedMediaUri = saved.mediaUri,
            displayPath = resolvedPath
        )
    }

    fun openApk(context: Context, shareUri: Uri) {
        val viewIntent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(shareUri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        val chooser = Intent.createChooser(viewIntent, "Abrir instalador APK").apply {
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(chooser)
    }

    fun shareApk(context: Context, shareUri: Uri, fileName: String) {
        val shareIntent = Intent(Intent.ACTION_SEND).apply {
            type = "application/vnd.android.package-archive"
            putExtra(Intent.EXTRA_STREAM, shareUri)
            putExtra(Intent.EXTRA_TITLE, fileName)
            putExtra(Intent.EXTRA_TEXT, "Instalador de SkillForge ($fileName) para Android")
            clipData = ClipData.newUri(context.contentResolver, fileName, shareUri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        val chooser = Intent.createChooser(shareIntent, "Compartir instalador APK").apply {
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(chooser)
    }

    private fun copyFile(source: File, dest: File) {
        FileInputStream(source).use { input ->
            FileOutputStream(dest).use { output ->
                input.copyTo(output)
            }
        }
    }
}
