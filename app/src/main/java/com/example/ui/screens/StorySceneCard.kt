package com.example.ui.screens

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import coil.compose.rememberAsyncImagePainter
import com.example.domain.model.StoryboardScene
import com.example.domain.model.StudioLanguage
import com.example.localization.LocalizedStrings
import com.example.ui.SceneImageUiState
import com.example.ui.components.StudioClipboardHelper
import java.io.File

@Composable
fun StorySceneCard(
    scene: StoryboardScene,
    index: Int,
    totalScenes: Int,
    isHybridOnline: Boolean,
    imageGenUiState: SceneImageUiState,
    uiLanguage: StudioLanguage = StudioLanguage.BENGALI,
    onUpdateScene: (StoryboardScene) -> Unit,
    onMoveUp: () -> Unit,
    onMoveDown: () -> Unit,
    onDeleteScene: () -> Unit,
    onUploadPhotoClick: () -> Unit,
    onGenerateAiImageClick: () -> Unit,
    onShowToast: (String) -> Unit
) {
    val context = LocalContext.current
    val strings = LocalizedStrings.get(uiLanguage)

    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Scene ${scene.sceneNumber} • ${scene.durationSec}s",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary
                    )
                    if (scene.characterNames.isNotEmpty()) {
                        Text(
                            text = "Cast: ${scene.characterNames.joinToString(", ")}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.secondary
                        )
                    }
                }
                Row {
                    IconButton(
                        onClick = {
                            val formatted = buildString {
                                appendLine("Scene ${scene.sceneNumber}: ${scene.title}")
                                if (scene.narration.isNotBlank()) appendLine("Narration: ${scene.narration}")
                                if (scene.dialogue.isNotBlank()) appendLine("Dialogue: ${scene.dialogue}")
                                if (scene.visualPrompt.isNotBlank()) appendLine("Visual Prompt: ${scene.visualPrompt}")
                            }.trim()
                            if (StudioClipboardHelper.copyText(context, "Scene ${scene.sceneNumber}", formatted)) {
                                onShowToast("Copied Scene ${scene.sceneNumber} text.")
                            }
                        },
                        modifier = Modifier.testTag("scene_copy_$index")
                    ) {
                        Icon(Icons.Default.ContentCopy, contentDescription = "Copy scene text")
                    }
                    IconButton(
                        onClick = onMoveUp,
                        enabled = index > 0,
                        modifier = Modifier.testTag("scene_move_up_$index")
                    ) {
                        Icon(Icons.Default.ArrowUpward, contentDescription = "Move scene up")
                    }
                    IconButton(
                        onClick = onMoveDown,
                        enabled = index < totalScenes - 1,
                        modifier = Modifier.testTag("scene_move_down_$index")
                    ) {
                        Icon(Icons.Default.ArrowDownward, contentDescription = "Move scene down")
                    }
                    IconButton(
                        onClick = onDeleteScene,
                        enabled = totalScenes > 1,
                        modifier = Modifier.testTag("scene_delete_$index")
                    ) {
                        Icon(Icons.Default.Delete, contentDescription = "Delete scene")
                    }
                }
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Duration: ${scene.durationSec}s", style = MaterialTheme.typography.labelSmall)
                Spacer(modifier = Modifier.width(8.dp))
                Slider(
                    value = scene.durationSec.toFloat(),
                    onValueChange = { onUpdateScene(scene.copy(durationSec = it.toInt().coerceIn(2, 15))) },
                    valueRange = 2f..15f,
                    modifier = Modifier.weight(1f)
                )
            }

            OutlinedTextField(
                value = scene.title,
                onValueChange = { onUpdateScene(scene.copy(title = it)) },
                label = { Text("Scene Title") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                value = scene.narration,
                onValueChange = { onUpdateScene(scene.copy(narration = it)) },
                label = { Text("Narration") },
                trailingIcon = {
                    IconButton(onClick = {
                        val pasted = StudioClipboardHelper.pasteText(context)
                        if (pasted != null) {
                            onUpdateScene(scene.copy(narration = pasted))
                            onShowToast("Pasted into Narration.")
                        } else {
                            onShowToast("Clipboard is empty.")
                        }
                    }) {
                        Icon(Icons.Default.ContentPaste, contentDescription = "Paste narration")
                    }
                },
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                value = scene.dialogue,
                onValueChange = { onUpdateScene(scene.copy(dialogue = it)) },
                label = { Text("Dialogue") },
                trailingIcon = {
                    IconButton(onClick = {
                        val pasted = StudioClipboardHelper.pasteText(context)
                        if (pasted != null) {
                            onUpdateScene(scene.copy(dialogue = pasted))
                            onShowToast("Pasted into Dialogue.")
                        } else {
                            onShowToast("Clipboard is empty.")
                        }
                    }) {
                        Icon(Icons.Default.ContentPaste, contentDescription = "Paste dialogue")
                    }
                },
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                value = scene.visualPrompt,
                onValueChange = { onUpdateScene(scene.copy(visualPrompt = it)) },
                label = { Text("Scene Image / Visual Prompt") },
                modifier = Modifier.fillMaxWidth()
            )

            Text(strings.sceneBackdropLabel, style = MaterialTheme.typography.labelSmall)
            val backdropChoices = listOf(
                "village" to strings.backdropVillage,
                "park" to strings.backdropPark,
                "fantasy" to strings.backdropFantasy,
                "night" to strings.backdropNight,
                "city" to strings.backdropCity,
                "room" to strings.backdropRoom,
                "studio" to strings.backdropStudio
            )
            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                items(backdropChoices) { (key, label) ->
                    FilterChip(
                        selected = scene.backdropKey == key,
                        onClick = { onUpdateScene(scene.copy(backdropKey = key)) },
                        label = { Text(label) }
                    )
                }
            }

            if (!scene.imageUri.isNullOrBlank() && File(scene.imageUri).exists()) {
                Image(
                    painter = rememberAsyncImagePainter(File(scene.imageUri)),
                    contentDescription = "Scene ${scene.sceneNumber} artwork",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(140.dp)
                        .clip(RoundedCornerShape(12.dp))
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = onUploadPhotoClick,
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Default.AddPhotoAlternate, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Upload Photo")
                }
                Button(
                    onClick = onGenerateAiImageClick,
                    enabled = isHybridOnline && imageGenUiState !is SceneImageUiState.Loading,
                    modifier = Modifier.weight(1f)
                ) {
                    if (imageGenUiState is SceneImageUiState.Loading && imageGenUiState.sceneId == scene.id) {
                        CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                    } else {
                        Icon(Icons.Default.AutoAwesome, contentDescription = null, modifier = Modifier.size(16.dp))
                    }
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("AI Image")
                }
            }
        }
    }
}
