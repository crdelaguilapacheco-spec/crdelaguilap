package com.example.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Clear
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.School
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.R
import com.example.data.ClipboardHelper
import com.example.data.DeviceFileDownloader
import com.example.data.RoadmapExportResult
import com.example.data.RoadmapExporter
import com.example.ui.components.ProSegmentedControl
import com.example.ui.components.RoadmapEmptyStateCard
import com.example.ui.components.RoadmapErrorCard
import com.example.ui.components.RoadmapHeroCard
import com.example.ui.components.RoadmapLoadingCard
import com.example.ui.components.RoadmapStreamingCard
import com.example.ui.components.RoadmapSuccessCard
import com.example.viewmodel.AiProvider
import com.example.viewmodel.RoadmapLevel
import com.example.viewmodel.SkillUiState
import com.example.viewmodel.SkillViewModel
import kotlinx.coroutines.launch

@Composable
fun SkillExplorerScreen(
    modifier: Modifier = Modifier,
    skillViewModel: SkillViewModel = viewModel(),
    onCopiedMessage: (String) -> Unit = {}
) {
    val state by skillViewModel.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    val clipboardManager = LocalClipboardManager.current
    val keyboardController = LocalSoftwareKeyboardController.current
    val copiedMessage = stringResource(R.string.roadmap_copied_message)
    var isExporting by remember { mutableStateOf(false) }
    var lastExportResult by remember(state.uiState) { mutableStateOf<RoadmapExportResult?>(null) }

    val saveRoadmapSafLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/markdown")
    ) { destinationUri ->
        val successState = state.uiState as? SkillUiState.Success ?: return@rememberLauncherForActivityResult
        if (destinationUri == null) return@rememberLauncherForActivityResult
        coroutineScope.launch {
            isExporting = true
            runCatching {
                RoadmapExporter.exportToUri(
                    context = context,
                    destinationUri = destinationUri,
                    topic = state.prompt,
                    level = state.level,
                    markdown = successState.responseText,
                    modelUsed = successState.modelUsed
                )
            }.onSuccess { result ->
                lastExportResult = result
                onCopiedMessage("Ruta guardada: ${result.fileName}")
            }.onFailure { err ->
                onCopiedMessage(err.localizedMessage ?: "No se pudo guardar la ruta en la carpeta elegida.")
            }
            isExporting = false
        }
    }

    val isGenerating = state.uiState is SkillUiState.Loading || state.uiState is SkillUiState.Streaming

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
                RoadmapHeroCard()
            }

            item {
                SkillTopicInputCard(
                    topic = state.prompt,
                    selectedLevel = state.level,
                    selectedProvider = state.provider,
                    isOpenRouterConfigured = state.isOpenRouterConfigured,
                    isGenerating = isGenerating,
                    onTopicChange = skillViewModel::onPromptChanged,
                    onLevelSelected = skillViewModel::onLevelSelected,
                    onProviderSelected = skillViewModel::onProviderSelected,
                    onQuickTopicSelected = { suggested ->
                        keyboardController?.hide()
                        skillViewModel.generateRoadmap(suggested)
                    },
                    onPasteTopicClick = {
                        val pasted = ClipboardHelper.readText(context)?.trim()
                        if (!pasted.isNullOrBlank()) {
                            skillViewModel.onPromptChanged(pasted)
                        } else {
                            onCopiedMessage("No hay texto disponible en el portapapeles.")
                        }
                    },
                    onGenerateClick = {
                        keyboardController?.hide()
                        skillViewModel.generateRoadmap()
                    }
                )
            }

            item {
                AnimatedContent(
                    targetState = state.uiState,
                    transitionSpec = {
                        (fadeIn() + slideInVertically { height -> height / 6 } + scaleIn(initialScale = 0.95f))
                            .togetherWith(fadeOut() + slideOutVertically { height -> -height / 6 } + scaleOut(targetScale = 0.95f))
                    },
                    label = "roadmap_ui_state"
                ) { uiState ->
                    when (uiState) {
                        is SkillUiState.Idle -> RoadmapEmptyStateCard()
                        is SkillUiState.Loading -> RoadmapLoadingCard()
                        is SkillUiState.Streaming -> RoadmapStreamingCard(partialText = uiState.partialResponse)
                        is SkillUiState.Success -> RoadmapSuccessCard(
                            roadmapMarkdown = uiState.responseText,
                            modelUsed = uiState.modelUsed,
                            onCopy = {
                                val copied = ClipboardHelper.copyText(
                                    context = context,
                                    label = "Ruta Educativa SkillForge",
                                    text = uiState.responseText
                                ) || runCatching {
                                    clipboardManager.setText(AnnotatedString(uiState.responseText))
                                    true
                                }.getOrDefault(false)
                                onCopiedMessage(
                                    if (copied) copiedMessage else "No se pudo copiar la ruta al portapapeles."
                                )
                            },
                            onReset = skillViewModel::clearRoadmap,
                            isExporting = isExporting,
                            lastExportResult = lastExportResult,
                            onExportToDownloads = {
                                coroutineScope.launch {
                                    isExporting = true
                                    runCatching {
                                        RoadmapExporter.exportToDownloads(
                                            context = context,
                                            topic = state.prompt,
                                            level = state.level,
                                            markdown = uiState.responseText,
                                            modelUsed = uiState.modelUsed
                                        )
                                    }.onSuccess { result ->
                                        lastExportResult = result
                                        onCopiedMessage("Ruta exportada a ${result.savedLocationLabel}/${result.fileName}")
                                    }.onFailure { err ->
                                        onCopiedMessage(err.localizedMessage ?: "No se pudo exportar la ruta a Descargas.")
                                    }
                                    isExporting = false
                                }
                            },
                            onExportToCustomFolder = {
                                val suggestedName = RoadmapExporter.buildSuggestedFileName(
                                    topic = state.prompt,
                                    level = state.level
                                )
                                runCatching {
                                    saveRoadmapSafLauncher.launch(suggestedName)
                                }.onFailure {
                                    onCopiedMessage("No se pudo abrir el selector de carpetas.")
                                }
                            },
                            onShareRoadmap = {
                                coroutineScope.launch {
                                    val prepared = runCatching {
                                        RoadmapExporter.prepareShareFileUri(
                                            context = context,
                                            topic = state.prompt,
                                            level = state.level,
                                            markdown = uiState.responseText,
                                            modelUsed = uiState.modelUsed
                                        )
                                    }.getOrNull()
                                    val shared = RoadmapExporter.launchShareChooser(
                                        context = context,
                                        topic = state.prompt,
                                        level = state.level,
                                        markdown = uiState.responseText,
                                        modelUsed = uiState.modelUsed,
                                        fileName = prepared?.first ?: RoadmapExporter.buildSuggestedFileName(state.prompt, state.level),
                                        shareUri = prepared?.second
                                    )
                                    if (!shared) {
                                        onCopiedMessage("No se encontró una aplicación para compartir la ruta.")
                                    }
                                }
                            },
                            onOpenExportedFile = { exported ->
                                if (!DeviceFileDownloader.openFile(context, exported.mediaUri, "text/markdown") &&
                                    !DeviceFileDownloader.openFile(context, exported.shareUri, "text/plain")
                                ) {
                                    onCopiedMessage("Archivo guardado en ${exported.savedLocationLabel}/${exported.fileName}.")
                                }
                            },
                            onOpenDownloadsFolder = {
                                if (!DeviceFileDownloader.openSystemDownloadsFolder(context)) {
                                    onCopiedMessage("Rutas exportadas en Descargas/SkillForge del dispositivo.")
                                }
                            },
                            onCopyExportedPath = { exported ->
                                val pathSummary = "${exported.savedLocationLabel}/${exported.fileName} (${exported.mediaUri})"
                                val copied = ClipboardHelper.copyText(
                                    context = context,
                                    label = "Ruta de archivo SkillForge",
                                    text = pathSummary
                                ) || runCatching {
                                    clipboardManager.setText(AnnotatedString(pathSummary))
                                    true
                                }.getOrDefault(false)
                                onCopiedMessage(
                                    if (copied) {
                                        "Ruta copiada al portapapeles: ${exported.savedLocationLabel}/${exported.fileName}"
                                    } else {
                                        "No se pudo copiar la ruta del archivo al portapapeles."
                                    }
                                )
                            }
                        )
                        is SkillUiState.Error -> RoadmapErrorCard(
                            message = uiState.message,
                            onRetry = { skillViewModel.generateRoadmap() }
                        )
                    }
                }
            }

            item {
                Spacer(modifier = Modifier.height(16.dp))
            }
        }
    }
}

@Composable
private fun SkillTopicInputCard(
    topic: String,
    selectedLevel: RoadmapLevel,
    selectedProvider: AiProvider,
    isOpenRouterConfigured: Boolean,
    isGenerating: Boolean,
    onTopicChange: (String) -> Unit,
    onLevelSelected: (RoadmapLevel) -> Unit,
    onProviderSelected: (AiProvider) -> Unit,
    onQuickTopicSelected: (String) -> Unit,
    onPasteTopicClick: () -> Unit,
    onGenerateClick: () -> Unit
) {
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
            Text(
                text = stringResource(R.string.roadmap_topic_label),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface
            )

            OutlinedTextField(
                value = topic,
                onValueChange = onTopicChange,
                placeholder = { Text(stringResource(R.string.roadmap_topic_hint)) },
                shape = RoundedCornerShape(14.dp),
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Rounded.School,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary
                    )
                },
                trailingIcon = {
                    if (topic.isNotEmpty() && !isGenerating) {
                        IconButton(
                            onClick = { onTopicChange("") },
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("clear_topic_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Clear,
                                contentDescription = stringResource(R.string.roadmap_clear_topic)
                            )
                        }
                    } else if (!isGenerating) {
                        IconButton(
                            onClick = onPasteTopicClick,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("paste_topic_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.ContentPaste,
                                contentDescription = "Pegar tema desde portapapeles"
                            )
                        }
                    }
                },
                singleLine = false,
                maxLines = 3,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(
                    onDone = { if (topic.isNotBlank() && !isGenerating) onGenerateClick() }
                ),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = MaterialTheme.colorScheme.primary,
                    unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("skill_topic_input")
            )

            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = stringResource(R.string.roadmap_level_label),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                ProSegmentedControl(
                    items = RoadmapLevel.entries,
                    selectedItem = selectedLevel,
                    labelProvider = { it.label },
                    onItemSelected = onLevelSelected,
                    enabled = !isGenerating,
                    tagProvider = { "roadmap_level_${it.name.lowercase()}" }
                )
            }

            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = "Motor de IA",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                ProSegmentedControl(
                    items = AiProvider.entries,
                    selectedItem = selectedProvider,
                    labelProvider = { it.label },
                    onItemSelected = onProviderSelected,
                    enabled = !isGenerating,
                    useSecondaryAccent = true,
                    tagProvider = { "roadmap_provider_${it.name.lowercase()}" }
                )
                if (selectedProvider == AiProvider.OPENROUTER && !isOpenRouterConfigured) {
                    Text(
                        text = "Configura OPENROUTER_API_KEY en el panel Secrets de AI Studio para activar OpenRouter.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = stringResource(R.string.roadmap_quick_topics_label),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    SkillViewModel.suggestedTopics.forEachIndexed { index, suggestion ->
                        Surface(
                            shape = RoundedCornerShape(50),
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .clip(RoundedCornerShape(50))
                                .clickable(enabled = !isGenerating) {
                                    onQuickTopicSelected(suggestion)
                                }
                                .testTag("quick_topic_chip_$index")
                        ) {
                            Text(
                                text = suggestion,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                            )
                        }
                    }
                }
            }

            Button(
                onClick = onGenerateClick,
                enabled = topic.isNotBlank() && !isGenerating,
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .minimumInteractiveComponentSize()
                    .testTag("generate_roadmap_button")
            ) {
                if (isGenerating) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        strokeWidth = 2.dp,
                        color = MaterialTheme.colorScheme.onPrimary
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(stringResource(R.string.roadmap_generating_cta))
                } else {
                    Icon(
                        imageVector = Icons.Rounded.AutoAwesome,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(stringResource(R.string.roadmap_generate_cta), fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}
