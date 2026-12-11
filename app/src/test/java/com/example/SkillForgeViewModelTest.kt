package com.example

import android.app.Application
import android.net.Uri
import com.example.data.ExportedVideoResult
import com.example.data.SkillCatalog
import com.example.data.SkillSearchDataSource
import com.example.data.VideoAnimationDataSource
import com.example.data.VideoExportDataSource
import com.example.model.AppDestination
import com.example.model.CameraMotionPreset
import com.example.model.GeneratedVideoClip
import com.example.model.GroundedResult
import com.example.model.GroundedSource
import com.example.model.SearchUiState
import com.example.model.SkillForgeUiState
import com.example.model.StudioAtmospherePreset
import com.example.model.VideoAspectRatio
import com.example.model.VideoExportFormat
import com.example.model.VideoGenerationModel
import com.example.model.VideoResolution
import com.example.model.VideoSaveLocation
import com.example.model.VideoUiState
import com.example.viewmodel.SkillForgeViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class SkillForgeViewModelTest {

    private val testDispatcher = StandardTestDispatcher()

    private class FakeSearchDataSource : SkillSearchDataSource {
        override suspend fun searchGroundedStream(
            query: String,
            onPartialText: (String) -> Unit
        ): GroundedResult {
            onPartialText("Parcial...")
            return GroundedResult(
                text = "Respuesta fundamentada para: $query",
                searchQueries = listOf("gemini-api-cli"),
                sources = listOf(
                    GroundedSource(
                        "Gemini Skills",
                        "https://github.com/google-gemini/gemini-skills"
                    )
                ),
                modelUsed = "gemini-4-hydrogen"
            )
        }
    }

    private class FakeVideoDataSource : VideoAnimationDataSource {
        override suspend fun generateVideoFromPhoto(
            photoUri: Uri,
            prompt: String,
            aspectRatio: VideoAspectRatio,
            durationSeconds: Int,
            resolution: VideoResolution,
            videoModel: VideoGenerationModel,
            onProgressUpdate: (Float, String) -> Unit
        ): GeneratedVideoClip {
            onProgressUpdate(0.5f, "Renderizando...")
            return GeneratedVideoClip(
                id = "clip_test_1",
                localFilePath = "/tmp/clip_test_1.mp4",
                sourcePhotoUri = photoUri,
                prompt = prompt,
                aspectRatio = aspectRatio,
                durationSeconds = durationSeconds,
                resolution = resolution,
                interactionId = "int_123",
                modelUsed = videoModel.id,
                directorSummary = "Coreografía generada para: $prompt"
            )
        }

        override suspend fun enhanceMotionPrompt(
            photoUri: Uri?,
            draftPrompt: String,
            aspectRatio: VideoAspectRatio
        ): String = "Zoom lento cinematográfico con luces neón para: ${draftPrompt.ifBlank { "escena" }}"
    }

    private class FakeExportDataSource : VideoExportDataSource {
        override suspend fun exportClip(
            clip: GeneratedVideoClip,
            format: VideoExportFormat,
            saveLocation: VideoSaveLocation,
            onProgress: (Float, String) -> Unit
        ): ExportedVideoResult {
            onProgress(1.0f, "Guardado")
            return ExportedVideoResult(
                fileName = "SkillForge_test.${format.extension}",
                format = format,
                shareUri = clip.sourcePhotoUri,
                savedLocationLabel = saveLocation.label,
                fileSizeBytes = 1024L,
                savedMediaUri = clip.sourcePhotoUri
            )
        }

        override suspend fun exportClipToUri(
            clip: GeneratedVideoClip,
            format: VideoExportFormat,
            destinationUri: Uri,
            onProgress: (Float, String) -> Unit
        ): ExportedVideoResult {
            onProgress(1.0f, "Guardado")
            return ExportedVideoResult(
                fileName = "SkillForge_custom.${format.extension}",
                format = format,
                shareUri = clip.sourcePhotoUri,
                savedLocationLabel = "Carpeta seleccionada",
                fileSizeBytes = 1024L,
                savedMediaUri = destinationUri
            )
        }
    }

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun createViewModel(): SkillForgeViewModel {
        return SkillForgeViewModel(
            application = Application(),
            searchRepository = FakeSearchDataSource(),
            videoRepository = FakeVideoDataSource(),
            exportManager = FakeExportDataSource()
        )
    }

    @Test
    fun filteringSkillsNarrowsListAndSelectionUpdatesState() {
        val vm = createViewModel()
        assertEquals(SkillCatalog.skills.size, vm.uiState.value.filteredSkills.size)

        vm.onSkillFilterChanged("omni")
        assertEquals(1, vm.uiState.value.filteredSkills.size)
        assertEquals("gemini-interactions-api", vm.uiState.value.filteredSkills.first().id)

        vm.onSkillSelected(vm.uiState.value.filteredSkills.first())
        assertEquals("gemini-interactions-api", vm.uiState.value.selectedSkill.id)
    }

    @Test
    fun searchGroundingStreamsAndCompletesWithGroundedResult() = runTest {
        val vm = createViewModel()
        vm.runSearch("¿Qué es gemini-api-cli?")
        advanceUntilIdle()

        val searchState = vm.uiState.value.searchState
        assertTrue(searchState is SearchUiState.Success)
        val success = searchState as SearchUiState.Success
        assertEquals("gemini-4-hydrogen", success.result.modelUsed)
        assertEquals(1, success.result.sources.size)
    }

    @Test
    fun videoDurationClampsUpTo20SecondsAndResolutionFormatUpdateCleanly() {
        val vm = createViewModel()
        assertEquals(VideoGenerationModel.FIREBASE_AI_MOTION, vm.uiState.value.videoModel)
        assertEquals(VideoSaveLocation.GALLERY, vm.uiState.value.selectedSaveLocation)

        vm.onDestinationSelected(AppDestination.VIDEO_STUDIO)
        vm.onAspectRatioSelected(VideoAspectRatio.PORTRAIT_9_16)
        vm.onDurationSecondsChanged(20)
        vm.onResolutionSelected(VideoResolution.RES_1080P)
        vm.onVideoModelSelected(VideoGenerationModel.VEO_2)
        vm.onExportFormatSelected(VideoExportFormat.MOV)
        vm.onSaveLocationSelected(VideoSaveLocation.DOWNLOADS)
        vm.onMotionPromptChanged("Órbita suave en cámara lenta")

        assertEquals(AppDestination.VIDEO_STUDIO, vm.uiState.value.currentDestination)
        assertEquals(VideoAspectRatio.PORTRAIT_9_16, vm.uiState.value.aspectRatio)
        assertEquals(20, vm.uiState.value.durationSeconds)
        assertEquals(VideoResolution.RES_1080P, vm.uiState.value.resolution)
        assertEquals(VideoGenerationModel.VEO_2, vm.uiState.value.videoModel)
        assertEquals(VideoExportFormat.MOV, vm.uiState.value.selectedExportFormat)
        assertEquals(VideoSaveLocation.DOWNLOADS, vm.uiState.value.selectedSaveLocation)

        vm.onDurationSecondsChanged(30)
        assertEquals(20, vm.uiState.value.durationSeconds)

        vm.onDurationSecondsChanged(1)
        assertEquals(3, vm.uiState.value.durationSeconds)

        vm.generateVideo()
        assertTrue(vm.uiState.value.videoState is VideoUiState.Error)

        vm.onNavigateBack()
        assertEquals(AppDestination.SKILLS, vm.uiState.value.currentDestination)
    }

    @Test
    fun allVideoModelsCanBeSelectedAndPresetsUpdatePrompt() {
        val vm = createViewModel()
        assertEquals(11, VideoGenerationModel.entries.size)
        assertTrue(VideoGenerationModel.entries.contains(VideoGenerationModel.NANO_BANANA_PRO_VIDEO))
        assertTrue(VideoGenerationModel.entries.contains(VideoGenerationModel.VEO_3))
        VideoGenerationModel.entries.forEach { model ->
            vm.onVideoModelSelected(model)
            assertEquals(model, vm.uiState.value.videoModel)
            assertTrue(model.id.isNotBlank())
            assertTrue(model.label.isNotBlank())
            assertTrue(model.description.isNotBlank())
        }
        SkillCatalog.motionPresets.forEach { preset ->
            vm.onMotionPromptChanged(preset)
            assertEquals(preset, vm.uiState.value.motionPrompt)
        }
    }

    @Test
    fun veo3AndNanoBananaProModelsHaveValidDefaultsAndParameters() {
        assertEquals("gemini-3-pro-image", VideoGenerationModel.NANO_BANANA_PRO_VIDEO.id)
        assertEquals("veo-3.0-generate-001", VideoGenerationModel.VEO_3.id)

        val (dur720, res720) = com.example.data.InteractionsVideoRepository.resolveVeoParameters(
            model = VideoGenerationModel.VEO_3,
            durationSeconds = 5,
            resolution = VideoResolution.RES_720P
        )
        assertEquals(4, dur720)
        assertEquals("720p", res720)

        val (dur1080, res1080) = com.example.data.InteractionsVideoRepository.resolveVeoParameters(
            model = VideoGenerationModel.VEO_3,
            durationSeconds = 5,
            resolution = VideoResolution.RES_1080P
        )
        assertEquals(8, dur1080)
        assertEquals("1080p", res1080)
    }

    @Test
    fun uiStateFilteredSkillsMatchesCaseInsensitively() {
        val state = SkillForgeUiState(skillFilterQuery = "CLI")
        assertTrue(state.filteredSkills.any { it.id == "gemini-api-cli" })
    }

    @Test
    fun uiStateFilteredDcimFilesFiltersByTypeAndQuery() {
        val img = com.example.data.DcimFileItem(
            uriString = "content://dcim/IMG_20260101.jpg",
            name = "IMG_20260101.jpg",
            relativeFolder = "Camera",
            mimeType = "image/jpeg",
            sizeBytes = 2048L,
            lastModifiedMs = 200L
        )
        val vid = com.example.data.DcimFileItem(
            uriString = "content://dcim/VID_20260101.mp4",
            name = "VID_20260101.mp4",
            relativeFolder = "Camera",
            mimeType = "video/mp4",
            sizeBytes = 8192L,
            lastModifiedMs = 100L
        )
        val doc = com.example.data.DcimFileItem(
            uriString = "content://dcim/notes.txt",
            name = "notes.txt",
            relativeFolder = "Screenshots",
            mimeType = "text/plain",
            sizeBytes = 128L,
            lastModifiedMs = 50L
        )

        val baseState = SkillForgeUiState(
            dcimState = com.example.model.DcimUiState.Loaded(
                treeUriString = "content://dcim",
                folderName = "DCIM",
                files = listOf(img, vid, doc),
                subfolderCount = 2
            )
        )

        assertEquals(3, baseState.filteredDcimFiles.size)
        assertEquals(listOf(img), baseState.copy(dcimFilter = com.example.model.DcimFileFilter.IMAGES).filteredDcimFiles)
        assertEquals(listOf(vid), baseState.copy(dcimFilter = com.example.model.DcimFileFilter.VIDEOS).filteredDcimFiles)
        assertEquals(listOf(doc), baseState.copy(dcimFilter = com.example.model.DcimFileFilter.OTHER).filteredDcimFiles)
        assertEquals(listOf(doc), baseState.copy(dcimSearchQuery = "screenshots").filteredDcimFiles)
    }

    @Test
    fun skillDemoPresetsUpdateMotionPromptModelAndAspect() {
        val vm = createViewModel()
        assertEquals(4, SkillCatalog.skillDemoPresets.size)

        SkillCatalog.skillDemoPresets.forEach { preset ->
            vm.onSelectSkillDemoPreset(preset)
            assertEquals(preset.prompt, vm.uiState.value.motionPrompt)
            assertEquals(preset.recommendedModel, vm.uiState.value.videoModel)
            assertEquals(preset.recommendedAspectRatio, vm.uiState.value.aspectRatio)
            assertEquals(preset.skillId, vm.uiState.value.selectedSkill.id)
        }
    }

    @Test
    fun onAnimateSkillDemoSwitchesDestinationToVideoStudioAndPreConfigures() {
        val vm = createViewModel()
        val skill = SkillCatalog.skills.first { it.id == "gemini-interactions-api" }
        vm.onAnimateSkillDemo(skill)

        assertEquals(AppDestination.VIDEO_STUDIO, vm.uiState.value.currentDestination)
        assertEquals("gemini-interactions-api", vm.uiState.value.selectedSkill.id)
        val expectedPreset = SkillCatalog.skillDemoPresets.first { it.skillId == "gemini-interactions-api" }
        assertEquals(expectedPreset.prompt, vm.uiState.value.motionPrompt)
        assertEquals(expectedPreset.recommendedModel, vm.uiState.value.videoModel)
    }

    @Test
    fun studioSampleGalleryContainsFourDistinctEmulatorReadyPhotos() {
        val samples = com.example.data.StudioSampleGallery.samples
        assertEquals(4, samples.size)
        assertEquals(4, samples.map { it.id }.distinct().size)
        samples.forEach { sample ->
            assertTrue(sample.title.isNotBlank())
            assertTrue(sample.subtitle.isNotBlank())
            assertTrue(sample.suggestedPrompt.isNotBlank())
            assertTrue(sample.drawableResId != 0)
        }
    }

    @Test
    fun clearAndEnhanceMotionPromptUpdatesStateCleanly() = runTest {
        val vm = createViewModel()
        vm.clearMotionPrompt()
        assertEquals("", vm.uiState.value.motionPrompt)

        vm.onMotionPromptChanged("lluvia neón sobre retrato")
        vm.enhanceMotionPromptWithAi()
        advanceUntilIdle()

        assertEquals(
            "Zoom lento cinematográfico con luces neón para: lluvia neón sobre retrato",
            vm.uiState.value.motionPrompt
        )
    }

    @Test
    fun studioDirectorCameraMotionAndAtmosphereSelectionUpdatesState() {
        val vm = createViewModel()
        assertEquals(com.example.model.CameraMotionPreset.AUTO, vm.uiState.value.selectedCameraMotion)
        assertEquals(com.example.model.StudioAtmospherePreset.AUTO, vm.uiState.value.selectedAtmosphere)

        vm.onCameraMotionSelected(com.example.model.CameraMotionPreset.ORBIT)
        vm.onAtmosphereSelected(com.example.model.StudioAtmospherePreset.NEON_SWEEP)

        assertEquals(com.example.model.CameraMotionPreset.ORBIT, vm.uiState.value.selectedCameraMotion)
        assertEquals(com.example.model.StudioAtmospherePreset.NEON_SWEEP, vm.uiState.value.selectedAtmosphere)
    }
}
