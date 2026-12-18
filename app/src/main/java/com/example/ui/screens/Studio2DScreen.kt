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
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Flip
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.MovieCreation
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.domain.model.AspectRatioOption
import com.example.domain.model.CameraMovement
import com.example.domain.model.CharacterAction
import com.example.domain.model.CharacterProfile
import com.example.domain.model.ClipType
import com.example.domain.model.FacialExpression
import com.example.domain.model.Keyframe2D
import com.example.domain.model.Layer2DItem
import com.example.domain.model.StudioLanguage
import com.example.domain.model.TextAnimationStyle
import com.example.domain.model.TimelineClip
import com.example.domain.model.TransitionType
import com.example.domain.model.VideoProject
import com.example.localization.LocalizedStrings
import com.example.ui.components.LiveClipPreviewCanvas
import com.example.ui.components.StudioClipboardHelper
import com.example.ui.components.StudioTopBar

@Composable
fun Studio2DScreen(
    project: VideoProject,
    selectedClipIndex: Int,
    characters: List<CharacterProfile>,
    uiLanguage: StudioLanguage = project.language,
    onBack: () -> Unit,
    onSelectClip: (Int) -> Unit,
    onAdd2DClip: (TimelineClip) -> Unit,
    onUpdateClip: ((TimelineClip) -> TimelineClip) -> Unit,
    onUpdateAspectRatio: (AspectRatioOption) -> Unit,
    onImportBackdrop: (Uri) -> Unit,
    onImportCustomCharacterImage: (Uri, (String) -> Unit) -> Unit,
    onSpeakText: (String) -> Unit = {},
    onExport: () -> Unit
) {
    val context = LocalContext.current
    val strings = LocalizedStrings.get(uiLanguage)
    val clip = project.clips.getOrElse(selectedClipIndex) {
        project.clips.firstOrNull() ?: TimelineClip(title = "2D Scene 1", clipType = ClipType.SCENE_2D)
    }
    var selectedLayerIndex by remember(clip.id) { mutableIntStateOf(0) }
    val activeLayer = clip.layers2D.getOrNull(selectedLayerIndex)

    val backdropPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri -> if (uri != null) onImportBackdrop(uri) }

    val customCharPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            onImportCustomCharacterImage(uri) { path ->
                onUpdateClip { c ->
                    c.copy(
                        clipType = ClipType.SCENE_2D,
                        layers2D = c.layers2D + Layer2DItem(
                            name = "Custom Character",
                            customImageUri = path,
                            x = 0.5f,
                            y = 0.65f
                        )
                    )
                }
            }
        }
    }

    Scaffold(
        topBar = {
            StudioTopBar(
                title = strings.studio2dTitle,
                subtitle = "${project.name} • 2D Engine",
                onBack = onBack,
                onExportClick = onExport
            )
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item {
                LiveClipPreviewCanvas(
                    clip = clip,
                    aspectRatio = project.aspectRatio,
                    language = uiLanguage,
                    subtitles = project.subtitles,
                    allClips = project.clips,
                    defaultFullSequence = project.clips.size > 1,
                    onSpeakText = onSpeakText
                )
            }

            // Scene Tabs
            item {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    LazyRow(
                        modifier = Modifier.weight(1f),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        itemsIndexed(project.clips) { idx, c ->
                            FilterChip(
                                selected = idx == selectedClipIndex,
                                onClick = { onSelectClip(idx) },
                                label = { Text("${idx + 1}. ${c.title.take(14)}") }
                            )
                        }
                    }
                    OutlinedButton(
                        onClick = {
                            onAdd2DClip(
                                TimelineClip(
                                    title = "2D Scene ${project.clips.size + 1}",
                                    clipType = ClipType.SCENE_2D,
                                    bundledBackdropKey = "fantasy",
                                    layers2D = listOf(Layer2DItem(name = "Aarav", action = CharacterAction.WALK))
                                )
                            )
                        },
                        modifier = Modifier.testTag("add_2d_scene_button")
                    ) {
                        Icon(Icons.Default.Add, contentDescription = "Add 2D scene", modifier = Modifier.size(16.dp))
                        Text("Scene")
                    }
                }
            }

            // Scene Duration & Aspect Ratio
            item {
                Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Scene Duration & Aspect Ratio", style = MaterialTheme.typography.titleMedium)
                        Text(
                            text = "Duration: ${String.format("%.1fs", clip.durationMs / 1000f)}",
                            style = MaterialTheme.typography.labelSmall
                        )
                        Slider(
                            value = clip.durationMs.toFloat(),
                            onValueChange = { ms ->
                                onUpdateClip { it.copy(durationMs = ms.toLong(), trimEndMs = it.trimStartMs + ms.toLong()) }
                            },
                            valueRange = 1000f..15000f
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

            // Background Selection
            item {
                val backdropOptions = listOf(
                    "village" to strings.backdropVillage,
                    "park" to strings.backdropPark,
                    "fantasy" to strings.backdropFantasy,
                    "night" to strings.backdropNight,
                    "city" to strings.backdropCity,
                    "room" to strings.backdropRoom,
                    "studio" to strings.backdropStudio
                )
                Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(strings.backdropSectionTitle, style = MaterialTheme.typography.titleMedium)
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(backdropOptions) { (key, label) ->
                                FilterChip(
                                    selected = clip.bundledBackdropKey == key && clip.mediaUri == null,
                                    onClick = { onUpdateClip { it.copy(bundledBackdropKey = key, mediaUri = null, clipType = ClipType.SCENE_2D) } },
                                    label = { Text(label) }
                                )
                            }
                            item {
                                OutlinedButton(
                                    onClick = {
                                        backdropPicker.launch(
                                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                        )
                                    }
                                ) {
                                    Icon(Icons.Default.Image, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Upload BG")
                                }
                            }
                        }
                    }
                }
            }

            // Layers & Characters
            item {
                Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Character Layers (${clip.layers2D.size})", style = MaterialTheme.typography.titleMedium)
                            OutlinedButton(
                                onClick = {
                                    customCharPicker.launch(
                                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                    )
                                }
                            ) {
                                Icon(Icons.Default.PersonAdd, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Upload Sprite")
                            }
                        }

                        Text("Add from Consistent Character Library:", style = MaterialTheme.typography.labelSmall)
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(characters, key = { it.id }) { ch ->
                                OutlinedButton(
                                    onClick = {
                                        onUpdateClip { c ->
                                            c.copy(
                                                clipType = ClipType.SCENE_2D,
                                                layers2D = c.layers2D + Layer2DItem(
                                                    name = ch.name,
                                                    characterId = ch.id,
                                                    customImageUri = ch.referenceImageUri,
                                                    skinColorHex = ch.skinColorHex,
                                                    outfitColorHex = ch.primaryColorHex,
                                                    hairColorHex = ch.hairColorHex,
                                                    headScale = ch.headScale,
                                                    bodyWidthScale = ch.bodyWidthScale,
                                                    scale = ch.proportionsScale,
                                                    x = 0.5f,
                                                    y = 0.68f,
                                                    action = CharacterAction.IDLE,
                                                    expression = FacialExpression.HAPPY
                                                )
                                            )
                                        }
                                        selectedLayerIndex = clip.layers2D.size
                                    }
                                ) {
                                    Text("+ ${ch.name}")
                                }
                            }
                        }

                        if (clip.layers2D.isNotEmpty()) {
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                itemsIndexed(clip.layers2D) { lIdx, layer ->
                                    FilterChip(
                                        selected = lIdx == selectedLayerIndex,
                                        onClick = { selectedLayerIndex = lIdx },
                                        label = { Text(layer.name) }
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Active Layer Pose, Action, Expression & Keyframes
            if (activeLayer != null) {
                item {
                    fun updateActiveLayer(transform: (Layer2DItem) -> Layer2DItem) {
                        onUpdateClip { c ->
                            val list = c.layers2D.toMutableList()
                            if (selectedLayerIndex in list.indices) {
                                list[selectedLayerIndex] = transform(list[selectedLayerIndex])
                            }
                            c.copy(layers2D = list)
                        }
                    }

                    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("Editing Layer: ${activeLayer.name}", style = MaterialTheme.typography.titleMedium)
                                Row {
                                    IconButton(onClick = { updateActiveLayer { it.copy(flipHorizontal = !it.flipHorizontal) } }) {
                                        Icon(Icons.Default.Flip, contentDescription = "Flip character")
                                    }
                                    IconButton(onClick = {
                                        onUpdateClip { c ->
                                            c.copy(layers2D = c.layers2D.filterIndexed { i, _ -> i != selectedLayerIndex })
                                        }
                                        selectedLayerIndex = 0
                                    }) {
                                        Icon(Icons.Default.Delete, contentDescription = "Remove layer")
                                    }
                                }
                            }

                            Text("Action", style = MaterialTheme.typography.labelLarge)
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                items(CharacterAction.entries) { act ->
                                    FilterChip(
                                        selected = activeLayer.action == act,
                                        onClick = { updateActiveLayer { it.copy(action = act) } },
                                        label = { Text(act.label) }
                                    )
                                }
                            }

                            Text("Facial Expression", style = MaterialTheme.typography.labelLarge)
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                items(FacialExpression.entries) { exp ->
                                    FilterChip(
                                        selected = activeLayer.expression == exp,
                                        onClick = { updateActiveLayer { it.copy(expression = exp) } },
                                        label = { Text(exp.label) }
                                    )
                                }
                            }

                            Text("Horizontal X: ${(activeLayer.x * 100).toInt()}%", style = MaterialTheme.typography.labelSmall)
                            Slider(
                                value = activeLayer.x,
                                onValueChange = { nx -> updateActiveLayer { it.copy(x = nx) } },
                                valueRange = 0.08f..0.92f
                            )
                            Text("Vertical Y: ${(activeLayer.y * 100).toInt()}%", style = MaterialTheme.typography.labelSmall)
                            Slider(
                                value = activeLayer.y,
                                onValueChange = { ny -> updateActiveLayer { it.copy(y = ny) } },
                                valueRange = 0.25f..0.92f
                            )
                            Text("Scale: ${String.format("%.2fx", activeLayer.scale)}", style = MaterialTheme.typography.labelSmall)
                            Slider(
                                value = activeLayer.scale,
                                onValueChange = { ns -> updateActiveLayer { it.copy(scale = ns) } },
                                valueRange = 0.4f..2.0f
                            )

                            Text("Keyframes (${activeLayer.keyframes.size})", style = MaterialTheme.typography.labelLarge)
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                listOf(0f to "Start 0%", 0.5f to "Mid 50%", 1f to "End 100%").forEach { (frac, label) ->
                                    Button(
                                        onClick = {
                                            updateActiveLayer { layer ->
                                                val kf = Keyframe2D(
                                                    timeFraction = frac,
                                                    x = layer.x,
                                                    y = layer.y,
                                                    scale = layer.scale,
                                                    rotationDeg = layer.rotationDeg,
                                                    action = layer.action,
                                                    expression = layer.expression
                                                )
                                                val filtered = layer.keyframes.filterNot { kotlin.math.abs(it.timeFraction - frac) < 0.05f }
                                                layer.copy(keyframes = (filtered + kf).sortedBy { it.timeFraction })
                                            }
                                        },
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Icon(Icons.Default.Key, contentDescription = null, modifier = Modifier.size(14.dp))
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text(label, maxLines = 1)
                                    }
                                }
                            }
                            if (activeLayer.keyframes.isNotEmpty()) {
                                OutlinedButton(onClick = { updateActiveLayer { it.copy(keyframes = emptyList()) } }) {
                                    Text("Clear Keyframes")
                                }
                            }
                        }
                    }
                }
            }

            // Camera Movement, Transition & Text Overlay
            item {
                Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("Camera, Transition & Title Text", style = MaterialTheme.typography.titleMedium)
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            items(CameraMovement.entries) { cam ->
                                FilterChip(
                                    selected = clip.cameraMovement == cam,
                                    onClick = { onUpdateClip { it.copy(cameraMovement = cam) } },
                                    label = { Text(cam.label) }
                                )
                            }
                        }
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            items(TransitionType.entries) { tr ->
                                FilterChip(
                                    selected = clip.transition == tr,
                                    onClick = { onUpdateClip { it.copy(transition = tr) } },
                                    label = { Text(tr.label) }
                                )
                            }
                        }
                        OutlinedTextField(
                            value = clip.speechBubbleText,
                            onValueChange = { bubble -> onUpdateClip { it.copy(speechBubbleText = bubble) } },
                            label = { Text(strings.speechBubbleLabel) },
                            trailingIcon = {
                                IconButton(onClick = {
                                    val pasted = StudioClipboardHelper.pasteText(context)
                                    if (!pasted.isNullOrBlank()) {
                                        onUpdateClip { it.copy(speechBubbleText = pasted.take(120)) }
                                    }
                                }) {
                                    Icon(Icons.Default.ContentPaste, contentDescription = strings.pasteLabel)
                                }
                            },
                            maxLines = 2,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("speech_bubble_input")
                        )
                        OutlinedTextField(
                            value = clip.overlayText,
                            onValueChange = { txt -> onUpdateClip { it.copy(overlayText = txt) } },
                            label = { Text("Scene Title / Overlay Text") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            items(TextAnimationStyle.entries) { st ->
                                FilterChip(
                                    selected = clip.textAnimation == st,
                                    onClick = { onUpdateClip { it.copy(textAnimation = st) } },
                                    label = { Text(st.label) }
                                )
                            }
                        }
                    }
                }
            }

            item {
                Button(
                    onClick = onExport,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("studio2d_export_cta")
                ) {
                    Icon(Icons.Default.MovieCreation, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(strings.renderExportCta)
                }
            }
        }
    }
}
