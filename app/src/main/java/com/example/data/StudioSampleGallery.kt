package com.example.data

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.annotation.DrawableRes
import androidx.core.content.ContextCompat
import com.example.R
import com.example.model.VideoAspectRatio
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

data class StudioSamplePhoto(
    val id: String,
    val title: String,
    val subtitle: String,
    @DrawableRes val drawableResId: Int,
    val recommendedAspect: VideoAspectRatio,
    val suggestedPrompt: String
)

object StudioSampleGallery {

    val samples: List<StudioSamplePhoto> = listOf(
        StudioSamplePhoto(
            id = "sample_portrait_neon",
            title = "Retrato Neón",
            subtitle = "9:16 • Estudio",
            drawableResId = R.drawable.img_sample_cyberpunk_portrait_1796834968861,
            recommendedAspect = VideoAspectRatio.PORTRAIT_9_16,
            suggestedPrompt = "Zoom cinematográfico lento hacia el retrato con destellos cian y ámbar en movimiento"
        ),
        StudioSamplePhoto(
            id = "sample_alpine_lake",
            title = "Lago Alpino",
            subtitle = "16:9 • Paisaje",
            drawableResId = R.drawable.img_sample_alpine_lake_1796834968379,
            recommendedAspect = VideoAspectRatio.LANDSCAPE_16_9,
            suggestedPrompt = "Paneo horizontal fluido sobre el lago alpino con neblina flotante y luz dorada"
        ),
        StudioSamplePhoto(
            id = "sample_product_lens",
            title = "Lente & Prisma",
            subtitle = "4:3 • Producto",
            drawableResId = R.drawable.img_sample_product_studio_1796834969898,
            recommendedAspect = VideoAspectRatio.LANDSCAPE_16_9,
            suggestedPrompt = "Órbita suave de estudio alrededor del lente y prisma holográfico con reflejos neón"
        ),
        StudioSamplePhoto(
            id = "sample_studio_scene",
            title = "Estudio IA",
            subtitle = "16:9 • Demo",
            drawableResId = R.drawable.img_video_studio_placeholder_1796513638287,
            recommendedAspect = VideoAspectRatio.LANDSCAPE_16_9,
            suggestedPrompt = "Zoom cinematográfico suave con partículas luminosas flotantes y contraste pro"
        )
    )

    suspend fun loadSampleToCacheUri(
        context: Context,
        sample: StudioSamplePhoto
    ): Uri = withContext(Dispatchers.IO) {
        val outDir = File(context.cacheDir, "studio_samples").apply { mkdirs() }
        val outFile = File(outDir, "${sample.id}.jpg")
        if (outFile.exists() && outFile.length() > 1024L) {
            return@withContext Uri.fromFile(outFile)
        }
        val bmp = decodeDrawableBitmap(context, sample.drawableResId)
        try {
            outFile.outputStream().use { out ->
                bmp.compress(Bitmap.CompressFormat.JPEG, 92, out)
            }
        } finally {
            bmp.recycle()
        }
        Uri.fromFile(outFile)
    }

    suspend fun seedSamplesToDeviceGallery(context: Context): List<Uri> = withContext(Dispatchers.IO) {
        val createdUris = mutableListOf<Uri>()
        for (sample in samples) {
            val fileName = "${sample.id}.jpg"
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val resolver = context.contentResolver
                val existingUri = findExistingMediaStoreImage(resolver, fileName)
                if (existingUri != null) {
                    createdUris.add(existingUri)
                    continue
                }
                val bmp = decodeDrawableBitmap(context, sample.drawableResId)
                try {
                    val values = ContentValues().apply {
                        put(MediaStore.Images.Media.DISPLAY_NAME, fileName)
                        put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
                        put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/SkillForge")
                        put(MediaStore.Images.Media.IS_PENDING, 1)
                    }
                    val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
                    if (uri != null) {
                        runCatching {
                            resolver.openOutputStream(uri)?.use { out ->
                                bmp.compress(Bitmap.CompressFormat.JPEG, 92, out)
                            }
                            values.clear()
                            values.put(MediaStore.Images.Media.IS_PENDING, 0)
                            resolver.update(uri, values, null, null)
                            createdUris.add(uri)
                        }.onFailure {
                            resolver.delete(uri, null, null)
                        }
                    }
                } finally {
                    bmp.recycle()
                }
            } else {
                val dir = context.getExternalFilesDir(Environment.DIRECTORY_PICTURES)
                    ?: File(context.filesDir, "studio_samples")
                dir.mkdirs()
                val file = File(dir, fileName)
                if (!file.exists() || file.length() <= 0L) {
                    val bmp = decodeDrawableBitmap(context, sample.drawableResId)
                    try {
                        file.outputStream().use { out ->
                            bmp.compress(Bitmap.CompressFormat.JPEG, 92, out)
                        }
                    } finally {
                        bmp.recycle()
                    }
                }
                createdUris.add(Uri.fromFile(file))
            }
        }
        createdUris
    }

    suspend fun hasDeviceGalleryImages(context: Context): Boolean = withContext(Dispatchers.IO) {
        runCatching {
            context.contentResolver.query(
                MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
                arrayOf(MediaStore.Images.Media._ID),
                null,
                null,
                null
            )?.use { cursor ->
                cursor.moveToFirst()
            } ?: false
        }.getOrDefault(false)
    }

    private fun findExistingMediaStoreImage(
        resolver: android.content.ContentResolver,
        displayName: String
    ): Uri? = runCatching {
        resolver.query(
            MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
            arrayOf(MediaStore.Images.Media._ID),
            "${MediaStore.Images.Media.DISPLAY_NAME} = ?",
            arrayOf(displayName),
            null
        )?.use { cursor ->
            if (cursor.moveToFirst()) {
                val id = cursor.getLong(0)
                android.content.ContentUris.withAppendedId(
                    MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
                    id
                )
            } else {
                null
            }
        }
    }.getOrNull()

    private fun decodeDrawableBitmap(context: Context, @DrawableRes resId: Int): Bitmap {
        val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeResource(context.resources, resId, boundsOpts)
        val maxEdge = maxOf(boundsOpts.outWidth, boundsOpts.outHeight)
        var sample = 1
        while (maxEdge > 0 && maxEdge / sample > 1600) {
            sample *= 2
        }
        val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sample }
        return BitmapFactory.decodeResource(context.resources, resId, decodeOpts)
            ?: ContextCompat.getDrawable(context, resId)?.let { drawable ->
                val w = drawable.intrinsicWidth.coerceIn(720, 1600)
                val h = drawable.intrinsicHeight.coerceIn(480, 1600)
                Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).also { created ->
                    val canvas = Canvas(created)
                    drawable.setBounds(0, 0, canvas.width, canvas.height)
                    drawable.draw(canvas)
                }
            }
            ?: throw IllegalStateException("Recurso visual del estudio no disponible.")
    }
}
