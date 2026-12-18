package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Animation
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.ClosedCaption
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.Face
import androidx.compose.material.icons.filled.MovieCreation
import androidx.compose.material.icons.filled.RecordVoiceOver
import androidx.compose.material.icons.filled.ViewAgenda
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.domain.model.AspectRatioOption
import com.example.domain.model.StoryCategory
import com.example.domain.model.StoryScriptData
import com.example.domain.model.StoryboardScene
import com.example.domain.model.StudioLanguage
import com.example.domain.model.VideoProject
import com.example.localization.LocalizedStrings
import com.example.ui.SceneImageUiState
import com.example.ui.StoryGenUiState
import com.example.ui.components.HybridStatusBadge
import com.example.ui.components.LanguageSelectorRow
import com.example.ui.components.StudioClipboardHelper
import com.example.ui.components.StudioTopBar
import com.example.ui.navigation.StudioRoute

@Composable
fun StoryWorkflowScreen(
    project: VideoProject,
    uiLanguage: StudioLanguage = project.language,
    isHybridOnline: Boolean,
    aiImageConsentGranted: Boolean,
    storyUiState: StoryGenUiState,
    imageGenUiState: SceneImageUiState,
    onBack: () -> Unit,
    onGenerateStory: (String, StoryCategory, StudioLanguage, Int, Boolean) -> Unit,
    onBuildFromPastedStory: (String, StoryCategory, StudioLanguage) -> Unit,
    onOneTap2DCartoon: (String, StoryCategory, StudioLanguage) -> Unit = { _, _, _ -> },
    onUpdateStory: (StoryScriptData) -> Unit,
    onMoveScene: (Int, Int) -> Unit,
    onAddScene: () -> Unit,
    onDeleteScene: (String) -> Unit,
    onApplyCharacterConsistency: () -> Unit,
    onUpdateAspectRatio: (AspectRatioOption) -> Unit,
    onGrantImageConsent: () -> Unit,
    onGenerateSceneImage: (StoryboardScene) -> Unit,
    onAssignPickedImage: (String, Uri) -> Unit,
    onConvertToTimeline: (Boolean) -> Unit,
    onShowToast: (String) -> Unit,
    onNavigate: (StudioRoute) -> Unit
) {
    val context = LocalContext.current
    val strings = LocalizedStrings.get(uiLanguage)
    val ideaText = project.storyData.idea
    var selectedCategory by remember(project.id) { mutableStateOf(project.category) }
    var selectedLanguage by remember(project.id) { mutableStateOf(project.language) }
    var sceneCount by remember { mutableIntStateOf(4) }
    var pendingConsentScene by remember { mutableStateOf<StoryboardScene?>(null) }
    var targetSceneIdForPicker by remember { mutableStateOf<String?>(null) }

    val photoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        val sceneId = targetSceneIdForPicker
        if (uri != null && sceneId != null) {
            onAssignPickedImage(sceneId, uri)
        }
    }

    Scaffold(
        topBar = {
            StudioTopBar(
                title = strings.storyPipelineTitle,
                subtitle = strings.storyPipelineSubtitle,
                onBack = onBack,
                onExportClick = { onNavigate(StudioRoute.ExportScreen) }
            )
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Hybrid Engine Status + Format Selection
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        HybridStatusBadge(
                            isHybridOnline = isHybridOnline,
                            offlineLabel = "Offline Story Builder Active",
                            onlineLabel = "Gemini Story AI + Offline Builder Ready",
                            onClick = { onNavigate(StudioRoute.SettingsAndPrivacy) }
                        )
                        Text(
                            text = "Workflow: Idea/Paste → Script → Characters → Storyboard → Images → Animation → Voice → Subtitles → MP4",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            AspectRatioOption.entries.forEach { ar ->
                                FilterChip(
                                    selected = project.aspectRatio == ar,
                                    onClick = { onUpdateAspectRatio(ar) },
                                    label = { Text(ar.label.substringBefore(" ")) }
                                )
                            }
                        }
                    }
                }
            }

            // Step 1: Language & 19 Content Categories
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(strings.step1LangCategory, style = MaterialTheme.typography.titleMedium)
                    LanguageSelectorRow(
                        selectedLanguage = selectedLanguage,
                        onSelect = { selectedLanguage = it }
                    )
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(StoryCategory.entries) { cat ->
                            FilterChip(
                                selected = selectedCategory == cat,
                                onClick = { selectedCategory = cat },
                                label = { Text(cat.label(selectedLanguage)) }
                            )
                        }
                    }
                }
            }

            // Step 2: Idea / Paste Story Input + Copy/Paste Toolbar + Generate / Split Actions
            item {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(strings.step2WritePaste, style = MaterialTheme.typography.titleMedium)
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            TextButton(
                                onClick = {
                                    val pasted = StudioClipboardHelper.pasteText(context)
                                    if (!pasted.isNullOrBlank()) {
                                        onUpdateStory(project.storyData.copy(idea = pasted))
                                        onShowToast("Pasted story from clipboard.")
                                    } else {
                                        onShowToast("Clipboard is empty.")
                                    }
                                },
                                modifier = Modifier.testTag("paste_story_idea_button")
                            ) {
                                Icon(Icons.Default.ContentPaste, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(strings.pasteLabel)
                            }
                            TextButton(
                                onClick = {
                                    if (StudioClipboardHelper.copyText(context, "Story Idea", ideaText)) {
                                        onShowToast("Copied story text to clipboard.")
                                    } else {
                                        onShowToast("Nothing to copy yet.")
                                    }
                                },
                                modifier = Modifier.testTag("copy_story_idea_button")
                            ) {
                                Icon(Icons.Default.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Copy")
                            }
                            if (ideaText.isNotEmpty()) {
                                TextButton(
                                    onClick = { onUpdateStory(project.storyData.copy(idea = "")) }
                                ) {
                                    Icon(Icons.Default.Clear, contentDescription = null, modifier = Modifier.size(16.dp))
                                }
                            }
                        }
                    }

                    OutlinedTextField(
                        value = ideaText,
                        onValueChange = { onUpdateStory(project.storyData.copy(idea = it)) },
                        label = { Text(strings.instantCartoonPlaceholder) },
                        placeholder = { Text(strings.instantCartoonHint) },
                        minLines = 4,
                        maxLines = 10,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("story_idea_input")
                    )

                    Button(
                        onClick = {
                            onOneTap2DCartoon(ideaText, selectedCategory, selectedLanguage)
                        },
                        enabled = ideaText.isNotBlank() && storyUiState !is StoryGenUiState.Loading,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("one_tap_2d_cartoon_button")
                    ) {
                        Icon(Icons.Default.Animation, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(strings.oneTap2dCartoonBtn)
                    }

                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("AI Scenes: $sceneCount", style = MaterialTheme.typography.labelLarge)
                        Spacer(modifier = Modifier.width(12.dp))
                        Slider(
                            value = sceneCount.toFloat(),
                            onValueChange = { sceneCount = it.toInt() },
                            valueRange = 2f..6f,
                            steps = 3,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Button(
                            onClick = {
                                onGenerateStory(ideaText, selectedCategory, selectedLanguage, sceneCount, true)
                            },
                            enabled = isHybridOnline && storyUiState !is StoryGenUiState.Loading,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("generate_ai_story_button")
                        ) {
                            Icon(Icons.Default.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(if (isHybridOnline) strings.aiGenerateBtn else "AI Offline")
                        }
                        OutlinedButton(
                            onClick = {
                                onGenerateStory(ideaText, selectedCategory, selectedLanguage, sceneCount, false)
                            },
                            enabled = storyUiState !is StoryGenUiState.Loading,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("build_offline_story_button")
                        ) {
                            Icon(Icons.Default.Build, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(strings.offlineBuildBtn)
                        }
                    }

                    OutlinedButton(
                        onClick = {
                            onBuildFromPastedStory(ideaText, selectedCategory, selectedLanguage)
                        },
                        enabled = ideaText.isNotBlank() && storyUiState !is StoryGenUiState.Loading,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("split_pasted_story_button")
                    ) {
                        Icon(Icons.Default.ViewAgenda, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(strings.directScenesBtn)
                    }

                    when (storyUiState) {
                        is StoryGenUiState.Loading -> {
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                                Text(storyUiState.statusLabel, style = MaterialTheme.typography.bodyMedium)
                            }
                        }
                        is StoryGenUiState.Success -> {
                            Text(
                                text = "Ready via ${storyUiState.providerUsed}. Copy, edit, or reorder any scene below!",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                        is StoryGenUiState.Error -> {
                            Text(
                                text = "Notice: ${storyUiState.message}",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.error
                            )
                        }
                        StoryGenUiState.Idle -> {}
                    }
                }
            }

            // Step 3: Always-accessible Title & Full Script with 1-tap Copy & Paste
            item {
                Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("3. Full Script (Copy / Paste)", style = MaterialTheme.typography.titleMedium)
                            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                TextButton(
                                    onClick = {
                                        val pasted = StudioClipboardHelper.pasteText(context)
                                        if (!pasted.isNullOrBlank()) {
                                            onUpdateStory(project.storyData.copy(fullScript = pasted))
                                            onShowToast("Pasted script into Full Script.")
                                        } else {
                                            onShowToast("Clipboard is empty.")
                                        }
                                    },
                                    modifier = Modifier.testTag("paste_full_script_button")
                                ) {
                                    Icon(Icons.Default.ContentPaste, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("Paste")
                                }
                                TextButton(
                                    onClick = {
                                        val fullCopy = buildString {
                                            if (project.storyData.title.isNotBlank()) appendLine(project.storyData.title)
                                            if (project.storyData.fullScript.isNotBlank()) {
                                                appendLine()
                                                append(project.storyData.fullScript)
                                            }
                                        }.trim()
                                        if (StudioClipboardHelper.copyText(context, "Full Story", fullCopy)) {
                                            onShowToast("Copied full story to clipboard.")
                                        } else {
                                            onShowToast("No script to copy yet.")
                                        }
                                    },
                                    modifier = Modifier.testTag("copy_full_script_button")
                                ) {
                                    Icon(Icons.Default.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("Copy All")
                                }
                            }
                        }

                        OutlinedTextField(
                            value = project.storyData.title,
                            onValueChange = { onUpdateStory(project.storyData.copy(title = it)) },
                            label = { Text("Story Title") },
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                            value = project.storyData.fullScript,
                            onValueChange = { onUpdateStory(project.storyData.copy(fullScript = it)) },
                            label = { Text("Full Script & Dialogue") },
                            placeholder = { Text("Paste or edit the full script here...") },
                            minLines = 4,
                            maxLines = 12,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("full_script_input")
                        )
                        if (project.storyData.fullScript.isNotBlank()) {
                            OutlinedButton(
                                onClick = {
                                    onBuildFromPastedStory(project.storyData.fullScript, selectedCategory, selectedLanguage)
                                },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Icon(Icons.Default.ViewAgenda, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Split Full Script into Scenes")
                            }
                        }
                    }
                }
            }

            // Step 4: Storyboard Scenes (shown when scenes exist)
            if (project.storyData.scenes.isNotEmpty()) {
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "${strings.step4Storyboard} (${project.storyData.scenes.size})",
                                style = MaterialTheme.typography.titleMedium
                            )
                            OutlinedButton(
                                onClick = onAddScene,
                                modifier = Modifier.testTag("add_storyboard_scene_button")
                            ) {
                                Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(strings.addSceneLabel)
                            }
                        }
                        OutlinedButton(
                            onClick = onApplyCharacterConsistency,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("sync_cast_continuity_button")
                        ) {
                            Icon(Icons.Default.Face, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(strings.syncCastLabel)
                        }
                    }
                }

                itemsIndexed(project.storyData.scenes, key = { _, s -> s.id }) { idx, scene ->
                    StorySceneCard(
                        scene = scene,
                        index = idx,
                        totalScenes = project.storyData.scenes.size,
                        isHybridOnline = isHybridOnline,
                        imageGenUiState = imageGenUiState,
                        uiLanguage = uiLanguage,
                        onUpdateScene = { updatedScene ->
                            val updated = project.storyData.scenes.mapIndexed { i, sc ->
                                if (i == idx) updatedScene else sc
                            }
                            onUpdateStory(project.storyData.copy(scenes = updated))
                        },
                        onMoveUp = { onMoveScene(idx, -1) },
                        onMoveDown = { onMoveScene(idx, 1) },
                        onDeleteScene = { onDeleteScene(scene.id) },
                        onUploadPhotoClick = {
                            targetSceneIdForPicker = scene.id
                            photoPicker.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                            )
                        },
                        onGenerateAiImageClick = {
                            if (aiImageConsentGranted) {
                                onGenerateSceneImage(scene)
                            } else {
                                pendingConsentScene = scene
                            }
                        },
                        onShowToast = onShowToast
                    )
                }

                if (imageGenUiState is SceneImageUiState.Error) {
                    item {
                        Text(
                            text = "AI Image Notice: ${imageGenUiState.message}",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                }

                // Step 5: Produce & Export Video
                item {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text(strings.step5ProduceVideo, style = MaterialTheme.typography.titleMedium)
                            Text(
                                text = "Convert your ordered scenes & consistent cast into an animated 2D movie or photo-motion sequence with synced subtitles.",
                                style = MaterialTheme.typography.bodyMedium
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Button(
                                    onClick = {
                                        onConvertToTimeline(true)
                                        onNavigate(StudioRoute.Studio2D)
                                    },
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("convert_2d_button")
                                ) {
                                    Icon(Icons.Default.Animation, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(strings.make2dCartoonBtn)
                                }
                                OutlinedButton(
                                    onClick = {
                                        onConvertToTimeline(false)
                                        onNavigate(StudioRoute.TimelineEditor)
                                    },
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("convert_photo_seq_button")
                                ) {
                                    Text("Photo Sequence")
                                }
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                TextButton(
                                    onClick = { onNavigate(StudioRoute.VoiceAudioStudio) },
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(Icons.Default.RecordVoiceOver, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("Voice")
                                }
                                TextButton(
                                    onClick = { onNavigate(StudioRoute.SubtitleEditor) },
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(Icons.Default.ClosedCaption, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("Subtitles")
                                }
                                TextButton(
                                    onClick = { onNavigate(StudioRoute.ExportScreen) },
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(Icons.Default.MovieCreation, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("Export MP4")
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    pendingConsentScene?.let { scene ->
        AlertDialog(
            onDismissRequest = { pendingConsentScene = null },
            title = { Text("Cloud AI Image Consent") },
            text = {
                Text(
                    "Gemini Nano Banana 2.1 image generation sends your scene prompt to Firebase AI Logic and may require a Firebase Blaze plan or hit daily free-tier limits. " +
                        "You can always upload your own photos locally for free. Continue with AI image generation?"
                )
            },
            confirmButton = {
                Button(onClick = {
                    onGrantImageConsent()
                    pendingConsentScene = null
                    onGenerateSceneImage(scene)
                }) {
                    Text("Allow & Generate")
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingConsentScene = null }) {
                    Text("Use Offline Photos")
                }
            }
        )
    }
}
