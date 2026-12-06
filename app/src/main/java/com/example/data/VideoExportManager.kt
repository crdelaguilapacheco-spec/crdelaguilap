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
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.nio.ByteBuffer

data class ExportedVideoResult(
    val fileName: String,
    val format: VideoExportFormat,
    val shareUri: Uri
)

interface VideoExportDataSource {
    suspend fun exportClip(
        clip: GeneratedVideoClip,
        format: VideoExportFormat,
        onProgress: (Float, String) -> Unit
    ): ExportedVideoResult
}

class VideoExportManager(
    private val context: Context
) : VideoExportDataSource {

    override suspend fun exportClip(
        clip: GeneratedVideoClip,
        format: VideoExportFormat,
        onProgress: (Float, String) -> Unit
    ): ExportedVideoResult = withContext(Dispatchers.IO) {
        val sourceFile = File(clip.localFilePath)
        if (!sourceFile.exists() || sourceFile.length() == 0L) {
            throw IllegalStateException("El archivo de video original no se encuentra disponible.")
        }

        val baseName = "SkillForge_${clip.resolution.apiValue}_${clip.aspectRatio.apiValue.replace(':', 'x')}_${clip.durationSeconds}s_${System.currentTimeMillis() % 10000}"
        val fileName = "$baseName.${format.extension}"

        onProgress(0.15f, "Convirtiendo al formato ${format.label}…")
        val cacheDir = File(context.cacheDir, "exports").apply { mkdirs() }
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
                    remuxMedia(
                        sourceFile = sourceFile,
                        destFile = preparedFile,
                        outputFormat = MediaMuxer.OutputFormat.MUXER_OUTPUT_3GPP,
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

        onProgress(0.65f, "Guardando en Descargas…")
        saveToDownloads(preparedFile, fileName, format.mimeType) { p ->
            onProgress(0.65f + p * 0.35f, "Guardando en Descargas…")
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
            shareUri = shareUri
        )
    }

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
                        "Este clip no contiene pista de audio para exportar en M4A."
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
                    @Suppress("DEPRECATION")
                    bufferInfo.flags = extractor.sampleFlags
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

    private fun saveToDownloads(
        sourceFile: File,
        fileName: String,
        mimeType: String,
        onProgress: (Float) -> Unit
    ) {
        val total = sourceFile.length().coerceAtLeast(1L)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val values = ContentValues().apply {
                put(MediaStore.Downloads.DISPLAY_NAME, fileName)
                put(MediaStore.Downloads.MIME_TYPE, mimeType)
                put(MediaStore.Downloads.RELATIVE_PATH, "${Environment.DIRECTORY_DOWNLOADS}/SkillForge")
                put(MediaStore.Downloads.IS_PENDING, 1)
            }
            val resolver = context.contentResolver
            val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
                ?: throw IllegalStateException("No se pudo crear el archivo en Descargas.")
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
                } ?: throw IllegalStateException("No se pudo abrir el flujo de escritura en Descargas.")

                val doneValues = ContentValues().apply {
                    put(MediaStore.Downloads.IS_PENDING, 0)
                }
                resolver.update(uri, doneValues, null, null)
            } catch (e: Exception) {
                resolver.delete(uri, null, null)
                throw e
            }
        } else {
            val dir = context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS)
                ?: File(context.filesDir, "downloads").apply { mkdirs() }
            val dest = File(dir, fileName)
            copyFileWithProgress(sourceFile, dest, onProgress)
        }
    }
}
