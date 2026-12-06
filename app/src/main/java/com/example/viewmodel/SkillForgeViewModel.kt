package com.example.viewmodel

import android.app.Application
import android.net.Uri
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.InteractionsVideoRepository
import com.example.data.PhotoImportDataSource
import com.example.data.PhotoImportManager
import com.example.data.SearchGroundingRepository
import com.example.data.SkillSearchDataSource
import com.example.data.ThemePreferenceManager
import com.example.data.VideoAnimationDataSource
import com.example.data.VideoExportDataSource
import com.example.data.VideoExportManager
import com.example.model.AppDestination
import com.example.model.DownloadUiState
import com.example.model.GeminiSkillInfo
import com.example.model.GeneratedVideoClip
import com.example.model.SearchUiState
import com.example.model.SkillForgeUiState
import com.example.model.VideoAspectRatio
import com.example.model.VideoExportFormat
import com.example.model.VideoResolution
import com.example.model.VideoUiState
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

private const val TAG = "SkillForgeViewModel"

class SkillForgeViewModel(
    application: Application,
    private val searchRepository: SkillSearchDataSource,
    private val videoRepository: VideoAnimationDataSource,
    private val exportManager: VideoExportDataSource,
    private val photoImporter: PhotoImportDataSource = PhotoImportManager(application),
    private val themeManager: ThemePreferenceManager? = runCatching { ThemePreferenceManager(application) }.getOrNull()
) : AndroidViewModel(application) {

    @Suppress("unused")
    constructor(application: Application) : this(
        application = application,
        searchRepository = SearchGroundingRepository(),
        videoRepository = InteractionsVideoRepository(application.applicationContext),
        exportManager = VideoExportManager(application.applicationContext),
        photoImporter = PhotoImportManager(application.applicationContext),
        themeManager = runCatching { ThemePreferenceManager(application.applicationContext) }.getOrNull()
    )

    private val _uiState = MutableStateFlow(SkillForgeUiState())
    val uiState: StateFlow<SkillForgeUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            runCatching {
                themeManager?.darkModeFlow?.collect { isDark ->
                    _uiState.update { it.copy(isDarkMode = isDark) }
                }
            }
        }
    }

    fun setDarkMode(enabled: Boolean) {
        viewModelScope.launch {
            runCatching {
                themeManager?.setDarkMode(enabled)
            }
            _uiState.update { it.copy(isDarkMode = enabled) }
        }
    }

    private var searchJob: Job? = null
    private var photoImportJob: Job? = null
    private var videoJob: Job? = null
    private var exportJob: Job? = null

    fun onDestinationSelected(destination: AppDestination) {
        _uiState.update { it.copy(currentDestination = destination) }
    }

    fun onNavigateBack() {
        _uiState.update { state ->
            if (state.currentDestination != AppDestination.SKILLS) {
                state.copy(currentDestination = AppDestination.SKILLS)
            } else {
                state
            }
        }
    }

    fun onSkillSelected(skill: GeminiSkillInfo) {
        _uiState.update { it.copy(selectedSkill = skill) }
    }

    fun onSkillFilterChanged(filter: String) {
        _uiState.update { it.copy(skillFilterQuery = filter) }
    }

    fun onSearchQueryChanged(newQuery: String) {
        _uiState.update { it.copy(searchQuery = newQuery) }
    }

    fun runSearch(overrideQuery: String? = null) {
        val activeQuery = (overrideQuery ?: _uiState.value.searchQuery).trim()
        if (activeQuery.isEmpty()) return

        _uiState.update { state ->
            state.copy(
                searchQuery = overrideQuery ?: state.searchQuery,
                searchState = SearchUiState.Loading
            )
        }

        searchJob?.cancel()
        searchJob = viewModelScope.launch {
            try {
                val result = searchRepository.searchGroundedStream(activeQuery) { partial ->
                    _uiState.update { it.copy(searchState = SearchUiState.Streaming(partial)) }
                }
                _uiState.update { it.copy(searchState = SearchUiState.Success(result)) }
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "Search-grounded query timed out", e)
                _uiState.update {
                    it.copy(
                        searchState = SearchUiState.Error(
                            "Se agotó el tiempo de espera en la búsqueda. Inténtalo de nuevo."
                        )
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Search-grounded query failed", e)
                _uiState.update {
                    it.copy(
                        searchState = SearchUiState.Error(
                            e.localizedMessage ?: "No se pudieron obtener resultados con Google Search."
                        )
                    )
                }
            }
        }
    }

    fun researchSelectedSkill() {
        val skill = _uiState.value.selectedSkill
        val prompt =
            "Explica en español las capacidades más recientes, banderas y pasos de instalación " +
                "para ${skill.id} en google-gemini/gemini-skills (${skill.installCommand})."
        runSearch(prompt)
    }

    fun onPhotoPicked(rawUri: Uri?) {
        if (rawUri == null) return

        photoImportJob?.cancel()
        photoImportJob = viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isImportingPhoto = true,
                    photoImportError = null
                )
            }
            try {
                val imported = photoImporter.importPhoto(rawUri)
                _uiState.update {
                    it.copy(
                        selectedPhotoUri = imported.uri,
                        selectedPhotoDimensions = imported.dimensionsLabel.takeIf { d -> d.isNotBlank() },
                        isImportingPhoto = false,
                        photoImportError = null
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Failed to import photo from $rawUri", e)
                _uiState.update {
                    it.copy(
                        isImportingPhoto = false,
                        photoImportError = e.localizedMessage
                            ?: "No se pudo cargar la imagen seleccionada."
                    )
                }
            }
        }
    }

    fun onPhotoSelected(uri: Uri?) {
        _uiState.update {
            it.copy(
                selectedPhotoUri = uri,
                selectedPhotoDimensions = null,
                isImportingPhoto = false,
                photoImportError = null
            )
        }
    }

    fun reportPhotoImportError(message: String) {
        _uiState.update {
            it.copy(
                isImportingPhoto = false,
                photoImportError = message
            )
        }
    }

    fun clearSelectedPhoto() {
        photoImportJob?.cancel()
        _uiState.update {
            it.copy(
                selectedPhotoUri = null,
                selectedPhotoDimensions = null,
                isImportingPhoto = false,
                photoImportError = null
            )
        }
    }

    fun onAspectRatioSelected(ratio: VideoAspectRatio) {
        _uiState.update { it.copy(aspectRatio = ratio) }
    }

    fun onDurationSecondsChanged(seconds: Int) {
        _uiState.update { it.copy(durationSeconds = seconds.coerceIn(3, 20)) }
    }

    fun onResolutionSelected(resolution: VideoResolution) {
        _uiState.update { it.copy(resolution = resolution) }
    }

    fun onMotionPromptChanged(prompt: String) {
        _uiState.update { it.copy(motionPrompt = prompt) }
    }

    fun onSelectClip(clip: GeneratedVideoClip) {
        _uiState.update {
            it.copy(
                videoState = VideoUiState.Success(clip),
                downloadState = DownloadUiState.Idle
            )
        }
    }

    fun onExportFormatSelected(format: VideoExportFormat) {
        _uiState.update {
            it.copy(
                selectedExportFormat = format,
                downloadState = DownloadUiState.Idle
            )
        }
    }

    fun generateVideo() {
        val snapshot = _uiState.value
        val photoUri = snapshot.selectedPhotoUri
        if (photoUri == null) {
            _uiState.update {
                it.copy(videoState = VideoUiState.Error("Primero selecciona una foto para animarla."))
            }
            return
        }

        val prompt = snapshot.motionPrompt.trim().ifBlank {
            "Movimiento cinematográfico suave que da vida natural a la escena."
        }
        val chosenRatio = snapshot.aspectRatio
        val chosenDuration = snapshot.durationSeconds
        val chosenResolution = snapshot.resolution

        videoJob?.cancel()
        videoJob = viewModelScope.launch {
            _uiState.update {
                it.copy(
                    videoState = VideoUiState.Generating(
                        progress = 0.08f,
                        statusMessage = "Iniciando tarea en API Interactions…"
                    ),
                    downloadState = DownloadUiState.Idle
                )
            }
            try {
                val clip = videoRepository.generateVideoFromPhoto(
                    photoUri = photoUri,
                    prompt = prompt,
                    aspectRatio = chosenRatio,
                    durationSeconds = chosenDuration,
                    resolution = chosenResolution,
                    onProgressUpdate = { progress, status ->
                        _uiState.update {
                            it.copy(
                                videoState = VideoUiState.Generating(
                                    progress = progress,
                                    statusMessage = status
                                )
                            )
                        }
                    }
                )
                _uiState.update { state ->
                    state.copy(
                        recentClips = listOf(clip) + state.recentClips,
                        videoState = VideoUiState.Success(clip)
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Video generation failed", e)
                _uiState.update {
                    it.copy(
                        videoState = VideoUiState.Error(
                            e.localizedMessage ?: "No se pudo generar el video con gemini-omni-1.2-flash."
                        )
                    )
                }
            }
        }
    }

    fun downloadActiveClip() {
        val activeClip = (_uiState.value.videoState as? VideoUiState.Success)?.clip ?: return
        val format = _uiState.value.selectedExportFormat

        exportJob?.cancel()
        exportJob = viewModelScope.launch {
            _uiState.update {
                it.copy(
                    downloadState = DownloadUiState.Exporting(
                        progress = 0.05f,
                        message = "Preparando exportación en ${format.label}…"
                    )
                )
            }
            try {
                val result = exportManager.exportClip(
                    clip = activeClip,
                    format = format,
                    onProgress = { progress, msg ->
                        _uiState.update {
                            it.copy(
                                downloadState = DownloadUiState.Exporting(
                                    progress = progress,
                                    message = msg
                                )
                            )
                        }
                    }
                )
                _uiState.update {
                    it.copy(
                        downloadState = DownloadUiState.Saved(
                            fileName = result.fileName,
                            format = result.format,
                            resolution = activeClip.resolution,
                            shareUri = result.shareUri
                        )
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Video export failed", e)
                _uiState.update {
                    it.copy(
                        downloadState = DownloadUiState.Error(
                            e.localizedMessage ?: "No se pudo descargar el video en formato ${format.label}."
                        )
                    )
                }
            }
        }
    }
}
