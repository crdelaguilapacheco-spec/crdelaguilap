package com.example.ui.components

import android.widget.VideoView
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Replay
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.example.R
import com.example.data.ShareIntentHelper
import com.example.model.DownloadUiState
import com.example.model.GeneratedVideoClip
import com.example.model.VideoAspectRatio
import com.example.model.VideoExportFormat
import com.example.model.VideoSaveLocation
import com.example.ui.theme.JetBrainsMonoFontFamily
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.roundToInt

private class VideoViewHolder {
    var view: VideoView? = null
}

@Composable
fun GeneratingProgressCard(
    progress: Float,
    statusMessage: String,
    modelName: String = "gemini-4-hydrogen",
    onCancel: (() -> Unit)? = null
) {
    val percent = (progress.coerceIn(0f, 1f) * 100).roundToInt()
    val infiniteTransition = rememberInfiniteTransition(label = "skeleton_shimmer")
    val shimmerAlpha by infiniteTransition.animateFloat(
        initialValue = 0.35f,
        targetValue = 0.85f,
        animationSpec = infiniteRepeatable(
            animation = tween(950, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "shimmer_alpha"
    )

    Card(
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.secondary.copy(alpha = 0.55f))
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        color = MaterialTheme.colorScheme.secondary,
                        strokeWidth = 2.dp
                    )
                    Text(
                        text = stringResource(R.string.generating_video_status),
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
                Surface(
                    shape = RoundedCornerShape(50),
                    color = MaterialTheme.colorScheme.secondaryContainer
                ) {
                    Text(
                        text = "$percent%",
                        style = MaterialTheme.typography.labelMedium,
                        fontFamily = JetBrainsMonoFontFamily,
                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(172.dp)
                    .clip(MaterialTheme.shapes.medium)
                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = shimmerAlpha)),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Movie,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.secondary,
                        modifier = Modifier.size(36.dp)
                    )
                    Text(
                        text = "Renderizando fotogramas con $modelName…",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            LinearProgressIndicator(
                progress = { progress.coerceIn(0f, 1f) },
                color = MaterialTheme.colorScheme.secondary,
                trackColor = MaterialTheme.colorScheme.surfaceVariant,
                strokeCap = StrokeCap.Round,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(8.dp)
                    .testTag("video_generation_progress_bar")
            )

            Text(
                text = statusMessage,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            if (onCancel != null) {
                OutlinedButton(
                    onClick = onCancel,
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.outlinedButtonColors(
                        contentColor = MaterialTheme.colorScheme.error
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .minimumInteractiveComponentSize()
                        .testTag("cancel_video_generation_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = stringResource(R.string.cancel_generation),
                        style = MaterialTheme.typography.labelMedium
                    )
                }
            }
        }
    }
}

@Composable
fun GeneratedVideoPlayerCard(
    clip: GeneratedVideoClip,
    selectedExportFormat: VideoExportFormat,
    selectedSaveLocation: VideoSaveLocation,
    downloadState: DownloadUiState,
    onExportFormatSelected: (VideoExportFormat) -> Unit,
    onSaveLocationSelected: (VideoSaveLocation) -> Unit,
    onDownloadClip: () -> Unit,
    onSaveToCustomFolder: () -> Unit,
    onStatusMessage: (String) -> Unit,
    onShareClip: ((GeneratedVideoClip) -> Unit)? = null
) {
    val context = LocalContext.current
    val clipFileSizeLabel by androidx.compose.runtime.produceState<String?>(
        initialValue = null,
        key1 = clip.localFilePath
    ) {
        value = withContext(Dispatchers.IO) {
            val bytes = runCatching { File(clip.localFilePath).length() }.getOrDefault(0L)
            if (bytes > 0L) formatClipFileSize(bytes) else null
        }
    }
    var isPlaying by remember(clip.id) { mutableStateOf(true) }
    var isPrepared by remember(clip.id) { mutableStateOf(false) }
    val viewHolder = remember(clip.id) { VideoViewHolder() }
    var totalDurationMs by remember(clip.id) { mutableIntStateOf(clip.durationSeconds * 1000) }
    var playbackError by remember(clip.id) { mutableStateOf<String?>(null) }

    LaunchedEffect(clip.id, clip.localFilePath) {
        isPrepared = false
        playbackError = null
        val view = viewHolder.view
        if (view != null && view.tag != clip.localFilePath) {
            view.tag = clip.localFilePath
            runCatching { view.setVideoPath(clip.localFilePath) }
        }
    }

    DisposableEffect(clip.id) {
        onDispose {
            runCatching {
                viewHolder.view?.stopPlayback()
            }
            viewHolder.view = null
        }
    }

    Card(
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.secondary)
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
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Movie,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.secondary
                    )
                    Text(
                        text = stringResource(R.string.video_output_title),
                        style = MaterialTheme.typography.titleMedium
                    )
                }
                Surface(
                    shape = RoundedCornerShape(50),
                    color = MaterialTheme.colorScheme.secondaryContainer
                ) {
                    val sizePart = clipFileSizeLabel?.let { " • $it" }.orEmpty()
                    Text(
                        text = "${clip.modelUsed} • ${clip.aspectRatio.apiValue} • ${clip.durationSeconds}s • ${clip.resolution.apiValue}$sizePart",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
            }

            val ratioModifier = if (clip.aspectRatio == VideoAspectRatio.PORTRAIT_9_16) {
                Modifier
                    .widthIn(max = 260.dp)
                    .aspectRatio(9f / 16f)
            } else {
                Modifier
                    .fillMaxWidth()
                    .aspectRatio(16f / 9f)
            }

            Box(
                modifier = Modifier.fillMaxWidth(),
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = ratioModifier
                        .clip(MaterialTheme.shapes.medium)
                        .background(Color.Black)
                        .border(
                            1.dp,
                            MaterialTheme.colorScheme.outlineVariant,
                            MaterialTheme.shapes.medium
                        )
                ) {
                    AndroidView(
                        factory = { ctx ->
                            VideoView(ctx).apply {
                                tag = clip.localFilePath
                                setOnPreparedListener { mp ->
                                    runCatching { mp.isLooping = true }
                                    isPrepared = true
                                    playbackError = null
                                    val dur = runCatching { duration }.getOrDefault(0)
                                    if (dur > 0) {
                                        totalDurationMs = dur
                                    }
                                    if (isPlaying) {
                                        runCatching { start() }
                                    }
                                }
                                setOnCompletionListener { mp ->
                                    runCatching {
                                        mp.seekTo(0)
                                        if (isPlaying) {
                                            mp.start()
                                        }
                                    }
                                }
                                setOnErrorListener { _, what, extra ->
                                    isPrepared = false
                                    isPlaying = false
                                    playbackError = "Error al reproducir clip ($what/$extra)."
                                    true
                                }
                                viewHolder.view = this
                                runCatching { setVideoPath(clip.localFilePath) }
                            }
                        },
                        update = { view ->
                            viewHolder.view = view
                            if (view.tag != clip.localFilePath) {
                                view.tag = clip.localFilePath
                                view.post {
                                    isPrepared = false
                                    playbackError = null
                                    runCatching { view.setVideoPath(clip.localFilePath) }
                                }
                            }
                        },
                        modifier = Modifier.fillMaxSize()
                    )

                    if (playbackError != null) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(Color(0xCC060910))
                                .padding(12.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = playbackError!!,
                                style = MaterialTheme.typography.bodySmall,
                                color = Color.White
                            )
                        }
                    }

                    Row(
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .padding(10.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = Color(0xBB060910)
                        ) {
                            IconButton(
                                onClick = {
                                    val vv = viewHolder.view
                                    if (vv != null && isPrepared) {
                                        val playingNow = runCatching { vv.isPlaying }.getOrDefault(false)
                                        if (playingNow) {
                                            runCatching { vv.pause() }
                                            isPlaying = false
                                        } else {
                                            runCatching { vv.start() }
                                            isPlaying = true
                                        }
                                    }
                                },
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("play_pause_video_button")
                            ) {
                                Icon(
                                    imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                    contentDescription = if (isPlaying) {
                                        stringResource(R.string.pause_video)
                                    } else {
                                        stringResource(R.string.play_video)
                                    },
                                    tint = Color.White
                                )
                            }
                        }

                        Surface(
                            shape = CircleShape,
                            color = Color(0xBB060910)
                        ) {
                            IconButton(
                                onClick = {
                                    val vv = viewHolder.view
                                    if (vv != null && isPrepared) {
                                        runCatching {
                                            vv.seekTo(0)
                                            vv.start()
                                        }
                                        isPlaying = true
                                    }
                                },
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("replay_video_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Replay,
                                    contentDescription = stringResource(R.string.replay_video),
                                    tint = Color.White
                                )
                            }
                        }
                    }
                }
            }

            PlaybackProgressBar(
                clipId = clip.id,
                viewHolder = viewHolder,
                isPrepared = isPrepared,
                isPlaying = isPlaying,
                initialTotalMs = totalDurationMs,
                onTotalDurationKnown = { known -> totalDurationMs = known },
                onPlayingStateChanged = { active -> isPlaying = active }
            )

            if (clip.directorSummary.isNotBlank()) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.secondary.copy(alpha = 0.3f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "Dirección IA: ${clip.directorSummary}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                        modifier = Modifier
                            .padding(horizontal = 10.dp, vertical = 7.dp)
                            .testTag("director_summary_text")
                    )
                }
            }

            Text(
                text = "Prompt: ${clip.prompt}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis
            )

            val savedExport = downloadState as? DownloadUiState.Saved
            FilledTonalButton(
                onClick = {
                    if (onShareClip != null) {
                        onShareClip(clip)
                    } else {
                        ShareIntentHelper.shareGeneratedVideo(
                            context = context,
                            clip = clip,
                            savedMediaUri = savedExport?.shareUri ?: savedExport?.savedMediaUri,
                            savedFormat = savedExport?.format,
                            onError = onStatusMessage
                        )
                    }
                },
                shape = RoundedCornerShape(12.dp),
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .minimumInteractiveComponentSize()
                    .testTag("quick_share_video_intent_button")
            ) {
                Icon(
                    imageVector = Icons.Rounded.Share,
                    contentDescription = stringResource(R.string.share_video_direct_cta),
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = stringResource(R.string.share_video_direct_cta),
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            VideoExportPanel(
                clip = clip,
                selectedExportFormat = selectedExportFormat,
                selectedSaveLocation = selectedSaveLocation,
                downloadState = downloadState,
                onExportFormatSelected = onExportFormatSelected,
                onSaveLocationSelected = onSaveLocationSelected,
                onDownloadClip = onDownloadClip,
                onSaveToCustomFolder = onSaveToCustomFolder,
                onStatusMessage = onStatusMessage
            )
        }
    }
}

@Composable
private fun PlaybackProgressBar(
    clipId: String,
    viewHolder: VideoViewHolder,
    isPrepared: Boolean,
    isPlaying: Boolean,
    initialTotalMs: Int,
    onTotalDurationKnown: (Int) -> Unit,
    onPlayingStateChanged: (Boolean) -> Unit
) {
    var currentPositionMs by remember(clipId) { mutableIntStateOf(0) }
    var isScrubbing by remember(clipId) { mutableStateOf(false) }

    LaunchedEffect(clipId, isPrepared, isPlaying, isScrubbing) {
        if (!isPrepared || !isPlaying || isScrubbing) return@LaunchedEffect
        while (true) {
            val vv = viewHolder.view ?: break
            val dur = runCatching { vv.duration }.getOrDefault(0)
            if (dur > 0 && dur != initialTotalMs) {
                onTotalDurationKnown(dur)
            }
            val pos = runCatching { vv.currentPosition }.getOrDefault(currentPositionMs)
            currentPositionMs = pos.coerceAtLeast(0)
            if (!runCatching { vv.isPlaying }.getOrDefault(true)) {
                val currentlyAtEnd = dur > 0 && pos >= dur - 80
                if (currentlyAtEnd) {
                    onPlayingStateChanged(false)
                }
            }
            delay(250)
        }
    }

    val safeTotal = initialTotalMs.coerceAtLeast(1000)

    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text(
            text = formatMillis(currentPositionMs),
            style = MaterialTheme.typography.labelSmall,
            fontFamily = JetBrainsMonoFontFamily,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Slider(
            value = currentPositionMs.toFloat().coerceIn(0f, safeTotal.toFloat()),
            onValueChange = { target ->
                isScrubbing = true
                currentPositionMs = target.roundToInt()
            },
            onValueChangeFinished = {
                if (isPrepared) {
                    runCatching { viewHolder.view?.seekTo(currentPositionMs) }
                }
                isScrubbing = false
            },
            valueRange = 0f..safeTotal.toFloat(),
            enabled = isPrepared,
            colors = SliderDefaults.colors(
                thumbColor = MaterialTheme.colorScheme.secondary,
                activeTrackColor = MaterialTheme.colorScheme.secondary
            ),
            modifier = Modifier
                .weight(1f)
                .testTag("video_playback_progress_bar")
        )
        Text(
            text = formatMillis(safeTotal),
            style = MaterialTheme.typography.labelSmall,
            fontFamily = JetBrainsMonoFontFamily,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

private fun formatMillis(millis: Int): String {
    val totalSeconds = (millis / 1000).coerceAtLeast(0)
    val minutes = totalSeconds / 60
    val seconds = totalSeconds % 60
    return "%02d:%02d".format(minutes, seconds)
}
