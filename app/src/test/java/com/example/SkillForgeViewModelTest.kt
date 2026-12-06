package com.example

import android.app.Application
import android.net.Uri
import com.example.data.ExportedVideoResult
import com.example.data.SkillCatalog
import com.example.data.SkillSearchDataSource
import com.example.data.VideoAnimationDataSource
import com.example.data.VideoExportDataSource
import com.example.model.AppDestination
import com.example.model.GeneratedVideoClip
import com.example.model.GroundedResult
import com.example.model.GroundedSource
import com.example.model.SearchUiState
import com.example.model.SkillForgeUiState
import com.example.model.VideoAspectRatio
import com.example.model.VideoExportFormat
import com.example.model.VideoResolution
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
                interactionId = "int_123"
            )
        }
    }

    private class FakeExportDataSource : VideoExportDataSource {
        override suspend fun exportClip(
            clip: GeneratedVideoClip,
            format: VideoExportFormat,
            onProgress: (Float, String) -> Unit
        ): ExportedVideoResult {
            onProgress(1.0f, "Guardado")
            return ExportedVideoResult(
                fileName = "SkillForge_test.${format.extension}",
                format = format,
                shareUri = clip.sourcePhotoUri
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
        vm.onDestinationSelected(AppDestination.VIDEO_STUDIO)
        vm.onAspectRatioSelected(VideoAspectRatio.PORTRAIT_9_16)
        vm.onDurationSecondsChanged(20)
        vm.onResolutionSelected(VideoResolution.RES_1080P)
        vm.onExportFormatSelected(VideoExportFormat.MOV)
        vm.onMotionPromptChanged("Órbita suave en cámara lenta")

        assertEquals(AppDestination.VIDEO_STUDIO, vm.uiState.value.currentDestination)
        assertEquals(VideoAspectRatio.PORTRAIT_9_16, vm.uiState.value.aspectRatio)
        assertEquals(20, vm.uiState.value.durationSeconds)
        assertEquals(VideoResolution.RES_1080P, vm.uiState.value.resolution)
        assertEquals(VideoExportFormat.MOV, vm.uiState.value.selectedExportFormat)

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
    fun uiStateFilteredSkillsMatchesCaseInsensitively() {
        val state = SkillForgeUiState(skillFilterQuery = "CLI")
        assertTrue(state.filteredSkills.any { it.id == "gemini-api-cli" })
    }
}
