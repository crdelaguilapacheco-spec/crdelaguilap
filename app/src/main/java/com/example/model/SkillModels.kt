package com.example.model

import android.net.Uri
import com.example.data.SkillCatalog

enum class AppDestination {
    SKILLS,
    VIDEO_STUDIO,
    SETTINGS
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

data class GeneratedVideoClip(
    val id: String,
    val localFilePath: String,
    val sourcePhotoUri: Uri,
    val prompt: String,
    val aspectRatio: VideoAspectRatio,
    val durationSeconds: Int,
    val resolution: VideoResolution,
    val interactionId: String?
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
        val shareUri: Uri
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
    val motionPrompt: String = SkillCatalog.motionPresets.first(),
    val videoState: VideoUiState = VideoUiState.Idle,
    val selectedExportFormat: VideoExportFormat = VideoExportFormat.MP4,
    val downloadState: DownloadUiState = DownloadUiState.Idle,
    val recentClips: List<GeneratedVideoClip> = emptyList()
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
}
