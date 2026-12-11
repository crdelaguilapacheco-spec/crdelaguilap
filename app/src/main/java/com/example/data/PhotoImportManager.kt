package com.example.data

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.net.Uri
import android.os.Build
import android.os.ParcelFileDescriptor
import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.util.concurrent.TimeUnit
import kotlin.math.max
import kotlin.math.roundToInt

private const val TAG = "PhotoImportManager"
private const val MAX_IMPORTED_EDGE_PX = 1920

data class ImportedPhoto(
    val uri: Uri,
    val dimensionsLabel: String
)

interface PhotoImportDataSource {
    suspend fun importPhoto(sourceUri: Uri): ImportedPhoto
}

class PhotoImportManager(
    private val context: Context
) : PhotoImportDataSource {

    private val httpClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(20, TimeUnit.SECONDS)
            .readTimeout(30, TimeUnit.SECONDS)
            .followRedirects(true)
            .build()
    }

    override suspend fun importPhoto(sourceUri: Uri): ImportedPhoto = withContext(Dispatchers.IO) {
        val scheme = sourceUri.scheme?.lowercase()
        if (scheme == "content") {
            runCatching {
                val takeFlags = Intent.FLAG_GRANT_READ_URI_PERMISSION
                context.contentResolver.takePersistableUriPermission(sourceUri, takeFlags)
            }
        }

        val targetDir = File(context.filesDir, "reference_photos").apply { mkdirs() }
        pruneOldReferencePhotos(targetDir)
        val destFile = File(targetDir, "ref_${System.currentTimeMillis()}.jpg")

        var stagedTempFile: File? = null
        try {
            val localSourceFile: File? = when {
                scheme == "file" && !sourceUri.path.isNullOrBlank() -> {
                    File(sourceUri.path!!).takeIf { it.exists() && it.length() > 0L }
                }
                scheme == "http" || scheme == "https" -> {
                    val tmp = File(context.cacheDir, "import_url_${System.currentTimeMillis()}.tmp")
                    downloadImageToFile(sourceUri.toString(), tmp)
                    stagedTempFile = tmp
                    tmp
                }
                else -> {
                    val tmp = File(context.cacheDir, "import_stage_${System.currentTimeMillis()}.tmp")
                    val copied = runCatching {
                        openUriStream(sourceUri)?.use { input ->
                            tmp.outputStream().use { output ->
                                input.copyTo(output)
                            }
                        }
                        tmp.exists() && tmp.length() > 0L
                    }.onFailure {
                        Log.w(TAG, "Staging stream copy failed for $sourceUri", it)
                    }.getOrDefault(false)

                    if (copied) {
                        stagedTempFile = tmp
                        tmp
                    } else {
                        tmp.delete()
                        null
                    }
                }
            }

            val decodedResult = if (localSourceFile != null) {
                decodeFromLocalFile(localSourceFile)
            } else {
                decodeFromContentUri(sourceUri)
            }

            val (finalBitmap, origW, origH) = decodedResult
            try {
                destFile.outputStream().use { out ->
                    if (!finalBitmap.compress(Bitmap.CompressFormat.JPEG, 92, out)) {
                        throw IllegalStateException("No se pudo guardar la imagen de referencia.")
                    }
                }
            } finally {
                finalBitmap.recycle()
            }

            if (!destFile.exists() || destFile.length() <= 0L) {
                throw IllegalStateException("No se pudo escribir la imagen importada en el almacenamiento interno.")
            }

            ImportedPhoto(
                uri = Uri.fromFile(destFile),
                dimensionsLabel = "${origW}×${origH}"
            )
        } finally {
            stagedTempFile?.delete()
        }
    }

    private fun decodeFromLocalFile(file: File): Triple<Bitmap, Int, Int> {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val imageDecoderResult = runCatching {
                decodeWithImageDecoder(ImageDecoder.createSource(file))
            }.onFailure {
                Log.w(TAG, "ImageDecoder failed on staged file, falling back to BitmapFactory", it)
            }.getOrNull()
            if (imageDecoderResult != null) return imageDecoderResult
        }

        val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.absolutePath, boundsOpts)
        val origW = boundsOpts.outWidth
        val origH = boundsOpts.outHeight
        if (origW <= 0 || origH <= 0) {
            throw IllegalStateException(
                "El archivo seleccionado no es una imagen compatible (JPG, PNG, WebP o HEIC)."
            )
        }

        var sampleSize = 1
        val maxEdge = max(origW, origH)
        while (maxEdge / sampleSize > MAX_IMPORTED_EDGE_PX) {
            sampleSize *= 2
        }

        val decodeOpts = BitmapFactory.Options().apply {
            inSampleSize = sampleSize
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        val decoded = BitmapFactory.decodeFile(file.absolutePath, decodeOpts)
            ?: throw IllegalStateException("No se pudo decodificar la imagen seleccionada.")

        return scaleDownIfNeeded(decoded, origW, origH)
    }

    private fun decodeFromContentUri(sourceUri: Uri): Triple<Bitmap, Int, Int> {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val imageDecoderResult = runCatching {
                decodeWithImageDecoder(ImageDecoder.createSource(context.contentResolver, sourceUri))
            }.onFailure {
                Log.w(TAG, "ImageDecoder failed on content URI, falling back to BitmapFactory", it)
            }.getOrNull()
            if (imageDecoderResult != null) return imageDecoderResult
        }

        val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        openUriStream(sourceUri)?.use { input ->
            BitmapFactory.decodeStream(input, null, boundsOpts)
        } ?: throw IllegalStateException(
            "No se pudo abrir la imagen desde el almacenamiento o Google Fotos. Intenta seleccionarla de nuevo."
        )

        val origW = boundsOpts.outWidth
        val origH = boundsOpts.outHeight
        if (origW <= 0 || origH <= 0) {
            throw IllegalStateException(
                "El archivo seleccionado no es una imagen compatible (JPG, PNG, WebP o HEIC)."
            )
        }

        var sampleSize = 1
        val maxEdge = max(origW, origH)
        while (maxEdge / sampleSize > MAX_IMPORTED_EDGE_PX) {
            sampleSize *= 2
        }

        val decodeOpts = BitmapFactory.Options().apply {
            inSampleSize = sampleSize
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        val decoded = openUriStream(sourceUri)?.use { input ->
            BitmapFactory.decodeStream(input, null, decodeOpts)
        } ?: throw IllegalStateException("No se pudo decodificar la imagen seleccionada.")

        return scaleDownIfNeeded(decoded, origW, origH)
    }

    private fun decodeWithImageDecoder(source: ImageDecoder.Source): Triple<Bitmap, Int, Int> {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) {
            throw UnsupportedOperationException("Requires API 28+")
        }
        var origW = 0
        var origH = 0
        val bitmap = ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
            decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            origW = info.size.width
            origH = info.size.height
            val maxEdge = max(origW, origH)
            if (maxEdge > MAX_IMPORTED_EDGE_PX && maxEdge > 0) {
                val scale = MAX_IMPORTED_EDGE_PX.toFloat() / maxEdge.toFloat()
                decoder.setTargetSize(
                    (origW * scale).roundToInt().coerceAtLeast(1),
                    (origH * scale).roundToInt().coerceAtLeast(1)
                )
            }
        }
        if (origW <= 0 || origH <= 0) {
            origW = bitmap.width
            origH = bitmap.height
        }
        return Triple(bitmap, origW, origH)
    }

    private fun scaleDownIfNeeded(
        decoded: Bitmap,
        origW: Int,
        origH: Int
    ): Triple<Bitmap, Int, Int> {
        val finalMax = max(decoded.width, decoded.height)
        val finalBitmap = if (finalMax > MAX_IMPORTED_EDGE_PX) {
            val scale = MAX_IMPORTED_EDGE_PX.toFloat() / finalMax.toFloat()
            val targetW = (decoded.width * scale).roundToInt().coerceAtLeast(1)
            val targetH = (decoded.height * scale).roundToInt().coerceAtLeast(1)
            Bitmap.createScaledBitmap(decoded, targetW, targetH, true).also {
                if (it !== decoded) decoded.recycle()
            }
        } else {
            decoded
        }
        return Triple(finalBitmap, origW, origH)
    }

    private fun pruneOldReferencePhotos(dir: File, keepCount: Int = 5) {
        runCatching {
            val files = dir.listFiles { f -> f.isFile && f.name.startsWith("ref_") }
                ?.sortedByDescending { it.lastModified() }
                ?: return
            files.drop(keepCount).forEach { it.delete() }
        }
    }

    private fun openUriStream(uri: Uri) =
        if (uri.scheme == "file" && !uri.path.isNullOrBlank()) {
            runCatching { File(uri.path!!).inputStream() }.getOrNull()
        } else {
            runCatching { context.contentResolver.openInputStream(uri) }.getOrNull()
                ?: runCatching {
                    context.contentResolver.openTypedAssetFileDescriptor(uri, "image/*", null)?.createInputStream()
                }.getOrNull()
                ?: runCatching { context.contentResolver.openAssetFileDescriptor(uri, "r")?.createInputStream() }.getOrNull()
                ?: runCatching {
                    context.contentResolver.openFileDescriptor(uri, "r")?.let {
                        ParcelFileDescriptor.AutoCloseInputStream(it)
                    }
                }.getOrNull()
        }

    private fun downloadImageToFile(url: String, dest: File) {
        val request = Request.Builder()
            .url(url)
            .header("User-Agent", "SkillForge-Android/1.2")
            .get()
            .build()

        httpClient.newCall(request).execute().use { response ->
            if (!response.isSuccessful) {
                throw IllegalStateException("No se pudo descargar la imagen (HTTP ${response.code}).")
            }
            val body = response.body
                ?: throw IllegalStateException("El servidor devolvió una respuesta vacía.")
            body.byteStream().use { input ->
                dest.outputStream().use { output ->
                    input.copyTo(output)
                }
            }
            if (!dest.exists() || dest.length() <= 0L) {
                throw IllegalStateException("La URL no devolvió datos de imagen válidos.")
            }
        }
    }
}
