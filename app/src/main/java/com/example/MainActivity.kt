package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Movie
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Terminal
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.Movie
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.ai.configureAppCheck
import com.example.model.AppDestination
import com.example.model.SkillForgeUiState
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.SkillsExplorerScreen
import com.example.ui.screens.VideoAnimatorScreen
import com.example.ui.theme.SkillForgeTheme
import com.example.viewmodel.SkillForgeViewModel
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
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SkillForgeApp(
    viewModel: SkillForgeViewModel,
    uiState: SkillForgeUiState
) {
    val snackbarHostState = remember { SnackbarHostState() }
    val coroutineScope = rememberCoroutineScope()

    if (uiState.currentDestination != AppDestination.SKILLS) {
        BackHandler {
            viewModel.onNavigateBack()
        }
    }

    val subtitleRes = when (uiState.currentDestination) {
        AppDestination.SKILLS -> R.string.topbar_subtitle_skills
        AppDestination.VIDEO_STUDIO -> R.string.topbar_subtitle_video
        AppDestination.SETTINGS -> R.string.topbar_subtitle_settings
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useRail = maxWidth >= 600.dp

        Scaffold(
            contentWindowInsets = WindowInsets.safeDrawing,
            containerColor = MaterialTheme.colorScheme.background,
            snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
            topBar = {
                Column {
                    TopAppBar(
                        colors = TopAppBarDefaults.topAppBarColors(
                            containerColor = MaterialTheme.colorScheme.surface,
                            titleContentColor = MaterialTheme.colorScheme.onSurface
                        ),
                        title = {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(36.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(MaterialTheme.colorScheme.primaryContainer),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.AutoAwesome,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                                Column {
                                    Text(
                                        text = stringResource(R.string.app_name),
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = stringResource(subtitleRes),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        },
                        actions = {
                            IconButton(
                                onClick = { viewModel.setDarkMode(!uiState.isDarkMode) },
                                modifier = Modifier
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
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    )
                    HorizontalDivider(
                        thickness = 1.dp,
                        color = MaterialTheme.colorScheme.outlineVariant
                    )
                }
            },
            bottomBar = {
                if (!useRail) {
                    Column {
                        HorizontalDivider(
                            thickness = 1.dp,
                            color = MaterialTheme.colorScheme.outlineVariant
                        )
                        NavigationBar(
                            windowInsets = WindowInsets.navigationBars,
                            containerColor = MaterialTheme.colorScheme.surface,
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
                                label = { Text(stringResource(R.string.nav_skills)) },
                                modifier = Modifier.testTag("nav_skills_tab")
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
                                label = { Text(stringResource(R.string.nav_animate)) },
                                modifier = Modifier.testTag("nav_video_tab")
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
                                label = { Text(stringResource(R.string.nav_settings)) },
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

                Box(modifier = Modifier.weight(1f)) {
                    when (uiState.currentDestination) {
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
                                motionPrompt = uiState.motionPrompt,
                                videoState = uiState.videoState,
                                selectedExportFormat = uiState.selectedExportFormat,
                                downloadState = uiState.downloadState,
                                recentClips = uiState.recentClips,
                                onPhotoPicked = viewModel::onPhotoPicked,
                                onClearPhoto = viewModel::clearSelectedPhoto,
                                onPhotoImportError = viewModel::reportPhotoImportError,
                                onAspectRatioSelected = viewModel::onAspectRatioSelected,
                                onDurationSecondsChanged = viewModel::onDurationSecondsChanged,
                                onResolutionSelected = viewModel::onResolutionSelected,
                                onPromptChange = viewModel::onMotionPromptChanged,
                                onGenerateVideo = viewModel::generateVideo,
                                onSelectClip = viewModel::onSelectClip,
                                onExportFormatSelected = viewModel::onExportFormatSelected,
                                onDownloadClip = viewModel::downloadActiveClip
                            )
                        }
                        AppDestination.SETTINGS -> {
                            SettingsScreen(
                                isDarkMode = uiState.isDarkMode,
                                onDarkModeChanged = viewModel::setDarkMode
                            )
                        }
                    }
                }
            }
        }
    }
}
