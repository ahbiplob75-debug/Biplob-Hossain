package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddCircle
import androidx.compose.material.icons.filled.Face
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Home
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.ai.configureAppCheck
import com.example.domain.model.ThemePreference
import com.example.domain.model.TimelineClip
import com.example.domain.model.VideoProject
import com.example.localization.LocalizedStrings
import com.example.ui.StoryGenUiState
import com.example.ui.StudioViewModel
import com.example.ui.navigation.StudioRoute
import com.example.ui.screens.CharacterLibraryScreen
import com.example.ui.screens.DashboardScreen
import com.example.ui.screens.ExportScreen
import com.example.ui.screens.ProjectsManagerScreen
import com.example.ui.screens.RealisticVideoScreen
import com.example.ui.screens.SettingsAndPrivacyScreen
import com.example.ui.screens.StoryWorkflowScreen
import com.example.ui.screens.Studio2DScreen
import com.example.ui.screens.Studio3DScreen
import com.example.ui.screens.SubtitleEditorScreen
import com.example.ui.screens.TimelineEditorScreen
import com.example.ui.screens.VoiceAudioScreen
import com.example.ui.theme.CreativeStudioTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Configure Firebase App Check with launch intent before UI or ViewModel creation
        configureAppCheck(this, intent)

        enableEdgeToEdge()
        setContent {
            val viewModel: StudioViewModel = viewModel()
            val settings by viewModel.settings.collectAsStateWithLifecycle()
            val darkTheme = when (settings.themePreference) {
                ThemePreference.DARK -> true
                ThemePreference.LIGHT -> false
                ThemePreference.SYSTEM -> isSystemInDarkTheme()
            }

            CreativeStudioTheme(darkTheme = darkTheme) {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background
                ) {
                    CreativeStudioApp(viewModel = viewModel)
                }
            }
        }
    }
}

@Composable
fun CreativeStudioApp(viewModel: StudioViewModel) {
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentDest = backStackEntry?.destination

    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val isHybridOnline by viewModel.isHybridOnlineActive.collectAsStateWithLifecycle()
    val isNetworkOnline by viewModel.isNetworkOnline.collectAsStateWithLifecycle()
    val projects by viewModel.projects.collectAsStateWithLifecycle()
    val characters by viewModel.characters.collectAsStateWithLifecycle()
    val reusableAssets by viewModel.reusableAssets.collectAsStateWithLifecycle()
    val activeProject by viewModel.activeProject.collectAsStateWithLifecycle()
    val selectedClipIndex by viewModel.selectedClipIndex.collectAsStateWithLifecycle()
    val canUndo by viewModel.canUndo.collectAsStateWithLifecycle()
    val canRedo by viewModel.canRedo.collectAsStateWithLifecycle()
    val storyUiState by viewModel.storyUiState.collectAsStateWithLifecycle()
    val imageGenUiState by viewModel.imageGenUiState.collectAsStateWithLifecycle()
    val exportUiState by viewModel.exportUiState.collectAsStateWithLifecycle()
    val ttsStatusMap by viewModel.ttsStatusMap.collectAsStateWithLifecycle()
    val isRecording by viewModel.isRecording.collectAsStateWithLifecycle()
    val aiProviders by viewModel.aiProviders.collectAsStateWithLifecycle()
    val statusBanner by viewModel.statusBanner.collectAsStateWithLifecycle()

    val snackbarHostState = remember { SnackbarHostState() }
    LaunchedEffect(statusBanner) {
        val msg = statusBanner ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(msg)
        viewModel.clearStatusBanner()
    }

    val strings = LocalizedStrings.get(settings.uiLanguage)
    val safeProject = activeProject ?: projects.firstOrNull() ?: VideoProject(
        name = "Studio Draft",
        clips = listOf(TimelineClip(title = "Scene 1"))
    )

    val topLevelRoutes = listOf(
        Triple(StudioRoute.Dashboard, strings.navHome, Icons.Default.Home),
        Triple(StudioRoute.StoryWorkflow, strings.navCreate, Icons.Default.AddCircle),
        Triple(StudioRoute.ProjectsManager, strings.navProjects, Icons.Default.FolderOpen),
        Triple(StudioRoute.CharacterLibrary, strings.navAssets, Icons.Default.Face)
    )

    val showTopLevelNav = currentDest == null || topLevelRoutes.any { (route, _, _) ->
        currentDest.hasRoute(route::class)
    }

    fun navigateTo(route: StudioRoute) {
        navController.navigate(route) {
            launchSingleTop = true
        }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val isWide = maxWidth >= 600.dp

        Scaffold(
            snackbarHost = { SnackbarHost(snackbarHostState) },
            contentWindowInsets = WindowInsets(0, 0, 0, 0),
            bottomBar = {
                if (!isWide && showTopLevelNav) {
                    NavigationBar {
                        topLevelRoutes.forEach { (route, label, icon) ->
                            val selected = currentDest?.hasRoute(route::class) == true
                            NavigationBarItem(
                                selected = selected,
                                onClick = { navigateTo(route) },
                                icon = { Icon(icon, contentDescription = label) },
                                label = { Text(label) }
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
                if (isWide && showTopLevelNav) {
                    NavigationRail {
                        topLevelRoutes.forEach { (route, label, icon) ->
                            val selected = currentDest?.hasRoute(route::class) == true
                            NavigationRailItem(
                                selected = selected,
                                onClick = { navigateTo(route) },
                                icon = { Icon(icon, contentDescription = label) },
                                label = { Text(label) }
                            )
                        }
                    }
                }

                NavHost(
                    navController = navController,
                    startDestination = StudioRoute.Dashboard,
                    modifier = Modifier
                        .weight(1f)
                        .widthIn(max = 1100.dp)
                ) {
                    composable<StudioRoute.Dashboard> {
                        DashboardScreen(
                            isHybridOnline = isHybridOnline,
                            uiLanguage = settings.uiLanguage,
                            projects = projects,
                            activeProject = activeProject,
                            isWideScreen = isWide,
                            isBuildingCartoon = storyUiState is StoryGenUiState.Loading,
                            onLanguageChange = viewModel::setUiLanguage,
                            onCreateProject = { name, mode, aspect ->
                                viewModel.createNewProject(name, mode, settings.uiLanguage, aspectRatio = aspect)
                            },
                            onQuickMake2DCartoon = { text, cat, autoVoice ->
                                viewModel.createInstant2DCartoonFromStory(
                                    rawText = text,
                                    category = cat,
                                    language = settings.uiLanguage,
                                    useAiIfOnline = true,
                                    autoVoice = autoVoice,
                                    createNewProject = true,
                                    onReady = { navigateTo(StudioRoute.Studio2D) }
                                )
                            },
                            onShowToast = viewModel::showStatusMessage,
                            onOpenProject = viewModel::selectProject,
                            onNavigate = ::navigateTo
                        )
                    }

                    composable<StudioRoute.StoryWorkflow> {
                        StoryWorkflowScreen(
                            project = safeProject,
                            uiLanguage = settings.uiLanguage,
                            isHybridOnline = isHybridOnline,
                            aiImageConsentGranted = settings.aiImageConsentGranted,
                            storyUiState = storyUiState,
                            imageGenUiState = imageGenUiState,
                            onBack = { navController.popBackStack() },
                            onGenerateStory = viewModel::generateStoryAndStoryboard,
                            onBuildFromPastedStory = viewModel::buildStoryboardFromPastedStory,
                            onOneTap2DCartoon = { text, cat, lang ->
                                viewModel.createInstant2DCartoonFromStory(
                                    rawText = text,
                                    category = cat,
                                    language = lang,
                                    useAiIfOnline = true,
                                    autoVoice = true,
                                    createNewProject = false,
                                    aspectRatio = safeProject.aspectRatio,
                                    onReady = { navigateTo(StudioRoute.Studio2D) }
                                )
                            },
                            onUpdateStory = viewModel::updateStoryData,
                            onMoveScene = viewModel::moveStoryboardScene,
                            onAddScene = viewModel::addBlankStoryboardScene,
                            onDeleteScene = viewModel::deleteStoryboardScene,
                            onApplyCharacterConsistency = viewModel::applyCharacterConsistencyToStoryboard,
                            onUpdateAspectRatio = { ar -> viewModel.setExportConfig(ar, safeProject.resolution) },
                            onGrantImageConsent = viewModel::grantAiImageConsent,
                            onGenerateSceneImage = viewModel::generateAiImageForScene,
                            onAssignPickedImage = viewModel::assignPickedImageToScene,
                            onConvertToTimeline = viewModel::convertStoryboardToTimelineClips,
                            onShowToast = viewModel::showStatusMessage,
                            onNavigate = ::navigateTo
                        )
                    }

                    composable<StudioRoute.Studio2D> {
                        Studio2DScreen(
                            project = safeProject,
                            selectedClipIndex = selectedClipIndex,
                            characters = characters,
                            uiLanguage = settings.uiLanguage,
                            onBack = { navController.popBackStack() },
                            onSelectClip = viewModel::selectClipIndex,
                            onAdd2DClip = viewModel::addNewClip,
                            onUpdateClip = viewModel::updateSelectedClip,
                            onUpdateAspectRatio = { ar -> viewModel.setExportConfig(ar, safeProject.resolution) },
                            onImportBackdrop = viewModel::importBackgroundForSelectedClip,
                            onImportCustomCharacterImage = viewModel::importCharacterImage,
                            onSpeakText = { spoken ->
                                viewModel.previewTts(spoken, settings.uiLanguage, 1.05f, 1.0f)
                            },
                            onExport = { navigateTo(StudioRoute.ExportScreen) }
                        )
                    }

                    composable<StudioRoute.Studio3D> {
                        Studio3DScreen(
                            project = safeProject,
                            selectedClipIndex = selectedClipIndex,
                            onBack = { navController.popBackStack() },
                            onSelectClip = viewModel::selectClipIndex,
                            onAdd3DClip = viewModel::addNewClip,
                            onUpdateClip = viewModel::updateSelectedClip,
                            onUpdateAspectRatio = { ar -> viewModel.setExportConfig(ar, safeProject.resolution) },
                            onImportGlbUri = viewModel::importGlbModelForSelectedClip,
                            onExport = { navigateTo(StudioRoute.ExportScreen) }
                        )
                    }

                    composable<StudioRoute.RealisticStudio> {
                        RealisticVideoScreen(
                            project = safeProject,
                            selectedClipIndex = selectedClipIndex,
                            onBack = { navController.popBackStack() },
                            onImportPhoto = viewModel::importPhotoClip,
                            onCreateImageToVideo = viewModel::importPhotoClipWithMotion,
                            onImportVideo = viewModel::importVideoClip,
                            onUpdateClip = viewModel::updateSelectedClip,
                            onUpdateAspectRatio = { ar -> viewModel.setExportConfig(ar, safeProject.resolution) },
                            onExport = { navigateTo(StudioRoute.ExportScreen) }
                        )
                    }

                    composable<StudioRoute.CharacterLibrary> {
                        CharacterLibraryScreen(
                            characters = characters,
                            isHybridOnline = isHybridOnline,
                            onBack = if (navController.previousBackStackEntry != null) {
                                { navController.popBackStack() }
                            } else null,
                            onSaveCharacter = viewModel::saveCharacter,
                            onDeleteCharacter = viewModel::deleteCharacter,
                            onImportImage = viewModel::importCharacterImage,
                            onGenerateAiCharacter = viewModel::generateAiCharacter
                        )
                    }

                    composable<StudioRoute.VoiceAudioStudio> {
                        VoiceAudioScreen(
                            project = safeProject,
                            ttsStatusMap = ttsStatusMap,
                            isRecording = isRecording,
                            onBack = { navController.popBackStack() },
                            onRefreshTts = { viewModel.audioEngine.refreshTtsLanguageStatuses() },
                            onPreviewTts = viewModel::previewTts,
                            onSynthesizeTts = viewModel::synthesizeTtsToTimeline,
                            onToggleRecording = viewModel::toggleVoiceRecording,
                            onImportAudio = viewModel::importAudioFile,
                            onAddBuiltinAudio = viewModel::addBuiltinRoyaltyFreeAudio,
                            onPlayFile = { path -> viewModel.audioEngine.playAudioFile(path) },
                            onStopPlayback = { viewModel.audioEngine.stopPlayback() },
                            onUpdateTrack = viewModel::updateAudioTrack,
                            onDeleteTrack = viewModel::deleteAudioTrack,
                            onShowToast = viewModel::showStatusMessage
                        )
                    }

                    composable<StudioRoute.SubtitleEditor> {
                        SubtitleEditorScreen(
                            project = safeProject,
                            onBack = { navController.popBackStack() },
                            onAutoGenerate = viewModel::autoGenerateSubtitlesFromProject,
                            onAddOrUpdateCue = viewModel::addOrUpdateSubtitle,
                            onDeleteCue = viewModel::deleteSubtitle,
                            onShowToast = viewModel::showStatusMessage
                        )
                    }

                    composable<StudioRoute.TimelineEditor> {
                        TimelineEditorScreen(
                            project = safeProject,
                            selectedClipIndex = selectedClipIndex,
                            canUndo = canUndo,
                            canRedo = canRedo,
                            onBack = { navController.popBackStack() },
                            onSelectClip = viewModel::selectClipIndex,
                            onUndo = viewModel::undo,
                            onRedo = viewModel::redo,
                            onSplitClip = viewModel::splitSelectedClip,
                            onMergeWithNext = viewModel::mergeSelectedWithNext,
                            onMoveClip = viewModel::moveClip,
                            onDeleteClip = viewModel::removeClip,
                            onUpdateClip = viewModel::updateSelectedClip,
                            onImportPhoto = viewModel::importPhotoClip,
                            onNavigate = ::navigateTo
                        )
                    }

                    composable<StudioRoute.ProjectsManager> {
                        ProjectsManagerScreen(
                            projects = projects,
                            activeProject = activeProject,
                            reusableAssets = reusableAssets,
                            onBack = if (navController.previousBackStackEntry != null) {
                                { navController.popBackStack() }
                            } else null,
                            onOpenProject = { p ->
                                viewModel.selectProject(p)
                                navigateTo(StudioRoute.TimelineEditor)
                            },
                            onRenameActiveProject = viewModel::renameActiveProject,
                            onDuplicateProject = viewModel::duplicateProject,
                            onDeleteProject = viewModel::deleteProject,
                            onExportProjectJson = viewModel::exportProjectJsonString
                        )
                    }

                    composable<StudioRoute.ExportScreen> {
                        ExportScreen(
                            project = safeProject,
                            capabilities = viewModel.exportCapabilities,
                            exportUiState = exportUiState,
                            uiLanguage = settings.uiLanguage,
                            onBack = { navController.popBackStack() },
                            onUpdateExportConfig = viewModel::setExportConfig,
                            onStartExport = viewModel::startMp4Export,
                            onDownloadSaveAs = viewModel::saveExportedVideoToUri,
                            onBuildShareIntent = viewModel::buildShareIntent
                        )
                    }

                    composable<StudioRoute.SettingsAndPrivacy> {
                        SettingsAndPrivacyScreen(
                            settings = settings,
                            isNetworkOnline = isNetworkOnline,
                            providers = aiProviders,
                            onBack = { navController.popBackStack() },
                            onLanguageChange = viewModel::setUiLanguage,
                            onThemeChange = viewModel::setThemePreference,
                            onOfflineOnlyChange = viewModel::setOfflineOnlyMode,
                            onSaveApkToUri = viewModel::saveAppApkToUri,
                            onBuildShareApkIntent = viewModel::buildShareApkIntent,
                            onShowToast = viewModel::showStatusMessage
                        )
                    }
                }
            }
        }
    }
}
