package com.example

import android.app.Application
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.view.ActionMode
import android.view.Menu
import android.view.MenuInflater
import android.view.View
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.platform.TextToolbarStatus
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.lifecycle.Lifecycle
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import com.example.data.ClipboardHelper
import com.example.data.DcimFileItem
import com.example.data.DeviceDownloadDataSource
import com.example.data.DeviceDownloadResult
import com.example.data.DeviceFileDownloader
import com.example.data.ExportedVideoResult
import com.example.data.OpenRouterDataSource
import com.example.data.OpenRouterTransientNetworkException
import com.example.data.PhotoImportManager
import com.example.data.RoadmapExportResult
import com.example.data.RoadmapExporter
import com.example.data.SavedApkResult
import com.example.data.ShareIntentHelper
import com.example.data.SkillSearchDataSource
import com.example.data.VideoAnimationDataSource
import com.example.data.VideoExportDataSource
import com.example.model.DeviceDownloadUiState
import com.example.model.DownloadUiState
import com.example.model.GeneratedVideoClip
import com.example.model.CameraMotionPreset
import com.example.model.GroundedResult
import com.example.model.GroundedSource
import com.example.model.SearchUiState
import com.example.model.StudioAtmospherePreset
import com.example.model.VideoAspectRatio
import com.example.model.VideoExportFormat
import com.example.model.VideoGenerationModel
import com.example.model.VideoResolution
import com.example.model.VideoSaveLocation
import com.example.model.VideoUiState
import com.example.ui.components.RoadmapSuccessCard
import com.example.ui.components.SafeTextToolbar
import com.example.ui.components.VideoShareSheetDialog
import com.example.ui.screens.SavedApkSummaryCard
import com.example.ui.theme.SkillForgeTheme
import com.example.viewmodel.RoadmapLevel
import com.example.viewmodel.SkillForgeViewModel
import com.example.viewmodel.SkillUiState
import com.example.viewmodel.SkillViewModel
import java.net.SocketException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ExampleRobolectricTest {

  @get:Rule
  val composeTestRule = createComposeRule()

  @Test
  fun `read string from context`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val appName = context.getString(R.string.app_name)
    assertEquals("SkillForge", appName)
  }

  @Test
  fun `photo and entered prompt produce clip with director summary`() = runTest {
    val dispatcher = StandardTestDispatcher(testScheduler)
    Dispatchers.setMain(dispatcher)
    try {
      val app = ApplicationProvider.getApplicationContext<Application>()
      val vm = SkillForgeViewModel(
        application = app,
        searchRepository = object : SkillSearchDataSource {
          override suspend fun searchGroundedStream(
            query: String,
            onPartialText: (String) -> Unit
          ): GroundedResult = GroundedResult("ok", emptyList(), emptyList(), "gemini-4-hydrogen")
        },
        videoRepository = object : VideoAnimationDataSource {
          override suspend fun generateVideoFromPhoto(
            photoUri: Uri,
            prompt: String,
            aspectRatio: VideoAspectRatio,
            durationSeconds: Int,
            resolution: VideoResolution,
            videoModel: VideoGenerationModel,
            onProgressUpdate: (Float, String) -> Unit
          ): GeneratedVideoClip = GeneratedVideoClip(
            id = "clip_robo_1",
            localFilePath = "/tmp/clip_robo_1.mp4",
            sourcePhotoUri = photoUri,
            prompt = prompt,
            aspectRatio = aspectRatio,
            durationSeconds = durationSeconds,
            resolution = resolution,
            interactionId = null,
            modelUsed = videoModel.id,
            directorSummary = "Movimiento dirigido: $prompt"
          )

          override suspend fun enhanceMotionPrompt(
            photoUri: Uri?,
            draftPrompt: String,
            aspectRatio: VideoAspectRatio
          ): String = "Zoom envolvente con luz neón para $draftPrompt"
        },
        exportManager = object : VideoExportDataSource {
          override suspend fun exportClip(
            clip: GeneratedVideoClip,
            format: VideoExportFormat,
            saveLocation: VideoSaveLocation,
            onProgress: (Float, String) -> Unit
          ): ExportedVideoResult = ExportedVideoResult("out.mp4", format, clip.sourcePhotoUri)

          override suspend fun exportClipToUri(
            clip: GeneratedVideoClip,
            format: VideoExportFormat,
            destinationUri: Uri,
            onProgress: (Float, String) -> Unit
          ): ExportedVideoResult = ExportedVideoResult("out.mp4", format, destinationUri)
        }
      )

      vm.onPhotoSelected(Uri.parse("file:///tmp/demo_photo.jpg"))
      vm.clearMotionPrompt()
      vm.onMotionPromptChanged("órbita en la escena")
      vm.enhanceMotionPromptWithAi()
      advanceUntilIdle()

      assertEquals("Zoom envolvente con luz neón para órbita en la escena", vm.uiState.value.motionPrompt)

      vm.generateVideo()
      advanceUntilIdle()

      val state = vm.uiState.value.videoState
      assertTrue(state is VideoUiState.Success)
      val clip = (state as VideoUiState.Success).clip
      assertEquals("Zoom envolvente con luz neón para órbita en la escena", clip.prompt)
      assertTrue(clip.directorSummary.contains("Movimiento dirigido"))
    } finally {
      Dispatchers.resetMain()
    }
  }

  @Test
  fun `device downloader resolves names mimes and writes local file`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val inferredName = DeviceFileDownloader.resolveFileName(
      customName = null,
      contentDisposition = "attachment; filename=\"clip_final.mp4\"",
      url = "https://example.com/download?id=42",
      mimeType = "video/mp4"
    )
    assertEquals("clip_final.mp4", inferredName)
    assertEquals("application/vnd.android.package-archive", DeviceFileDownloader.inferMimeTypeFromName("SkillForge.apk"))

    val cacheDir = java.io.File(context.cacheDir, "shared_test").apply { mkdirs() }
    val sample = java.io.File(cacheDir, "test_export.txt").apply {
      writeText("skillforge emulator download check")
    }
    val writeResult = DeviceFileDownloader.saveFileToPublicDownloads(
      context = context,
      sourceFile = sample,
      fileName = "test_export.txt",
      mimeType = "text/plain"
    )
    assertTrue(writeResult.locationLabel.isNotBlank())
    assertTrue(writeResult.shareUri.toString().isNotBlank())
  }

  @Test
  fun `viewmodel downloads file from url and saves vault item to downloads`() = runTest {
    val dispatcher = StandardTestDispatcher(testScheduler)
    Dispatchers.setMain(dispatcher)
    try {
      val app = ApplicationProvider.getApplicationContext<Application>()
      val fakeDownloader = object : DeviceDownloadDataSource {
        override suspend fun downloadUrlToDevice(
          url: String,
          customFileName: String?,
          onProgress: (Float, String) -> Unit
        ): DeviceDownloadResult {
          onProgress(1.0f, "Descargado")
          val uri = Uri.parse(url)
          return DeviceDownloadResult(
            id = "dl_url_1",
            fileName = "animacion_web.mp4",
            mimeType = "video/mp4",
            savedLocationLabel = "Descargas/SkillForge",
            fileSizeBytes = 2048L,
            savedMediaUri = uri,
            shareUri = uri,
            isImage = false
          )
        }

        override suspend fun saveLocalUriToDownloads(
          sourceUri: Uri,
          suggestedName: String?,
          suggestedMimeType: String?,
          onProgress: (Float, String) -> Unit
        ): DeviceDownloadResult {
          onProgress(1.0f, "Copiado")
          return DeviceDownloadResult(
            id = "dl_vault_1",
            fileName = suggestedName ?: "foto.jpg",
            mimeType = suggestedMimeType ?: "image/jpeg",
            savedLocationLabel = "Descargas/SkillForge",
            fileSizeBytes = 1024L,
            savedMediaUri = sourceUri,
            shareUri = sourceUri,
            isImage = true
          )
        }
      }

      val vm = SkillForgeViewModel(
        application = app,
        searchRepository = object : SkillSearchDataSource {
          override suspend fun searchGroundedStream(
            query: String,
            onPartialText: (String) -> Unit
          ): GroundedResult = GroundedResult("ok", emptyList(), emptyList(), "gemini-4-hydrogen")
        },
        videoRepository = object : VideoAnimationDataSource {
          override suspend fun generateVideoFromPhoto(
            photoUri: Uri,
            prompt: String,
            aspectRatio: VideoAspectRatio,
            durationSeconds: Int,
            resolution: VideoResolution,
            videoModel: VideoGenerationModel,
            onProgressUpdate: (Float, String) -> Unit
          ): GeneratedVideoClip = error("unused")
        },
        exportManager = object : VideoExportDataSource {
          override suspend fun exportClip(
            clip: GeneratedVideoClip,
            format: VideoExportFormat,
            saveLocation: VideoSaveLocation,
            onProgress: (Float, String) -> Unit
          ): ExportedVideoResult = error("unused")

          override suspend fun exportClipToUri(
            clip: GeneratedVideoClip,
            format: VideoExportFormat,
            destinationUri: Uri,
            onProgress: (Float, String) -> Unit
          ): ExportedVideoResult = error("unused")
        },
        deviceDownloader = fakeDownloader
      )

      vm.onDownloadUrlChanged("https://example.com/animacion_web.mp4")
      vm.downloadFileFromUrlToDevice()
      advanceUntilIdle()

      val dlState = vm.uiState.value.deviceDownloadState
      assertTrue(dlState is DeviceDownloadUiState.Saved)
      assertEquals(1, vm.uiState.value.downloadedFiles.size)
      assertEquals("animacion_web.mp4", vm.uiState.value.downloadedFiles.first().fileName)

      vm.saveVaultItemToDownloads(
        DcimFileItem(
          uriString = "content://media/external/images/1",
          name = "mi_foto.jpg",
          relativeFolder = "DCIM/Camera",
          mimeType = "image/jpeg",
          sizeBytes = 1024L,
          lastModifiedMs = 1000L
        )
      )
      advanceUntilIdle()

      assertEquals(2, vm.uiState.value.downloadedFiles.size)
      assertEquals("mi_foto.jpg", vm.uiState.value.downloadedFiles.first().fileName)
    } finally {
      Dispatchers.resetMain()
    }
  }

  @Test
  fun `studio director presets propagate and render cancellation resets to idle`() = runTest {
    val dispatcher = StandardTestDispatcher(testScheduler)
    Dispatchers.setMain(dispatcher)
    try {
      val app = ApplicationProvider.getApplicationContext<Application>()
      var capturedCamera: com.example.model.CameraMotionPreset? = null
      var capturedAtmosphere: com.example.model.StudioAtmospherePreset? = null
      val gate = kotlinx.coroutines.CompletableDeferred<Unit>()

      val vm = SkillForgeViewModel(
        application = app,
        searchRepository = object : SkillSearchDataSource {
          override suspend fun searchGroundedStream(
            query: String,
            onPartialText: (String) -> Unit
          ): GroundedResult = GroundedResult("ok", emptyList(), emptyList(), "gemini-4-hydrogen")
        },
        videoRepository = object : VideoAnimationDataSource {
          override suspend fun generateVideoFromPhoto(
            photoUri: Uri,
            prompt: String,
            aspectRatio: VideoAspectRatio,
            durationSeconds: Int,
            resolution: VideoResolution,
            videoModel: VideoGenerationModel,
            onProgressUpdate: (Float, String) -> Unit
          ): GeneratedVideoClip = error("should invoke generateVideoWithDirector")

          override suspend fun generateVideoWithDirector(
            photoUri: Uri,
            prompt: String,
            aspectRatio: VideoAspectRatio,
            durationSeconds: Int,
            resolution: VideoResolution,
            videoModel: VideoGenerationModel,
            cameraMotion: com.example.model.CameraMotionPreset,
            atmosphere: com.example.model.StudioAtmospherePreset,
            onProgressUpdate: (Float, String) -> Unit
          ): GeneratedVideoClip {
            capturedCamera = cameraMotion
            capturedAtmosphere = atmosphere
            onProgressUpdate(0.4f, "Analizando toma…")
            gate.await()
            return GeneratedVideoClip(
              id = "clip_dir_1",
              localFilePath = "/tmp/clip_dir_1.mp4",
              sourcePhotoUri = photoUri,
              prompt = prompt,
              aspectRatio = aspectRatio,
              durationSeconds = durationSeconds,
              resolution = resolution,
              interactionId = null,
              modelUsed = videoModel.id,
              directorSummary = "Órbita 3D • Neón"
            )
          }
        },
        exportManager = object : VideoExportDataSource {
          override suspend fun exportClip(
            clip: GeneratedVideoClip,
            format: VideoExportFormat,
            saveLocation: VideoSaveLocation,
            onProgress: (Float, String) -> Unit
          ): ExportedVideoResult = error("unused")

          override suspend fun exportClipToUri(
            clip: GeneratedVideoClip,
            format: VideoExportFormat,
            destinationUri: Uri,
            onProgress: (Float, String) -> Unit
          ): ExportedVideoResult = error("unused")
        }
      )

      vm.onPhotoSelected(Uri.parse("file:///tmp/studio_capture.jpg"))
      vm.onCameraMotionSelected(com.example.model.CameraMotionPreset.DOLLY_ZOOM)
      vm.onAtmosphereSelected(com.example.model.StudioAtmospherePreset.BOKEH_ORB)
      vm.generateVideo()
      runCurrent()

      assertTrue(vm.uiState.value.videoState is VideoUiState.Generating)
      assertEquals(com.example.model.CameraMotionPreset.DOLLY_ZOOM, capturedCamera)
      assertEquals(com.example.model.StudioAtmospherePreset.BOKEH_ORB, capturedAtmosphere)

      vm.cancelVideoGeneration()
      advanceUntilIdle()
      assertTrue(vm.uiState.value.videoState is VideoUiState.Idle)
    } finally {
      Dispatchers.resetMain()
    }
  }

  @Test
  fun `roadmap exporter generates clean filenames exports to downloads and writes uri`() = runTest {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val fileName = RoadmapExporter.buildSuggestedFileName(
      topic = "Arquitectura Clean & Kotlin!",
      level = RoadmapLevel.INTERMEDIATE
    )
    assertEquals("SkillForge_Ruta_arquitectura_clean_kotlin_intermediate.md", fileName)

    val downloadResult = RoadmapExporter.exportToDownloads(
      context = context,
      topic = "Jetpack Compose",
      level = RoadmapLevel.BEGINNER,
      markdown = "## Fase 1\n- Fundamentos",
      modelUsed = "gemini-4-hydrogen"
    )
    assertTrue(downloadResult.fileName.startsWith("SkillForge_Ruta_jetpack_compose"))
    assertTrue(downloadResult.sizeBytes > 20L)
    assertTrue(downloadResult.savedLocationLabel.isNotBlank())

    val customDest = File(context.cacheDir, "custom_roadmap_export.md")
    val safResult = RoadmapExporter.exportToUri(
      context = context,
      destinationUri = Uri.fromFile(customDest),
      topic = "Coroutines",
      level = RoadmapLevel.ADVANCED,
      markdown = "## Flow\n- StateFlow",
      modelUsed = "gemini-4-hydrogen"
    )
    assertTrue(customDest.exists())
    assertTrue(customDest.readText().contains("# Ruta Educativa: Coroutines"))
    assertTrue(safResult.sizeBytes > 20L)
  }

  @Test
  fun `photo import manager imports local jpeg and prunes stale files`() = runTest {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val refDir = File(context.filesDir, "reference_photos").apply { mkdirs() }
    repeat(6) { idx ->
      File(refDir, "ref_old_$idx.jpg").writeText("stale_$idx")
    }

    val srcFile = File(context.cacheDir, "test_photo_import.jpg")
    val bmp = Bitmap.createBitmap(64, 48, Bitmap.Config.ARGB_8888)
    try {
      srcFile.outputStream().use { out ->
        bmp.compress(Bitmap.CompressFormat.JPEG, 90, out)
      }
    } finally {
      bmp.recycle()
    }

    val importer = PhotoImportManager(context)
    val imported = importer.importPhoto(Uri.fromFile(srcFile))
    assertEquals("64×48", imported.dimensionsLabel)
    val importedFile = File(imported.uri.path!!)
    assertTrue(importedFile.exists() && importedFile.length() > 0L)
    val remainingCount = refDir.listFiles { f -> f.isFile && f.name.startsWith("ref_") }?.size ?: 0
    assertTrue("Expected pruned count <= 6, got $remainingCount", remainingCount <= 6)
  }

  @Test
  fun `roadmap success card renders export and share controls and triggers callbacks`() {
    var copiedRoadmap = 0
    var copiedExportedPath = false
    var exportedDownloads = false
    var exportedSaf = false
    var sharedRoadmap = false
    var openedFile = false
    var openedDownloads = false

    val sampleResult = RoadmapExportResult(
      fileName = "SkillForge_Ruta_compose_beginner.md",
      savedLocationLabel = "Descargas/SkillForge",
      mediaUri = Uri.parse("file:///tmp/roadmap.md"),
      shareUri = Uri.parse("file:///tmp/roadmap.md"),
      sizeBytes = 1024L
    )

    composeTestRule.setContent {
      SkillForgeTheme(darkTheme = true) {
        RoadmapSuccessCard(
          roadmapMarkdown = "## Fase 1\n- Aprende estados",
          modelUsed = "gemini-4-hydrogen",
          onCopy = { copiedRoadmap++ },
          onReset = {},
          lastExportResult = sampleResult,
          onExportToDownloads = { exportedDownloads = true },
          onExportToCustomFolder = { exportedSaf = true },
          onShareRoadmap = { sharedRoadmap = true },
          onOpenExportedFile = { openedFile = true },
          onOpenDownloadsFolder = { openedDownloads = true },
          onCopyExportedPath = { copiedExportedPath = true }
        )
      }
    }

    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("copy_roadmap_button").assertIsDisplayed().performClick()
    composeTestRule.onNodeWithTag("copy_roadmap_action_button").assertIsDisplayed().performClick()
    composeTestRule.onNodeWithTag("export_roadmap_downloads_button").assertIsDisplayed().performClick()
    composeTestRule.onNodeWithTag("export_roadmap_saf_button").assertIsDisplayed().performClick()
    composeTestRule.onNodeWithTag("share_roadmap_button").assertIsDisplayed().performClick()
    composeTestRule.onNodeWithTag("roadmap_export_saved_banner").assertIsDisplayed()
    composeTestRule.onNodeWithTag("open_exported_roadmap_button").performClick()
    composeTestRule.onNodeWithTag("open_roadmap_downloads_button").performClick()
    composeTestRule.onNodeWithTag("copy_exported_roadmap_path_button").performClick()

    assertEquals(2, copiedRoadmap)
    assertTrue(copiedExportedPath)
    assertTrue(exportedDownloads)
    assertTrue(exportedSaf)
    assertTrue(sharedRoadmap)
    assertTrue(openedFile)
    assertTrue(openedDownloads)
  }

  @Test
  fun `clipboard helper and video share sheet copy prompt and file path`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    assertFalse(ClipboardHelper.copyText(context, "Vacío", ""))
    assertTrue(ClipboardHelper.copyText(context, "Ruta", "Descargas/SkillForge/ruta.md"))
    assertEquals("Descargas/SkillForge/ruta.md", ClipboardHelper.readText(context))

    val clip = GeneratedVideoClip(
      id = "clip_clip_test",
      localFilePath = "/data/user/0/com.example/files/animacion.mp4",
      sourcePhotoUri = Uri.parse("file:///tmp/photo.jpg"),
      prompt = "Órbita cinematográfica suave",
      aspectRatio = VideoAspectRatio.LANDSCAPE_16_9,
      durationSeconds = 5,
      resolution = VideoResolution.RES_720P,
      interactionId = null,
      modelUsed = "veo-3"
    )
    var lastStatus = ""

    composeTestRule.setContent {
      SkillForgeTheme(darkTheme = false) {
        VideoShareSheetDialog(
          clip = clip,
          savedMediaUri = Uri.parse("content://media/external/video/media/42"),
          savedFormat = VideoExportFormat.MP4,
          onDismiss = {},
          onSaveClick = {},
          onStatusMessage = { lastStatus = it }
        )
      }
    }

    composeTestRule.waitForIdle()
    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager

    composeTestRule.onNodeWithTag("share_sheet_copy_prompt_button").assertIsDisplayed().performClick()
    assertEquals("Órbita cinematográfica suave", clipboard.primaryClip?.getItemAt(0)?.text?.toString())
    assertTrue(lastStatus.contains("Prompt copiado"))

    composeTestRule.onNodeWithTag("share_sheet_copy_path_button").assertIsDisplayed().performClick()
    assertEquals("content://media/external/video/media/42", clipboard.primaryClip?.getItemAt(0)?.text?.toString())
    assertTrue(lastStatus.contains("Ruta copiada"))
  }

  @Test
  fun `skill viewmodel automatically falls back to firebase ai on openrouter socket abort`() = runTest {
    val dispatcher = StandardTestDispatcher(testScheduler)
    Dispatchers.setMain(dispatcher)
    try {
      val app = ApplicationProvider.getApplicationContext<Application>()
      val failingOpenRouter = object : OpenRouterDataSource {
        override fun isConfigured(): Boolean = true
        override suspend fun generateRoadmapStream(
          prompt: String,
          onPartialText: (String) -> Unit
        ): Pair<String, String> {
          throw OpenRouterTransientNetworkException(
            "Error de red al consultar OpenRouter: Software caused connection abort",
            SocketException("Software caused connection abort")
          )
        }
      }

      val vm = SkillViewModel(
        application = app,
        openRouterRepository = failingOpenRouter,
        firebaseFallbackOverride = { _, onPartial ->
          onPartial("## 1. Fundamentos")
          "## 1. Fundamentos\n- Jetpack Compose" to "gemini-4-hydrogen"
        }
      )

      vm.generateRoadmap("Jetpack Compose")
      advanceUntilIdle()

      val uiState = vm.state.value.uiState
      assertTrue("Expected Success fallback state, got $uiState", uiState is SkillUiState.Success)
      val success = uiState as SkillUiState.Success
      assertEquals("gemini-4-hydrogen", success.modelUsed)
      assertTrue(success.responseText.contains("Jetpack Compose"))
    } finally {
      Dispatchers.resetMain()
    }
  }

  @Test
  fun `saved apk summary card displays full installer path and triggers copy`() {
    var copiedPath = false
    val saved = SavedApkResult(
      fileName = "SkillForge_v1.2.0.apk",
      locationLabel = "Descargas/SkillForge",
      shareUri = Uri.parse("content://com.example.fileprovider/cache/SkillForge_v1.2.0.apk"),
      fileSizeBytes = 12_500_000L,
      savedMediaUri = Uri.parse("content://media/external/downloads/99"),
      displayPath = "/storage/emulated/0/Download/SkillForge/SkillForge_v1.2.0.apk"
    )

    composeTestRule.setContent {
      SkillForgeTheme(darkTheme = false) {
        SavedApkSummaryCard(
          savedApk = saved,
          onOpenApk = {},
          onShareApk = {},
          onCopyPath = { copiedPath = true },
          onOpenDownloadsFolder = {}
        )
      }
    }

    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("saved_apk_summary_card").assertIsDisplayed()
    composeTestRule.onNodeWithText("Ruta: /storage/emulated/0/Download/SkillForge/SkillForge_v1.2.0.apk").assertIsDisplayed()
    composeTestRule.onNodeWithTag("copy_saved_apk_path_button").assertIsDisplayed().performClick()
    assertTrue(copiedPath)
  }

  @Test
  fun `safe text toolbar prevents stale or duplicate finish calls on floating action mode`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    var finishCount = 0
    var startedCallback: ActionMode.Callback? = null

    val fakeMode = object : ActionMode() {
      override fun setTitle(title: CharSequence?) {}
      override fun setTitle(resId: Int) {}
      override fun setSubtitle(subtitle: CharSequence?) {}
      override fun setSubtitle(resId: Int) {}
      override fun setCustomView(view: View?) {}
      override fun invalidate() {}
      override fun finish() {
        finishCount++
        startedCallback?.onDestroyActionMode(this)
      }
      override fun getMenu(): Menu? = null
      override fun getTitle(): CharSequence? = null
      override fun getSubtitle(): CharSequence? = null
      override fun getCustomView(): View? = null
      override fun getMenuInflater(): MenuInflater? = null
    }

    var attached = false
    val hostView = object : View(context) {
      override fun isAttachedToWindow(): Boolean = attached
      override fun startActionMode(callback: ActionMode.Callback?, type: Int): ActionMode? {
        startedCallback = callback
        return fakeMode
      }
    }

    val toolbar = SafeTextToolbar(hostView)

    // Detached view must not start an ActionMode
    toolbar.showMenu(Rect(0f, 0f, 100f, 40f), onCopyRequested = {})
    assertEquals(TextToolbarStatus.Hidden, toolbar.status)

    // Attached view starts Floating ActionMode and finishes cleanly once
    attached = true
    toolbar.showMenu(Rect(0f, 0f, 100f, 40f), onCopyRequested = {})
    assertEquals(TextToolbarStatus.Shown, toolbar.status)
    toolbar.hide()
    toolbar.hide()
    assertEquals(1, finishCount)
    assertEquals(TextToolbarStatus.Hidden, toolbar.status)

    // If DecorView already destroyed the ActionMode externally, hide() must NOT call finish() again
    toolbar.showMenu(Rect(0f, 0f, 100f, 40f), onCopyRequested = {})
    assertEquals(TextToolbarStatus.Shown, toolbar.status)
    startedCallback?.onDestroyActionMode(fakeMode)
    assertEquals(TextToolbarStatus.Hidden, toolbar.status)
    toolbar.hide()
    assertEquals(1, finishCount)
  }

  @Test
  fun `device file downloader normalizes bare domains and handles local file paths`() = runTest {
    val context = ApplicationProvider.getApplicationContext<Context>()
    assertEquals("https://example.com/clip.mp4", DeviceFileDownloader.normalizeWebUrl("example.com/clip.mp4"))
    assertEquals("http://example.com/a.apk", DeviceFileDownloader.normalizeWebUrl("  http://example.com/a.apk  "))
    assertNull(DeviceFileDownloader.normalizeWebUrl("not a url"))
    assertNull(DeviceFileDownloader.normalizeWebUrl("/storage/emulated/0/Download/test.apk"))

    val sampleLocal = File(context.cacheDir, "local_copy_sample.apk").apply {
      writeText("fake apk payload")
    }
    val downloader = DeviceFileDownloader(context)
    val result = downloader.downloadUrlToDevice(
      url = sampleLocal.absolutePath,
      customFileName = "SkillForge_copy.apk",
      onProgress = { _, _ -> }
    )
    assertEquals("SkillForge_copy.apk", result.fileName)
    assertTrue(result.fileSizeBytes > 0L)
  }

  @Test
  fun `video configuration card renders and selects veo 3 and nano banana pro models`() {
    var selectedModel = VideoGenerationModel.FIREBASE_AI_MOTION
    composeTestRule.setContent {
      SkillForgeTheme(darkTheme = true) {
        com.example.ui.components.VideoConfigurationCard(
          aspectRatio = VideoAspectRatio.LANDSCAPE_16_9,
          durationSeconds = 8,
          resolution = VideoResolution.RES_720P,
          selectedVideoModel = selectedModel,
          motionPrompt = "Paneo cinematográfico con luz cálida",
          isGenerating = false,
          hasPhoto = true,
          onAspectRatioSelected = {},
          onDurationSecondsChanged = {},
          onResolutionSelected = {},
          onVideoModelSelected = { selectedModel = it },
          onPromptChange = {},
          onGenerateVideo = {}
        )
      }
    }

    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("video_model_nano_banana_pro_video").assertIsDisplayed().performClick()
    assertEquals(VideoGenerationModel.NANO_BANANA_PRO_VIDEO, selectedModel)

    composeTestRule.onNodeWithTag("video_model_veo_3").assertIsDisplayed().performClick()
    assertEquals(VideoGenerationModel.VEO_3, selectedModel)

    val payload = com.example.data.InteractionsVideoRepository.buildVeoRequestPayload(
      model = VideoGenerationModel.VEO_3,
      prompt = "Órbita cinematográfica con neón",
      imageBase64 = "ZmFrZV9pbWFnZQ==",
      aspectRatio = VideoAspectRatio.PORTRAIT_9_16,
      durationSeconds = 6,
      resolution = VideoResolution.RES_720P
    )
    val instance = payload.getJSONArray("instances").getJSONObject(0)
    assertEquals("Órbita cinematográfica con neón", instance.getString("prompt"))
    assertEquals("ZmFrZV9pbWFnZQ==", instance.getJSONObject("image").getString("bytesBase64Encoded"))
    assertEquals("image/jpeg", instance.getJSONObject("image").getString("mimeType"))

    val params = payload.getJSONObject("parameters")
    assertEquals("9:16", params.getString("aspectRatio"))
    assertEquals("720p", params.getString("resolution"))
    assertEquals(6, params.getInt("durationSeconds"))
  }

  @Test
  fun `device downloader resolves real path copies via saf helper and surfaces folder button`() = runTest {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val srcFile = File(context.cacheDir, "saf_src_clip.mp4").apply {
      writeText("fake video bytes")
    }
    val destFile = File(context.cacheDir, "saf_dest_clip.mp4")

    val copiedBytes = DeviceFileDownloader.copyUriToUri(
      context = context,
      sourceUri = Uri.fromFile(srcFile),
      destinationUri = Uri.fromFile(destFile)
    )
    assertTrue(copiedBytes > 0L)
    assertEquals("fake video bytes", destFile.readText())

    val resolvedPath = DeviceFileDownloader.resolvePublicDisplayPath(
      context = context,
      mediaUri = Uri.parse("content://media/external/downloads/1"),
      locationLabel = "Descargas/SkillForge",
      fileName = "saf_clip.mp4"
    )
    assertTrue(resolvedPath.endsWith("SkillForge/saf_clip.mp4"))

    val savedResult = DeviceDownloadResult(
      id = "dl_saf_1",
      fileName = "saf_clip.mp4",
      mimeType = "video/mp4",
      savedLocationLabel = "Descargas/SkillForge",
      fileSizeBytes = copiedBytes,
      savedMediaUri = Uri.fromFile(destFile),
      shareUri = Uri.fromFile(srcFile),
      isImage = false,
      displayPath = "/storage/emulated/0/Download/SkillForge/saf_clip.mp4"
    )
    var saveToFolderTriggered = false

    composeTestRule.setContent {
      SkillForgeTheme(darkTheme = false) {
        com.example.ui.components.DeviceFileDownloaderCard(
          urlDraft = "",
          downloadState = DeviceDownloadUiState.Saved(savedResult),
          downloadedFiles = listOf(savedResult),
          onUrlChange = {},
          onDownloadClick = {},
          onOpenDownloadsFolder = {},
          onOpenFile = {},
          onShareFile = {},
          onAnimateImage = {},
          onSaveToFolder = { saveToFolderTriggered = true }
        )
      }
    }

    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithText("/storage/emulated/0/Download/SkillForge/saf_clip.mp4").assertIsDisplayed()
    composeTestRule.onNodeWithTag("save_downloaded_file_as_button").assertIsDisplayed().performClick()
    assertTrue(saveToFolderTriggered)
  }

  @Test
  fun `device downloader opens valid web url in browser and card renders active browser button`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    assertFalse(DeviceFileDownloader.openUrlInBrowser(context, ""))
    assertFalse(DeviceFileDownloader.openUrlInBrowser(context, "/storage/emulated/0/Download/test.apk"))
    assertEquals(
      "https://example.com/mi%20archivo.mp4",
      DeviceFileDownloader.normalizeWebUrl("https://example.com/mi archivo.mp4")
    )

    var browserTriggered = 0
    composeTestRule.setContent {
      SkillForgeTheme(darkTheme = true) {
        com.example.ui.components.DeviceFileDownloaderCard(
          urlDraft = "",
          downloadState = DeviceDownloadUiState.Idle,
          downloadedFiles = emptyList(),
          onUrlChange = {},
          onDownloadClick = {},
          onOpenDownloadsFolder = {},
          onOpenFile = {},
          onShareFile = {},
          onAnimateImage = {},
          onOpenUrlInBrowser = { browserTriggered++ }
        )
      }
    }

    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("open_url_in_browser_button").assertIsDisplayed().performClick()
    assertEquals(1, browserTriggered)
  }

  @Test
  @Config(sdk = [34], qualifiers = "w412dp-h915dp-xxhdpi")
  fun `main activity launches and switches across all five tabs without freezing`() {
    val scenario = ActivityScenario.launch(MainActivity::class.java)
    try {
      scenario.moveToState(Lifecycle.State.RESUMED)
      composeTestRule.waitForIdle()

      composeTestRule.onNodeWithTag("nav_skills_tab").assertIsDisplayed()
      composeTestRule.onNodeWithTag("topbar_theme_toggle").assertIsDisplayed().performClick()
      composeTestRule.waitForIdle()

      composeTestRule.onNodeWithTag("nav_roadmap_tab").performClick()
      composeTestRule.waitForIdle()
      composeTestRule.onNodeWithTag("generate_roadmap_button").assertExists()
      composeTestRule.onNodeWithTag("roadmap_empty_card").assertExists()

      composeTestRule.onNodeWithTag("nav_video_tab").performClick()
      composeTestRule.waitForIdle()
      composeTestRule.onNodeWithTag("pick_photo_button").assertIsDisplayed()

      composeTestRule.onNodeWithTag("nav_dcim_tab").performClick()
      composeTestRule.waitForIdle()
      composeTestRule.onNodeWithTag("device_download_url_input").assertIsDisplayed()
      composeTestRule.onNodeWithTag("download_url_to_device_button").assertIsDisplayed()

      composeTestRule.onNodeWithTag("nav_settings_tab").performClick()
      composeTestRule.waitForIdle()

      composeTestRule.onNodeWithTag("nav_skills_tab").performClick()
      composeTestRule.waitForIdle()
    } finally {
      scenario.close()
    }
  }

  @Test
  fun `search result share intent builds formatted text and button triggers share callback`() {
    val groundedResult = GroundedResult(
      text = "Gemini 4 Hydrogen ofrece búsqueda verificada y multimodalidad.",
      searchQueries = listOf("gemini 4 hydrogen grounding", "android compose"),
      sources = listOf(
        GroundedSource("Android Developers", "https://developer.android.com/ai"),
        GroundedSource("Firebase AI Logic", "https://firebase.google.com/docs/ai-logic")
      ),
      modelUsed = "gemini-4-hydrogen"
    )

    val shareIntent = ShareIntentHelper.createSearchResultShareIntent(
      result = groundedResult,
      query = "novedades gemini"
    )
    assertEquals(Intent.ACTION_SEND, shareIntent.action)
    assertEquals("text/plain", shareIntent.type)
    val sharedBody = shareIntent.getStringExtra(Intent.EXTRA_TEXT).orEmpty()
    assertTrue(sharedBody.contains("Consulta: novedades gemini"))
    assertTrue(sharedBody.contains("Gemini 4 Hydrogen ofrece búsqueda verificada"))
    assertTrue(sharedBody.contains("https://developer.android.com/ai"))
    assertTrue(sharedBody.contains("https://firebase.google.com/docs/ai-logic"))

    var sharedResult: GroundedResult? = null
    var sharedQuery: String? = null
    composeTestRule.setContent {
      SkillForgeTheme(darkTheme = false) {
        Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
          com.example.ui.components.SearchGroundingSection(
            queryText = "novedades gemini",
            searchState = SearchUiState.Success(groundedResult),
            onQueryChange = {},
            onRunSearch = {},
            onShareSearchResult = { res, q ->
              sharedResult = res
              sharedQuery = q
            }
          )
        }
      }
    }

    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("share_search_result_button")
      .performScrollTo()
      .assertIsDisplayed()
      .performClick()
    composeTestRule.onNodeWithTag("copy_search_result_button")
      .performScrollTo()
      .assertIsDisplayed()
    assertEquals(groundedResult, sharedResult)
    assertEquals("novedades gemini", sharedQuery)
  }

  @Test
  fun `generated video share intent builds valid fileprovider stream and player button triggers share`() {
    // Clear FileProvider static cache so Robolectric's per-test filesDir matches the authority roots
    runCatching {
      val cacheField = androidx.core.content.FileProvider::class.java.getDeclaredField("sCache")
      cacheField.isAccessible = true
      @Suppress("UNCHECKED_CAST")
      (cacheField.get(null) as? MutableMap<*, *>)?.clear()
    }

    val context = ApplicationProvider.getApplicationContext<Context>()
    val videosDir = File(context.filesDir, "generated_videos").apply { mkdirs() }
    val videoFile = File(videosDir, "share_test_clip.mp4").apply {
      writeBytes(byteArrayOf(0x00, 0x00, 0x00, 0x18, 0x66, 0x74, 0x79, 0x70))
    }

    val clip = GeneratedVideoClip(
      id = "clip_share_1",
      localFilePath = videoFile.absolutePath,
      sourcePhotoUri = Uri.parse("file:///tmp/photo.jpg"),
      prompt = "Paneo orbital luminoso",
      aspectRatio = VideoAspectRatio.LANDSCAPE_16_9,
      durationSeconds = 6,
      resolution = VideoResolution.RES_720P,
      interactionId = null,
      modelUsed = VideoGenerationModel.VEO_3.id,
      directorSummary = "Órbita fluida"
    )

    val shareIntent = ShareIntentHelper.createVideoShareIntent(
      context = context,
      clip = clip
    )
    assertEquals(Intent.ACTION_SEND, shareIntent.action)
    assertEquals("video/mp4", shareIntent.type)
    assertTrue((shareIntent.flags and Intent.FLAG_GRANT_READ_URI_PERMISSION) != 0)
    @Suppress("DEPRECATION")
    val streamUri = shareIntent.getParcelableExtra<Uri>(Intent.EXTRA_STREAM)
    assertTrue(streamUri != null && streamUri.scheme == "content")
    assertTrue(shareIntent.getStringExtra(Intent.EXTRA_TEXT).orEmpty().contains("Paneo orbital luminoso"))

    var quickSharedClip: GeneratedVideoClip? = null
    composeTestRule.setContent {
      SkillForgeTheme(darkTheme = true) {
        Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
          com.example.ui.components.GeneratedVideoPlayerCard(
            clip = clip,
            selectedExportFormat = VideoExportFormat.MP4,
            selectedSaveLocation = VideoSaveLocation.DOWNLOADS,
            downloadState = DownloadUiState.Idle,
            onExportFormatSelected = {},
            onSaveLocationSelected = {},
            onDownloadClip = {},
            onSaveToCustomFolder = {},
            onStatusMessage = {},
            onShareClip = { quickSharedClip = it }
          )
        }
      }
    }

    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("quick_share_video_intent_button")
      .performScrollTo()
      .assertIsDisplayed()
      .performClick()
    assertEquals(clip.id, quickSharedClip?.id)
  }

  @Test
  fun `interactions video repository enhances prompt with cinematic directions`() = runTest {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val repo = com.example.data.InteractionsVideoRepository(context)

    val enhanced = repo.enhanceMotionPrompt(
      photoUri = null,
      draftPrompt = "un robot en el laboratorio",
      aspectRatio = VideoAspectRatio.LANDSCAPE_16_9
    )
    assertTrue(enhanced.contains("robot en el laboratorio"))
    assertTrue(enhanced.contains("cinematográfico") || enhanced.contains("16:9"))
  }
}
