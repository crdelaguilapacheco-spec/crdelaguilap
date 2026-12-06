package com.example.ui.screens

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AddPhotoAlternate
import androidx.compose.material.icons.rounded.AutoAwesomeMotion
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Crop169
import androidx.compose.material.icons.rounded.CropPortrait
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.HighQuality
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import coil.compose.AsyncImage
import com.example.R
import com.example.data.SkillCatalog
import com.example.model.DownloadUiState
import com.example.model.GeneratedVideoClip
import com.example.model.VideoAspectRatio
import com.example.model.VideoExportFormat
import com.example.model.VideoResolution
import com.example.model.VideoUiState
import com.example.ui.components.GeneratedVideoPlayerCard
import com.example.ui.components.GeneratingProgressCard
import com.example.ui.components.SessionClipsStrip
import com.example.ui.theme.JetBrainsMonoFontFamily
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.max
import kotlin.math.roundToInt

@Composable
fun VideoAnimatorScreen(
    selectedPhotoUri: Uri?,
    selectedPhotoDimensions: String?,
    isImportingPhoto: Boolean,
    photoImportError: String?,
    aspectRatio: VideoAspectRatio,
    durationSeconds: Int,
    resolution: VideoResolution,
    motionPrompt: String,
    videoState: VideoUiState,
    selectedExportFormat: VideoExportFormat,
    downloadState: DownloadUiState,
    recentClips: List<GeneratedVideoClip>,
    onPhotoPicked: (Uri?) -> Unit,
    onClearPhoto: () -> Unit,
    onPhotoImportError: (String) -> Unit,
    onAspectRatioSelected: (VideoAspectRatio) -> Unit,
    onDurationSecondsChanged: (Int) -> Unit,
    onResolutionSelected: (VideoResolution) -> Unit,
    onPromptChange: (String) -> Unit,
    onGenerateVideo: () -> Unit,
    onSelectClip: (GeneratedVideoClip) -> Unit,
    onExportFormatSelected: (VideoExportFormat) -> Unit,
    onDownloadClip: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var pendingCameraFilePath by rememberSaveable { mutableStateOf<String?>(null) }
    var cameraPermissionDenied by rememberSaveable { mutableStateOf(false) }
    var cameraPermissionPermanentlyDenied by rememberSaveable { mutableStateOf(false) }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                val granted = ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.CAMERA
                ) == PackageManager.PERMISSION_GRANTED
                if (granted) {
                    cameraPermissionDenied = false
                    cameraPermissionPermanentlyDenied = false
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val documentPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) onPhotoPicked(uri)
    }

    val getContentLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri ->
        if (uri != null) onPhotoPicked(uri)
    }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) onPhotoPicked(uri)
    }

    val takePictureLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicture()
    ) { success ->
        val file = pendingCameraFilePath?.let { File(it) }
        if (success && file != null && file.exists() && file.length() > 0L) {
            onPhotoPicked(Uri.fromFile(file))
        }
    }

    val launchCamera = {
        runCatching {
            val dir = File(context.cacheDir, "camera_photos").apply { mkdirs() }
            val photoFile = File(dir, "cam_${System.currentTimeMillis()}.jpg")
            pendingCameraFilePath = photoFile.absolutePath
            val photoUri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                photoFile
            )
            takePictureLauncher.launch(photoUri)
        }.onFailure {
            onPhotoImportError("No se pudo abrir la cámara en este dispositivo.")
        }
    }

    val cameraPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            cameraPermissionDenied = false
            cameraPermissionPermanentlyDenied = false
            launchCamera()
        } else {
            cameraPermissionDenied = true
            val activity = context.findActivity()
            cameraPermissionPermanentlyDenied = activity != null &&
                !ActivityCompat.shouldShowRequestPermissionRationale(activity, Manifest.permission.CAMERA)
        }
    }

    val requestCameraWithPermission = {
        val granted = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.CAMERA
        ) == PackageManager.PERMISSION_GRANTED
        if (granted) {
            cameraPermissionDenied = false
            cameraPermissionPermanentlyDenied = false
            launchCamera()
        } else {
            cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
        }
    }

    val openAppSettings = {
        val intent = Intent(
            Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
            Uri.fromParts("package", context.packageName, null)
        )
        runCatching { context.startActivity(intent) }
    }

    val launchFileBrowser = {
        runCatching {
            documentPickerLauncher.launch(arrayOf("image/*", "*/*"))
        }.recoverCatching {
            getContentLauncher.launch("image/*")
        }.onFailure {
            onPhotoImportError("No se encontró un explorador de archivos disponible en este dispositivo.")
        }
    }

    val launchGalleryPicker = {
        val launched = if (ActivityResultContracts.PickVisualMedia.isPhotoPickerAvailable(context)) {
            runCatching {
                photoPickerLauncher.launch(
                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                )
            }.isSuccess
        } else {
            false
        }
        if (!launched) {
            runCatching {
                getContentLauncher.launch("image/*")
            }.recoverCatching {
                documentPickerLauncher.launch(arrayOf("image/*"))
            }.onFailure {
                onPhotoImportError("No se pudo abrir la galería de imágenes en este dispositivo.")
            }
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
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            item {
                VideoHeaderBanner()
            }

            item {
                PhotoUploadCard(
                    selectedPhotoUri = selectedPhotoUri,
                    selectedPhotoDimensions = selectedPhotoDimensions,
                    isImportingPhoto = isImportingPhoto,
                    pickerErrorMessage = photoImportError,
                    cameraPermissionDenied = cameraPermissionDenied,
                    cameraPermissionPermanentlyDenied = cameraPermissionPermanentlyDenied,
                    onPickFromGallery = { launchGalleryPicker() },
                    onPickFromFiles = { launchFileBrowser() },
                    onTakePhoto = { requestCameraWithPermission() },
                    onRetryCameraPermission = { cameraPermissionLauncher.launch(Manifest.permission.CAMERA) },
                    onOpenSettings = { openAppSettings() },
                    onClearPhoto = onClearPhoto
                )
            }

            item {
                VideoConfigurationCard(
                    aspectRatio = aspectRatio,
                    durationSeconds = durationSeconds,
                    resolution = resolution,
                    motionPrompt = motionPrompt,
                    isGenerating = videoState is VideoUiState.Generating,
                    hasPhoto = selectedPhotoUri != null && !isImportingPhoto,
                    onAspectRatioSelected = onAspectRatioSelected,
                    onDurationSecondsChanged = onDurationSecondsChanged,
                    onResolutionSelected = onResolutionSelected,
                    onPromptChange = onPromptChange,
                    onGenerateVideo = onGenerateVideo
                )
            }

            item {
                AnimatedVisibility(visible = videoState !is VideoUiState.Idle) {
                    when (videoState) {
                        is VideoUiState.Idle -> Unit
                        is VideoUiState.Generating -> {
                            GeneratingProgressCard(
                                progress = videoState.progress,
                                statusMessage = videoState.statusMessage
                            )
                        }
                        is VideoUiState.Success -> {
                            GeneratedVideoPlayerCard(
                                clip = videoState.clip,
                                selectedExportFormat = selectedExportFormat,
                                downloadState = downloadState,
                                onExportFormatSelected = onExportFormatSelected,
                                onDownloadClip = onDownloadClip
                            )
                        }
                        is VideoUiState.Error -> {
                            Surface(
                                shape = MaterialTheme.shapes.medium,
                                color = MaterialTheme.colorScheme.errorContainer,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(16.dp),
                                    verticalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Text(
                                        text = videoState.message,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onErrorContainer
                                    )
                                    OutlinedButton(
                                        onClick = onGenerateVideo,
                                        enabled = selectedPhotoUri != null,
                                        modifier = Modifier
                                            .minimumInteractiveComponentSize()
                                            .testTag("retry_video_button")
                                    ) {
                                        Text(stringResource(R.string.retry))
                                    }
                                }
                            }
                        }
                    }
                }
            }

            if (recentClips.isNotEmpty()) {
                item {
                    SessionClipsStrip(
                        clips = recentClips,
                        activeClipId = (videoState as? VideoUiState.Success)?.clip?.id,
                        onSelectClip = onSelectClip
                    )
                }
            }

            item {
                Spacer(modifier = Modifier.height(16.dp))
            }
        }
    }
}

@Composable
private fun VideoHeaderBanner() {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
                text = stringResource(R.string.video_studio_title),
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onBackground
            )
            Surface(
                shape = RoundedCornerShape(50),
                color = MaterialTheme.colorScheme.secondaryContainer
            ) {
                Text(
                    text = stringResource(R.string.video_model_badge),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                )
            }
        }
    }
}

@Composable
private fun PhotoUploadCard(
    selectedPhotoUri: Uri?,
    selectedPhotoDimensions: String?,
    isImportingPhoto: Boolean,
    pickerErrorMessage: String?,
    cameraPermissionDenied: Boolean,
    cameraPermissionPermanentlyDenied: Boolean,
    onPickFromGallery: () -> Unit,
    onPickFromFiles: () -> Unit,
    onTakePhoto: () -> Unit,
    onRetryCameraPermission: () -> Unit,
    onOpenSettings: () -> Unit,
    onClearPhoto: () -> Unit
) {
    val context = LocalContext.current
    var previewBitmap by remember(selectedPhotoUri) { mutableStateOf<ImageBitmap?>(null) }
    var localDimensions by remember(selectedPhotoUri) { mutableStateOf<String?>(null) }

    LaunchedEffect(selectedPhotoUri) {
        if (selectedPhotoUri == null) {
            previewBitmap = null
            localDimensions = null
            return@LaunchedEffect
        }
        val loaded = withContext(Dispatchers.IO) {
            decodePreviewBitmap(context, selectedPhotoUri)
        }
        previewBitmap = loaded?.first
        localDimensions = loaded?.second
    }

    val badgeDimensions = selectedPhotoDimensions ?: localDimensions

    Card(
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stringResource(R.string.step_photo_title),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                if (selectedPhotoUri != null && !isImportingPhoto) {
                    TextButton(
                        onClick = onClearPhoto,
                        modifier = Modifier.testTag("clear_photo_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(stringResource(R.string.clear_photo))
                    }
                }
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(212.dp)
                    .clip(MaterialTheme.shapes.medium)
                    .background(MaterialTheme.colorScheme.surfaceContainerLow)
                    .clickable(enabled = !isImportingPhoto, onClick = onPickFromGallery)
                    .testTag("photo_preview_box")
            ) {
                if (selectedPhotoUri != null) {
                    val bmp = previewBitmap
                    if (bmp != null) {
                        Image(
                            bitmap = bmp,
                            contentDescription = "Foto de referencia seleccionada para animar",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                    } else {
                        AsyncImage(
                            model = selectedPhotoUri,
                            contentDescription = "Foto de referencia seleccionada para animar",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = Color(0xC2070B12),
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(12.dp)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.AddPhotoAlternate,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.secondary,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = badgeDimensions?.let { "$it • ${stringResource(R.string.change_photo)}" }
                                    ?: stringResource(R.string.change_photo),
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White
                            )
                        }
                    }
                } else {
                    Image(
                        painter = painterResource(id = R.drawable.img_video_studio_placeholder_1796513638287),
                        contentDescription = "Fondo del estudio de animación",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                Brush.verticalGradient(
                                    colors = listOf(
                                        Color(0x55070B12),
                                        Color(0xEB070B12)
                                    )
                                )
                            )
                    )
                    Column(
                        modifier = Modifier
                            .align(Alignment.BottomStart)
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.photo_placeholder_title),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = Color.White
                        )
                        Text(
                            text = stringResource(R.string.photo_placeholder_subtitle),
                            style = MaterialTheme.typography.bodySmall,
                            color = Color(0xFFE2E8F0)
                        )
                    }
                }

                if (isImportingPhoto) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Color(0xB3070B12)),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            CircularProgressIndicator(
                                color = MaterialTheme.colorScheme.secondary,
                                modifier = Modifier.size(32.dp)
                            )
                            Text(
                                text = "Cargando imagen…",
                                style = MaterialTheme.typography.labelMedium,
                                color = Color.White
                            )
                        }
                    }
                }
            }

            if (cameraPermissionDenied) {
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.secondaryContainer,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.secondary.copy(alpha = 0.4f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("camera_permission_banner")
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.CameraAlt,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSecondaryContainer,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = stringResource(R.string.camera_permission_title),
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSecondaryContainer
                            )
                        }
                        Text(
                            text = stringResource(R.string.camera_permission_rationale),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSecondaryContainer
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            if (!cameraPermissionPermanentlyDenied) {
                                OutlinedButton(
                                    onClick = onRetryCameraPermission,
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .testTag("grant_camera_permission_button")
                                ) {
                                    Text(stringResource(R.string.camera_permission_grant))
                                }
                            }
                            OutlinedButton(
                                onClick = onOpenSettings,
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("open_camera_settings_button")
                            ) {
                                Text(stringResource(R.string.camera_permission_settings))
                            }
                        }
                    }
                }
            }

            if (!pickerErrorMessage.isNullOrBlank()) {
                Surface(
                    shape = MaterialTheme.shapes.small,
                    color = MaterialTheme.colorScheme.errorContainer,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = pickerErrorMessage,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FilledTonalButton(
                    onClick = onPickFromGallery,
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                    modifier = Modifier
                        .weight(1f)
                        .minimumInteractiveComponentSize()
                        .testTag("pick_photo_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.AddPhotoAlternate,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(5.dp))
                    Text(
                        text = stringResource(R.string.pick_photo),
                        style = MaterialTheme.typography.labelMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                OutlinedButton(
                    onClick = onPickFromFiles,
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                    modifier = Modifier
                        .weight(1f)
                        .minimumInteractiveComponentSize()
                        .testTag("pick_device_file_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.FolderOpen,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(5.dp))
                    Text(
                        text = stringResource(R.string.pick_device_file),
                        style = MaterialTheme.typography.labelMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                OutlinedButton(
                    onClick = onTakePhoto,
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                    modifier = Modifier
                        .weight(1f)
                        .minimumInteractiveComponentSize()
                        .testTag("take_photo_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.CameraAlt,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(5.dp))
                    Text(
                        text = stringResource(R.string.pick_camera),
                        style = MaterialTheme.typography.labelMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@Composable
private fun VideoConfigurationCard(
    aspectRatio: VideoAspectRatio,
    durationSeconds: Int,
    resolution: VideoResolution,
    motionPrompt: String,
    isGenerating: Boolean,
    hasPhoto: Boolean,
    onAspectRatioSelected: (VideoAspectRatio) -> Unit,
    onDurationSecondsChanged: (Int) -> Unit,
    onResolutionSelected: (VideoResolution) -> Unit,
    onPromptChange: (String) -> Unit,
    onGenerateVideo: () -> Unit
) {
    val quickDurations = remember { listOf(5, 10, 15, 20) }

    Card(
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Text(
                text = stringResource(R.string.step_config_title),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                VideoAspectRatio.entries.forEach { option ->
                    val selected = option == aspectRatio
                    val icon = if (option == VideoAspectRatio.LANDSCAPE_16_9) {
                        Icons.Rounded.Crop169
                    } else {
                        Icons.Rounded.CropPortrait
                    }
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = if (selected) {
                            MaterialTheme.colorScheme.secondaryContainer
                        } else {
                            MaterialTheme.colorScheme.surfaceContainerLow
                        },
                        border = BorderStroke(
                            width = if (selected) 1.5.dp else 1.dp,
                            color = if (selected) {
                                MaterialTheme.colorScheme.secondary
                            } else {
                                MaterialTheme.colorScheme.outlineVariant
                            }
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .minimumInteractiveComponentSize()
                            .clip(RoundedCornerShape(14.dp))
                            .clickable { onAspectRatioSelected(option) }
                            .testTag(
                                if (option == VideoAspectRatio.LANDSCAPE_16_9) {
                                    "aspect_ratio_16_9"
                                } else {
                                    "aspect_ratio_9_16"
                                }
                            )
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center
                        ) {
                            Icon(
                                imageVector = icon,
                                contentDescription = option.label,
                                tint = if (selected) {
                                    MaterialTheme.colorScheme.secondary
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                }
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = option.label,
                                style = MaterialTheme.typography.labelLarge,
                                color = if (selected) {
                                    MaterialTheme.colorScheme.onSecondaryContainer
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                }
                            )
                        }
                    }
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Timer,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.secondary,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = stringResource(R.string.duration_label),
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = MaterialTheme.colorScheme.secondaryContainer
                    ) {
                        Text(
                            text = "$durationSeconds seg (máx. 20 s)",
                            style = MaterialTheme.typography.labelSmall,
                            fontFamily = JetBrainsMonoFontFamily,
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                    }
                }

                Slider(
                    value = durationSeconds.toFloat(),
                    onValueChange = { onDurationSecondsChanged(it.roundToInt()) },
                    valueRange = 3f..20f,
                    steps = 16,
                    colors = SliderDefaults.colors(
                        thumbColor = MaterialTheme.colorScheme.secondary,
                        activeTrackColor = MaterialTheme.colorScheme.secondary,
                        inactiveTrackColor = MaterialTheme.colorScheme.surfaceVariant
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("duration_slider")
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    quickDurations.forEach { sec ->
                        FilterChip(
                            selected = durationSeconds == sec,
                            onClick = { onDurationSecondsChanged(sec) },
                            label = { Text("${sec}s") },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = MaterialTheme.colorScheme.secondaryContainer,
                                selectedLabelColor = MaterialTheme.colorScheme.onSecondaryContainer
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .minimumInteractiveComponentSize()
                                .testTag("duration_${sec}s")
                        )
                    }
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.HighQuality,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.secondary,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = stringResource(R.string.resolution_label),
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    VideoResolution.entries.forEach { res ->
                        FilterChip(
                            selected = res == resolution,
                            onClick = { onResolutionSelected(res) },
                            label = { Text(res.label) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = MaterialTheme.colorScheme.secondaryContainer,
                                selectedLabelColor = MaterialTheme.colorScheme.onSecondaryContainer
                            ),
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("resolution_${res.apiValue}")
                        )
                    }
                }
            }

            Text(
                text = stringResource(R.string.motion_prompt_label),
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface
            )

            OutlinedTextField(
                value = motionPrompt,
                onValueChange = onPromptChange,
                placeholder = { Text(stringResource(R.string.motion_prompt_hint)) },
                maxLines = 3,
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = MaterialTheme.colorScheme.secondary,
                    unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("motion_prompt_input")
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                SkillCatalog.motionPresets.forEachIndexed { idx, preset ->
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .clip(RoundedCornerShape(50))
                            .clickable { onPromptChange(preset) }
                            .testTag("motion_preset_$idx")
                    ) {
                        Text(
                            text = preset.take(34) + if (preset.length > 34) "…" else "",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                        )
                    }
                }
            }

            Button(
                onClick = onGenerateVideo,
                enabled = hasPhoto && !isGenerating,
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.secondary,
                    contentColor = MaterialTheme.colorScheme.onSecondary
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .testTag("generate_video_button")
            ) {
                Icon(
                    imageVector = Icons.Rounded.AutoAwesomeMotion,
                    contentDescription = null,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = if (isGenerating) {
                        stringResource(R.string.generating_video_status)
                    } else {
                        stringResource(R.string.generate_video_cta)
                    },
                    fontWeight = FontWeight.SemiBold
                )
            }
        }
    }
}

private fun decodePreviewBitmap(context: Context, uri: Uri): Pair<ImageBitmap, String>? {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
        val decoded = runCatching {
            val source = if (uri.scheme == "file" && !uri.path.isNullOrBlank()) {
                ImageDecoder.createSource(File(uri.path!!))
            } else {
                ImageDecoder.createSource(context.contentResolver, uri)
            }
            var origW = 0
            var origH = 0
            val bmp = ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
                decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                origW = info.size.width
                origH = info.size.height
                val maxEdge = max(origW, origH)
                if (maxEdge > 1080 && maxEdge > 0) {
                    val scale = 1080f / maxEdge.toFloat()
                    decoder.setTargetSize(
                        (origW * scale).roundToInt().coerceAtLeast(1),
                        (origH * scale).roundToInt().coerceAtLeast(1)
                    )
                }
            }
            bmp.asImageBitmap() to "${origW}×${origH}"
        }.getOrNull()
        if (decoded != null) return decoded
    }

    return runCatching {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        val openStream = {
            if (uri.scheme == "file" && !uri.path.isNullOrBlank()) {
                File(uri.path!!).inputStream()
            } else {
                context.contentResolver.openInputStream(uri)
            }
        }
        openStream()?.use { BitmapFactory.decodeStream(it, null, bounds) } ?: return null
        val maxSide = max(bounds.outWidth, bounds.outHeight)
        var sample = 1
        while (maxSide / sample > 1080) {
            sample *= 2
        }
        val opts = BitmapFactory.Options().apply { inSampleSize = sample }
        val bmp = openStream()?.use { BitmapFactory.decodeStream(it, null, opts) } ?: return null
        bmp.asImageBitmap() to "${bounds.outWidth}×${bounds.outHeight}"
    }.getOrNull()
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}
