package com.example.ui

import android.app.Application
import android.content.Intent
import android.net.Uri
import androidx.core.content.FileProvider
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.ai.AiProviderDescriptor
import com.example.ai.ConnectivityMonitor
import com.example.ai.FirebaseAiImageProvider
import com.example.ai.FirebaseAiStoryProvider
import com.example.ai.OfflineStoryEngine
import com.example.ai.ProviderHealth
import com.example.data.local.ProjectRepository
import com.example.data.local.ReusableAssetEntity
import com.example.data.local.StudioDatabase
import com.example.data.local.StudioPreferences
import com.example.data.local.StudioSettings
import com.example.domain.model.AspectRatioOption
import com.example.domain.model.AudioKind
import com.example.domain.model.AudioTrackItem
import com.example.domain.model.Camera3DConfig
import com.example.domain.model.CameraMovement
import com.example.domain.model.CharacterAction
import com.example.domain.model.CharacterProfile
import com.example.domain.model.ClipType
import com.example.domain.model.ColorFilterPreset
import com.example.domain.model.FacialExpression
import com.example.domain.model.Keyframe2D
import com.example.domain.model.Keyframe3D
import com.example.domain.model.Layer2DItem
import com.example.domain.model.Lighting3DConfig
import com.example.domain.model.Mesh3DPreset
import com.example.domain.model.ResolutionOption
import com.example.domain.model.Scene3DObject
import com.example.domain.model.StoryCategory
import com.example.domain.model.StoryScriptData
import com.example.domain.model.StoryboardHelper
import com.example.domain.model.StoryboardScene
import com.example.domain.model.StudioLanguage
import com.example.domain.model.StudioMode
import com.example.domain.model.SubtitleCue
import com.example.domain.model.TextAnimationStyle
import com.example.domain.model.ThemePreference
import com.example.domain.model.TimelineClip
import com.example.domain.model.TransitionType
import com.example.domain.model.VideoProject
import com.example.engine.AudioStudioEngine
import com.example.engine.ExportCapabilities
import com.example.engine.ExportOutcome
import com.example.engine.TtsLanguageStatus
import com.example.engine.VideoExportEngine
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.File
import java.util.UUID

sealed interface StoryGenUiState {
    data object Idle : StoryGenUiState
    data class Loading(val statusLabel: String) : StoryGenUiState
    data class Success(val providerUsed: String) : StoryGenUiState
    data class Error(val message: String) : StoryGenUiState
}

sealed interface SceneImageUiState {
    data object Idle : SceneImageUiState
    data class Loading(val sceneId: String) : SceneImageUiState
    data class Success(val sceneId: String, val path: String) : SceneImageUiState
    data class Error(val message: String) : SceneImageUiState
}

sealed interface ExportUiState {
    data object Idle : ExportUiState
    data class Exporting(val progress: Float, val message: String) : ExportUiState
    data class Completed(val outcome: ExportOutcome) : ExportUiState
    data class Error(val message: String) : ExportUiState
}

class StudioViewModel(application: Application) : AndroidViewModel(application) {
    private val db = StudioDatabase.getInstance(application)
    private val repository = ProjectRepository(application, db.studioDao())
    private val preferences = StudioPreferences(application)
    private val connectivityMonitor = ConnectivityMonitor(application)

    private val aiStoryProvider = FirebaseAiStoryProvider()
    private val aiImageProvider = FirebaseAiImageProvider()
    private val offlineStoryEngine = OfflineStoryEngine()

    val audioEngine = AudioStudioEngine(application)
    private val exportEngine = VideoExportEngine(application)

    val settings: StateFlow<StudioSettings> = preferences.settingsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), StudioSettings())

    val isNetworkOnline: StateFlow<Boolean> = connectivityMonitor.isOnline

    val isHybridOnlineActive: StateFlow<Boolean> = combine(isNetworkOnline, settings) { net, prefs ->
        net && !prefs.offlineOnlyMode
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), false)

    val projects: StateFlow<List<VideoProject>> = repository.projectsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val characters: StateFlow<List<CharacterProfile>> = repository.charactersFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val reusableAssets: StateFlow<List<ReusableAssetEntity>> = repository.assetsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val ttsStatusMap: StateFlow<Map<StudioLanguage, TtsLanguageStatus>> = audioEngine.ttsStatusMap
    val isRecording: StateFlow<Boolean> = audioEngine.isRecording
    val isSpeaking: StateFlow<Boolean> = audioEngine.isSpeaking

    private val _activeProject = MutableStateFlow<VideoProject?>(null)
    val activeProject: StateFlow<VideoProject?> = _activeProject.asStateFlow()

    private val _selectedClipIndex = MutableStateFlow(0)
    val selectedClipIndex: StateFlow<Int> = _selectedClipIndex.asStateFlow()

    private val undoStack = ArrayDeque<VideoProject>()
    private val redoStack = ArrayDeque<VideoProject>()

    private val _canUndo = MutableStateFlow(false)
    val canUndo: StateFlow<Boolean> = _canUndo.asStateFlow()

    private val _canRedo = MutableStateFlow(false)
    val canRedo: StateFlow<Boolean> = _canRedo.asStateFlow()

    private val _storyUiState = MutableStateFlow<StoryGenUiState>(StoryGenUiState.Idle)
    val storyUiState: StateFlow<StoryGenUiState> = _storyUiState.asStateFlow()

    private val _imageGenUiState = MutableStateFlow<SceneImageUiState>(SceneImageUiState.Idle)
    val imageGenUiState: StateFlow<SceneImageUiState> = _imageGenUiState.asStateFlow()

    private val _exportUiState = MutableStateFlow<ExportUiState>(ExportUiState.Idle)
    val exportUiState: StateFlow<ExportUiState> = _exportUiState.asStateFlow()

    private val _statusBanner = MutableStateFlow<String?>(null)
    val statusBanner: StateFlow<String?> = _statusBanner.asStateFlow()

    val exportCapabilities: ExportCapabilities = exportEngine.checkDeviceCapabilities()

    val aiProviders: StateFlow<List<AiProviderDescriptor>> = combine(
        isNetworkOnline,
        settings
    ) { net, prefs ->
        val online = net && !prefs.offlineOnlyMode
        listOf(
            AiProviderDescriptor(
                id = "gemini_story",
                title = "Gemini Story & Script Engine",
                capability = "Idea → Script, Cast & Storyboard (BN/EN/HI)",
                health = if (online) ProviderHealth.ONLINE_READY else ProviderHealth.OFFLINE_MODE,
                quotaSummary = if (online) {
                    "Free-tier Gemini 4 Hydrogen + Flash-Lite failover active. Subject to daily free-tier rate limits."
                } else {
                    "Offline mode active: using local Offline Story Template Builder."
                }
            ),
            AiProviderDescriptor(
                id = "gemini_image",
                title = "Gemini Scene Image Generator",
                capability = "Text-to-Image scene illustration (Nano Banana 2.1)",
                health = when {
                    !online -> ProviderHealth.OFFLINE_MODE
                    !prefs.aiImageConsentGranted -> ProviderHealth.CONSENT_REQUIRED
                    else -> ProviderHealth.ONLINE_READY
                },
                quotaSummary = "Image generation may require Firebase Blaze quota and takes 30–60s. Upload your own photos anytime for free.",
                requiresConsentOrBlaze = true
            ),
            AiProviderDescriptor(
                id = "offline_tts",
                title = "Android On-Device Voice & Audio",
                capability = "Bengali, English & Hindi TTS + Mic Recording + WAV Synth",
                health = ProviderHealth.ONLINE_READY,
                quotaSummary = "100% free & offline. Voice availability depends on device TTS language packs."
            ),
            AiProviderDescriptor(
                id = "cloud_video_gen",
                title = "Direct Cloud Text-to-Video",
                capability = "External cloud video diffusion",
                health = ProviderHealth.UNAVAILABLE_LOCAL_ONLY,
                quotaSummary = "Not bundled (paid cloud APIs excluded). Use our free local 2D/3D/Image-Sequence MP4 renderer instead."
            )
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    init {
        viewModelScope.launch {
            repository.seedStarterLibraryIfEmpty()
            val list = repository.projectsFlow.first()
            if (_activeProject.value == null && list.isNotEmpty()) {
                _activeProject.value = list.first()
            }
        }
    }

    fun clearStatusBanner() { _statusBanner.value = null }

    fun showStatusMessage(message: String) {
        _statusBanner.value = message
    }

    fun setUiLanguage(lang: StudioLanguage) {
        viewModelScope.launch { preferences.setUiLanguage(lang) }
    }

    fun setThemePreference(pref: ThemePreference) {
        viewModelScope.launch { preferences.setThemePreference(pref) }
    }

    fun setOfflineOnlyMode(enabled: Boolean) {
        viewModelScope.launch { preferences.setOfflineOnlyMode(enabled) }
    }

    fun grantAiImageConsent() {
        viewModelScope.launch { preferences.setAiImageConsentGranted(true) }
    }

    fun selectProject(project: VideoProject) {
        undoStack.clear()
        redoStack.clear()
        updateUndoFlags()
        _activeProject.value = project
        _selectedClipIndex.value = 0
        _exportUiState.value = ExportUiState.Idle
    }

    fun createNewProject(
        name: String,
        mode: StudioMode,
        language: StudioLanguage = settings.value.uiLanguage,
        category: StoryCategory = StoryCategory.MORAL_STORIES,
        aspectRatio: AspectRatioOption = AspectRatioOption.LANDSCAPE_16_9
    ): VideoProject {
        val defaultClip = when (mode) {
            StudioMode.ANIMATION_2D -> TimelineClip(
                title = "2D Scene 1",
                clipType = ClipType.SCENE_2D,
                bundledBackdropKey = "village",
                layers2D = listOf(
                    Layer2DItem(
                        name = "Aarav",
                        characterId = "char_aarav",
                        x = 0.35f,
                        y = 0.68f,
                        action = CharacterAction.WAVE,
                        expression = FacialExpression.HAPPY,
                        keyframes = listOf(
                            Keyframe2D(timeFraction = 0f, x = 0.25f, y = 0.68f, action = CharacterAction.WALK, expression = FacialExpression.HAPPY),
                            Keyframe2D(timeFraction = 1f, x = 0.60f, y = 0.68f, action = CharacterAction.WAVE, expression = FacialExpression.HAPPY)
                        )
                    )
                )
            )
            StudioMode.ANIMATION_3D -> TimelineClip(
                title = "3D Stage 1",
                clipType = ClipType.SCENE_3D,
                objects3D = listOf(
                    Scene3DObject(
                        name = "Kino Bot",
                        meshPreset = Mesh3DPreset.HERO_BOT,
                        keyframes = listOf(
                            Keyframe3D(timeFraction = 0f, rotY = -25f),
                            Keyframe3D(timeFraction = 1f, rotY = 45f)
                        )
                    )
                ),
                camera3D = Camera3DConfig(autoOrbitSpeed = 0.4f)
            )
            StudioMode.REALISTIC_VIDEO -> TimelineClip(
                title = "Cinematic Clip 1",
                clipType = ClipType.PHOTO,
                bundledBackdropKey = "village",
                cameraMovement = CameraMovement.ZOOM_IN,
                colorFilter = ColorFilterPreset.WARM_CINEMA
            )
            StudioMode.HYBRID_STORY -> TimelineClip(
                title = "Opening Scene",
                clipType = ClipType.SCENE_2D,
                bundledBackdropKey = "village",
                layers2D = listOf(
                    Layer2DItem(name = "Aarav", characterId = "char_aarav", action = CharacterAction.TALK, expression = FacialExpression.HAPPY)
                )
            )
        }
        val project = VideoProject(
            name = name.ifBlank { "Untitled Studio Project" },
            studioMode = mode,
            language = language,
            category = category,
            aspectRatio = aspectRatio,
            storyData = StoryScriptData(category = category, language = language),
            clips = listOf(defaultClip)
        )
        selectProject(project)
        autosave(project)
        return project
    }

    fun duplicateProject(project: VideoProject) {
        viewModelScope.launch {
            val copy = repository.duplicateProject(project)
            selectProject(copy)
            _statusBanner.value = "Duplicated '${project.name}' locally."
        }
    }

    fun renameActiveProject(newName: String) {
        val current = _activeProject.value ?: return
        if (newName.isBlank()) return
        mutateProject { it.copy(name = newName.trim()) }
    }

    fun deleteProject(id: String) {
        viewModelScope.launch {
            repository.deleteProject(id)
            if (_activeProject.value?.id == id) {
                _activeProject.value = repository.projectsFlow.first().firstOrNull()
            }
        }
    }

    fun selectClipIndex(index: Int) {
        val size = _activeProject.value?.clips?.size ?: 0
        if (size > 0) _selectedClipIndex.value = index.coerceIn(0, size - 1)
    }

    fun mutateProject(recordUndo: Boolean = true, transform: (VideoProject) -> VideoProject) {
        val current = _activeProject.value ?: return
        if (recordUndo) {
            if (undoStack.size >= 25) undoStack.removeFirst()
            undoStack.addLast(current)
            redoStack.clear()
            updateUndoFlags()
        }
        val updated = transform(current).copy(updatedAt = System.currentTimeMillis())
        _activeProject.value = updated
        if (updated.clips.isNotEmpty() && _selectedClipIndex.value >= updated.clips.size) {
            _selectedClipIndex.value = updated.clips.lastIndex
        }
        autosave(updated)
    }

    fun undo() {
        val prev = undoStack.removeLastOrNull() ?: return
        _activeProject.value?.let { redoStack.addLast(it) }
        _activeProject.value = prev
        updateUndoFlags()
        autosave(prev)
    }

    fun redo() {
        val next = redoStack.removeLastOrNull() ?: return
        _activeProject.value?.let { undoStack.addLast(it) }
        _activeProject.value = next
        updateUndoFlags()
        autosave(next)
    }

    private fun updateUndoFlags() {
        _canUndo.value = undoStack.isNotEmpty()
        _canRedo.value = redoStack.isNotEmpty()
    }

    private fun autosave(project: VideoProject) {
        viewModelScope.launch {
            repository.saveProject(project)
        }
    }

    // --- Story-to-Video Workflow ---
    fun generateStoryAndStoryboard(
        idea: String,
        category: StoryCategory,
        language: StudioLanguage,
        sceneCount: Int,
        preferAi: Boolean
    ) {
        viewModelScope.launch {
            val useAi = preferAi && isHybridOnlineActive.value
            _storyUiState.value = StoryGenUiState.Loading(
                if (useAi) "Generating story & storyboard with Gemini..." else "Building offline storyboard..."
            )
            try {
                val result = if (useAi) {
                    aiStoryProvider.generateStoryAndStoryboard(idea, category, language, sceneCount)
                } else {
                    offlineStoryEngine.generateStoryAndStoryboard(idea, category, language, sceneCount)
                }

                result.onSuccess { generated ->
                    // Save suggested cast to local character library
                    generated.suggestedCharacters.forEach { repository.saveCharacter(it) }
                    mutateProject { proj ->
                        proj.copy(
                            name = generated.story.title.take(40).ifBlank { proj.name },
                            language = language,
                            category = category,
                            storyData = generated.story,
                            workflowStep = 2
                        )
                    }
                    _storyUiState.value = StoryGenUiState.Success(generated.providerUsed)
                }.onFailure { err ->
                    _storyUiState.value = StoryGenUiState.Error(
                        err.localizedMessage ?: "Story generation failed."
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _storyUiState.value = StoryGenUiState.Error(e.localizedMessage ?: "Unexpected error.")
            }
        }
    }

    fun updateStoryData(updated: StoryScriptData) {
        mutateProject { it.copy(storyData = updated, language = updated.language, category = updated.category) }
    }

    fun buildStoryboardFromPastedStory(
        rawStory: String,
        category: StoryCategory,
        language: StudioLanguage
    ) {
        if (rawStory.isBlank()) {
            _statusBanner.value = "Please paste or write a story first."
            return
        }
        val castNames = characters.value.take(2).map { it.name }
        val built = StoryboardHelper.splitPastedStoryToStoryboard(
            rawStory = rawStory,
            category = category,
            language = language,
            castNames = castNames
        )
        mutateProject { proj ->
            proj.copy(
                name = built.title.take(40).ifBlank { proj.name },
                language = language,
                category = category,
                storyData = built,
                workflowStep = 2
            )
        }
        _storyUiState.value = StoryGenUiState.Success("Pasted Story → ${built.scenes.size} Scenes")
        _statusBanner.value = "Split pasted story into ${built.scenes.size} editable scenes."
    }

    fun moveStoryboardScene(index: Int, delta: Int) {
        mutateProject { proj ->
            val updated = StoryboardHelper.moveScene(proj.storyData.scenes, index, delta)
            proj.copy(storyData = proj.storyData.copy(scenes = updated))
        }
    }

    fun addBlankStoryboardScene() {
        mutateProject { proj ->
            val updated = StoryboardHelper.addBlankScene(proj.storyData.scenes, proj.language)
            proj.copy(storyData = proj.storyData.copy(scenes = updated))
        }
    }

    fun deleteStoryboardScene(sceneId: String) {
        mutateProject { proj ->
            val updated = StoryboardHelper.deleteScene(proj.storyData.scenes, sceneId)
            proj.copy(storyData = proj.storyData.copy(scenes = updated))
        }
    }

    fun applyCharacterConsistencyToStoryboard() {
        val chars = characters.value
        if (chars.isEmpty()) {
            _statusBanner.value = "Create at least one character in the Character Library first."
            return
        }
        mutateProject { proj ->
            val updated = StoryboardHelper.applyCharacterConsistency(proj.storyData.scenes, chars)
            proj.copy(storyData = proj.storyData.copy(scenes = updated))
        }
        _statusBanner.value = "Applied consistent character outfits & traits across all scene prompts."
    }

    private fun buildClipsAndSubtitlesFromStory(
        proj: VideoProject,
        as2DAnimation: Boolean,
        availableChars: List<CharacterProfile>
    ): Pair<List<TimelineClip>, List<SubtitleCue>> {
        val scenes = proj.storyData.scenes
        var cursorMs = 0L
        val newClips = scenes.map { sc ->
            val durMs = (sc.durationSec.coerceIn(2, 15)) * 1000L
            val sceneText = "${sc.title} ${sc.narration} ${sc.dialogue}"
            val (primaryAction, primaryExpr) = StoryboardHelper.inferActionAndExpression(
                text = sceneText,
                isSpeakingCharacter = sc.dialogue.isNotBlank()
            )
            val bubble = sc.dialogue.ifBlank { sc.narration.take(90) }
            val sceneLayers = if (as2DAnimation) {
                val matched = sc.characterNames.mapIndexed { idx, cname ->
                    val profile = availableChars.firstOrNull { it.name.equals(cname, true) }
                    val isSecond = idx % 2 == 1
                    val (action, expr) = if (idx == 0) {
                        primaryAction to primaryExpr
                    } else {
                        StoryboardHelper.inferActionAndExpression(sceneText, isSpeakingCharacter = false)
                    }
                    val startX = (0.24f + idx * 0.34f).coerceIn(0.18f, 0.78f)
                    val endX = (if (isSecond) startX - 0.08f else startX + 0.12f).coerceIn(0.18f, 0.84f)
                    Layer2DItem(
                        name = profile?.name ?: cname,
                        characterId = profile?.id,
                        customImageUri = profile?.referenceImageUri,
                        skinColorHex = profile?.skinColorHex ?: "#E6A87C",
                        outfitColorHex = profile?.primaryColorHex ?: if (isSecond) "#F59E0B" else "#22D3EE",
                        hairColorHex = profile?.hairColorHex ?: "#1E293B",
                        headScale = profile?.headScale ?: 1.0f,
                        bodyWidthScale = profile?.bodyWidthScale ?: 1.0f,
                        scale = profile?.proportionsScale ?: 1.0f,
                        x = endX,
                        y = 0.68f,
                        flipHorizontal = isSecond,
                        action = action,
                        expression = expr,
                        keyframes = listOf(
                            Keyframe2D(timeFraction = 0f, x = startX, y = 0.68f, action = CharacterAction.WALK, expression = FacialExpression.HAPPY),
                            Keyframe2D(timeFraction = 0.35f, x = endX, y = 0.68f, action = action, expression = expr),
                            Keyframe2D(timeFraction = 1f, x = endX, y = 0.68f, action = action, expression = expr)
                        )
                    )
                }
                matched.ifEmpty {
                    val defaultChar = availableChars.firstOrNull()
                    listOf(
                        Layer2DItem(
                            name = defaultChar?.name ?: "Narrator Hero",
                            characterId = defaultChar?.id,
                            customImageUri = defaultChar?.referenceImageUri,
                            skinColorHex = defaultChar?.skinColorHex ?: "#E6A87C",
                            outfitColorHex = defaultChar?.primaryColorHex ?: "#22D3EE",
                            hairColorHex = defaultChar?.hairColorHex ?: "#1E293B",
                            x = 0.45f,
                            y = 0.68f,
                            action = primaryAction,
                            expression = primaryExpr,
                            keyframes = listOf(
                                Keyframe2D(timeFraction = 0f, x = 0.28f, y = 0.68f, action = CharacterAction.WALK, expression = FacialExpression.HAPPY),
                                Keyframe2D(timeFraction = 1f, x = 0.52f, y = 0.68f, action = primaryAction, expression = primaryExpr)
                            )
                        )
                    )
                }
            } else emptyList()

            TimelineClip(
                title = "Scene ${sc.sceneNumber}: ${sc.title}",
                clipType = if (as2DAnimation) ClipType.SCENE_2D else ClipType.PHOTO,
                mediaUri = sc.imageUri,
                bundledBackdropKey = sc.backdropKey,
                durationMs = durMs,
                trimEndMs = durMs,
                cameraMovement = if (sc.sceneNumber % 2 == 0) CameraMovement.ZOOM_IN else CameraMovement.PAN_RIGHT,
                transition = TransitionType.CROSSFADE,
                layers2D = sceneLayers,
                overlayText = sc.title,
                speechBubbleText = bubble,
                visualPrompt = sc.visualPrompt
            )
        }

        val newSubtitles = scenes.map { sc ->
            val durMs = (sc.durationSec.coerceIn(2, 15)) * 1000L
            val cueText = sc.dialogue.ifBlank { sc.narration }.ifBlank { sc.title }
            val cue = SubtitleCue(
                startMs = cursorMs,
                endMs = cursorMs + durMs - 200L,
                text = cueText,
                language = proj.language
            )
            cursorMs += durMs
            cue
        }
        return newClips to newSubtitles
    }

    fun convertStoryboardToTimelineClips(as2DAnimation: Boolean) {
        val proj = _activeProject.value ?: return
        if (proj.storyData.scenes.isEmpty()) return
        val (newClips, newSubtitles) = buildClipsAndSubtitlesFromStory(proj, as2DAnimation, characters.value)

        mutateProject {
            it.copy(
                clips = newClips,
                subtitles = newSubtitles,
                studioMode = if (as2DAnimation) StudioMode.ANIMATION_2D else it.studioMode,
                workflowStep = 5
            )
        }
        _selectedClipIndex.value = 0
        _statusBanner.value = "Converted ${newClips.size} storyboard scenes into animated clips & subtitles."
    }

    fun createInstant2DCartoonFromStory(
        rawText: String,
        category: StoryCategory = StoryCategory.MORAL_STORIES,
        language: StudioLanguage = settings.value.uiLanguage,
        useAiIfOnline: Boolean = true,
        autoVoice: Boolean = true,
        createNewProject: Boolean = false,
        aspectRatio: AspectRatioOption = _activeProject.value?.aspectRatio ?: AspectRatioOption.LANDSCAPE_16_9,
        onReady: () -> Unit = {}
    ) {
        val cleanText = rawText.trim()
        if (cleanText.isBlank()) {
            _statusBanner.value = when (language) {
                StudioLanguage.BENGALI -> "অনুগ্রহ করে আগে একটি গল্প পেস্ট করুন বা আইডিয়া লিখুন।"
                StudioLanguage.HINDI -> "कृपया पहले कहानी पेस्ट करें या आइडिया लिखें।"
                StudioLanguage.ENGLISH -> "Please paste a story or enter an idea first."
            }
            return
        }

        viewModelScope.launch {
            _storyUiState.value = StoryGenUiState.Loading(
                when (language) {
                    StudioLanguage.BENGALI -> "২ডি কার্টুন দৃশ্য, চরিত্র ও ভয়েস তৈরি হচ্ছে..."
                    StudioLanguage.HINDI -> "2D कार्टून दृश्य और वॉइस तैयार हो रहे हैं..."
                    StudioLanguage.ENGLISH -> "Creating 2D cartoon scenes, cast & voice..."
                }
            )
            try {
                val isLongPastedStory = cleanText.contains('\n') || cleanText.length > 140
                val castList = characters.value

                val generatedStoryResult = if (isLongPastedStory) {
                    val split = StoryboardHelper.splitPastedStoryToStoryboard(
                        rawStory = cleanText,
                        category = category,
                        language = language,
                        castNames = castList.take(2).map { it.name }
                    )
                    com.example.ai.GeneratedStoryResult(
                        story = split,
                        suggestedCharacters = emptyList(),
                        providerUsed = "Instant Story-to-2D Engine"
                    )
                } else if (useAiIfOnline && isHybridOnlineActive.value) {
                    aiStoryProvider.generateStoryAndStoryboard(cleanText, category, language, 4)
                        .getOrElse {
                            offlineStoryEngine.generateStoryAndStoryboard(cleanText, category, language, 4).getOrThrow()
                        }
                } else {
                    offlineStoryEngine.generateStoryAndStoryboard(cleanText, category, language, 4).getOrThrow()
                }

                generatedStoryResult.suggestedCharacters.forEach { repository.saveCharacter(it) }
                val updatedCast = repository.charactersFlow.first()

                val baseProj = if (createNewProject || _activeProject.value == null) {
                    VideoProject(
                        name = generatedStoryResult.story.title.take(36).ifBlank { "2D Cartoon Story" },
                        studioMode = StudioMode.ANIMATION_2D,
                        language = language,
                        category = category,
                        aspectRatio = aspectRatio,
                        storyData = generatedStoryResult.story
                    )
                } else {
                    _activeProject.value!!.copy(
                        name = generatedStoryResult.story.title.take(36).ifBlank { _activeProject.value!!.name },
                        studioMode = StudioMode.ANIMATION_2D,
                        language = language,
                        category = category,
                        aspectRatio = aspectRatio,
                        storyData = generatedStoryResult.story
                    )
                }

                val (newClips, newSubtitles) = buildClipsAndSubtitlesFromStory(
                    proj = baseProj,
                    as2DAnimation = true,
                    availableChars = updatedCast
                )

                val generatedAudioTracks = mutableListOf<AudioTrackItem>()
                if (autoVoice) {
                    var cursorMs = 0L
                    generatedStoryResult.story.scenes.forEachIndexed { idx, sc ->
                        val spoken = sc.dialogue.ifBlank { sc.narration }
                        val clipDur = newClips.getOrNull(idx)?.durationMs ?: 4000L
                        if (spoken.isNotBlank()) {
                            val outFile = File(
                                repository.getAudioDir(),
                                "cartoon_tts_${idx + 1}_${System.currentTimeMillis()}.wav"
                            )
                            val synthOk = withTimeoutOrNull(2500L) {
                                audioEngine.synthesizeToWavFile(spoken, language, outFile, 1.05f, 1.0f)
                            } ?: false
                            if (synthOk) {
                                generatedAudioTracks.add(
                                    AudioTrackItem(
                                        title = "Scene ${idx + 1} Voice (${language.nativeLabel})",
                                        kind = AudioKind.NARRATION,
                                        sourceUri = outFile.absolutePath,
                                        ttsText = spoken,
                                        language = language,
                                        startMs = cursorMs,
                                        durationMs = clipDur
                                    )
                                )
                            }
                        }
                        cursorMs += clipDur
                    }
                    if (generatedAudioTracks.isEmpty()) {
                        val totalSec = (newClips.sumOf { it.durationMs } / 1000L).toInt().coerceIn(4, 24)
                        val musicFile = File(
                            repository.getAudioDir(),
                            "cartoon_flute_${System.currentTimeMillis()}.wav"
                        )
                        withContext(Dispatchers.IO) {
                            audioEngine.generateBuiltInAudioWav("Warm Village Flute", musicFile, durationSec = totalSec)
                        }
                        generatedAudioTracks.add(
                            AudioTrackItem(
                                title = "Warm Village Flute (BG)",
                                kind = AudioKind.MUSIC,
                                sourceUri = musicFile.absolutePath,
                                startMs = 0L,
                                durationMs = totalSec * 1000L,
                                volume = 0.45f,
                                builtinPreset = "Warm Village Flute"
                            )
                        )
                    }
                }

                val readyProject = baseProj.copy(
                    clips = newClips,
                    subtitles = newSubtitles,
                    audioTracks = if (generatedAudioTracks.isNotEmpty()) generatedAudioTracks else baseProj.audioTracks,
                    workflowStep = 5,
                    updatedAt = System.currentTimeMillis()
                )

                repository.saveProject(readyProject)
                _activeProject.value = readyProject
                _selectedClipIndex.value = 0
                _exportUiState.value = ExportUiState.Idle
                _storyUiState.value = StoryGenUiState.Success(generatedStoryResult.providerUsed)
                _statusBanner.value = when (language) {
                    StudioLanguage.BENGALI -> "${newClips.size} দৃশ্যের ২ডি কার্টুন তৈরি হয়েছে! প্লে ও এক্সপোর্ট করুন।"
                    StudioLanguage.HINDI -> "${newClips.size} दृश्यों का 2D कार्टून तैयार है!"
                    StudioLanguage.ENGLISH -> "Created ${newClips.size}-scene 2D cartoon! Ready to preview & export."
                }
                onReady()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _storyUiState.value = StoryGenUiState.Error(e.localizedMessage ?: "Failed to build 2D cartoon.")
            }
        }
    }

    fun generateAiImageForScene(scene: StoryboardScene) {
        if (!isHybridOnlineActive.value) {
            _imageGenUiState.value = SceneImageUiState.Error("Offline mode is active. Connect to internet or upload a photo from gallery.")
            return
        }
        if (!settings.value.aiImageConsentGranted) {
            _imageGenUiState.value = SceneImageUiState.Error("Please confirm AI Image Generation consent first (may use Firebase Blaze quota).")
            return
        }
        viewModelScope.launch {
            _imageGenUiState.value = SceneImageUiState.Loading(scene.id)
            val res = aiImageProvider.generateSceneImage(scene.visualPrompt.ifBlank { scene.title })
            res.onSuccess { bmp ->
                val savedPath = repository.saveBitmapToInternalMedia(bmp, "scene_${scene.sceneNumber}")
                if (savedPath != null) {
                    repository.saveReusableAsset("Scene ${scene.sceneNumber} Art", "IMAGE_2D", savedPath)
                    mutateProject { proj ->
                        val updatedScenes = proj.storyData.scenes.map {
                            if (it.id == scene.id) it.copy(imageUri = savedPath) else it
                        }
                        proj.copy(storyData = proj.storyData.copy(scenes = updatedScenes))
                    }
                    _imageGenUiState.value = SceneImageUiState.Success(scene.id, savedPath)
                } else {
                    _imageGenUiState.value = SceneImageUiState.Error("Failed to save generated image locally.")
                }
            }.onFailure { err ->
                _imageGenUiState.value = SceneImageUiState.Error(err.localizedMessage ?: "Image generation failed.")
            }
        }
    }

    fun assignPickedImageToScene(sceneId: String, uri: Uri) {
        viewModelScope.launch {
            val copied = repository.copyUriToInternalMedia(uri, "media", "jpg") ?: return@launch
            repository.saveReusableAsset(copied.second, "IMAGE_2D", copied.first)
            mutateProject { proj ->
                val updatedScenes = proj.storyData.scenes.map {
                    if (it.id == sceneId) it.copy(imageUri = copied.first) else it
                }
                proj.copy(storyData = proj.storyData.copy(scenes = updatedScenes))
            }
        }
    }

    // --- Character Library ---
    fun saveCharacter(profile: CharacterProfile) {
        viewModelScope.launch {
            repository.saveCharacter(profile)
            _statusBanner.value = "Saved character '${profile.name}' to library."
        }
    }

    fun deleteCharacter(id: String) {
        viewModelScope.launch { repository.deleteCharacter(id) }
    }

    fun generateAiCharacter(prompt: String, styleTag: String, onDone: (CharacterProfile?) -> Unit) {
        viewModelScope.launch {
            if (!isHybridOnlineActive.value) {
                onDone(null)
                _statusBanner.value = "Offline mode: customize character manually below."
                return@launch
            }
            val res = aiStoryProvider.generateCharacterSheet(prompt, settings.value.uiLanguage, styleTag)
            res.onSuccess {
                repository.saveCharacter(it)
                onDone(it)
            }.onFailure {
                _statusBanner.value = it.localizedMessage ?: "AI character creation failed."
                onDone(null)
            }
        }
    }

    fun importCharacterImage(uri: Uri, onCopied: (String) -> Unit) {
        viewModelScope.launch {
            val copied = repository.copyUriToInternalMedia(uri, "media", "png") ?: return@launch
            repository.saveReusableAsset(copied.second, "IMAGE_2D", copied.first)
            onCopied(copied.first)
        }
    }

    // --- 2D / 3D / Timeline Clip Operations ---
    fun updateSelectedClip(transform: (TimelineClip) -> TimelineClip) {
        val idx = _selectedClipIndex.value
        mutateProject { proj ->
            if (idx !in proj.clips.indices) return@mutateProject proj
            val updatedClips = proj.clips.toMutableList()
            updatedClips[idx] = transform(updatedClips[idx])
            proj.copy(clips = updatedClips)
        }
    }

    fun addNewClip(clip: TimelineClip) {
        mutateProject { proj ->
            val updated = proj.clips + clip
            proj.copy(clips = updated)
        }
        val size = _activeProject.value?.clips?.size ?: 1
        _selectedClipIndex.value = size - 1
    }

    fun importPhotoClip(uri: Uri) {
        importPhotoClipWithMotion(uri, CameraMovement.ZOOM_IN, 4000L, ColorFilterPreset.NATURAL)
    }

    fun importPhotoClipWithMotion(
        uri: Uri,
        cameraMovement: CameraMovement,
        durationMs: Long,
        colorFilter: ColorFilterPreset
    ) {
        viewModelScope.launch {
            val copied = repository.copyUriToInternalMedia(uri, "media", "jpg") ?: return@launch
            repository.saveReusableAsset(copied.second, "IMAGE_2D", copied.first)
            addNewClip(
                TimelineClip(
                    title = copied.second.take(24),
                    clipType = ClipType.PHOTO,
                    mediaUri = copied.first,
                    durationMs = durationMs.coerceIn(1500L, 15000L),
                    trimEndMs = durationMs.coerceIn(1500L, 15000L),
                    cameraMovement = cameraMovement,
                    colorFilter = colorFilter
                )
            )
            _statusBanner.value = "Created Image-to-Video motion clip on timeline."
        }
    }

    fun importVideoClip(uri: Uri) {
        viewModelScope.launch {
            val copied = repository.copyUriToInternalMedia(uri, "media", "mp4") ?: return@launch
            addNewClip(
                TimelineClip(
                    title = copied.second.take(24),
                    clipType = ClipType.VIDEO,
                    mediaUri = copied.first,
                    durationMs = 5000L,
                    trimEndMs = 5000L
                )
            )
        }
    }

    fun importBackgroundForSelectedClip(uri: Uri) {
        viewModelScope.launch {
            val copied = repository.copyUriToInternalMedia(uri, "media", "jpg") ?: return@launch
            repository.saveReusableAsset(copied.second, "BACKDROP", copied.first)
            updateSelectedClip { it.copy(mediaUri = copied.first) }
        }
    }

    fun importGlbModelForSelectedClip(uri: Uri) {
        viewModelScope.launch {
            val copied = repository.copyUriToInternalMedia(uri, "media", "glb") ?: return@launch
            repository.saveReusableAsset(copied.second, "MODEL_3D", copied.first)
            updateSelectedClip { clip ->
                val newObj = Scene3DObject(
                    name = copied.second.substringBeforeLast('.').take(20),
                    glbUri = copied.first,
                    keyframes = listOf(
                        Keyframe3D(timeFraction = 0f, rotY = 0f),
                        Keyframe3D(timeFraction = 1f, rotY = 90f)
                    )
                )
                clip.copy(clipType = ClipType.SCENE_3D, objects3D = clip.objects3D + newObj)
            }
        }
    }

    fun splitSelectedClip() {
        val idx = _selectedClipIndex.value
        val proj = _activeProject.value ?: return
        val clip = proj.clips.getOrNull(idx) ?: return
        if (clip.durationMs < 1200L) return
        val half = clip.durationMs / 2L
        val first = clip.copy(title = "${clip.title} (1/2)", durationMs = half, trimEndMs = clip.trimStartMs + half)
        val second = clip.copy(
            id = UUID.randomUUID().toString(),
            title = "${clip.title} (2/2)",
            durationMs = clip.durationMs - half,
            trimStartMs = clip.trimStartMs + half
        )
        mutateProject { p ->
            val list = p.clips.toMutableList()
            list.removeAt(idx)
            list.add(idx, first)
            list.add(idx + 1, second)
            p.copy(clips = list)
        }
    }

    fun mergeSelectedWithNext() {
        val idx = _selectedClipIndex.value
        val proj = _activeProject.value ?: return
        if (idx !in 0 until proj.clips.lastIndex) return
        val a = proj.clips[idx]
        val b = proj.clips[idx + 1]
        val merged = a.copy(
            title = "${a.title} + ${b.title}".take(32),
            durationMs = (a.durationMs + b.durationMs).coerceAtMost(20_000L),
            trimEndMs = a.trimEndMs + b.durationMs,
            layers2D = (a.layers2D + b.layers2D).distinctBy { it.name },
            objects3D = (a.objects3D + b.objects3D).distinctBy { it.name }
        )
        mutateProject { p ->
            val list = p.clips.toMutableList()
            list[idx] = merged
            list.removeAt(idx + 1)
            p.copy(clips = list)
        }
    }

    fun moveClip(index: Int, delta: Int) {
        val proj = _activeProject.value ?: return
        val target = index + delta
        if (index !in proj.clips.indices || target !in proj.clips.indices) return
        mutateProject { p ->
            val list = p.clips.toMutableList()
            val item = list.removeAt(index)
            list.add(target, item)
            p.copy(clips = list)
        }
        _selectedClipIndex.value = target
    }

    fun removeClip(index: Int) {
        val proj = _activeProject.value ?: return
        if (proj.clips.size <= 1 || index !in proj.clips.indices) return
        mutateProject { p ->
            val list = p.clips.toMutableList()
            list.removeAt(index)
            p.copy(clips = list)
        }
    }

    // --- Voice, TTS & Audio ---
    fun previewTts(text: String, language: StudioLanguage, pitch: Float, rate: Float, voiceName: String? = null) {
        val ok = audioEngine.speakPreview(text, language, pitch, rate, voiceName)
        if (!ok) {
            _statusBanner.value = "TTS voice for ${language.englishName} is unavailable or initializing on this device."
        }
    }

    fun synthesizeTtsToTimeline(
        text: String,
        language: StudioLanguage,
        pitch: Float,
        rate: Float,
        voiceName: String? = null
    ) {
        if (text.isBlank()) return
        viewModelScope.launch {
            val outFile = File(repository.getAudioDir(), "tts_${language.code}_${System.currentTimeMillis()}.wav")
            val ok = audioEngine.synthesizeToWavFile(text, language, outFile, pitch, rate, voiceName)
            val track = AudioTrackItem(
                title = "TTS (${language.nativeLabel}): ${text.take(18)}",
                kind = AudioKind.NARRATION,
                sourceUri = if (ok) outFile.absolutePath else null,
                ttsText = text,
                language = language,
                voicePitch = pitch,
                voiceRate = rate,
                durationMs = ((text.length * 65L).coerceIn(2000L, 12000L))
            )
            mutateProject { it.copy(audioTracks = it.audioTracks + track) }
            _statusBanner.value = if (ok) {
                "Synthesized offline TTS audio and added to timeline."
            } else {
                "Added TTS cue to project (device TTS file synthesis unavailable for ${language.englishName})."
            }
        }
    }

    fun toggleVoiceRecording() {
        if (audioEngine.isRecording.value) {
            audioEngine.stopRecording()
            val latest = repository.getAudioDir().listFiles()?.maxByOrNull { it.lastModified() }
            if (latest != null && latest.length() > 500) {
                mutateProject {
                    it.copy(
                        audioTracks = it.audioTracks + AudioTrackItem(
                            title = "Voice Recording",
                            kind = AudioKind.VOICE_RECORDING,
                            sourceUri = latest.absolutePath,
                            durationMs = 5000L
                        )
                    )
                }
                _statusBanner.value = "Saved voice recording to audio timeline."
            }
        } else {
            val file = File(repository.getAudioDir(), "voice_${System.currentTimeMillis()}.m4a")
            val started = audioEngine.startRecording(file)
            if (!started) _statusBanner.value = "Unable to start microphone recording."
        }
    }

    fun importAudioFile(uri: Uri) {
        viewModelScope.launch {
            val copied = repository.copyUriToInternalMedia(uri, "audio", "m4a") ?: return@launch
            repository.saveReusableAsset(copied.second, "AUDIO", copied.first)
            mutateProject {
                it.copy(
                    audioTracks = it.audioTracks + AudioTrackItem(
                        title = copied.second.take(24),
                        kind = AudioKind.MUSIC,
                        sourceUri = copied.first,
                        durationMs = 6000L
                    )
                )
            }
        }
    }

    fun addBuiltinRoyaltyFreeAudio(presetName: String, kind: AudioKind) {
        viewModelScope.launch {
            val outFile = File(repository.getAudioDir(), "builtin_${presetName.replace(" ", "_")}_${System.currentTimeMillis()}.wav")
            audioEngine.generateBuiltInAudioWav(presetName, outFile, durationSec = 5)
            mutateProject {
                it.copy(
                    audioTracks = it.audioTracks + AudioTrackItem(
                        title = "$presetName (Royalty-Free)",
                        kind = kind,
                        sourceUri = outFile.absolutePath,
                        durationMs = 5000L,
                        builtinPreset = presetName
                    )
                )
            }
            _statusBanner.value = "Added copyright-safe '$presetName' to audio timeline."
        }
    }

    fun updateAudioTrack(trackId: String, transform: (AudioTrackItem) -> AudioTrackItem) {
        mutateProject { proj ->
            proj.copy(audioTracks = proj.audioTracks.map { if (it.id == trackId) transform(it) else it })
        }
    }

    fun deleteAudioTrack(trackId: String) {
        mutateProject { proj -> proj.copy(audioTracks = proj.audioTracks.filterNot { it.id == trackId }) }
    }

    // --- Subtitles ---
    fun autoGenerateSubtitlesFromProject() {
        val proj = _activeProject.value ?: return
        var cursor = 0L
        val cues = mutableListOf<SubtitleCue>()
        proj.clips.forEachIndexed { idx, clip ->
            val dur = (clip.durationMs / clip.speed.coerceAtLeast(0.25f)).toLong()
            val sceneText = proj.storyData.scenes.getOrNull(idx)?.let {
                it.dialogue.ifBlank { it.narration }
            } ?: clip.overlayText.ifBlank { clip.title }
            cues.add(
                SubtitleCue(
                    startMs = cursor,
                    endMs = (cursor + dur - 150L).coerceAtLeast(cursor + 500L),
                    text = sceneText,
                    language = proj.language
                )
            )
            cursor += dur
        }
        mutateProject { it.copy(subtitles = cues) }
        _statusBanner.value = "Generated ${cues.size} timed subtitle cues."
    }

    fun addOrUpdateSubtitle(cue: SubtitleCue) {
        mutateProject { proj ->
            val exists = proj.subtitles.any { it.id == cue.id }
            val updated = if (exists) {
                proj.subtitles.map { if (it.id == cue.id) cue else it }
            } else {
                proj.subtitles + cue
            }.sortedBy { it.startMs }
            proj.copy(subtitles = updated)
        }
    }

    fun deleteSubtitle(id: String) {
        mutateProject { proj -> proj.copy(subtitles = proj.subtitles.filterNot { it.id == id }) }
    }

    // --- Export ---
    fun setExportConfig(aspectRatio: AspectRatioOption, resolution: ResolutionOption) {
        mutateProject { it.copy(aspectRatio = aspectRatio, resolution = resolution) }
    }

    fun startMp4Export(saveToGallery: Boolean) {
        val proj = _activeProject.value ?: return
        if (proj.clips.isEmpty()) {
            _exportUiState.value = ExportUiState.Error("Add at least one scene or clip before exporting.")
            return
        }
        viewModelScope.launch {
            _exportUiState.value = ExportUiState.Exporting(0.02f, "Preparing offline encoder...")
            val safeName = proj.name.replace(Regex("[^a-zA-Z0-9._-]"), "_").take(28).ifBlank { "studio_video" }
            val outFile = File(repository.getExportsDir(), "${safeName}_${System.currentTimeMillis()}.mp4")
            val result = exportEngine.exportProjectToMp4(proj, outFile, saveToGallery) { p, msg ->
                _exportUiState.value = ExportUiState.Exporting(p, msg)
            }
            result.onSuccess { outcome ->
                mutateProject(recordUndo = false) { it.copy(lastExportPath = outcome.filePath) }
                _exportUiState.value = ExportUiState.Completed(outcome)
            }.onFailure { err ->
                _exportUiState.value = ExportUiState.Error(err.localizedMessage ?: "Export failed.")
            }
        }
    }

    fun saveExportedVideoToUri(filePath: String, destUri: Uri) {
        viewModelScope.launch {
            val ok = exportEngine.copyFileToUri(File(filePath), destUri)
            _statusBanner.value = if (ok) {
                "Downloaded MP4 to your chosen folder."
            } else {
                "Could not write MP4 to selected location."
            }
        }
    }

    fun buildShareIntent(filePath: String): Intent? {
        val file = File(filePath)
        if (!file.exists()) return null
        val ctx = getApplication<Application>()
        val uri = FileProvider.getUriForFile(ctx, "${ctx.packageName}.fileprovider", file)
        return Intent(Intent.ACTION_SEND).apply {
            type = "video/mp4"
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
    }

    fun exportProjectJsonString(): String? = _activeProject.value?.let { repository.exportProjectJson(it) }

    fun saveAppApkToUri(destUri: Uri) {
        viewModelScope.launch(Dispatchers.IO) {
            val ctx = getApplication<Application>()
            val strings = com.example.localization.LocalizedStrings.get(settings.value.uiLanguage)
            val ok = runCatching {
                val apkFile = File(ctx.applicationInfo.sourceDir)
                if (!apkFile.exists()) return@runCatching false
                ctx.contentResolver.openOutputStream(destUri)?.use { out ->
                    apkFile.inputStream().use { input ->
                        input.copyTo(out)
                    }
                } ?: return@runCatching false
                true
            }.getOrDefault(false)
            _statusBanner.value = if (ok) strings.apkSavedMsg else strings.apkErrorMsg
        }
    }

    fun buildShareApkIntent(): Intent? {
        val ctx = getApplication<Application>()
        return runCatching {
            val src = File(ctx.applicationInfo.sourceDir)
            if (!src.exists()) return@runCatching null
            val outApk = File(ctx.cacheDir, "CreativeAIStudio.apk")
            src.inputStream().use { input ->
                outApk.outputStream().use { output ->
                    input.copyTo(output)
                }
            }
            val uri = FileProvider.getUriForFile(ctx, "${ctx.packageName}.fileprovider", outApk)
            Intent(Intent.ACTION_SEND).apply {
                type = "application/vnd.android.package-archive"
                putExtra(Intent.EXTRA_STREAM, uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
        }.getOrNull()
    }

    override fun onCleared() {
        super.onCleared()
        connectivityMonitor.unregister()
        audioEngine.release()
    }
}
