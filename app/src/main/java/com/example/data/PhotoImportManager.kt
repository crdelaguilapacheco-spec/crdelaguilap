package com.example.data

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.net.Uri
import android.os.Build
import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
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

    override suspend fun importPhoto(sourceUri: Uri): ImportedPhoto = withContext(Dispatchers.IO) {
        runCatching {
            val takeFlags = Intent.FLAG_GRANT_READ_URI_PERMISSION
            context.contentResolver.takePersistableUriPermission(sourceUri, takeFlags)
        }

        val targetDir = File(context.filesDir, "reference_photos").apply { mkdirs() }
        val destFile = File(targetDir, "ref_${System.currentTimeMillis()}.jpg")

        val decodedResult = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            runCatching { decodeWithImageDecoder(sourceUri) }
                .onFailure { Log.w(TAG, "ImageDecoder failed, falling back to BitmapFactory", it) }
                .getOrNull()
        } else {
            null
        } ?: decodeWithBitmapFactory(sourceUri)

        val (finalBitmap, origW, origH) = decodedResult

        try {
            destFile.outputStream().use { out ->
                if (!finalBitmap.compress(Bitmap.CompressFormat.JPEG, 92, out)) {
                    throw IllegalStateException("No se pudo comprimir y guardar la imagen de referencia.")
                }
            }
        } finally {
            finalBitmap.recycle()
        }

        if (!destFile.exists() || destFile.length() <= 0L) {
            throw IllegalStateException("No se pudo guardar la imagen procesada en el almacenamiento local.")
        }

        ImportedPhoto(
            uri = Uri.fromFile(destFile),
            dimensionsLabel = "${origW}×${origH}"
        )
    }

    private fun decodeWithImageDecoder(sourceUri: Uri): Triple<Bitmap, Int, Int> {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) {
            throw UnsupportedOperationException("Requires API 28+")
        }
        val source = if (sourceUri.scheme == "file" && !sourceUri.path.isNullOrBlank()) {
            ImageDecoder.createSource(File(sourceUri.path!!))
        } else {
            ImageDecoder.createSource(context.contentResolver, sourceUri)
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
                val targetW = (origW * scale).roundToInt().coerceAtLeast(1)
                val targetH = (origH * scale).roundToInt().coerceAtLeast(1)
                decoder.setTargetSize(targetW, targetH)
            }
        }
        if (origW <= 0 || origH <= 0) {
            origW = bitmap.width
            origH = bitmap.height
        }
        return Triple(bitmap, origW, origH)
    }

    private fun decodeWithBitmapFactory(sourceUri: Uri): Triple<Bitmap, Int, Int> {
        val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        openUriStream(sourceUri)?.use { input ->
            BitmapFactory.decodeStream(input, null, boundsOpts)
        } ?: throw IllegalStateException(
            "No se pudo leer el archivo seleccionado. Asegúrate de seleccionar una imagen válida desde Galería o Archivos."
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

    private fun openUriStream(uri: Uri) =
        if (uri.scheme == "file" && !uri.path.isNullOrBlank()) {
            File(uri.path!!).inputStream()
        } else {
            context.contentResolver.openInputStream(uri)
                ?: context.contentResolver.openAssetFileDescriptor(uri, "r")?.createInputStream()
        }
}
