package com.example.data

import android.app.DownloadManager
import android.content.ClipData
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.DocumentsContract
import android.provider.MediaStore
import android.provider.OpenableColumns
import android.webkit.MimeTypeMap
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.IOException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.util.concurrent.TimeUnit

data class DeviceDownloadResult(
    val id: String,
    val fileName: String,
    val mimeType: String,
    val savedLocationLabel: String,
    val fileSizeBytes: Long,
    val savedMediaUri: Uri,
    val shareUri: Uri,
    val isImage: Boolean,
    val displayPath: String = "$savedLocationLabel/$fileName",
    val sourceUrl: String? = null
)

data class PublicStorageWriteResult(
    val mediaUri: Uri,
    val shareUri: Uri,
    val locationLabel: String,
    val displayPath: String = ""
)

interface DeviceDownloadDataSource {
    suspend fun downloadUrlToDevice(
        url: String,
        customFileName: String? = null,
        onProgress: (Float, String) -> Unit
    ): DeviceDownloadResult

    suspend fun saveLocalUriToDownloads(
        sourceUri: Uri,
        suggestedName: String? = null,
        suggestedMimeType: String? = null,
        onProgress: (Float, String) -> Unit
    ): DeviceDownloadResult
}

class DeviceFileDownloader(
    private val context: Context
) : DeviceDownloadDataSource {

    private val client: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .protocols(listOf(Protocol.HTTP_1_1))
            .retryOnConnectionFailure(true)
            .connectTimeout(25, TimeUnit.SECONDS)
            .readTimeout(90, TimeUnit.SECONDS)
            .followRedirects(true)
            .followSslRedirects(true)
            .build()
    }

    override suspend fun downloadUrlToDevice(
        url: String,
        customFileName: String?,
        onProgress: (Float, String) -> Unit
    ): DeviceDownloadResult = withContext(Dispatchers.IO) {
        val rawInput = url.trim()
        if (rawInput.isEmpty()) {
            throw IllegalArgumentException("Ingresa un enlace https:// para descargarlo en el móvil.")
        }

        val parsedRaw = runCatching { Uri.parse(rawInput) }.getOrNull()
        val rawScheme = parsedRaw?.scheme?.lowercase()
        if (rawScheme == "content" || rawScheme == "file" || rawInput.startsWith("/")) {
            val localUri = if (rawInput.startsWith("/")) {
                val localFile = File(rawInput)
                if (!localFile.exists() || !localFile.isFile) {
                    throw IllegalArgumentException(
                        "No se encontró el archivo local \"$rawInput\". Usa una URL https:// o selecciona un archivo del dispositivo."
                    )
                }
                Uri.fromFile(localFile)
            } else {
                parsedRaw ?: throw IllegalArgumentException("URI local inválida.")
            }
            return@withContext saveLocalUriToDownloads(
                sourceUri = localUri,
                suggestedName = customFileName,
                onProgress = onProgress
            )
        }

        val normalizedUrl = normalizeWebUrl(rawInput)
            ?: throw IllegalArgumentException(
                "Ingresa una URL web válida (por ejemplo https://ejemplo.com/archivo.mp4)."
            )

        onProgress(0.06f, "Conectando con el servidor…")
        val request = Request.Builder()
            .url(normalizedUrl)
            .header("User-Agent", "SkillForge-Android/1.2")
            .build()

        val stagingDir = File(context.cacheDir, "device_downloads").apply { mkdirs() }
        pruneOldStagingFiles(stagingDir)

        var stagedFile: File? = null
        var resolvedName = "archivo_${System.currentTimeMillis()}"
        var resolvedMime = "application/octet-stream"

        try {
            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    throw IllegalStateException("El servidor respondió HTTP ${response.code}. No se pudo descargar.")
                }
                val body = response.body
                    ?: throw IllegalStateException("La respuesta no contiene datos descargables.")

            val headerMime = response.header("Content-Type")
                ?.substringBefore(';')
                ?.trim()
                ?.lowercase()
                ?.takeIf { it.isNotBlank() && it != "application/octet-stream" }

            val contentDisposition = response.header("Content-Disposition").orEmpty()
            resolvedName = resolveFileName(
                customName = customFileName,
                contentDisposition = contentDisposition,
                url = response.request.url.toString(),
                mimeType = headerMime
            )
            resolvedMime = headerMime ?: inferMimeTypeFromName(resolvedName)

            val tempFile = File(stagingDir, "${System.currentTimeMillis()}_$resolvedName")
            stagedFile = tempFile
            val totalBytes = body.contentLength()
            var downloadedBytes = 0L
            val buffer = ByteArray(16 * 1024)

                body.byteStream().use { input ->
                    FileOutputStream(tempFile).use { output ->
                        while (true) {
                            currentCoroutineContext().ensureActive()
                            val read = input.read(buffer)
                            if (read <= 0) break
                            output.write(buffer, 0, read)
                            downloadedBytes += read
                            if (totalBytes > 0L) {
                                val ratio = (downloadedBytes.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f)
                                onProgress(0.10f + ratio * 0.65f, "Descargando $resolvedName (${(ratio * 100).toInt()}%)…")
                            } else {
                                onProgress(0.45f, "Descargando $resolvedName…")
                            }
                        }
                    }
                }
            }
        } catch (e: UnknownHostException) {
            throw IllegalStateException("No se pudo resolver el servidor de descarga. Verifica el enlace e internet.", e)
        } catch (e: SocketTimeoutException) {
            throw IllegalStateException("Se agotó el tiempo de espera durante la descarga.", e)
        } catch (e: IOException) {
            throw IllegalStateException("Error de red al descargar el archivo: ${e.localizedMessage}", e)
        }

        val finalStaged = stagedFile
            ?: throw IllegalStateException("No se pudo guardar temporalmente el archivo descargado.")
        if (!finalStaged.exists() || finalStaged.length() <= 0L) {
            throw IllegalStateException("El archivo descargado está vacío (0 bytes).")
        }

        onProgress(0.80f, "Guardando en Descargas del móvil…")
        val saved = saveFileToPublicDownloads(
            context = context,
            sourceFile = finalStaged,
            fileName = resolvedName,
            mimeType = resolvedMime,
            subfolder = "SkillForge"
        ) { writeProgress ->
            onProgress(0.80f + writeProgress * 0.20f, "Guardando en ${savedLocationPreview()}…")
        }

        onProgress(1.0f, "Descargado en ${saved.locationLabel}: $resolvedName")
        DeviceDownloadResult(
            id = "dl_${System.currentTimeMillis()}",
            fileName = resolvedName,
            mimeType = resolvedMime,
            savedLocationLabel = saved.locationLabel,
            fileSizeBytes = finalStaged.length(),
            savedMediaUri = saved.mediaUri,
            shareUri = saved.shareUri,
            isImage = resolvedMime.startsWith("image/", ignoreCase = true),
            displayPath = saved.displayPath.ifBlank { "${saved.locationLabel}/$resolvedName" },
            sourceUrl = normalizedUrl
        )
    }

    override suspend fun saveLocalUriToDownloads(
        sourceUri: Uri,
        suggestedName: String?,
        suggestedMimeType: String?,
        onProgress: (Float, String) -> Unit
    ): DeviceDownloadResult = withContext(Dispatchers.IO) {
        onProgress(0.10f, "Preparando copia local…")
        val resolver = context.contentResolver
        val rawMime = suggestedMimeType?.takeIf { it.isNotBlank() }
            ?: runCatching { resolver.getType(sourceUri) }.getOrNull()
        val queriedName = runCatching {
            resolver.query(sourceUri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
                ?.use { cursor ->
                    if (cursor.moveToFirst()) cursor.getString(0) else null
                }
        }.getOrNull()

        val baseName = sanitizeFileName(
            suggestedName?.takeIf { it.isNotBlank() }
                ?: queriedName?.takeIf { it.isNotBlank() }
                ?: sourceUri.lastPathSegment?.substringAfterLast('/')?.takeIf { it.isNotBlank() }
                ?: "SkillForge_${System.currentTimeMillis()}"
        )
        val resolvedMime = rawMime ?: inferMimeTypeFromName(baseName)
        val finalName = ensureExtension(baseName, resolvedMime)

        val stagingDir = File(context.cacheDir, "device_downloads").apply { mkdirs() }
        pruneOldStagingFiles(stagingDir)
        val stagedFile = File(stagingDir, "${System.currentTimeMillis()}_$finalName")

        if (sourceUri.scheme.equals("file", ignoreCase = true)) {
            val rawFile = File(sourceUri.path ?: "")
            if (!rawFile.exists() || rawFile.length() <= 0L) {
                throw IllegalStateException("No se encontró el archivo original en el dispositivo.")
            }
            FileInputStream(rawFile).use { input ->
                FileOutputStream(stagedFile).use { output ->
                    input.copyTo(output)
                }
            }
        } else {
            resolver.openInputStream(sourceUri)?.use { input ->
                FileOutputStream(stagedFile).use { output ->
                    input.copyTo(output)
                }
            } ?: throw IllegalStateException("No se pudo leer el archivo seleccionado para copiarlo a Descargas.")
        }

        if (!stagedFile.exists() || stagedFile.length() <= 0L) {
            throw IllegalStateException("El archivo seleccionado no contiene datos.")
        }

        onProgress(0.60f, "Guardando en Descargas del móvil…")
        val saved = saveFileToPublicDownloads(
            context = context,
            sourceFile = stagedFile,
            fileName = finalName,
            mimeType = resolvedMime,
            subfolder = "SkillForge"
        ) { p ->
            onProgress(0.60f + p * 0.40f, "Copiando en Descargas…")
        }

        onProgress(1.0f, "Guardado en Descargas: $finalName")
        DeviceDownloadResult(
            id = "dl_${System.currentTimeMillis()}",
            fileName = finalName,
            mimeType = resolvedMime,
            savedLocationLabel = saved.locationLabel,
            fileSizeBytes = stagedFile.length(),
            savedMediaUri = saved.mediaUri,
            shareUri = saved.shareUri,
            isImage = resolvedMime.startsWith("image/", ignoreCase = true),
            displayPath = saved.displayPath.ifBlank { "${saved.locationLabel}/$finalName" }
        )
    }

    private fun savedLocationPreview(): String = "Descargas/SkillForge"

    private fun pruneOldStagingFiles(dir: File) {
        val files = dir.listFiles()?.sortedByDescending { it.lastModified() } ?: return
        if (files.size > 10) {
            files.drop(10).forEach { runCatching { it.delete() } }
        }
    }

    companion object {
        fun normalizeWebUrl(raw: String): String? {
            val trimmed = raw.trim()
            if (trimmed.isEmpty()) return null
            val hasExplicitHttp = trimmed.startsWith("http://", ignoreCase = true) ||
                trimmed.startsWith("https://", ignoreCase = true)
            if (!hasExplicitHttp && trimmed.any { it.isWhitespace() }) return null
            val candidate = if (hasExplicitHttp) {
                trimmed.replace(" ", "%20")
            } else if (!trimmed.contains("://") &&
                !trimmed.startsWith("/") &&
                trimmed.substringBefore('/').contains('.')
            ) {
                "https://$trimmed"
            } else {
                return null
            }
            val parsed = candidate.toHttpUrlOrNull() ?: return null
            if (parsed.scheme != "http" && parsed.scheme != "https") return null
            return parsed.toString()
        }

        fun saveFileToPublicDownloads(
            context: Context,
            sourceFile: File,
            fileName: String,
            mimeType: String,
            subfolder: String = "SkillForge",
            onProgress: (Float) -> Unit = {}
        ): PublicStorageWriteResult {
            val total = sourceFile.length().coerceAtLeast(1L)
            val shareUri = runCatching {
                FileProvider.getUriForFile(
                    context,
                    "${context.packageName}.fileprovider",
                    sourceFile
                )
            }.getOrElse { Uri.fromFile(sourceFile) }

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val resolver = context.contentResolver
                val cleanSubfolder = subfolder.trim().trim('/')
                val subPath = if (cleanSubfolder.isNotEmpty()) {
                    "${Environment.DIRECTORY_DOWNLOADS}/$cleanSubfolder"
                } else {
                    Environment.DIRECTORY_DOWNLOADS
                }

                // Multi-tier Q+ candidates to avoid emulator MediaProvider rejections
                val attempts = listOf(
                    Triple(MediaStore.Downloads.EXTERNAL_CONTENT_URI, subPath, mimeType),
                    Triple(MediaStore.Downloads.EXTERNAL_CONTENT_URI, Environment.DIRECTORY_DOWNLOADS, mimeType),
                    Triple(MediaStore.Downloads.EXTERNAL_CONTENT_URI, Environment.DIRECTORY_DOWNLOADS, "application/octet-stream"),
                    Triple(MediaStore.Files.getContentUri("external"), Environment.DIRECTORY_DOWNLOADS, mimeType)
                )

                for ((collectionUri, relativePath, attemptMime) in attempts) {
                    val values = ContentValues().apply {
                        put(MediaStore.MediaColumns.DISPLAY_NAME, fileName)
                        put(MediaStore.MediaColumns.MIME_TYPE, attemptMime)
                        put(MediaStore.MediaColumns.RELATIVE_PATH, relativePath)
                        put(MediaStore.MediaColumns.IS_PENDING, 1)
                    }
                    val insertedUri = runCatching { resolver.insert(collectionUri, values) }.getOrNull()
                    if (insertedUri != null) {
                        val writeOutcome = runCatching {
                            resolver.openOutputStream(insertedUri)?.use { out ->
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
                            } ?: throw IllegalStateException("No se pudo abrir flujo de escritura.")
                            val doneValues = ContentValues().apply {
                                put(MediaStore.MediaColumns.IS_PENDING, 0)
                            }
                            resolver.update(insertedUri, doneValues, null, null)
                        }
                        if (writeOutcome.isSuccess) {
                            val label = if (relativePath == subPath && cleanSubfolder.isNotEmpty()) {
                                "Descargas/$cleanSubfolder"
                            } else {
                                "Descargas"
                            }
                            val resolvedDisplayPath = resolvePublicDisplayPath(
                                context = context,
                                mediaUri = insertedUri,
                                locationLabel = label,
                                fileName = fileName
                            )
                            runCatching {
                                if (resolvedDisplayPath.startsWith("/")) {
                                    MediaScannerConnection.scanFile(
                                        context,
                                        arrayOf(resolvedDisplayPath),
                                        arrayOf(attemptMime),
                                        null
                                    )
                                }
                            }
                            return PublicStorageWriteResult(
                                mediaUri = insertedUri,
                                shareUri = shareUri,
                                locationLabel = label,
                                displayPath = resolvedDisplayPath
                            )
                        } else {
                            runCatching { resolver.delete(insertedUri, null, null) }
                        }
                    }
                }
            }

            // Legacy API < 29 or last-resort fallback to external storage + MediaScanner
            val publicDownloadDir = runCatching {
                @Suppress("DEPRECATION")
                val base = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
                val target = if (subfolder.isNotBlank()) File(base, subfolder) else base
                if (target.exists() || target.mkdirs()) target else null
            }.getOrNull()

            val fallbackAppDir = context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS)
                ?: File(context.filesDir, "downloads").apply { mkdirs() }

            val targetDir = listOfNotNull(publicDownloadDir, fallbackAppDir).firstOrNull { dir ->
                runCatching {
                    val probe = File(dir, ".probe_${System.currentTimeMillis()}")
                    probe.writeText("ok")
                    probe.delete()
                    true
                }.getOrDefault(false)
            } ?: fallbackAppDir

            val destFile = File(targetDir, fileName)
            FileInputStream(sourceFile).use { input ->
                FileOutputStream(destFile).use { output ->
                    val buffer = ByteArray(16 * 1024)
                    var written = 0L
                    while (true) {
                        val read = input.read(buffer)
                        if (read <= 0) break
                        output.write(buffer, 0, read)
                        written += read
                        onProgress((written.toFloat() / total.toFloat()).coerceIn(0f, 1f))
                    }
                }
            }

            runCatching {
                MediaScannerConnection.scanFile(
                    context,
                    arrayOf(destFile.absolutePath),
                    arrayOf(mimeType),
                    null
                )
            }

            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q && targetDir == publicDownloadDir) {
                runCatching {
                    val dm = context.getSystemService(Context.DOWNLOAD_SERVICE) as? DownloadManager
                    @Suppress("DEPRECATION")
                    dm?.addCompletedDownload(
                        fileName,
                        "Descarga de SkillForge",
                        true,
                        mimeType.ifBlank { "application/octet-stream" },
                        destFile.absolutePath,
                        destFile.length(),
                        true
                    )
                }
            }

            val destShareUri = runCatching {
                FileProvider.getUriForFile(
                    context,
                    "${context.packageName}.fileprovider",
                    destFile
                )
            }.getOrDefault(shareUri)

            val label = if (targetDir == publicDownloadDir) {
                "Descargas/${subfolder.ifBlank { "SkillForge" }}"
            } else {
                "Almacenamiento/Download"
            }

            return PublicStorageWriteResult(
                mediaUri = destShareUri,
                shareUri = destShareUri,
                locationLabel = label,
                displayPath = destFile.absolutePath
            )
        }

        fun resolvePublicDisplayPath(
            context: Context,
            mediaUri: Uri,
            locationLabel: String,
            fileName: String
        ): String {
            val queriedDataPath = if (mediaUri.scheme == "content") {
                runCatching {
                    context.contentResolver.query(
                        mediaUri,
                        arrayOf(MediaStore.MediaColumns.DATA),
                        null,
                        null,
                        null
                    )?.use { cursor ->
                        if (cursor.moveToFirst()) {
                            val idx = cursor.getColumnIndex(MediaStore.MediaColumns.DATA)
                            if (idx >= 0) cursor.getString(idx)?.takeIf { it.isNotBlank() } else null
                        } else {
                            null
                        }
                    }
                }.getOrNull()
            } else if (mediaUri.scheme == "file") {
                mediaUri.path?.takeIf { it.isNotBlank() }
            } else {
                null
            }
            if (!queriedDataPath.isNullOrBlank()) {
                return queriedDataPath
            }

            @Suppress("DEPRECATION")
            val downloadsDir = runCatching {
                Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS).absolutePath
            }.getOrNull() ?: "/storage/emulated/0/Download"

            return when {
                locationLabel.startsWith("Descargas/") -> {
                    val sub = locationLabel.removePrefix("Descargas/").trim('/')
                    "$downloadsDir/$sub/$fileName"
                }
                locationLabel == "Descargas" -> "$downloadsDir/$fileName"
                else -> "$locationLabel/$fileName"
            }
        }

        suspend fun copyUriToUri(
            context: Context,
            sourceUri: Uri,
            destinationUri: Uri
        ): Long = withContext(Dispatchers.IO) {
            val resolver = context.contentResolver
            val inputStream = if (sourceUri.scheme.equals("file", ignoreCase = true)) {
                FileInputStream(File(sourceUri.path ?: ""))
            } else {
                resolver.openInputStream(sourceUri)
            } ?: throw IllegalStateException("No se pudo leer el archivo de origen.")

            var totalBytes = 0L
            inputStream.use { input ->
                resolver.openOutputStream(destinationUri, "w")?.use { output ->
                    val buffer = ByteArray(16 * 1024)
                    while (true) {
                        val read = input.read(buffer)
                        if (read <= 0) break
                        output.write(buffer, 0, read)
                        totalBytes += read
                    }
                    output.flush()
                } ?: throw IllegalStateException("No se pudo abrir la carpeta de destino seleccionada.")
            }
            totalBytes
        }

        fun isRunningOnEmulator(): Boolean {
            val fingerprint = Build.FINGERPRINT.lowercase()
            val model = Build.MODEL.lowercase()
            val manufacturer = Build.MANUFACTURER.lowercase()
            val brand = Build.BRAND.lowercase()
            val device = Build.DEVICE.lowercase()
            val product = Build.PRODUCT.lowercase()
            val hardware = Build.HARDWARE.lowercase()
            return fingerprint.startsWith("generic") ||
                fingerprint.startsWith("unknown") ||
                "emulator" in fingerprint ||
                "sdk_gphone" in product ||
                "emulator" in product ||
                "simulator" in product ||
                "vbox" in product ||
                "goldfish" in hardware ||
                "ranchu" in hardware ||
                "google_sdk" in model ||
                "emulator" in model ||
                "android sdk built for" in model ||
                "genymotion" in manufacturer ||
                (brand.startsWith("generic") && device.startsWith("generic"))
        }

        fun openSystemDownloadsFolder(context: Context): Boolean {
            val viewDownloads = Intent(DownloadManager.ACTION_VIEW_DOWNLOADS).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            if (runCatching { context.startActivity(viewDownloads) }.isSuccess) {
                return true
            }

            // Fallback: open DocumentsUI pointed at primary:Download
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val downloadsUri = runCatching {
                    DocumentsContract.buildDocumentUri(
                        "com.android.externalstorage.documents",
                        "primary:Download"
                    )
                }.getOrNull()
                if (downloadsUri != null) {
                    val browseIntent = Intent(Intent.ACTION_VIEW).apply {
                        setDataAndType(downloadsUri, DocumentsContract.Document.MIME_TYPE_DIR)
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    }
                    if (runCatching { context.startActivity(browseIntent) }.isSuccess) {
                        return true
                    }
                }
            }
            return false
        }

        fun openUrlInBrowser(context: Context, rawUrl: String): Boolean {
            val normalized = normalizeWebUrl(rawUrl) ?: return false
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(normalized)).apply {
                addCategory(Intent.CATEGORY_BROWSABLE)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            return runCatching {
                context.startActivity(intent)
            }.recoverCatching {
                val chooser = Intent.createChooser(intent, "Abrir en navegador").apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                context.startActivity(chooser)
            }.isSuccess
        }

        fun openBrowserApp(context: Context): Boolean {
            val browserIntent = Intent.makeMainSelectorActivity(
                Intent.ACTION_MAIN,
                Intent.CATEGORY_APP_BROWSER
            ).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            if (runCatching { context.startActivity(browserIntent) }.isSuccess) {
                return true
            }
            return openUrlInBrowser(context, "https://www.google.com")
        }

        fun openFile(context: Context, uri: Uri, mimeType: String): Boolean {
            val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, mimeType.ifBlank { "*/*" })
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            return runCatching {
                context.startActivity(Intent.createChooser(intent, "Abrir archivo"))
            }.isSuccess
        }

        fun shareFile(context: Context, shareUri: Uri, mimeType: String, title: String): Boolean {
            val shareIntent = Intent(Intent.ACTION_SEND).apply {
                type = mimeType.ifBlank { "*/*" }
                putExtra(Intent.EXTRA_STREAM, shareUri)
                putExtra(Intent.EXTRA_TITLE, title)
                clipData = ClipData.newUri(context.contentResolver, title, shareUri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            return runCatching {
                context.startActivity(Intent.createChooser(shareIntent, "Compartir $title"))
            }.isSuccess
        }

        internal fun resolveFileName(
            customName: String?,
            contentDisposition: String,
            url: String,
            mimeType: String?
        ): String {
            val fromCustom = customName?.trim()?.takeIf { it.isNotBlank() }
            val fromHeader = extractContentDispositionFileName(contentDisposition)
            val fromUrl = Uri.parse(url).lastPathSegment
                ?.substringAfterLast('/')
                ?.substringBefore('?')
                ?.takeIf { it.isNotBlank() && it != "/" }

            val raw = sanitizeFileName(
                fromCustom ?: fromHeader ?: fromUrl ?: "descarga_${System.currentTimeMillis()}"
            )
            return ensureExtension(raw, mimeType ?: inferMimeTypeFromName(raw))
        }

        private fun extractContentDispositionFileName(header: String): String? {
            if (header.isBlank()) return null
            val regex = Regex("""filename\*?=(?:UTF-8''|")?([^";\r\n"]+)""", RegexOption.IGNORE_CASE)
            return regex.find(header)?.groupValues?.getOrNull(1)?.trim()?.takeIf { it.isNotBlank() }
        }

        private fun sanitizeFileName(name: String): String {
            val cleaned = name.replace(Regex("""[\\/:*?"<>|]"""), "_").trim()
            return cleaned.ifBlank { "archivo_${System.currentTimeMillis()}" }
        }

        private fun ensureExtension(name: String, mimeType: String): String {
            if (name.contains('.') && name.substringAfterLast('.').length in 1..6) {
                return name
            }
            val ext = MimeTypeMap.getSingleton().getExtensionFromMimeType(mimeType)
                ?: when (mimeType.lowercase()) {
                    "application/vnd.android.package-archive" -> "apk"
                    "video/mp4" -> "mp4"
                    "image/jpeg" -> "jpg"
                    "image/png" -> "png"
                    "application/pdf" -> "pdf"
                    else -> null
                }
            return if (!ext.isNullOrBlank()) "$name.$ext" else name
        }

        internal fun inferMimeTypeFromName(name: String): String {
            val ext = name.substringAfterLast('.', "").lowercase()
            if (ext.isBlank()) return "application/octet-stream"
            return when (ext) {
                "apk" -> "application/vnd.android.package-archive"
                "mp4" -> "video/mp4"
                "mov" -> "video/quicktime"
                "3gp" -> "video/3gpp"
                "m4a" -> "audio/mp4"
                "jpg", "jpeg" -> "image/jpeg"
                "png" -> "image/png"
                "webp" -> "image/webp"
                "pdf" -> "application/pdf"
                "zip" -> "application/zip"
                "json" -> "application/json"
                "txt" -> "text/plain"
                else -> MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext)
                    ?: "application/octet-stream"
            }
        }
    }
}
