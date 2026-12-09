package com.example.model

import android.net.Uri
import com.example.data.DcimFileItem
import com.example.data.SkillCatalog

enum class AppDestination {
    SKILLS,
    ROADMAP,
    VIDEO_STUDIO,
    DCIM,
    SETTINGS
}

enum class DcimFileFilter(val label: String) {
    ALL("Todos"),
    IMAGES("Imágenes"),
    VIDEOS("Videos"),
    OTHER("Otros")
}

sealed interface DcimUiState {
    data object NeedsFolderSelection : DcimUiState
    data class Loading(val folderName: String? = null) : DcimUiState
    data class Loaded(
        val treeUriString: String,
        val folderName: String,
        val files: List<DcimFileItem>,
        val subfolderCount: Int
    ) : DcimUiState {
        val treeUri: Uri
            get() = Uri.parse(treeUriString)
    }
    data class Error(val message: String) : DcimUiState
}

data class GeminiSkillInfo(
    val id: String,
    val title: String,
    val badge: String,
    val summary: String,
    val installCommand: String,
    val sampleCliCommand: String,
    val highlights: List<String>
)

data class GroundedSource(
    val title: String,
    val uri: String
)

data class GroundedResult(
    val text: String,
    val searchQueries: List<String>,
    val sources: List<GroundedSource>,
    val modelUsed: String
)

sealed interface SearchUiState {
    data object Idle : SearchUiState
    data object Loading : SearchUiState
    data class Streaming(val partialText: String) : SearchUiState
    data class Success(val result: GroundedResult) : SearchUiState
    data class Error(val message: String) : SearchUiState
}

enum class VideoAspectRatio(
    val apiValue: String,
    val label: String,
    val widthRatio: Float,
    val heightRatio: Float
) {
    LANDSCAPE_16_9("16:9", "16:9 Horizontal", 16f, 9f),
    PORTRAIT_9_16("9:16", "9:16 Vertical", 9f, 16f)
}

enum class VideoResolution(val apiValue: String, val label: String) {
    RES_360P("360p", "360p"),
    RES_720P("720p", "720p HD"),
    RES_1080P("1080p", "1080p FHD"),
    RES_4K("4k", "4K UHD")
}

enum class VideoModelAuthType {
    FIREBASE_AI,
    FIREBASE_AI_IMAGE,
    OPENROUTER_API,
    GEMINI_API
}

enum class VideoGenerationModel(
    val id: String,
    val label: String,
    val requiresApiKey: Boolean,
    val authType: VideoModelAuthType,
    val badgeText: String,
    val description: String
) {
    FIREBASE_AI_MOTION(
        id = "gemini-4-hydrogen",
        label = "Gemini 4 Motion",
        requiresApiKey = false,
        authType = VideoModelAuthType.FIREBASE_AI,
        badgeText = "Sin API Key",
        description = "Director cinematográfico equilibrado con análisis multimodal y failover automático."
    ),
    GEMINI_38_FLASH_DIRECTOR(
        id = "gemini-3.8-flash",
        label = "Gemini 3.8 Flash FX",
        requiresApiKey = false,
        authType = VideoModelAuthType.FIREBASE_AI,
        badgeText = "Sin API Key",
        description = "Coreografía dinámica con partículas, destellos neón, lluvia y curvas de velocidad."
    ),
    GEMINI_FLASH_LITE_TURBO(
        id = "gemini-3.5-flash-lite",
        label = "Gemini 3.5 Turbo",
        requiresApiKey = false,
        authType = VideoModelAuthType.FIREBASE_AI,
        badgeText = "Ultra rápido",
        description = "Planificación instantánea de baja latencia ideal para reels y clips ágiles."
    ),
    NANO_BANANA_MORPH(
        id = "gemini-nano-banana-2.1",
        label = "Nano Banana Morph",
        requiresApiKey = false,
        authType = VideoModelAuthType.FIREBASE_AI_IMAGE,
        badgeText = "Morph IA",
        description = "Genera un fotograma final transformado según tu prompt y lo anima en MP4 fluido."
    ),
    OPENROUTER_VISION(
        id = "openrouter/auto",
        label = "OpenRouter Vision",
        requiresApiKey = true,
        authType = VideoModelAuthType.OPENROUTER_API,
        badgeText = "OpenRouter",
        description = "Usa tu clave de OpenRouter para dirigir movimiento y colorimetría desde el prompt."
    ),
    VEO_2(
        id = "veo-2.0-generate-001",
        label = "Google Veo 2.0",
        requiresApiKey = true,
        authType = VideoModelAuthType.GEMINI_API,
        badgeText = "API Cloud",
        description = "Generación neural de video en la nube mediante GEMINI_API_KEY."
    ),
    GEMINI_OMNI_FLASH(
        id = "gemini-omni-1.2-flash",
        label = "Gemini Omni 1.2",
        requiresApiKey = true,
        authType = VideoModelAuthType.GEMINI_API,
        badgeText = "API Cloud",
        description = "Video multimodal mediante Gemini Interactions API con GEMINI_API_KEY."
    )
}

enum class VideoExportFormat(
    val extension: String,
    val mimeType: String,
    val label: String,
    val description: String
) {
    MP4("mp4", "video/mp4", "MP4", "Video universal H.264/AAC"),
    MOV("mov", "video/quicktime", "MOV", "Contenedor QuickTime edición"),
    THREE_GP("3gp", "video/3gpp", "3GP", "Formato móvil compacto"),
    M4A("m4a", "audio/mp4", "M4A", "Solo pista de audio AAC")
}

enum class VideoSaveLocation(
    val label: String,
    val description: String
) {
    GALLERY("Galería (Movies)", "Movies/SkillForge • visible en Fotos"),
    DOWNLOADS("Descargas", "Descargas/SkillForge • archivo local")
}

data class GeneratedVideoClip(
    val id: String,
    val localFilePath: String,
    val sourcePhotoUri: Uri,
    val prompt: String,
    val aspectRatio: VideoAspectRatio,
    val durationSeconds: Int,
    val resolution: VideoResolution,
    val interactionId: String?,
    val modelUsed: String = "gemini-4-hydrogen"
)

sealed interface VideoUiState {
    data object Idle : VideoUiState
    data class Generating(val progress: Float, val statusMessage: String) : VideoUiState
    data class Success(val clip: GeneratedVideoClip) : VideoUiState
    data class Error(val message: String) : VideoUiState
}

sealed interface DownloadUiState {
    data object Idle : DownloadUiState
    data class Exporting(val progress: Float, val message: String) : DownloadUiState
    data class Saved(
        val fileName: String,
        val format: VideoExportFormat,
        val resolution: VideoResolution,
        val shareUri: Uri,
        val savedLocationLabel: String = "Descargas/SkillForge",
        val fileSizeBytes: Long = 0L,
        val savedMediaUri: Uri? = null
    ) : DownloadUiState
    data class Error(val message: String) : DownloadUiState
}

data class SkillForgeUiState(
    val currentDestination: AppDestination = AppDestination.SKILLS,
    val isDarkMode: Boolean = true,
    val skills: List<GeminiSkillInfo> = SkillCatalog.skills,
    val skillFilterQuery: String = "",
    val selectedSkill: GeminiSkillInfo = SkillCatalog.skills.first(),
    val searchQuery: String = SkillCatalog.quickSearchQueries.first(),
    val searchState: SearchUiState = SearchUiState.Idle,
    val selectedPhotoUri: Uri? = null,
    val selectedPhotoDimensions: String? = null,
    val isImportingPhoto: Boolean = false,
    val photoImportError: String? = null,
    val aspectRatio: VideoAspectRatio = VideoAspectRatio.LANDSCAPE_16_9,
    val durationSeconds: Int = 10,
    val resolution: VideoResolution = VideoResolution.RES_720P,
    val videoModel: VideoGenerationModel = VideoGenerationModel.FIREBASE_AI_MOTION,
    val motionPrompt: String = SkillCatalog.motionPresets.first(),
    val videoState: VideoUiState = VideoUiState.Idle,
    val selectedExportFormat: VideoExportFormat = VideoExportFormat.MP4,
    val selectedSaveLocation: VideoSaveLocation = VideoSaveLocation.GALLERY,
    val downloadState: DownloadUiState = DownloadUiState.Idle,
    val recentClips: List<GeneratedVideoClip> = emptyList(),
    val dcimState: DcimUiState = DcimUiState.NeedsFolderSelection,
    val dcimFilter: DcimFileFilter = DcimFileFilter.ALL,
    val dcimSearchQuery: String = ""
) {
    val filteredSkills: List<GeminiSkillInfo>
        get() {
            val q = skillFilterQuery.trim().lowercase()
            if (q.isEmpty()) return skills
            return skills.filter { skill ->
                skill.title.lowercase().contains(q) ||
                    skill.badge.lowercase().contains(q) ||
                    skill.summary.lowercase().contains(q)
            }
        }

    val filteredDcimFiles: List<DcimFileItem>
        get() {
            val loaded = dcimState as? DcimUiState.Loaded ?: return emptyList()
            val q = dcimSearchQuery.trim().lowercase()
            return loaded.files.filter { item ->
                val matchesType = when (dcimFilter) {
                    DcimFileFilter.ALL -> true
                    DcimFileFilter.IMAGES -> item.isImage
                    DcimFileFilter.VIDEOS -> item.isVideo
                    DcimFileFilter.OTHER -> !item.isImage && !item.isVideo
                }
                val matchesQuery = q.isEmpty() ||
                    item.name.lowercase().contains(q) ||
                    item.relativeFolder.lowercase().contains(q)
                matchesType && matchesQuery
            }
        }
}
