package com.example.viewmodel

import android.app.Application
import android.net.Uri
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.DcimDataSource
import com.example.data.DcimFileItem
import com.example.data.DcimRepository
import com.example.data.DeviceDownloadDataSource
import com.example.data.DeviceFileDownloader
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
import com.example.model.CameraMotionPreset
import com.example.model.DcimFileFilter
import com.example.model.DcimUiState
import com.example.model.DeviceDownloadUiState
import com.example.model.DownloadUiState
import com.example.model.GeminiSkillInfo
import com.example.model.GeneratedVideoClip
import com.example.model.SearchUiState
import com.example.model.SkillForgeUiState
import com.example.model.StudioAtmospherePreset
import com.example.model.VideoAspectRatio
import com.example.model.VideoExportFormat
import com.example.model.VideoGenerationModel
import com.example.model.VideoResolution
import com.example.model.VideoSaveLocation
import com.example.model.VideoUiState
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val TAG = "SkillForgeViewModel"

class SkillForgeViewModel(
    application: Application,
    private val searchRepository: SkillSearchDataSource,
    private val videoRepository: VideoAnimationDataSource,
    private val exportManager: VideoExportDataSource,
    private val photoImporter: PhotoImportDataSource = PhotoImportManager(application),
    private val themeManager: ThemePreferenceManager? = runCatching { ThemePreferenceManager(application) }.getOrNull(),
    private val dcimRepository: DcimDataSource = DcimRepository(application),
    private val deviceDownloader: DeviceDownloadDataSource = DeviceFileDownloader(application)
) : AndroidViewModel(application) {

    @Suppress("unused")
    constructor(application: Application) : this(
        application = application,
        searchRepository = SearchGroundingRepository(),
        videoRepository = InteractionsVideoRepository(application.applicationContext),
        exportManager = VideoExportManager(application.applicationContext),
        photoImporter = PhotoImportManager(application.applicationContext),
        themeManager = runCatching { ThemePreferenceManager(application.applicationContext) }.getOrNull(),
        dcimRepository = DcimRepository(application.applicationContext),
        deviceDownloader = DeviceFileDownloader(application.applicationContext)
    )

    private val _uiState = MutableStateFlow(SkillForgeUiState())
    val uiState: StateFlow<SkillForgeUiState> = _uiState.asStateFlow()

    private var savedDcimTreeUri: Uri? = null
    private var dcimScanJob: Job? = null

    init {
        viewModelScope.launch {
            runCatching {
                themeManager?.darkModeFlow
                    ?.distinctUntilChanged()
                    ?.flowOn(Dispatchers.IO)
                    ?.collect { isDark ->
                        _uiState.update { state ->
                            if (state.isDarkMode == isDark) state else state.copy(isDarkMode = isDark)
                        }
                    }
            }
        }
        viewModelScope.launch {
            runCatching {
                val persisted = withContext(Dispatchers.IO) {
                    themeManager?.dcimTreeUriFlow?.firstOrNull()
                }
                if (!persisted.isNullOrBlank()) {
                    val uri = Uri.parse(persisted)
                    savedDcimTreeUri = uri
                    scanDcimTree(uri)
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
    private var promptEnhanceJob: Job? = null
    private var videoJob: Job? = null
    private var exportJob: Job? = null
    private var deviceDownloadJob: Job? = null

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

    fun onDcimFolderSelected(treeUri: Uri?) {
        if (treeUri == null) return
        savedDcimTreeUri = treeUri
        viewModelScope.launch {
            runCatching {
                themeManager?.setDcimTreeUri(treeUri.toString())
            }
        }
        scanDcimTree(treeUri)
    }

    fun refreshDcimFolder() {
        val loaded = uiState.value.dcimState as? DcimUiState.Loaded
        val activeUri = loaded?.treeUri ?: savedDcimTreeUri
        if (activeUri != null && activeUri.scheme != "picked") {
            scanDcimTree(activeUri)
        } else if (loaded != null && loaded.treeUriString == "picked://mobile-media") {
            viewModelScope.launch {
                val uris = loaded.files.map { it.uri }
                if (uris.isNotEmpty()) {
                    val result = dcimRepository.inspectPickedUris(uris)
                    _uiState.update {
                        it.copy(
                            dcimState = DcimUiState.Loaded(
                                treeUriString = "picked://mobile-media",
                                folderName = result.folderName,
                                files = result.files,
                                subfolderCount = 0
                            )
                        )
                    }
                }
            }
        }
    }

    fun onMobileMediaPicked(uris: List<Uri>) {
        if (uris.isEmpty()) return
        dcimScanJob?.cancel()
        dcimScanJob = viewModelScope.launch {
            val previousLoaded = _uiState.value.dcimState as? DcimUiState.Loaded
            _uiState.update { it.copy(dcimState = DcimUiState.Loading("Almacenamiento del móvil")) }
            try {
                val result = dcimRepository.inspectPickedUris(uris)
                val mergedFiles = if (previousLoaded != null) {
                    (result.files + previousLoaded.files).distinctBy { it.uriString }
                } else {
                    result.files
                }
                _uiState.update {
                    it.copy(
                        dcimState = DcimUiState.Loaded(
                            treeUriString = previousLoaded?.treeUriString ?: "picked://mobile-media",
                            folderName = previousLoaded?.folderName ?: result.folderName,
                            files = mergedFiles,
                            subfolderCount = previousLoaded?.subfolderCount ?: 0
                        )
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Failed to inspect picked mobile files", e)
                _uiState.update {
                    it.copy(
                        dcimState = DcimUiState.Error(
                            e.localizedMessage ?: "No se pudieron leer los archivos seleccionados."
                        )
                    )
                }
            }
        }
    }

    fun onDcimFilterSelected(filter: DcimFileFilter) {
        _uiState.update { it.copy(dcimFilter = filter) }
    }

    fun onDcimSearchQueryChanged(query: String) {
        _uiState.update { it.copy(dcimSearchQuery = query) }
    }

    fun animateDcimImage(imageUri: Uri) {
        onPhotoPicked(imageUri)
        _uiState.update { it.copy(currentDestination = AppDestination.VIDEO_STUDIO) }
    }

    private fun scanDcimTree(treeUri: Uri) {
        dcimScanJob?.cancel()
        dcimScanJob = viewModelScope.launch {
            val previousName = (_uiState.value.dcimState as? DcimUiState.Loaded)?.folderName
            _uiState.update { it.copy(dcimState = DcimUiState.Loading(previousName)) }
            try {
                val result = dcimRepository.scanFolderTree(treeUri)
                _uiState.update {
                    it.copy(
                        dcimState = DcimUiState.Loaded(
                            treeUriString = treeUri.toString(),
                            folderName = result.folderName,
                            files = result.files,
                            subfolderCount = result.subfolderCount
                        )
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: SecurityException) {
                Log.w(TAG, "DCIM folder access revoked or invalid", e)
                savedDcimTreeUri = null
                runCatching { themeManager?.setDcimTreeUri(null) }
                _uiState.update {
                    it.copy(dcimState = DcimUiState.NeedsFolderSelection)
                }
            } catch (e: Exception) {
                Log.e(TAG, "Failed to scan DCIM tree", e)
                _uiState.update {
                    it.copy(
                        dcimState = DcimUiState.Error(
                            e.localizedMessage ?: "No se pudieron listar los archivos de la carpeta seleccionada."
                        )
                    )
                }
            }
        }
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

    fun onVideoModelSelected(model: VideoGenerationModel) {
        _uiState.update { it.copy(videoModel = model) }
    }

    fun onMotionPromptChanged(prompt: String) {
        _uiState.update { it.copy(motionPrompt = prompt, promptEnhanceError = null) }
    }

    fun clearMotionPrompt() {
        promptEnhanceJob?.cancel()
        _uiState.update {
            it.copy(
                motionPrompt = "",
                isEnhancingPrompt = false,
                promptEnhanceError = null
            )
        }
    }

    fun onCameraMotionSelected(motion: CameraMotionPreset) {
        _uiState.update { it.copy(selectedCameraMotion = motion) }
    }

    fun onAtmosphereSelected(atmosphere: StudioAtmospherePreset) {
        _uiState.update { it.copy(selectedAtmosphere = atmosphere) }
    }

    fun cancelVideoGeneration() {
        videoJob?.cancel()
        _uiState.update { it.copy(videoState = VideoUiState.Idle) }
    }

    fun enhanceMotionPromptWithAi() {
        val snapshot = _uiState.value
        promptEnhanceJob?.cancel()
        promptEnhanceJob = viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isEnhancingPrompt = true,
                    promptEnhanceError = null
                )
            }
            try {
                val refined = videoRepository.enhanceMotionPrompt(
                    photoUri = snapshot.selectedPhotoUri,
                    draftPrompt = snapshot.motionPrompt,
                    aspectRatio = snapshot.aspectRatio
                )
                _uiState.update {
                    it.copy(
                        motionPrompt = refined,
                        isEnhancingPrompt = false,
                        promptEnhanceError = null
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Prompt enhancement failed", e)
                _uiState.update {
                    it.copy(
                        isEnhancingPrompt = false,
                        promptEnhanceError = e.localizedMessage
                            ?: "No se pudo optimizar el prompt con Gemini."
                    )
                }
            }
        }
    }

    fun onSelectSkillDemoPreset(preset: com.example.data.SkillDemoPreset) {
        val skill = com.example.data.SkillCatalog.skills.find { it.id == preset.skillId }
            ?: com.example.data.SkillCatalog.skills.first()
        _uiState.update { state ->
            state.copy(
                motionPrompt = preset.prompt,
                videoModel = preset.recommendedModel,
                aspectRatio = preset.recommendedAspectRatio,
                selectedSkill = skill
            )
        }
        if (_uiState.value.selectedPhotoUri == null) {
            onGenerateSkillGraphicCard(skill)
        }
    }

    fun onGenerateSkillGraphicCard(skill: GeminiSkillInfo) {
        viewModelScope.launch {
            _uiState.update { it.copy(isImportingPhoto = true, photoImportError = null) }
            runCatching {
                val (uri, dim) = com.example.data.SkillDemoGraphicGenerator.generateGraphicCard(
                    context = getApplication<Application>().applicationContext,
                    skill = skill,
                    aspectRatio = _uiState.value.aspectRatio
                )
                _uiState.update {
                    it.copy(
                        selectedPhotoUri = uri,
                        selectedPhotoDimensions = dim,
                        isImportingPhoto = false,
                        photoImportError = null
                    )
                }
            }.onFailure { e ->
                Log.e(TAG, "Error generating skill graphic card", e)
                _uiState.update {
                    it.copy(
                        isImportingPhoto = false,
                        photoImportError = "No se pudo generar la tarjeta gráfica del skill."
                    )
                }
            }
        }
    }

    fun onAnimateSkillDemo(skill: GeminiSkillInfo) {
        val preset = com.example.data.SkillCatalog.skillDemoPresets.find { it.skillId == skill.id }
        _uiState.update {
            it.copy(
                selectedSkill = skill,
                currentDestination = AppDestination.VIDEO_STUDIO,
                motionPrompt = preset?.prompt ?: "Demostración de ${skill.title} ejecutando ${skill.sampleCliCommand} con animación cinematográfica.",
                videoModel = preset?.recommendedModel ?: VideoGenerationModel.FIREBASE_AI_MOTION,
                aspectRatio = preset?.recommendedAspectRatio ?: VideoAspectRatio.LANDSCAPE_16_9
            )
        }
        onGenerateSkillGraphicCard(skill)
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

    fun onSaveLocationSelected(location: VideoSaveLocation) {
        _uiState.update {
            it.copy(
                selectedSaveLocation = location,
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
        val chosenModel = snapshot.videoModel

        videoJob?.cancel()
        videoJob = viewModelScope.launch {
            _uiState.update {
                it.copy(
                    videoState = VideoUiState.Generating(
                        progress = 0.08f,
                        statusMessage = "Iniciando animación con ${chosenModel.label}…"
                    ),
                    downloadState = DownloadUiState.Idle
                )
            }
            try {
                var lastProgressEmitMs = 0L
                var lastStatusText = ""
                val clip = videoRepository.generateVideoWithDirector(
                    photoUri = photoUri,
                    prompt = prompt,
                    aspectRatio = chosenRatio,
                    durationSeconds = chosenDuration,
                    resolution = chosenResolution,
                    videoModel = chosenModel,
                    cameraMotion = snapshot.selectedCameraMotion,
                    atmosphere = snapshot.selectedAtmosphere,
                    onProgressUpdate = { progress, status ->
                        val now = System.currentTimeMillis()
                        if (now - lastProgressEmitMs >= 80L || status != lastStatusText || progress >= 0.99f) {
                            lastProgressEmitMs = now
                            lastStatusText = status
                            _uiState.update {
                                it.copy(
                                    videoState = VideoUiState.Generating(
                                        progress = progress,
                                        statusMessage = status
                                    )
                                )
                            }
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
                            e.localizedMessage ?: "No se pudo generar el video con ${chosenModel.label}."
                        )
                    )
                }
            }
        }
    }

    fun downloadActiveClip() {
        val activeClip = (_uiState.value.videoState as? VideoUiState.Success)?.clip ?: return
        val format = _uiState.value.selectedExportFormat
        val saveLocation = _uiState.value.selectedSaveLocation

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
                    saveLocation = saveLocation,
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
                            shareUri = result.shareUri,
                            savedLocationLabel = result.savedLocationLabel,
                            fileSizeBytes = result.fileSizeBytes,
                            savedMediaUri = result.savedMediaUri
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
                            e.localizedMessage ?: "No se pudo guardar el video en formato ${format.label}."
                        )
                    )
                }
            }
        }
    }

    fun exportActiveClipToUri(destinationUri: Uri?) {
        if (destinationUri == null) return
        val activeClip = (_uiState.value.videoState as? VideoUiState.Success)?.clip ?: return
        val format = _uiState.value.selectedExportFormat

        exportJob?.cancel()
        exportJob = viewModelScope.launch {
            _uiState.update {
                it.copy(
                    downloadState = DownloadUiState.Exporting(
                        progress = 0.05f,
                        message = "Preparando archivo ${format.label} para guardar…"
                    )
                )
            }
            try {
                val result = exportManager.exportClipToUri(
                    clip = activeClip,
                    format = format,
                    destinationUri = destinationUri,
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
                            shareUri = result.shareUri,
                            savedLocationLabel = result.savedLocationLabel,
                            fileSizeBytes = result.fileSizeBytes,
                            savedMediaUri = result.savedMediaUri
                        )
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Video SAF export failed", e)
                _uiState.update {
                    it.copy(
                        downloadState = DownloadUiState.Error(
                            e.localizedMessage ?: "No se pudo guardar el archivo en la carpeta seleccionada."
                        )
                    )
                }
            }
        }
    }

    fun onDownloadUrlChanged(url: String) {
        _uiState.update {
            it.copy(
                downloadUrlDraft = url,
                deviceDownloadState = if (it.deviceDownloadState is DeviceDownloadUiState.Error) {
                    DeviceDownloadUiState.Idle
                } else {
                    it.deviceDownloadState
                }
            )
        }
    }

    fun clearDeviceDownloadStatus() {
        _uiState.update { it.copy(deviceDownloadState = DeviceDownloadUiState.Idle) }
    }

    fun downloadFileFromUrlToDevice(customFileName: String? = null) {
        val url = _uiState.value.downloadUrlDraft.trim()
        if (url.isBlank()) {
            _uiState.update {
                it.copy(
                    deviceDownloadState = DeviceDownloadUiState.Error(
                        "Ingresa un enlace https:// para descargarlo en el móvil."
                    )
                )
            }
            return
        }

        deviceDownloadJob?.cancel()
        deviceDownloadJob = viewModelScope.launch {
            _uiState.update {
                it.copy(
                    deviceDownloadState = DeviceDownloadUiState.Downloading(
                        progress = 0.05f,
                        message = "Iniciando descarga al móvil…"
                    )
                )
            }
            try {
                val result = deviceDownloader.downloadUrlToDevice(
                    url = url,
                    customFileName = customFileName,
                    onProgress = { progress, msg ->
                        _uiState.update {
                            it.copy(
                                deviceDownloadState = DeviceDownloadUiState.Downloading(
                                    progress = progress,
                                    message = msg
                                )
                            )
                        }
                    }
                )
                _uiState.update { state ->
                    state.copy(
                        deviceDownloadState = DeviceDownloadUiState.Saved(result),
                        downloadedFiles = listOf(result) + state.downloadedFiles.filterNot { it.id == result.id }
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: IllegalArgumentException) {
                Log.w(TAG, "Invalid device download input: ${e.message}")
                _uiState.update {
                    it.copy(
                        deviceDownloadState = DeviceDownloadUiState.Error(
                            e.localizedMessage ?: "Ingresa una URL web válida (https://...) o una ruta local existente."
                        )
                    )
                }
            } catch (e: Exception) {
                Log.w(TAG, "Device file download failed: ${e.localizedMessage}")
                _uiState.update {
                    it.copy(
                        deviceDownloadState = DeviceDownloadUiState.Error(
                            e.localizedMessage ?: "No se pudo descargar el archivo al móvil."
                        )
                    )
                }
            }
        }
    }

    fun saveVaultItemToDownloads(item: DcimFileItem) {
        deviceDownloadJob?.cancel()
        deviceDownloadJob = viewModelScope.launch {
            _uiState.update {
                it.copy(
                    deviceDownloadState = DeviceDownloadUiState.Downloading(
                        progress = 0.10f,
                        message = "Copiando ${item.name} a Descargas…"
                    )
                )
            }
            try {
                val result = deviceDownloader.saveLocalUriToDownloads(
                    sourceUri = item.uri,
                    suggestedName = item.name,
                    suggestedMimeType = item.mimeType.ifBlank { null },
                    onProgress = { progress, msg ->
                        _uiState.update {
                            it.copy(
                                deviceDownloadState = DeviceDownloadUiState.Downloading(
                                    progress = progress,
                                    message = msg
                                )
                            )
                        }
                    }
                )
                _uiState.update { state ->
                    state.copy(
                        deviceDownloadState = DeviceDownloadUiState.Saved(result),
                        downloadedFiles = listOf(result) + state.downloadedFiles.filterNot { it.id == result.id }
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Vault file copy to Downloads failed", e)
                _uiState.update {
                    it.copy(
                        deviceDownloadState = DeviceDownloadUiState.Error(
                            e.localizedMessage ?: "No se pudo guardar ${item.name} en Descargas."
                        )
                    )
                }
            }
        }
    }
}
