package com.example.ui.components

import android.content.Context
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.net.Uri
import android.os.Build
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AddPhotoAlternate
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.example.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.max
import kotlin.math.roundToInt

@Composable
fun PhotoUploadCard(
    selectedPhotoUri: Uri?,
    selectedPhotoDimensions: String?,
    isImportingPhoto: Boolean,
    pickerErrorMessage: String?,
    cameraPermissionDenied: Boolean,
    cameraPermissionPermanentlyDenied: Boolean,
    onPickFromGallery: () -> Unit,
    onPickFromFiles: () -> Unit,
    onOpenDcimBrowser: () -> Unit,
    onTakePhoto: () -> Unit,
    onUseSamplePhoto: () -> Unit,
    onUseSkillDemoCard: (() -> Unit)? = null,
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

    Surface(
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.92f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            ProSectionKicker(
                kicker = "01 / FOTOGRAFÍA DE REFERENCIA",
                title = if (selectedPhotoUri != null) "Escena cargada" else "Lienzo de origen",
                trailingContent = if (selectedPhotoUri != null && !isImportingPhoto) {
                    {
                        TextButton(
                            onClick = onClearPhoto,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("clear_photo_button")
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
                } else {
                    null
                }
            )

            var coilLoadError by remember(selectedPhotoUri) { mutableStateOf(false) }
            var coilLoading by remember(selectedPhotoUri) { mutableStateOf(false) }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(224.dp)
                    .clip(RoundedCornerShape(18.dp))
                    .background(Color(0xFF030508))
                    .border(
                        width = 1.dp,
                        color = if (selectedPhotoUri != null) {
                            MaterialTheme.colorScheme.primary.copy(alpha = 0.55f)
                        } else {
                            MaterialTheme.colorScheme.outlineVariant
                        },
                        shape = RoundedCornerShape(18.dp)
                    )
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
                    } else if (!coilLoadError) {
                        val imageRequest = remember(selectedPhotoUri, context) {
                            ImageRequest.Builder(context)
                                .data(selectedPhotoUri)
                                .size(1080)
                                .crossfade(true)
                                .build()
                        }
                        AsyncImage(
                            model = imageRequest,
                            contentDescription = "Foto de referencia seleccionada para animar",
                            contentScale = ContentScale.Crop,
                            onLoading = { coilLoading = true },
                            onSuccess = { coilLoading = false },
                            onError = {
                                coilLoading = false
                                coilLoadError = true
                            },
                            modifier = Modifier.fillMaxSize()
                        )
                        if (coilLoading) {
                            CircularProgressIndicator(
                                color = MaterialTheme.colorScheme.secondary,
                                modifier = Modifier
                                    .align(Alignment.Center)
                                    .size(28.dp)
                            )
                        }
                    } else {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(16.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.AddPhotoAlternate,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.secondary,
                                modifier = Modifier.size(36.dp)
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = "No se pudo previsualizar esta imagen. Toca para elegir otra.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = Color(0xD405070B),
                        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.18f)),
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
                                modifier = Modifier.size(15.dp)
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
                    val studioImageBoost = remember {
                        ColorFilter.colorMatrix(
                            ColorMatrix().apply { setToScale(1.2f, 1.2f, 1.2f, 1f) }
                        )
                    }
                    Image(
                        painter = painterResource(id = R.drawable.img_video_studio_placeholder_1796513638287),
                        contentDescription = "Fondo del estudio de animación",
                        contentScale = ContentScale.Crop,
                        colorFilter = studioImageBoost,
                        modifier = Modifier.fillMaxSize()
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                Brush.verticalGradient(
                                    colorStops = arrayOf(
                                        0.0f to Color(0x1805070B),
                                        0.45f to Color(0x5505070B),
                                        1.0f to Color(0xEA05070B)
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
                            fontWeight = FontWeight.Bold,
                            color = Color.White
                        )
                        Text(
                            text = stringResource(R.string.photo_placeholder_subtitle),
                            style = MaterialTheme.typography.bodySmall,
                            color = Color(0xFFDCE5F2)
                        )
                    }
                }

                if (isImportingPhoto) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Color(0xC005070B)),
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

            AnimatedVisibility(visible = cameraPermissionDenied) {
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
                ProActionDockButton(
                    icon = Icons.Rounded.AddPhotoAlternate,
                    label = stringResource(R.string.pick_photo),
                    onClick = onPickFromGallery,
                    highlighted = true,
                    testTagValue = "pick_photo_button",
                    modifier = Modifier.weight(1f)
                )
                ProActionDockButton(
                    icon = Icons.Rounded.PhotoLibrary,
                    label = "DCIM",
                    onClick = onOpenDcimBrowser,
                    testTagValue = "open_dcim_browser_button",
                    modifier = Modifier.weight(1f)
                )
                ProActionDockButton(
                    icon = Icons.Rounded.FolderOpen,
                    label = stringResource(R.string.pick_device_file),
                    onClick = onPickFromFiles,
                    testTagValue = "pick_device_file_button",
                    modifier = Modifier.weight(1f)
                )
                ProActionDockButton(
                    icon = Icons.Rounded.CameraAlt,
                    label = stringResource(R.string.pick_camera),
                    onClick = onTakePhoto,
                    testTagValue = "take_photo_button",
                    modifier = Modifier.weight(1f)
                )
            }

            if (selectedPhotoUri == null) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (onUseSkillDemoCard != null) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.7f),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.secondary.copy(alpha = 0.35f)),
                            modifier = Modifier
                                .weight(1f)
                                .minimumInteractiveComponentSize()
                                .clip(RoundedCornerShape(12.dp))
                                .clickable { onUseSkillDemoCard() }
                                .testTag("use_skill_demo_card_button")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.AutoAwesome,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.secondary,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = "Tarjeta Gráfica Skill",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                    }
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier
                            .weight(1f)
                            .minimumInteractiveComponentSize()
                            .clip(RoundedCornerShape(12.dp))
                            .clickable { onUseSamplePhoto() }
                            .testTag("use_sample_photo_button")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center
                        ) {
                            Text(
                                text = "Foto de Ejemplo",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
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
