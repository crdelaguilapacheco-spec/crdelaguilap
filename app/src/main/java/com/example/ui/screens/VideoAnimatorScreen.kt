package com.example.ui.screens

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContract
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesomeMotion
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.R
import com.example.data.StudioSampleGallery
import com.example.data.StudioSamplePhoto
import com.example.model.CameraMotionPreset
import com.example.model.DownloadUiState
import com.example.model.GeneratedVideoClip
import com.example.model.StudioAtmospherePreset
import com.example.model.VideoAspectRatio
import com.example.model.VideoExportFormat
import com.example.model.VideoGenerationModel
import com.example.model.VideoResolution
import com.example.model.VideoSaveLocation
import com.example.model.VideoUiState
import com.example.ui.components.GeneratedVideoPlayerCard
import com.example.ui.components.GeneratingProgressCard
import com.example.ui.components.PhotoUploadCard
import com.example.ui.components.SessionClipsStrip
import com.example.ui.components.VideoConfigurationCard
import com.example.ui.components.VideoShareSheetDialog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

@Composable
fun VideoAnimatorScreen(
    selectedPhotoUri: Uri?,
    selectedPhotoDimensions: String?,
    isImportingPhoto: Boolean,
    photoImportError: String?,
    aspectRatio: VideoAspectRatio,
    durationSeconds: Int,
    resolution: VideoResolution,
    selectedVideoModel: VideoGenerationModel,
    motionPrompt: String,
    selectedCameraMotion: CameraMotionPreset = CameraMotionPreset.AUTO,
    selectedAtmosphere: StudioAtmospherePreset = StudioAtmospherePreset.AUTO,
    isEnhancingPrompt: Boolean = false,
    promptEnhanceError: String? = null,
    videoState: VideoUiState,
    selectedExportFormat: VideoExportFormat,
    selectedSaveLocation: VideoSaveLocation,
    downloadState: DownloadUiState,
    recentClips: List<GeneratedVideoClip>,
    onPhotoPicked: (Uri?) -> Unit,
    onClearPhoto: () -> Unit,
    onOpenDcimBrowser: () -> Unit,
    onPhotoImportError: (String) -> Unit,
    onAspectRatioSelected: (VideoAspectRatio) -> Unit,
    onDurationSecondsChanged: (Int) -> Unit,
    onResolutionSelected: (VideoResolution) -> Unit,
    onVideoModelSelected: (VideoGenerationModel) -> Unit,
    onCameraMotionSelected: (CameraMotionPreset) -> Unit = {},
    onAtmosphereSelected: (StudioAtmospherePreset) -> Unit = {},
    onPromptChange: (String) -> Unit,
    onClearPrompt: (() -> Unit)? = null,
    onEnhancePromptWithAi: (() -> Unit)? = null,
    onGenerateVideo: () -> Unit,
    onCancelVideoGeneration: (() -> Unit)? = null,
    onSelectClip: (GeneratedVideoClip) -> Unit,
    onExportFormatSelected: (VideoExportFormat) -> Unit,
    onSaveLocationSelected: (VideoSaveLocation) -> Unit,
    onDownloadClip: () -> Unit,
    onExportClipToUri: (Uri?) -> Unit,
    onStatusMessage: (String) -> Unit,
    onSelectSkillDemoPreset: ((com.example.data.SkillDemoPreset) -> Unit)? = null,
    onUseSkillDemoCard: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val coroutineScope = rememberCoroutineScope()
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

    var showEmptyGalleryHint by rememberSaveable { mutableStateOf(false) }

    val handlePickerResult: (Uri?) -> Unit = { uri ->
        if (uri != null) {
            showEmptyGalleryHint = false
            onPhotoPicked(uri)
        } else {
            coroutineScope.launch {
                val hasPhotos = StudioSampleGallery.hasDeviceGalleryImages(context)
                if (!hasPhotos) {
                    showEmptyGalleryHint = true
                }
            }
        }
    }

    val documentPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        handlePickerResult(uri)
    }

    val getContentLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri ->
        handlePickerResult(uri)
    }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        handlePickerResult(uri)
    }

    val saveAsLauncher = rememberLauncherForActivityResult(
        contract = remember { CreateExportDocumentContract() }
    ) { destinationUri ->
        if (destinationUri != null) {
            onExportClipToUri(destinationUri)
        }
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

    val launchAlternativeGalleryPicker = {
        runCatching {
            getContentLauncher.launch("image/*")
        }.recoverCatching {
            documentPickerLauncher.launch(arrayOf("image/*"))
        }.onFailure {
            onPhotoImportError("No se pudo abrir Google Fotos ni un selector alternativo en este dispositivo.")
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
            launchAlternativeGalleryPicker()
        }
    }

    val seedDeviceGallery = {
        coroutineScope.launch {
            runCatching {
                StudioSampleGallery.seedSamplesToDeviceGallery(context)
            }.onSuccess { uris ->
                showEmptyGalleryHint = false
                if (uris.isNotEmpty()) {
                    onPhotoPicked(uris.first())
                    onStatusMessage("4 fotos HD guardadas en Pictures/SkillForge del dispositivo.")
                } else {
                    onPhotoImportError("No se pudieron guardar las fotos en la galería del dispositivo.")
                }
            }.onFailure { err ->
                onPhotoImportError(err.localizedMessage ?: "No se pudo poblar la galería del dispositivo.")
            }
        }
    }

    val useSampleStudioPhoto: () -> Unit = {
        coroutineScope.launch {
            runCatching {
                val sample = StudioSampleGallery.samples.last()
                StudioSampleGallery.loadSampleToCacheUri(context, sample)
            }.onSuccess { sampleUri ->
                showEmptyGalleryHint = false
                onPhotoPicked(sampleUri)
            }.onFailure {
                onPhotoImportError("No se pudo cargar la imagen de ejemplo.")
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
                VideoHeaderBanner(selectedVideoModel = selectedVideoModel)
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
                    onOpenDcimBrowser = onOpenDcimBrowser,
                    onTakePhoto = { requestCameraWithPermission() },
                    onUseSamplePhoto = useSampleStudioPhoto,
                    onUseSkillDemoCard = onUseSkillDemoCard,
                    onSelectStudioSample = { sample: StudioSamplePhoto ->
                        coroutineScope.launch {
                            runCatching {
                                StudioSampleGallery.loadSampleToCacheUri(context, sample)
                            }.onSuccess { sampleUri ->
                                onPhotoPicked(sampleUri)
                                onAspectRatioSelected(sample.recommendedAspect)
                                onPromptChange(sample.suggestedPrompt)
                            }.onFailure {
                                onPhotoImportError("No se pudo cargar la muestra '${sample.title}'.")
                            }
                        }
                    },
                    onImportFromUrl = { url ->
                        showEmptyGalleryHint = false
                        onPhotoPicked(Uri.parse(url))
                    },
                    showEmptyGalleryHint = showEmptyGalleryHint,
                    onSeedDeviceGallery = { seedDeviceGallery() },
                    onPickAlternative = { launchAlternativeGalleryPicker() },
                    onDismissEmptyGalleryHint = { showEmptyGalleryHint = false },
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
                    selectedVideoModel = selectedVideoModel,
                    motionPrompt = motionPrompt,
                    selectedCameraMotion = selectedCameraMotion,
                    selectedAtmosphere = selectedAtmosphere,
                    isEnhancingPrompt = isEnhancingPrompt,
                    promptEnhanceError = promptEnhanceError,
                    isGenerating = videoState is VideoUiState.Generating,
                    hasPhoto = selectedPhotoUri != null && !isImportingPhoto,
                    onAspectRatioSelected = onAspectRatioSelected,
                    onDurationSecondsChanged = onDurationSecondsChanged,
                    onResolutionSelected = onResolutionSelected,
                    onVideoModelSelected = onVideoModelSelected,
                    onCameraMotionSelected = onCameraMotionSelected,
                    onAtmosphereSelected = onAtmosphereSelected,
                    onPromptChange = onPromptChange,
                    onClearPrompt = onClearPrompt,
                    onEnhancePromptWithAi = onEnhancePromptWithAi,
                    onUseQuickSamplePhoto = useSampleStudioPhoto,
                    onSelectSkillDemoPreset = onSelectSkillDemoPreset ?: {},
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
                                statusMessage = videoState.statusMessage,
                                modelName = selectedVideoModel.id,
                                onCancel = onCancelVideoGeneration
                            )
                        }
                        is VideoUiState.Success -> {
                            val activeClip = videoState.clip
                            GeneratedVideoPlayerCard(
                                clip = activeClip,
                                selectedExportFormat = selectedExportFormat,
                                selectedSaveLocation = selectedSaveLocation,
                                downloadState = downloadState,
                                onExportFormatSelected = onExportFormatSelected,
                                onSaveLocationSelected = onSaveLocationSelected,
                                onDownloadClip = onDownloadClip,
                                onSaveToCustomFolder = {
                                    val ratioTag = activeClip.aspectRatio.apiValue.replace(':', 'x')
                                    val suggestedName =
                                        "SkillForge_${activeClip.resolution.apiValue}_${ratioTag}_${activeClip.durationSeconds}s.${selectedExportFormat.extension}"
                                    runCatching {
                                        saveAsLauncher.launch(suggestedName to selectedExportFormat.mimeType)
                                    }.onFailure {
                                        onStatusMessage("No se pudo abrir el selector de carpetas en este dispositivo.")
                                    }
                                },
                                onStatusMessage = onStatusMessage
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
                        onSelectClip = onSelectClip,
                        onShareError = onStatusMessage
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
private fun VideoHeaderBanner(selectedVideoModel: VideoGenerationModel) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = "MOTOR STUDIO • IA",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.secondary,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = stringResource(R.string.video_studio_title),
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onBackground
            )
        }
        Surface(
            shape = RoundedCornerShape(10.dp),
            color = MaterialTheme.colorScheme.secondaryContainer,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.secondary.copy(alpha = 0.35f))
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.AutoAwesomeMotion,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.secondary,
                    modifier = Modifier.size(14.dp)
                )
                Text(
                    text = selectedVideoModel.id,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSecondaryContainer
                )
            }
        }
    }
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

private class CreateExportDocumentContract : ActivityResultContract<Pair<String, String>, Uri?>() {
    override fun createIntent(context: Context, input: Pair<String, String>): Intent {
        val (suggestedName, mimeType) = input
        return Intent(Intent.ACTION_CREATE_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = mimeType
            putExtra(Intent.EXTRA_TITLE, suggestedName)
        }
    }

    override fun parseResult(resultCode: Int, intent: Intent?): Uri? =
        if (resultCode == Activity.RESULT_OK) intent?.data else null
}
