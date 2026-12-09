package com.example.data

import android.content.ContentValues
import android.content.Context
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMuxer
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.core.content.FileProvider
import com.example.model.GeneratedVideoClip
import com.example.model.VideoExportFormat
import com.example.model.VideoSaveLocation
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.nio.ByteBuffer

data class ExportedVideoResult(
    val fileName: String,
    val format: VideoExportFormat,
    val shareUri: Uri,
    val savedLocationLabel: String = "Descargas/SkillForge",
    val fileSizeBytes: Long = 0L,
    val savedMediaUri: Uri? = null
)

interface VideoExportDataSource {
    suspend fun exportClip(
        clip: GeneratedVideoClip,
        format: VideoExportFormat,
        saveLocation: VideoSaveLocation = VideoSaveLocation.GALLERY,
        onProgress: (Float, String) -> Unit
    ): ExportedVideoResult

    suspend fun exportClipToUri(
        clip: GeneratedVideoClip,
        format: VideoExportFormat,
        destinationUri: Uri,
        onProgress: (Float, String) -> Unit
    ): ExportedVideoResult
}

class VideoExportManager(
    private val context: Context
) : VideoExportDataSource {

    override suspend fun exportClip(
        clip: GeneratedVideoClip,
        format: VideoExportFormat,
        saveLocation: VideoSaveLocation,
        onProgress: (Float, String) -> Unit
    ): ExportedVideoResult = withContext(Dispatchers.IO) {
        val (fileName, preparedFile) = prepareExportedFile(clip, format, onProgress)

        val locationLabel = when (saveLocation) {
            VideoSaveLocation.GALLERY -> if (format == VideoExportFormat.M4A) {
                "Música/SkillForge"
            } else {
                "Galería (Movies/SkillForge)"
            }
            VideoSaveLocation.DOWNLOADS -> "Descargas/SkillForge"
        }

        onProgress(0.65f, "Guardando en $locationLabel…")
        val savedMediaUri = saveToMediaStoreOrAppStorage(
            sourceFile = preparedFile,
            fileName = fileName,
            format = format,
            saveLocation = saveLocation
        ) { p ->
            onProgress(0.65f + p * 0.35f, "Guardando en $locationLabel…")
        }

        val shareUri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            preparedFile
        )

        onProgress(1.0f, "Guardado: $fileName")
        ExportedVideoResult(
            fileName = fileName,
            format = format,
            shareUri = shareUri,
            savedLocationLabel = locationLabel,
            fileSizeBytes = preparedFile.length(),
            savedMediaUri = savedMediaUri ?: shareUri
        )
    }

    override suspend fun exportClipToUri(
        clip: GeneratedVideoClip,
        format: VideoExportFormat,
        destinationUri: Uri,
        onProgress: (Float, String) -> Unit
    ): ExportedVideoResult = withContext(Dispatchers.IO) {
        val (fileName, preparedFile) = prepareExportedFile(clip, format, onProgress)

        onProgress(0.65f, "Escribiendo archivo en la carpeta seleccionada…")
        val total = preparedFile.length().coerceAtLeast(1L)
        context.contentResolver.openOutputStream(destinationUri)?.use { out ->
            FileInputStream(preparedFile).use { input ->
                val buffer = ByteArray(16 * 1024)
                var written = 0L
                while (true) {
                    val read = input.read(buffer)
                    if (read <= 0) break
                    out.write(buffer, 0, read)
                    written += read
                    val p = (written.toFloat() / total.toFloat()).coerceIn(0f, 1f)
                    onProgress(0.65f + p * 0.35f, "Guardando archivo en la ubicación elegida…")
                }
            }
        } ?: throw IllegalStateException("No se pudo abrir la ubicación elegida para guardar el video.")

        val shareUri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            preparedFile
        )

        val resolvedName = resolveDisplayName(destinationUri) ?: fileName
        onProgress(1.0f, "Guardado: $resolvedName")
        ExportedVideoResult(
            fileName = resolvedName,
            format = format,
            shareUri = shareUri,
            savedLocationLabel = "Carpeta seleccionada",
            fileSizeBytes = preparedFile.length(),
            savedMediaUri = destinationUri
        )
    }

    private fun prepareExportedFile(
        clip: GeneratedVideoClip,
        format: VideoExportFormat,
        onProgress: (Float, String) -> Unit
    ): Pair<String, File> {
        val sourceFile = File(clip.localFilePath)
        if (!sourceFile.exists() || sourceFile.length() == 0L) {
            throw IllegalStateException("El archivo de video original no se encuentra disponible.")
        }

        val baseName = buildSuggestedExportBaseName(clip)
        val fileName = "$baseName.${format.extension}"

        onProgress(0.12f, "Convirtiendo al formato ${format.label}…")
        val cacheDir = File(context.cacheDir, "exports").apply { mkdirs() }
        pruneOldCacheExports(cacheDir)
        val preparedFile = File(cacheDir, fileName)

        when (format) {
            VideoExportFormat.MP4 -> {
                copyFileWithProgress(sourceFile, preparedFile) { p ->
                    onProgress(0.15f + p * 0.45f, "Empaquetando MP4 (${clip.resolution.apiValue})…")
                }
            }
            VideoExportFormat.MOV -> {
                remuxMedia(
                    sourceFile = sourceFile,
                    destFile = preparedFile,
                    outputFormat = MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4,
                    includeVideo = true,
                    includeAudio = true,
                    onProgress = { p ->
                        onProgress(0.15f + p * 0.45f, "Empaquetando QuickTime MOV…")
                    }
                )
            }
            VideoExportFormat.THREE_GP -> {
                try {
                    val format3gp = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                        MediaMuxer.OutputFormat.MUXER_OUTPUT_3GPP
                    } else {
                        MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4
                    }
                    remuxMedia(
                        sourceFile = sourceFile,
                        destFile = preparedFile,
                        outputFormat = format3gp,
                        includeVideo = true,
                        includeAudio = true,
                        onProgress = { p ->
                            onProgress(0.15f + p * 0.45f, "Empaquetando 3GP compacto…")
                        }
                    )
                } catch (_: Exception) {
                    // Fallback to ISO-BMFF container when device 3GPP muxer rejects high-profile H.264/AAC
                    remuxMedia(
                        sourceFile = sourceFile,
                        destFile = preparedFile,
                        outputFormat = MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4,
                        includeVideo = true,
                        includeAudio = true,
                        onProgress = { p ->
                            onProgress(0.15f + p * 0.45f, "Empaquetando formato móvil…")
                        }
                    )
                }
            }
            VideoExportFormat.M4A -> {
                remuxMedia(
                    sourceFile = sourceFile,
                    destFile = preparedFile,
                    outputFormat = MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4,
                    includeVideo = false,
                    includeAudio = true,
                    onProgress = { p ->
                        onProgress(0.15f + p * 0.45f, "Extrayendo pista de audio M4A…")
                    }
                )
            }
        }
        return fileName to preparedFile
    }

    private fun buildSuggestedExportBaseName(clip: GeneratedVideoClip): String {
        val ratioTag = clip.aspectRatio.apiValue.replace(':', 'x')
        return "SkillForge_${clip.resolution.apiValue}_${ratioTag}_${clip.durationSeconds}s_${System.currentTimeMillis() % 10000}"
    }

    private fun pruneOldCacheExports(cacheDir: File) {
        val files = cacheDir.listFiles()?.sortedByDescending { it.lastModified() } ?: return
        if (files.size > 6) {
            files.drop(6).forEach { runCatching { it.delete() } }
        }
    }

    private fun resolveDisplayName(uri: Uri): String? = runCatching {
        context.contentResolver.query(
            uri,
            arrayOf(android.provider.OpenableColumns.DISPLAY_NAME),
            null,
            null,
            null
        )?.use { cursor ->
            if (cursor.moveToFirst()) cursor.getString(0) else null
        }
    }.getOrNull()

    private fun copyFileWithProgress(
        source: File,
        dest: File,
        onProgress: (Float) -> Unit
    ) {
        val total = source.length().coerceAtLeast(1L)
        var copied = 0L
        val buffer = ByteArray(16 * 1024)
        FileInputStream(source).use { input ->
            FileOutputStream(dest).use { output ->
                while (true) {
                    val read = input.read(buffer)
                    if (read <= 0) break
                    output.write(buffer, 0, read)
                    copied += read
                    onProgress((copied.toFloat() / total.toFloat()).coerceIn(0f, 1f))
                }
            }
        }
    }

    private fun remuxMedia(
        sourceFile: File,
        destFile: File,
        outputFormat: Int,
        includeVideo: Boolean,
        includeAudio: Boolean,
        onProgress: (Float) -> Unit
    ) {
        val extractor = MediaExtractor()
        extractor.setDataSource(sourceFile.absolutePath)
        val muxer = MediaMuxer(destFile.absolutePath, outputFormat)
        try {
            val trackIndexMap = mutableMapOf<Int, Int>()
            var maxDurationUs = 1L
            var maxBufferSize = 256 * 1024

            for (i in 0 until extractor.trackCount) {
                val trackFormat = extractor.getTrackFormat(i)
                val mime = trackFormat.getString(MediaFormat.KEY_MIME).orEmpty()
                val shouldKeep = (includeVideo && mime.startsWith("video/")) ||
                    (includeAudio && mime.startsWith("audio/"))
                if (shouldKeep) {
                    extractor.selectTrack(i)
                    val muxTrack = muxer.addTrack(trackFormat)
                    trackIndexMap[i] = muxTrack
                    if (trackFormat.containsKey(MediaFormat.KEY_DURATION)) {
                        maxDurationUs = maxOf(maxDurationUs, trackFormat.getLong(MediaFormat.KEY_DURATION))
                    }
                    if (trackFormat.containsKey(MediaFormat.KEY_MAX_INPUT_SIZE)) {
                        maxBufferSize = maxOf(maxBufferSize, trackFormat.getInteger(MediaFormat.KEY_MAX_INPUT_SIZE))
                    }
                }
            }

            if (trackIndexMap.isEmpty()) {
                throw IllegalStateException(
                    if (!includeVideo) {
                        "Este clip no contiene pista de audio para exportar en M4A. Selecciona MP4, MOV o 3GP."
                    } else {
                        "No se encontraron pistas multimedia válidas en el video."
                    }
                )
            }

            muxer.start()
            val buffer = ByteBuffer.allocate(maxBufferSize)
            val bufferInfo = MediaCodec.BufferInfo()

            while (true) {
                bufferInfo.offset = 0
                bufferInfo.size = extractor.readSampleData(buffer, 0)
                if (bufferInfo.size < 0) {
                    bufferInfo.size = 0
                    break
                }
                val sampleTrack = extractor.sampleTrackIndex
                val destTrack = trackIndexMap[sampleTrack]
                if (destTrack != null) {
                    bufferInfo.presentationTimeUs = extractor.sampleTime
                    bufferInfo.flags = mapExtractorSampleFlags(extractor.sampleFlags)
                    muxer.writeSampleData(destTrack, buffer, bufferInfo)
                    onProgress((bufferInfo.presentationTimeUs.toFloat() / maxDurationUs.toFloat()).coerceIn(0f, 1f))
                }
                extractor.advance()
            }
            muxer.stop()
        } finally {
            runCatching { muxer.release() }
            runCatching { extractor.release() }
        }
    }

    private fun saveToMediaStoreOrAppStorage(
        sourceFile: File,
        fileName: String,
        format: VideoExportFormat,
        saveLocation: VideoSaveLocation,
        onProgress: (Float) -> Unit
    ): Uri? {
        val total = sourceFile.length().coerceAtLeast(1L)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val resolver = context.contentResolver
            val (collectionUri, values) = when (saveLocation) {
                VideoSaveLocation.GALLERY -> {
                    if (format == VideoExportFormat.M4A) {
                        MediaStore.Audio.Media.EXTERNAL_CONTENT_URI to ContentValues().apply {
                            put(MediaStore.Audio.Media.DISPLAY_NAME, fileName)
                            put(MediaStore.Audio.Media.MIME_TYPE, format.mimeType)
                            put(MediaStore.Audio.Media.RELATIVE_PATH, "${Environment.DIRECTORY_MUSIC}/SkillForge")
                            put(MediaStore.Audio.Media.IS_PENDING, 1)
                        }
                    } else {
                        MediaStore.Video.Media.EXTERNAL_CONTENT_URI to ContentValues().apply {
                            put(MediaStore.Video.Media.DISPLAY_NAME, fileName)
                            put(MediaStore.Video.Media.MIME_TYPE, format.mimeType)
                            put(MediaStore.Video.Media.RELATIVE_PATH, "${Environment.DIRECTORY_MOVIES}/SkillForge")
                            put(MediaStore.Video.Media.IS_PENDING, 1)
                        }
                    }
                }
                VideoSaveLocation.DOWNLOADS -> {
                    MediaStore.Downloads.EXTERNAL_CONTENT_URI to ContentValues().apply {
                        put(MediaStore.Downloads.DISPLAY_NAME, fileName)
                        put(MediaStore.Downloads.MIME_TYPE, format.mimeType)
                        put(MediaStore.Downloads.RELATIVE_PATH, "${Environment.DIRECTORY_DOWNLOADS}/SkillForge")
                        put(MediaStore.Downloads.IS_PENDING, 1)
                    }
                }
            }

            val uri = resolver.insert(collectionUri, values)
                ?: throw IllegalStateException("No se pudo crear el archivo en el almacenamiento del dispositivo.")
            try {
                resolver.openOutputStream(uri)?.use { out ->
                    FileInputStream(sourceFile).use { input ->
                        val buffer = ByteArray(16 * 1024)
                        var written = 0L
                        while (true) {
                            val read = input.read(buffer)
                            if (read <= 0) break
                            out.write(buffer, 0, read)
                            written += read
                            onProgress((written.toFloat() / total.toFloat()).coerceIn(0f, 1f))
                        }
                    }
                } ?: throw IllegalStateException("No se pudo abrir el flujo de escritura en el dispositivo.")

                val doneValues = ContentValues().apply {
                    put(MediaStore.MediaColumns.IS_PENDING, 0)
                }
                resolver.update(uri, doneValues, null, null)
                return uri
            } catch (e: Exception) {
                resolver.delete(uri, null, null)
                throw e
            }
        } else {
            val dirType = when (saveLocation) {
                VideoSaveLocation.GALLERY -> Environment.DIRECTORY_MOVIES
                VideoSaveLocation.DOWNLOADS -> Environment.DIRECTORY_DOWNLOADS
            }
            val dir = context.getExternalFilesDir(dirType)
                ?: File(context.filesDir, "exports_local").apply { mkdirs() }
            val dest = File(dir, fileName)
            copyFileWithProgress(sourceFile, dest, onProgress)
            return FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                dest
            )
        }
    }

    private fun mapExtractorSampleFlags(sampleFlags: Int): Int {
        var codecFlags = 0
        if ((sampleFlags and MediaExtractor.SAMPLE_FLAG_SYNC) != 0) {
            codecFlags = codecFlags or MediaCodec.BUFFER_FLAG_KEY_FRAME
        }
        if ((sampleFlags and MediaExtractor.SAMPLE_FLAG_PARTIAL_FRAME) != 0 &&
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.O
        ) {
            codecFlags = codecFlags or MediaCodec.BUFFER_FLAG_PARTIAL_FRAME
        }
        return codecFlags
    }
}
