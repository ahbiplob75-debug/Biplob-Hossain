package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.PersonAdd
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
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import coil.compose.rememberAsyncImagePainter
import com.example.domain.model.CharacterProfile
import com.example.ui.components.CharacterAvatarCanvas
import com.example.ui.components.StudioTopBar
import java.io.File
import java.util.UUID

@Composable
fun CharacterLibraryScreen(
    characters: List<CharacterProfile>,
    isHybridOnline: Boolean,
    onBack: (() -> Unit)? = null,
    onSaveCharacter: (CharacterProfile) -> Unit,
    onDeleteCharacter: (String) -> Unit,
    onImportImage: (Uri, (String) -> Unit) -> Unit,
    onGenerateAiCharacter: (String, String, (CharacterProfile?) -> Unit) -> Unit
) {
    var editingId by remember { mutableStateOf<String?>(null) }
    var name by remember { mutableStateOf("") }
    var description by remember { mutableStateOf("") }
    var clothing by remember { mutableStateOf("") }
    var hairstyle by remember { mutableStateOf("") }
    var primaryHex by remember { mutableStateOf("#22D3EE") }
    var skinHex by remember { mutableStateOf("#F2B880") }
    var hairHex by remember { mutableStateOf("#1E293B") }
    var headScale by remember { mutableFloatStateOf(1.0f) }
    var bodyWidthScale by remember { mutableFloatStateOf(1.0f) }
    var proportionsScale by remember { mutableFloatStateOf(1.0f) }
    var refImagePath by remember { mutableStateOf<String?>(null) }
    var aiPrompt by remember { mutableStateOf("") }
    var generatingAi by remember { mutableStateOf(false) }

    fun resetForm() {
        editingId = null
        name = ""
        description = ""
        clothing = ""
        hairstyle = ""
        primaryHex = "#22D3EE"
        skinHex = "#F2B880"
        hairHex = "#1E293B"
        headScale = 1.0f
        bodyWidthScale = 1.0f
        proportionsScale = 1.0f
        refImagePath = null
    }

    fun loadForEditing(ch: CharacterProfile) {
        editingId = ch.id
        name = ch.name
        description = ch.description
        clothing = ch.clothing
        hairstyle = ch.hairstyle
        primaryHex = ch.primaryColorHex
        skinHex = ch.skinColorHex
        hairHex = ch.hairColorHex
        headScale = ch.headScale
        bodyWidthScale = ch.bodyWidthScale
        proportionsScale = ch.proportionsScale
        refImagePath = ch.referenceImageUri
    }

    val picker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            onImportImage(uri) { path -> refImagePath = path }
        }
    }

    val livePreviewProfile = remember(
        editingId, name, primaryHex, skinHex, hairHex, headScale, bodyWidthScale, proportionsScale, refImagePath
    ) {
        CharacterProfile(
            id = editingId ?: "preview",
            name = name.ifBlank { "Preview" },
            description = description,
            clothing = clothing,
            hairstyle = hairstyle,
            primaryColorHex = primaryHex,
            skinColorHex = skinHex,
            hairColorHex = hairHex,
            headScale = headScale,
            bodyWidthScale = bodyWidthScale,
            proportionsScale = proportionsScale,
            referenceImageUri = refImagePath
        )
    }

    Scaffold(
        topBar = {
            StudioTopBar(
                title = "Cartoon Character Creator",
                subtitle = "Consistent Cast & Proportions (${characters.size})",
                onBack = onBack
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
                Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = if (editingId == null) "Create Reusable Character" else "Editing: $name",
                                style = MaterialTheme.typography.titleMedium
                            )
                            if (editingId != null) {
                                TextButton(onClick = { resetForm() }) {
                                    Icon(Icons.Default.Close, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("Cancel")
                                }
                            }
                        }

                        if (isHybridOnline) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                OutlinedTextField(
                                    value = aiPrompt,
                                    onValueChange = { aiPrompt = it },
                                    label = { Text("Optional AI character idea") },
                                    singleLine = true,
                                    modifier = Modifier.weight(1f)
                                )
                                Button(
                                    onClick = {
                                        if (aiPrompt.isNotBlank()) {
                                            generatingAi = true
                                            onGenerateAiCharacter(aiPrompt, "2D Cartoon") {
                                                generatingAi = false
                                                if (it != null) {
                                                    aiPrompt = ""
                                                    loadForEditing(it)
                                                }
                                            }
                                        }
                                    },
                                    enabled = !generatingAi
                                ) {
                                    if (generatingAi) {
                                        CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                                    } else {
                                        Icon(Icons.Default.AutoAwesome, contentDescription = null, modifier = Modifier.size(16.dp))
                                    }
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("AI")
                                }
                            }
                        }

                        Row(
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            CharacterAvatarCanvas(
                                profile = livePreviewProfile,
                                modifier = Modifier.size(96.dp)
                            )
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text("Head Ratio: ${String.format("%.2fx", headScale)}", style = MaterialTheme.typography.labelSmall)
                                Slider(value = headScale, onValueChange = { headScale = it }, valueRange = 0.75f..1.4f)
                                Text("Body Width: ${String.format("%.2fx", bodyWidthScale)}", style = MaterialTheme.typography.labelSmall)
                                Slider(value = bodyWidthScale, onValueChange = { bodyWidthScale = it }, valueRange = 0.75f..1.35f)
                            }
                        }

                        Text("Height Scale: ${String.format("%.2fx", proportionsScale)}", style = MaterialTheme.typography.labelSmall)
                        Slider(value = proportionsScale, onValueChange = { proportionsScale = it }, valueRange = 0.7f..1.35f)

                        OutlinedTextField(
                            value = name,
                            onValueChange = { name = it },
                            label = { Text("Character Name") },
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("character_name_input")
                        )
                        OutlinedTextField(
                            value = description,
                            onValueChange = { description = it },
                            label = { Text("Personality & Face Features") },
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                            value = clothing,
                            onValueChange = { clothing = it },
                            label = { Text("Consistent Clothing / Outfit") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                            value = hairstyle,
                            onValueChange = { hairstyle = it },
                            label = { Text("Hairstyle & Traits") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )

                        Text("Outfit Color", style = MaterialTheme.typography.labelSmall)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf("#22D3EE" to "Cyan", "#F59E0B" to "Amber", "#FB7185" to "Coral", "#34D399" to "Emerald").forEach { (hex, label) ->
                                FilterChip(
                                    selected = primaryHex.equals(hex, true),
                                    onClick = { primaryHex = hex },
                                    leadingIcon = {
                                        Box(
                                            modifier = Modifier
                                                .size(10.dp)
                                                .background(Color(android.graphics.Color.parseColor(hex)), CircleShape)
                                        )
                                    },
                                    label = { Text(label, maxLines = 1) },
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }

                        Text("Skin Tone & Hair Color", style = MaterialTheme.typography.labelSmall)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf("#F2B880" to "Warm", "#D49B6A" to "Tan", "#8D5524" to "Deep").forEach { (hex, label) ->
                                FilterChip(
                                    selected = skinHex.equals(hex, true),
                                    onClick = { skinHex = hex },
                                    leadingIcon = {
                                        Box(
                                            modifier = Modifier
                                                .size(10.dp)
                                                .background(Color(android.graphics.Color.parseColor(hex)), CircleShape)
                                        )
                                    },
                                    label = { Text(label, maxLines = 1) },
                                    modifier = Modifier.weight(1f)
                                )
                            }
                            listOf("#1E293B" to "Black", "#78350F" to "Brown").forEach { (hex, label) ->
                                FilterChip(
                                    selected = hairHex.equals(hex, true),
                                    onClick = { hairHex = hex },
                                    leadingIcon = {
                                        Box(
                                            modifier = Modifier
                                                .size(10.dp)
                                                .background(Color(android.graphics.Color.parseColor(hex)), CircleShape)
                                        )
                                    },
                                    label = { Text(label, maxLines = 1) },
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedButton(
                                onClick = {
                                    picker.launch(
                                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                    )
                                },
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Default.AddPhotoAlternate, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(if (refImagePath != null) "Photo Attached" else "Reference Image")
                            }
                            Button(
                                onClick = {
                                    if (name.isNotBlank()) {
                                        onSaveCharacter(
                                            CharacterProfile(
                                                id = editingId ?: UUID.randomUUID().toString(),
                                                name = name.trim(),
                                                description = description.ifBlank { "Custom studio character" },
                                                clothing = clothing.ifBlank { "Signature outfit" },
                                                hairstyle = hairstyle.ifBlank { "Classic style" },
                                                primaryColorHex = primaryHex,
                                                skinColorHex = skinHex,
                                                hairColorHex = hairHex,
                                                headScale = headScale,
                                                bodyWidthScale = bodyWidthScale,
                                                proportionsScale = proportionsScale,
                                                referenceImageUri = refImagePath
                                            )
                                        )
                                        resetForm()
                                    }
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("save_character_button")
                            ) {
                                Icon(Icons.Default.PersonAdd, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(if (editingId == null) "Save Cast" else "Update Cast")
                            }
                        }
                    }
                }
            }

            item {
                Text("Saved Character Library", style = MaterialTheme.typography.titleMedium)
            }

            items(characters, key = { it.id }) { ch ->
                Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        if (!ch.referenceImageUri.isNullOrBlank() && File(ch.referenceImageUri).exists()) {
                            Image(
                                painter = rememberAsyncImagePainter(File(ch.referenceImageUri)),
                                contentDescription = ch.name,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .size(58.dp)
                                    .clip(RoundedCornerShape(12.dp))
                            )
                        } else {
                            CharacterAvatarCanvas(
                                profile = ch,
                                modifier = Modifier.size(58.dp)
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(ch.name, style = MaterialTheme.typography.titleMedium)
                            Text(
                                text = "${ch.clothing} • ${ch.hairstyle}",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = ch.description,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        IconButton(
                            onClick = { loadForEditing(ch) },
                            modifier = Modifier.testTag("edit_character_${ch.id}")
                        ) {
                            Icon(Icons.Default.Edit, contentDescription = "Edit character")
                        }
                        IconButton(onClick = {
                            if (editingId == ch.id) resetForm()
                            onDeleteCharacter(ch.id)
                        }) {
                            Icon(Icons.Default.Delete, contentDescription = "Delete character")
                        }
                    }
                }
            }
        }
    }
}
