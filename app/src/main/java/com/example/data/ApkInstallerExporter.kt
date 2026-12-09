package com.example.data

import android.content.ClipData
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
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
    val fileSizeBytes: Long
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

        val shareUri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            stagedFile
        )

        // 2. Save directly to public Downloads folder
        var locationLabel = "Descargas/SkillForge"
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val resolver = context.contentResolver
            val values = ContentValues().apply {
                put(MediaStore.Downloads.DISPLAY_NAME, fileName)
                put(MediaStore.Downloads.MIME_TYPE, "application/vnd.android.package-archive")
                put(MediaStore.Downloads.RELATIVE_PATH, "${Environment.DIRECTORY_DOWNLOADS}/SkillForge")
                put(MediaStore.Downloads.IS_PENDING, 1)
            }
            val insertUri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
                ?: throw IllegalStateException("No se pudo registrar el archivo APK en Descargas.")
            try {
                resolver.openOutputStream(insertUri)?.use { out ->
                    FileInputStream(stagedFile).use { input ->
                        input.copyTo(out)
                    }
                } ?: throw IllegalStateException("Error al escribir el archivo APK en Descargas.")
                values.clear()
                values.put(MediaStore.Downloads.IS_PENDING, 0)
                resolver.update(insertUri, values, null, null)
            } catch (e: Exception) {
                resolver.delete(insertUri, null, null)
                throw e
            }
        } else {
            val targetDir = runCatching {
                val publicDir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
                File(publicDir, "SkillForge").apply { mkdirs() }
            }.getOrNull() ?: context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS)
                ?: File(context.filesDir, "downloads").apply { mkdirs() }

            val targetFile = File(targetDir, fileName)
            copyFile(stagedFile, targetFile)
            locationLabel = targetDir.path
        }

        SavedApkResult(
            fileName = fileName,
            locationLabel = locationLabel,
            shareUri = shareUri,
            fileSizeBytes = fileSize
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
