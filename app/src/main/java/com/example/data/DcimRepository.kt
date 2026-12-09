package com.example.data

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.DocumentsContract
import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext

private const val TAG = "DcimRepository"
private const val MAX_SCAN_FILES = 2000

data class DcimFileItem(
    val uriString: String,
    val name: String,
    val relativeFolder: String,
    val mimeType: String,
    val sizeBytes: Long,
    val lastModifiedMs: Long
) {
    val uri: Uri
        get() = Uri.parse(uriString)
    val extension: String
        get() = name.substringAfterLast('.', "").lowercase()

    val isImage: Boolean
        get() = mimeType.startsWith("image/", ignoreCase = true) ||
            extension in setOf("jpg", "jpeg", "png", "webp", "heic", "heif", "gif", "dng", "bmp")

    val isVideo: Boolean
        get() = mimeType.startsWith("video/", ignoreCase = true) ||
            extension in setOf("mp4", "mov", "3gp", "mkv", "webm", "avi", "m4v")
}

data class DcimScanResult(
    val folderName: String,
    val files: List<DcimFileItem>,
    val subfolderCount: Int
)

interface DcimDataSource {
    suspend fun scanFolderTree(treeUri: Uri): DcimScanResult
    suspend fun inspectPickedUris(uris: List<Uri>): DcimScanResult
}

class DcimRepository(
    private val context: Context
) : DcimDataSource {

    override suspend fun inspectPickedUris(uris: List<Uri>): DcimScanResult = withContext(Dispatchers.IO) {
        val items = uris.mapNotNull { uri ->
            currentCoroutineContext().ensureActive()
            runCatching {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            }
            val mimeType = runCatching { context.contentResolver.getType(uri) }.getOrNull().orEmpty()
            var displayName: String? = null
            var sizeBytes = 0L
            var lastModified = System.currentTimeMillis()

            runCatching {
                context.contentResolver.query(
                    uri,
                    arrayOf(
                        android.provider.OpenableColumns.DISPLAY_NAME,
                        android.provider.OpenableColumns.SIZE,
                        DocumentsContract.Document.COLUMN_LAST_MODIFIED
                    ),
                    null,
                    null,
                    null
                )?.use { cursor ->
                    if (cursor.moveToFirst()) {
                        val nameIdx = cursor.getColumnIndex(android.provider.OpenableColumns.DISPLAY_NAME)
                        val sizeIdx = cursor.getColumnIndex(android.provider.OpenableColumns.SIZE)
                        val modIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_LAST_MODIFIED)
                        if (nameIdx >= 0 && !cursor.isNull(nameIdx)) {
                            displayName = cursor.getString(nameIdx)
                        }
                        if (sizeIdx >= 0 && !cursor.isNull(sizeIdx)) {
                            sizeBytes = cursor.getLong(sizeIdx)
                        }
                        if (modIdx >= 0 && !cursor.isNull(modIdx)) {
                            lastModified = cursor.getLong(modIdx)
                        }
                    }
                }
            }

            val resolvedName = displayName?.takeIf { it.isNotBlank() }
                ?: uri.lastPathSegment?.substringAfterLast('/')?.takeIf { it.isNotBlank() }
                ?: "archivo_${uri.hashCode()}"

            val authorityLabel = when {
                uri.authority?.contains("photos", ignoreCase = true) == true -> "Google Fotos"
                uri.authority?.contains("media", ignoreCase = true) == true -> "Galería móvil"
                else -> "Almacenamiento"
            }

            DcimFileItem(
                uriString = uri.toString(),
                name = resolvedName,
                relativeFolder = authorityLabel,
                mimeType = mimeType,
                sizeBytes = sizeBytes,
                lastModifiedMs = lastModified
            )
        }

        DcimScanResult(
            folderName = "Almacenamiento del móvil",
            files = items.sortedByDescending { it.lastModifiedMs },
            subfolderCount = 0
        )
    }

    override suspend fun scanFolderTree(treeUri: Uri): DcimScanResult = withContext(Dispatchers.IO) {
        runCatching {
            context.contentResolver.takePersistableUriPermission(
                treeUri,
                Intent.FLAG_GRANT_READ_URI_PERMISSION
            )
        }

        val rootDocId = DocumentsContract.getTreeDocumentId(treeUri)
        val rootDocUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, rootDocId)
        val folderName = queryDisplayName(rootDocUri) ?: rootDocId.substringAfterLast(':').ifBlank { "DCIM" }

        val files = mutableListOf<DcimFileItem>()
        val visitedDocIds = hashSetOf<String>()
        val queue = ArrayDeque<Pair<String, String>>()
        queue.add(rootDocId to "")
        var subfolderCount = 0

        val projection = arrayOf(
            DocumentsContract.Document.COLUMN_DOCUMENT_ID,
            DocumentsContract.Document.COLUMN_DISPLAY_NAME,
            DocumentsContract.Document.COLUMN_MIME_TYPE,
            DocumentsContract.Document.COLUMN_SIZE,
            DocumentsContract.Document.COLUMN_LAST_MODIFIED
        )

        while (queue.isNotEmpty() && files.size < MAX_SCAN_FILES) {
            currentCoroutineContext().ensureActive()
            val (currentDocId, relativePath) = queue.removeFirst()
            if (!visitedDocIds.add(currentDocId)) continue

            val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, currentDocId)
            runCatching {
                context.contentResolver.query(childrenUri, projection, null, null, null)?.use { cursor ->
                    val idIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DOCUMENT_ID)
                    val nameIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
                    val mimeIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_MIME_TYPE)
                    val sizeIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_SIZE)
                    val modIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_LAST_MODIFIED)

                    while (cursor.moveToNext() && files.size < MAX_SCAN_FILES) {
                        val docId = if (idIdx >= 0) cursor.getString(idIdx) else null
                        if (docId.isNullOrBlank()) continue
                        val name = (if (nameIdx >= 0) cursor.getString(nameIdx) else null)
                            ?.takeIf { it.isNotBlank() } ?: docId.substringAfterLast('/')
                        val mimeType = (if (mimeIdx >= 0) cursor.getString(mimeIdx) else null).orEmpty()

                        if (mimeType == DocumentsContract.Document.MIME_TYPE_DIR) {
                            if (!name.startsWith(".")) {
                                subfolderCount++
                                val nextRelative = if (relativePath.isBlank()) name else "$relativePath/$name"
                                queue.addLast(docId to nextRelative)
                            }
                        } else if (!name.startsWith(".")) {
                            val sizeBytes = if (sizeIdx >= 0 && !cursor.isNull(sizeIdx)) cursor.getLong(sizeIdx) else 0L
                            val lastModified = if (modIdx >= 0 && !cursor.isNull(modIdx)) cursor.getLong(modIdx) else 0L
                            val itemUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, docId)
                            files.add(
                                DcimFileItem(
                                    uriString = itemUri.toString(),
                                    name = name,
                                    relativeFolder = relativePath.ifBlank { folderName },
                                    mimeType = mimeType,
                                    sizeBytes = sizeBytes,
                                    lastModifiedMs = lastModified
                                )
                            )
                        }
                    }
                }
            }.onFailure { err ->
                Log.w(TAG, "Failed to query folder $currentDocId", err)
                if (currentDocId == rootDocId) {
                    throw SecurityException(
                        "No se pudo acceder a la carpeta seleccionada. Prueba elegir una subcarpeta (ej. DCIM/Camera o Pictures) o usa 'Cargar fotos y videos'.",
                        err
                    )
                }
            }
        }

        val sortedFiles = files.sortedWith(
            compareByDescending<DcimFileItem> { it.lastModifiedMs }
                .thenBy { it.name.lowercase() }
        )

        DcimScanResult(
            folderName = folderName,
            files = sortedFiles,
            subfolderCount = subfolderCount
        )
    }

    private fun queryDisplayName(docUri: Uri): String? {
        return runCatching {
            context.contentResolver.query(
                docUri,
                arrayOf(DocumentsContract.Document.COLUMN_DISPLAY_NAME),
                null,
                null,
                null
            )?.use { cursor ->
                if (cursor.moveToFirst()) cursor.getString(0) else null
            }
        }.getOrNull()
    }
}

fun buildDefaultDcimInitialUri(): Uri? {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return null
    return runCatching {
        DocumentsContract.buildDocumentUri("com.android.externalstorage.documents", "primary:DCIM/Camera")
    }.getOrNull()
}
