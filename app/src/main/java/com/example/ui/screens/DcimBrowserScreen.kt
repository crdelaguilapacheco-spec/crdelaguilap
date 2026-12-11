package com.example.ui.screens

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.DocumentsContract
import android.text.format.Formatter
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContract
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.AutoAwesomeMotion
import androidx.compose.material.icons.rounded.Clear
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.example.data.ClipboardHelper
import com.example.data.DcimFileItem
import com.example.data.DeviceDownloadResult
import com.example.data.DeviceFileDownloader
import com.example.data.StudioSampleGallery
import com.example.data.buildDefaultDcimInitialUri
import com.example.model.DcimFileFilter
import com.example.model.DcimUiState
import com.example.model.DeviceDownloadUiState
import com.example.ui.components.DcimFileRowCard
import com.example.ui.components.DcimOnboardingCard
import com.example.ui.components.DcimSummaryHeaderCard
import com.example.ui.components.DeviceFileDownloaderCard
import com.example.ui.theme.JetBrainsMonoFontFamily
import kotlinx.coroutines.launch

@Composable
fun DcimBrowserScreen(
    dcimState: DcimUiState,
    filteredFiles: List<DcimFileItem>,
    activeFilter: DcimFileFilter,
    searchQuery: String,
    downloadUrlDraft: String = "",
    deviceDownloadState: DeviceDownloadUiState = DeviceDownloadUiState.Idle,
    downloadedFiles: List<DeviceDownloadResult> = emptyList(),
    onDownloadUrlChange: (String) -> Unit = {},
    onDownloadFromUrl: () -> Unit = {},
    onSaveItemToDownloads: (DcimFileItem) -> Unit = {},
    onFolderSelected: (Uri?) -> Unit,
    onMediaPicked: (List<Uri>) -> Unit,
    onRefresh: () -> Unit,
    onFilterSelected: (DcimFileFilter) -> Unit,
    onSearchQueryChange: (String) -> Unit,
    onAnimateImage: (Uri) -> Unit,
    onShowMessage: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    var previewItem by remember { mutableStateOf<DcimFileItem?>(null) }
    var pendingSaveFile by remember { mutableStateOf<DeviceDownloadResult?>(null) }

    val saveDownloadedAsLauncher = rememberLauncherForActivityResult(
        contract = CreateDownloadDocumentContract()
    ) { destUri ->
        val target = pendingSaveFile
        pendingSaveFile = null
        if (destUri != null && target != null) {
            coroutineScope.launch {
                runCatching {
                    DeviceFileDownloader.copyUriToUri(
                        context = context,
                        sourceUri = target.shareUri,
                        destinationUri = destUri
                    )
                }.onSuccess {
                    onShowMessage("Archivo guardado en la carpeta elegida: ${target.fileName}")
                }.onFailure { err ->
                    onShowMessage(err.localizedMessage ?: "No se pudo guardar ${target.fileName} en la carpeta elegida.")
                }
            }
        }
    }

    val openFolderLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree()
    ) { treeUri ->
        if (treeUri != null) {
            onFolderSelected(treeUri)
        }
    }

    val openMultipleDocumentsLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments()
    ) { uris ->
        if (uris.isNotEmpty()) {
            onMediaPicked(uris)
        }
    }

    val pickMultipleVisualMediaLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia(maxItems = 50)
    ) { uris ->
        if (uris.isNotEmpty()) {
            onMediaPicked(uris)
        }
    }

    val pickSingleVisualMediaLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            onMediaPicked(listOf(uri))
        }
    }

    val getContentFallbackLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetMultipleContents()
    ) { uris ->
        if (uris.isNotEmpty()) {
            onMediaPicked(uris)
        }
    }

    val launchMobileGalleryPicker: () -> Unit = {
        val launched = if (ActivityResultContracts.PickVisualMedia.isPhotoPickerAvailable(context)) {
            runCatching {
                pickMultipleVisualMediaLauncher.launch(
                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo)
                )
            }.recoverCatching {
                pickSingleVisualMediaLauncher.launch(
                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                )
            }.isSuccess
        } else {
            false
        }
        if (!launched) {
            runCatching {
                openMultipleDocumentsLauncher.launch(arrayOf("image/*", "video/*"))
            }.recoverCatching {
                getContentFallbackLauncher.launch("image/*")
            }.onFailure {
                onShowMessage("No se pudo abrir la galería ni Google Fotos en este dispositivo.")
            }
        }
    }

    val launchDeviceFilesPicker: () -> Unit = {
        runCatching {
            openMultipleDocumentsLauncher.launch(arrayOf("image/*", "video/*", "*/*"))
        }.recoverCatching {
            getContentFallbackLauncher.launch("*/*")
        }.onFailure {
            onShowMessage("No se pudo abrir el selector de archivos del dispositivo.")
        }
    }

    val launchDcimPicker: () -> Unit = {
        val initialUri = buildDefaultDcimInitialUri()
        runCatching {
            openFolderLauncher.launch(initialUri)
        }.recoverCatching {
            openFolderLauncher.launch(null)
        }.onFailure {
            onShowMessage("No se pudo abrir el selector de carpetas en este dispositivo.")
        }
    }

    val openExternalFile: (DcimFileItem) -> Unit = { item ->
        val resolvedMime = item.mimeType.ifBlank { "*/*" }
        val viewIntent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(item.uri, resolvedMime)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        runCatching {
            context.startActivity(Intent.createChooser(viewIntent, item.name))
        }.recoverCatching {
            val shareIntent = Intent(Intent.ACTION_SEND).apply {
                type = resolvedMime
                putExtra(Intent.EXTRA_STREAM, item.uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            context.startActivity(Intent.createChooser(shareIntent, item.name))
        }.onFailure {
            onShowMessage("No se encontró una app compatible para abrir ${item.name}.")
        }
    }

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 680.dp),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item {
                DeviceFileDownloaderCard(
                    urlDraft = downloadUrlDraft,
                    downloadState = deviceDownloadState,
                    downloadedFiles = downloadedFiles,
                    onUrlChange = onDownloadUrlChange,
                    onDownloadClick = onDownloadFromUrl,
                    onOpenDownloadsFolder = {
                        if (!DeviceFileDownloader.openSystemDownloadsFolder(context)) {
                            onShowMessage("Los archivos se guardan en Descargas/SkillForge del dispositivo.")
                        }
                    },
                    onOpenFile = { downloaded ->
                        if (!DeviceFileDownloader.openFile(context, downloaded.savedMediaUri, downloaded.mimeType) &&
                            !DeviceFileDownloader.openFile(context, downloaded.shareUri, downloaded.mimeType)
                        ) {
                            onShowMessage("No se encontró una app compatible para abrir ${downloaded.fileName}.")
                        }
                    },
                    onShareFile = { downloaded ->
                        if (!DeviceFileDownloader.shareFile(context, downloaded.shareUri, downloaded.mimeType, downloaded.fileName)) {
                            onShowMessage("No se pudo abrir el menú de compartir para ${downloaded.fileName}.")
                        }
                    },
                    onAnimateImage = { downloaded ->
                        onAnimateImage(downloaded.shareUri)
                    },
                    onSaveToFolder = { downloaded ->
                        pendingSaveFile = downloaded
                        runCatching {
                            saveDownloadedAsLauncher.launch(downloaded.fileName to downloaded.mimeType)
                        }.onFailure {
                            pendingSaveFile = null
                            onShowMessage("No se pudo abrir el selector de carpetas en este dispositivo.")
                        }
                    },
                    onShowMessage = onShowMessage
                )
            }

            when (dcimState) {
                is DcimUiState.NeedsFolderSelection -> {
                    item {
                        DcimOnboardingCard(
                            onPickFromGallery = launchMobileGalleryPicker,
                            onPickDeviceFiles = launchDeviceFilesPicker,
                            onSelectDcim = launchDcimPicker,
                            onSeedEmulatorSamples = {
                                coroutineScope.launch {
                                    runCatching {
                                        StudioSampleGallery.seedSamplesToDeviceGallery(context)
                                    }.onSuccess { seededUris ->
                                        if (seededUris.isNotEmpty()) {
                                            onMediaPicked(seededUris)
                                            onShowMessage("4 fotos HD guardadas en Pictures/SkillForge del emulador.")
                                        } else {
                                            onShowMessage("No se pudieron guardar las muestras en la galería.")
                                        }
                                    }.onFailure { err ->
                                        onShowMessage(err.localizedMessage ?: "Error al poblar la galería del emulador.")
                                    }
                                }
                            }
                        )
                    }
                }

                is DcimUiState.Loading -> {
                    item {
                        Card(
                            shape = MaterialTheme.shapes.large,
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(28.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                                Text(
                                    text = "Escaneando archivos de ${dcimState.folderName ?: "DCIM"}…",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = "Leyendo fotos, videos y subcarpetas directamente desde tu dispositivo.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }

                is DcimUiState.Error -> {
                    item {
                        Card(
                            shape = MaterialTheme.shapes.large,
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer)
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(18.dp),
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Text(
                                    text = dcimState.message,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onErrorContainer
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                    OutlinedButton(
                                        onClick = onRefresh,
                                        modifier = Modifier.minimumInteractiveComponentSize()
                                    ) {
                                        Text("Reintentar")
                                    }
                                    Button(
                                        onClick = launchDcimPicker,
                                        modifier = Modifier.minimumInteractiveComponentSize()
                                    ) {
                                        Text("Elegir carpeta DCIM")
                                    }
                                }
                            }
                        }
                    }
                }

                is DcimUiState.Loaded -> {
                    val imageCount = dcimState.files.count { it.isImage }
                    val videoCount = dcimState.files.count { it.isVideo }
                    val otherCount = dcimState.files.size - imageCount - videoCount

                    item {
                        DcimSummaryHeaderCard(
                            folderName = dcimState.folderName,
                            totalFiles = dcimState.files.size,
                            imageCount = imageCount,
                            videoCount = videoCount,
                            subfolderCount = dcimState.subfolderCount,
                            onRefresh = onRefresh,
                            onImportMore = launchMobileGalleryPicker,
                            onChangeFolder = launchDcimPicker
                        )
                    }

                    item {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            OutlinedTextField(
                                value = searchQuery,
                                onValueChange = onSearchQueryChange,
                                placeholder = { Text("Buscar archivo o subcarpeta (Camera, Screenshots)…") },
                                shape = RoundedCornerShape(14.dp),
                                leadingIcon = {
                                    Icon(
                                        imageVector = Icons.Rounded.Search,
                                        contentDescription = null
                                    )
                                },
                                trailingIcon = {
                                    if (searchQuery.isNotEmpty()) {
                                        IconButton(
                                            onClick = { onSearchQueryChange("") },
                                            modifier = Modifier.minimumInteractiveComponentSize()
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.Clear,
                                                contentDescription = "Limpiar búsqueda"
                                            )
                                        }
                                    }
                                },
                                singleLine = true,
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedBorderColor = MaterialTheme.colorScheme.primary,
                                    unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("dcim_search_input")
                            )

                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                DcimFileFilter.entries.forEach { filter ->
                                    val count = when (filter) {
                                        DcimFileFilter.ALL -> dcimState.files.size
                                        DcimFileFilter.IMAGES -> imageCount
                                        DcimFileFilter.VIDEOS -> videoCount
                                        DcimFileFilter.OTHER -> otherCount
                                    }
                                    FilterChip(
                                        selected = filter == activeFilter,
                                        onClick = { onFilterSelected(filter) },
                                        label = { Text("${filter.label} ($count)") },
                                        colors = FilterChipDefaults.filterChipColors(
                                            selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                            selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer
                                        ),
                                        modifier = Modifier
                                            .minimumInteractiveComponentSize()
                                            .testTag("dcim_filter_${filter.name.lowercase()}")
                                    )
                                }
                            }
                        }
                    }

                    if (filteredFiles.isEmpty()) {
                        item {
                            Surface(
                                shape = MaterialTheme.shapes.medium,
                                color = MaterialTheme.colorScheme.surface,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(24.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.FolderOpen,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(32.dp)
                                    )
                                    Text(
                                        text = if (dcimState.files.isEmpty()) {
                                            "Esta carpeta no contiene archivos visibles."
                                        } else {
                                            "No hay archivos que coincidan con el filtro actual."
                                        },
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    } else {
                        items(filteredFiles, key = { it.uriString }) { item ->
                            DcimFileRowCard(
                                item = item,
                                onPreviewOrOpen = {
                                    if (item.isImage) {
                                        previewItem = item
                                    } else {
                                        openExternalFile(item)
                                    }
                                },
                                onOpenExternal = { openExternalFile(item) },
                                onSaveToDownloads = { onSaveItemToDownloads(item) },
                                onAnimate = { onAnimateImage(item.uri) }
                            )
                        }
                    }
                }
            }

            item {
                Spacer(modifier = Modifier.height(16.dp))
            }
        }
    }

    val activePreview = previewItem
    if (activePreview != null) {
        Dialog(onDismissRequest = { previewItem = null }) {
            Card(
                shape = MaterialTheme.shapes.large,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = activePreview.name,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        IconButton(
                            onClick = { previewItem = null },
                            modifier = Modifier.minimumInteractiveComponentSize()
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = "Cerrar vista previa"
                            )
                        }
                    }

                    val previewRequest = remember(activePreview.uri, context) {
                        ImageRequest.Builder(context)
                            .data(activePreview.uri)
                            .size(1200)
                            .crossfade(true)
                            .build()
                    }
                    AsyncImage(
                        model = previewRequest,
                        contentDescription = activePreview.name,
                        contentScale = ContentScale.Fit,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(300.dp)
                            .clip(MaterialTheme.shapes.medium)
                            .background(MaterialTheme.colorScheme.surfaceContainerLow)
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "${activePreview.relativeFolder} • ${Formatter.formatShortFileSize(context, activePreview.sizeBytes)}",
                            style = MaterialTheme.typography.labelSmall,
                            fontFamily = JetBrainsMonoFontFamily,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.weight(1f)
                        )
                        IconButton(
                            onClick = {
                                val pathText = "${activePreview.relativeFolder}/${activePreview.name} (${activePreview.uri})"
                                val copied = ClipboardHelper.copyText(
                                    context = context,
                                    label = "Ruta archivo DCIM",
                                    text = pathText
                                )
                                onShowMessage(
                                    if (copied) "Ruta copiada: ${activePreview.relativeFolder}/${activePreview.name}"
                                    else "No se pudo copiar la ruta al portapapeles."
                                )
                            },
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("copy_dcim_item_path_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.ContentCopy,
                                contentDescription = "Copiar ruta de ${activePreview.name}",
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = { openExternalFile(activePreview) },
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .weight(1f)
                                .minimumInteractiveComponentSize()
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Abrir")
                        }
                        OutlinedButton(
                            onClick = {
                                val target = activePreview
                                previewItem = null
                                onSaveItemToDownloads(target)
                            },
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .weight(1f)
                                .minimumInteractiveComponentSize()
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Download,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Guardar")
                        }
                        Button(
                            onClick = {
                                val uri = activePreview.uri
                                previewItem = null
                                onAnimateImage(uri)
                            },
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.secondary,
                                contentColor = MaterialTheme.colorScheme.onSecondary
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .minimumInteractiveComponentSize()
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.AutoAwesomeMotion,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Animar")
                        }
                    }
                }
            }
        }
    }
}

private class CreateDownloadDocumentContract : ActivityResultContract<Pair<String, String>, Uri?>() {
    override fun createIntent(context: Context, input: Pair<String, String>): Intent {
        val (fileName, mimeType) = input
        return Intent(Intent.ACTION_CREATE_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = mimeType.ifBlank { "*/*" }
            putExtra(Intent.EXTRA_TITLE, fileName)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val downloadsUri = runCatching {
                    DocumentsContract.buildDocumentUri(
                        "com.android.externalstorage.documents",
                        "primary:Download"
                    )
                }.getOrNull()
                if (downloadsUri != null) {
                    putExtra(DocumentsContract.EXTRA_INITIAL_URI, downloadsUri)
                }
            }
        }
    }

    override fun parseResult(resultCode: Int, intent: Intent?): Uri? {
        return if (resultCode == android.app.Activity.RESULT_OK) intent?.data else null
    }
}
