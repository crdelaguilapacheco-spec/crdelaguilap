package com.example

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Movie
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material.icons.outlined.Route
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Terminal
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.Route
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalTextToolbar
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.ai.configureAppCheck
import com.example.model.AppDestination
import com.example.model.SkillForgeUiState
import com.example.ui.components.rememberSafeTextToolbar
import com.example.ui.screens.DcimBrowserScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.SkillExplorerScreen
import com.example.ui.screens.SkillsExplorerScreen
import com.example.ui.screens.VideoAnimatorScreen
import com.example.ui.theme.SkillForgeTheme
import com.example.viewmodel.SkillForgeViewModel
import com.example.viewmodel.SkillViewModel
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // STEP 1: Configure App Check with launch intent before any UI or Firebase operations
        configureAppCheck(this, intent)

        enableEdgeToEdge()
        setContent {
            val viewModel: SkillForgeViewModel = viewModel()
            val uiState by viewModel.uiState.collectAsStateWithLifecycle()

            SkillForgeTheme(darkTheme = uiState.isDarkMode) {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background
                ) {
                    SkillForgeApp(viewModel = viewModel, uiState = uiState)
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        configureAppCheck(this, intent)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SkillForgeApp(
    viewModel: SkillForgeViewModel,
    uiState: SkillForgeUiState,
    skillViewModel: SkillViewModel = viewModel()
) {
    val snackbarHostState = remember { SnackbarHostState() }
    val coroutineScope = rememberCoroutineScope()
    val safeTextToolbar = rememberSafeTextToolbar()

    CompositionLocalProvider(LocalTextToolbar provides safeTextToolbar) {
    if (uiState.currentDestination != AppDestination.SKILLS) {
        BackHandler {
            viewModel.onNavigateBack()
        }
    }

    val subtitleRes = when (uiState.currentDestination) {
        AppDestination.SKILLS -> R.string.topbar_subtitle_skills
        AppDestination.ROADMAP -> R.string.topbar_subtitle_roadmap
        AppDestination.VIDEO_STUDIO -> R.string.topbar_subtitle_video
        AppDestination.DCIM -> R.string.topbar_subtitle_dcim
        AppDestination.SETTINGS -> R.string.topbar_subtitle_settings
    }

    val primaryAura = MaterialTheme.colorScheme.primary
    val secondaryAura = MaterialTheme.colorScheme.secondary
    val isDark = uiState.isDarkMode

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .drawWithCache {
                val topBrush = Brush.radialGradient(
                    colors = listOf(
                        primaryAura.copy(alpha = if (isDark) 0.11f else 0.06f),
                        Color.Transparent
                    ),
                    center = Offset(size.width * 0.85f, size.height * 0.06f),
                    radius = (size.width * 0.78f).coerceAtLeast(1f)
                )
                val sideBrush = Brush.radialGradient(
                    colors = listOf(
                        secondaryAura.copy(alpha = if (isDark) 0.07f else 0.04f),
                        Color.Transparent
                    ),
                    center = Offset(size.width * 0.12f, size.height * 0.22f),
                    radius = (size.width * 0.65f).coerceAtLeast(1f)
                )
                onDrawBehind {
                    drawCircle(
                        brush = topBrush,
                        radius = size.width * 0.78f,
                        center = Offset(size.width * 0.85f, size.height * 0.06f)
                    )
                    drawCircle(
                        brush = sideBrush,
                        radius = size.width * 0.65f,
                        center = Offset(size.width * 0.12f, size.height * 0.22f)
                    )
                }
            }
    ) {
        val useRail = maxWidth >= 600.dp

        Scaffold(
            contentWindowInsets = WindowInsets.safeDrawing,
            containerColor = Color.Transparent,
            snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
            topBar = {
                Column {
                    TopAppBar(
                        colors = TopAppBarDefaults.topAppBarColors(
                            containerColor = MaterialTheme.colorScheme.background.copy(alpha = 0.88f),
                            titleContentColor = MaterialTheme.colorScheme.onSurface
                        ),
                        title = {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(38.dp)
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(
                                            Brush.linearGradient(
                                                colors = listOf(
                                                    MaterialTheme.colorScheme.primaryContainer,
                                                    MaterialTheme.colorScheme.tertiaryContainer
                                                )
                                            )
                                        ),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.AutoAwesome,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                                Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Text(
                                            text = stringResource(R.string.app_name),
                                            style = MaterialTheme.typography.titleMedium,
                                            fontWeight = FontWeight.Bold,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                        Surface(
                                            shape = RoundedCornerShape(6.dp),
                                            color = MaterialTheme.colorScheme.primaryContainer,
                                            border = BorderStroke(
                                                1.dp,
                                                MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)
                                            )
                                        ) {
                                            Text(
                                                text = "PRO",
                                                style = MaterialTheme.typography.labelSmall,
                                                fontWeight = FontWeight.Bold,
                                                color = MaterialTheme.colorScheme.primary,
                                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp)
                                            )
                                        }
                                    }
                                    Text(
                                        text = stringResource(subtitleRes),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        },
                        actions = {
                            Surface(
                                shape = CircleShape,
                                color = MaterialTheme.colorScheme.surfaceContainer,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                modifier = Modifier.padding(end = 8.dp)
                            ) {
                                IconButton(
                                    onClick = { viewModel.setDarkMode(!uiState.isDarkMode) },
                                    modifier = Modifier
                                        .size(48.dp)
                                        .minimumInteractiveComponentSize()
                                        .testTag("topbar_theme_toggle")
                                ) {
                                    Icon(
                                        imageVector = if (uiState.isDarkMode) {
                                            Icons.Rounded.LightMode
                                        } else {
                                            Icons.Rounded.DarkMode
                                        },
                                        contentDescription = stringResource(R.string.toggle_theme_cd),
                                        tint = if (uiState.isDarkMode) {
                                            MaterialTheme.colorScheme.secondary
                                        } else {
                                            MaterialTheme.colorScheme.primary
                                        },
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }
                        }
                    )
                    HorizontalDivider(
                        thickness = 1.dp,
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f)
                    )
                }
            },
            bottomBar = {
                if (!useRail) {
                    Column {
                        HorizontalDivider(
                            thickness = 0.5.dp,
                            color = MaterialTheme.colorScheme.outlineVariant
                        )
                        NavigationBar(
                            windowInsets = WindowInsets.navigationBars,
                            containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.96f),
                            tonalElevation = 0.dp
                        ) {
                            val navColors = NavigationBarItemDefaults.colors(
                                selectedIconColor = MaterialTheme.colorScheme.primary,
                                selectedTextColor = MaterialTheme.colorScheme.primary,
                                indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                                unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            NavigationBarItem(
                                selected = uiState.currentDestination == AppDestination.SKILLS,
                                onClick = { viewModel.onDestinationSelected(AppDestination.SKILLS) },
                                colors = navColors,
                                icon = {
                                    Icon(
                                        imageVector = if (uiState.currentDestination == AppDestination.SKILLS) {
                                            Icons.Rounded.Terminal
                                        } else {
                                            Icons.Outlined.Terminal
                                        },
                                        contentDescription = stringResource(R.string.nav_skills)
                                    )
                                },
                                label = {
                                    Text(
                                        text = stringResource(R.string.nav_skills),
                                        maxLines = 1,
                                        softWrap = false,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                },
                                modifier = Modifier.testTag("nav_skills_tab")
                            )
                            NavigationBarItem(
                                selected = uiState.currentDestination == AppDestination.ROADMAP,
                                onClick = { viewModel.onDestinationSelected(AppDestination.ROADMAP) },
                                colors = navColors,
                                icon = {
                                    Icon(
                                        imageVector = if (uiState.currentDestination == AppDestination.ROADMAP) {
                                            Icons.Rounded.Route
                                        } else {
                                            Icons.Outlined.Route
                                        },
                                        contentDescription = stringResource(R.string.nav_roadmap)
                                    )
                                },
                                label = {
                                    Text(
                                        text = stringResource(R.string.nav_roadmap),
                                        maxLines = 1,
                                        softWrap = false,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                },
                                modifier = Modifier.testTag("nav_roadmap_tab")
                            )
                            NavigationBarItem(
                                selected = uiState.currentDestination == AppDestination.VIDEO_STUDIO,
                                onClick = { viewModel.onDestinationSelected(AppDestination.VIDEO_STUDIO) },
                                colors = navColors,
                                icon = {
                                    Icon(
                                        imageVector = if (uiState.currentDestination == AppDestination.VIDEO_STUDIO) {
                                            Icons.Rounded.Movie
                                        } else {
                                            Icons.Outlined.Movie
                                        },
                                        contentDescription = stringResource(R.string.nav_animate)
                                    )
                                },
                                label = {
                                    Text(
                                        text = stringResource(R.string.nav_animate),
                                        maxLines = 1,
                                        softWrap = false,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                },
                                modifier = Modifier.testTag("nav_video_tab")
                            )
                            NavigationBarItem(
                                selected = uiState.currentDestination == AppDestination.DCIM,
                                onClick = { viewModel.onDestinationSelected(AppDestination.DCIM) },
                                colors = navColors,
                                icon = {
                                    Icon(
                                        imageVector = if (uiState.currentDestination == AppDestination.DCIM) {
                                            Icons.Rounded.PhotoLibrary
                                        } else {
                                            Icons.Outlined.PhotoLibrary
                                        },
                                        contentDescription = stringResource(R.string.nav_dcim)
                                    )
                                },
                                label = {
                                    Text(
                                        text = stringResource(R.string.nav_dcim),
                                        maxLines = 1,
                                        softWrap = false,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                },
                                modifier = Modifier.testTag("nav_dcim_tab")
                            )
                            NavigationBarItem(
                                selected = uiState.currentDestination == AppDestination.SETTINGS,
                                onClick = { viewModel.onDestinationSelected(AppDestination.SETTINGS) },
                                colors = navColors,
                                icon = {
                                    Icon(
                                        imageVector = if (uiState.currentDestination == AppDestination.SETTINGS) {
                                            Icons.Rounded.Settings
                                        } else {
                                            Icons.Outlined.Settings
                                        },
                                        contentDescription = stringResource(R.string.nav_settings)
                                    )
                                },
                                label = {
                                    Text(
                                        text = stringResource(R.string.nav_settings),
                                        maxLines = 1,
                                        softWrap = false,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                },
                                modifier = Modifier.testTag("nav_settings_tab")
                            )
                        }
                    }
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (useRail) {
                    val railColors = NavigationRailItemDefaults.colors(
                        selectedIconColor = MaterialTheme.colorScheme.primary,
                        selectedTextColor = MaterialTheme.colorScheme.primary,
                        indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                        unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                        unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    NavigationRail(
                        containerColor = MaterialTheme.colorScheme.surface
                    ) {
                        NavigationRailItem(
                            selected = uiState.currentDestination == AppDestination.SKILLS,
                            onClick = { viewModel.onDestinationSelected(AppDestination.SKILLS) },
                            colors = railColors,
                            icon = {
                                Icon(
                                    imageVector = if (uiState.currentDestination == AppDestination.SKILLS) {
                                        Icons.Rounded.Terminal
                                    } else {
                                        Icons.Outlined.Terminal
                                    },
                                    contentDescription = stringResource(R.string.nav_skills)
                                )
                            },
                            label = { Text(stringResource(R.string.nav_skills)) },
                            modifier = Modifier.testTag("nav_skills_rail")
                        )
                        NavigationRailItem(
                            selected = uiState.currentDestination == AppDestination.ROADMAP,
                            onClick = { viewModel.onDestinationSelected(AppDestination.ROADMAP) },
                            colors = railColors,
                            icon = {
                                Icon(
                                    imageVector = if (uiState.currentDestination == AppDestination.ROADMAP) {
                                        Icons.Rounded.Route
                                    } else {
                                        Icons.Outlined.Route
                                    },
                                    contentDescription = stringResource(R.string.nav_roadmap)
                                )
                            },
                            label = { Text(stringResource(R.string.nav_roadmap)) },
                            modifier = Modifier.testTag("nav_roadmap_rail")
                        )
                        NavigationRailItem(
                            selected = uiState.currentDestination == AppDestination.VIDEO_STUDIO,
                            onClick = { viewModel.onDestinationSelected(AppDestination.VIDEO_STUDIO) },
                            colors = railColors,
                            icon = {
                                Icon(
                                    imageVector = if (uiState.currentDestination == AppDestination.VIDEO_STUDIO) {
                                        Icons.Rounded.Movie
                                    } else {
                                        Icons.Outlined.Movie
                                    },
                                    contentDescription = stringResource(R.string.nav_animate)
                                )
                            },
                            label = { Text(stringResource(R.string.nav_animate)) },
                            modifier = Modifier.testTag("nav_video_rail")
                        )
                        NavigationRailItem(
                            selected = uiState.currentDestination == AppDestination.DCIM,
                            onClick = { viewModel.onDestinationSelected(AppDestination.DCIM) },
                            colors = railColors,
                            icon = {
                                Icon(
                                    imageVector = if (uiState.currentDestination == AppDestination.DCIM) {
                                        Icons.Rounded.PhotoLibrary
                                    } else {
                                        Icons.Outlined.PhotoLibrary
                                    },
                                    contentDescription = stringResource(R.string.nav_dcim)
                                )
                            },
                            label = { Text(stringResource(R.string.nav_dcim)) },
                            modifier = Modifier.testTag("nav_dcim_rail")
                        )
                        NavigationRailItem(
                            selected = uiState.currentDestination == AppDestination.SETTINGS,
                            onClick = { viewModel.onDestinationSelected(AppDestination.SETTINGS) },
                            colors = railColors,
                            icon = {
                                Icon(
                                    imageVector = if (uiState.currentDestination == AppDestination.SETTINGS) {
                                        Icons.Rounded.Settings
                                    } else {
                                        Icons.Outlined.Settings
                                    },
                                    contentDescription = stringResource(R.string.nav_settings)
                                )
                            },
                            label = { Text(stringResource(R.string.nav_settings)) },
                            modifier = Modifier.testTag("nav_settings_rail")
                        )
                    }
                }

                Crossfade(
                    targetState = uiState.currentDestination,
                    animationSpec = tween(140),
                    label = "destination_transition",
                    modifier = Modifier.weight(1f)
                ) { destination ->
                    when (destination) {
                        AppDestination.SKILLS -> {
                            SkillsExplorerScreen(
                                skills = uiState.filteredSkills,
                                skillFilterQuery = uiState.skillFilterQuery,
                                selectedSkill = uiState.selectedSkill,
                                queryText = uiState.searchQuery,
                                searchState = uiState.searchState,
                                onSkillFilterChange = viewModel::onSkillFilterChanged,
                                onSelectSkill = viewModel::onSkillSelected,
                                onQueryChange = viewModel::onSearchQueryChanged,
                                onRunSearch = viewModel::runSearch,
                                onResearchSkill = viewModel::researchSelectedSkill,
                                onAnimateDemo = { skill ->
                                    viewModel.onAnimateSkillDemo(skill)
                                    coroutineScope.launch {
                                        snackbarHostState.showSnackbar("Modo demostración de ${skill.id} activado en Studio")
                                    }
                                },
                                onCopiedMessage = { message ->
                                    coroutineScope.launch {
                                        snackbarHostState.showSnackbar(message)
                                    }
                                }
                            )
                        }
                        AppDestination.ROADMAP -> {
                            SkillExplorerScreen(
                                skillViewModel = skillViewModel,
                                onCopiedMessage = { message ->
                                    coroutineScope.launch {
                                        snackbarHostState.showSnackbar(message)
                                    }
                                }
                            )
                        }
                        AppDestination.VIDEO_STUDIO -> {
                            VideoAnimatorScreen(
                                selectedPhotoUri = uiState.selectedPhotoUri,
                                selectedPhotoDimensions = uiState.selectedPhotoDimensions,
                                isImportingPhoto = uiState.isImportingPhoto,
                                photoImportError = uiState.photoImportError,
                                aspectRatio = uiState.aspectRatio,
                                durationSeconds = uiState.durationSeconds,
                                resolution = uiState.resolution,
                                selectedVideoModel = uiState.videoModel,
                                motionPrompt = uiState.motionPrompt,
                                selectedCameraMotion = uiState.selectedCameraMotion,
                                selectedAtmosphere = uiState.selectedAtmosphere,
                                isEnhancingPrompt = uiState.isEnhancingPrompt,
                                promptEnhanceError = uiState.promptEnhanceError,
                                videoState = uiState.videoState,
                                selectedExportFormat = uiState.selectedExportFormat,
                                selectedSaveLocation = uiState.selectedSaveLocation,
                                downloadState = uiState.downloadState,
                                recentClips = uiState.recentClips,
                                onPhotoPicked = viewModel::onPhotoPicked,
                                onClearPhoto = viewModel::clearSelectedPhoto,
                                onOpenDcimBrowser = {
                                    viewModel.onDestinationSelected(AppDestination.DCIM)
                                },
                                onPhotoImportError = viewModel::reportPhotoImportError,
                                onAspectRatioSelected = viewModel::onAspectRatioSelected,
                                onDurationSecondsChanged = viewModel::onDurationSecondsChanged,
                                onResolutionSelected = viewModel::onResolutionSelected,
                                onVideoModelSelected = viewModel::onVideoModelSelected,
                                onCameraMotionSelected = viewModel::onCameraMotionSelected,
                                onAtmosphereSelected = viewModel::onAtmosphereSelected,
                                onPromptChange = viewModel::onMotionPromptChanged,
                                onClearPrompt = viewModel::clearMotionPrompt,
                                onEnhancePromptWithAi = viewModel::enhanceMotionPromptWithAi,
                                onSelectSkillDemoPreset = viewModel::onSelectSkillDemoPreset,
                                onUseSkillDemoCard = {
                                    viewModel.onGenerateSkillGraphicCard(uiState.selectedSkill)
                                },
                                onGenerateVideo = viewModel::generateVideo,
                                onCancelVideoGeneration = viewModel::cancelVideoGeneration,
                                onSelectClip = viewModel::onSelectClip,
                                onExportFormatSelected = viewModel::onExportFormatSelected,
                                onSaveLocationSelected = viewModel::onSaveLocationSelected,
                                onDownloadClip = viewModel::downloadActiveClip,
                                onExportClipToUri = viewModel::exportActiveClipToUri,
                                onStatusMessage = { message ->
                                    coroutineScope.launch {
                                        snackbarHostState.showSnackbar(message)
                                    }
                                }
                            )
                        }
                        AppDestination.DCIM -> {
                            DcimBrowserScreen(
                                dcimState = uiState.dcimState,
                                filteredFiles = uiState.filteredDcimFiles,
                                activeFilter = uiState.dcimFilter,
                                searchQuery = uiState.dcimSearchQuery,
                                downloadUrlDraft = uiState.downloadUrlDraft,
                                deviceDownloadState = uiState.deviceDownloadState,
                                downloadedFiles = uiState.downloadedFiles,
                                onDownloadUrlChange = viewModel::onDownloadUrlChanged,
                                onDownloadFromUrl = viewModel::downloadFileFromUrlToDevice,
                                onSaveItemToDownloads = viewModel::saveVaultItemToDownloads,
                                onFolderSelected = viewModel::onDcimFolderSelected,
                                onMediaPicked = viewModel::onMobileMediaPicked,
                                onRefresh = viewModel::refreshDcimFolder,
                                onFilterSelected = viewModel::onDcimFilterSelected,
                                onSearchQueryChange = viewModel::onDcimSearchQueryChanged,
                                onAnimateImage = viewModel::animateDcimImage,
                                onShowMessage = { message ->
                                    coroutineScope.launch {
                                        snackbarHostState.showSnackbar(message)
                                    }
                                }
                            )
                        }
                        AppDestination.SETTINGS -> {
                            SettingsScreen(
                                isDarkMode = uiState.isDarkMode,
                                onDarkModeChanged = viewModel::setDarkMode,
                                onStatusMessage = { message ->
                                    coroutineScope.launch {
                                        snackbarHostState.showSnackbar(message)
                                    }
                                }
                            )
                        }
                    }
                }
            }
        }
    }
    }
}
