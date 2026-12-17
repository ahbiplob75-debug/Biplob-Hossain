package com.example.ui.screens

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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Save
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.domain.model.StudioLanguage
import com.example.domain.model.SubtitleCue
import com.example.domain.model.SubtitleFontStyle
import com.example.domain.model.SubtitlePosition
import com.example.domain.model.VideoProject
import com.example.ui.components.LanguageSelectorRow
import com.example.ui.components.StudioClipboardHelper
import com.example.ui.components.StudioTopBar
import com.example.ui.theme.BengaliFontFamily
import com.example.ui.theme.BodyFontFamily
import com.example.ui.theme.DisplayFontFamily
import com.example.ui.theme.HindiFontFamily
import java.util.UUID

@Composable
fun SubtitleEditorScreen(
    project: VideoProject,
    onBack: () -> Unit,
    onAutoGenerate: () -> Unit,
    onAddOrUpdateCue: (SubtitleCue) -> Unit,
    onDeleteCue: (String) -> Unit,
    onShowToast: (String) -> Unit = {}
) {
    val context = LocalContext.current
    var editingCueId by remember { mutableStateOf<String?>(null) }
    var text by remember { mutableStateOf("") }
    var startSec by remember { mutableStateOf("0.0") }
    var endSec by remember { mutableStateOf("3.5") }
    var language by remember(project.id) { mutableStateOf(project.language) }
    var fontStyle by remember { mutableStateOf(SubtitleFontStyle.MODERN_SANS) }
    var fontSizeScale by remember { mutableFloatStateOf(1.0f) }
    var textColorHex by remember { mutableStateOf("#FFFFFF") }
    var bgColorHex by remember { mutableStateOf("#0A0F1A") }
    var position by remember { mutableStateOf(SubtitlePosition.BOTTOM) }

    fun loadCueForEditing(cue: SubtitleCue) {
        editingCueId = cue.id
        text = cue.text
        startSec = String.format("%.1f", cue.startMs / 1000f)
        endSec = String.format("%.1f", cue.endMs / 1000f)
        language = cue.language
        fontStyle = cue.fontStyle
        fontSizeScale = cue.fontSizeScale
        textColorHex = cue.textColorHex
        bgColorHex = cue.bgColorHex
        position = cue.position
    }

    fun resetForm(nextStartMs: Long = 0L) {
        editingCueId = null
        text = ""
        startSec = String.format("%.1f", nextStartMs / 1000f)
        endSec = String.format("%.1f", (nextStartMs + 3500L) / 1000f)
    }

    val previewFontFamily = when (language) {
        StudioLanguage.BENGALI -> BengaliFontFamily
        StudioLanguage.HINDI -> HindiFontFamily
        StudioLanguage.ENGLISH -> when (fontStyle) {
            SubtitleFontStyle.MODERN_SANS -> BodyFontFamily
            SubtitleFontStyle.DISPLAY_BOLD -> DisplayFontFamily
            SubtitleFontStyle.CLASSIC_SERIF -> FontFamily.Serif
        }
    }

    Scaffold(
        topBar = {
            StudioTopBar(
                title = "Subtitle Generator & Editor",
                subtitle = "Bengali, English & Hindi Styled Captions",
                onBack = onBack
            )
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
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
                                text = if (editingCueId == null) "Add Timed Subtitle" else "Editing Subtitle Cue",
                                style = MaterialTheme.typography.titleMedium
                            )
                            if (editingCueId != null) {
                                TextButton(onClick = { resetForm() }) {
                                    Icon(Icons.Default.Close, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("Cancel")
                                }
                            } else {
                                OutlinedButton(
                                    onClick = onAutoGenerate,
                                    modifier = Modifier.testTag("auto_subtitles_button")
                                ) {
                                    Icon(Icons.Default.AutoFixHigh, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("Auto-Sync")
                                }
                            }
                        }

                        LanguageSelectorRow(selectedLanguage = language, onSelect = { language = it })

                        OutlinedTextField(
                            value = text,
                            onValueChange = { text = it },
                            label = { Text("Subtitle Text (Unicode BN/EN/HI)") },
                            trailingIcon = {
                                IconButton(onClick = {
                                    val pasted = StudioClipboardHelper.pasteText(context)
                                    if (!pasted.isNullOrBlank()) {
                                        text = pasted
                                        onShowToast("Pasted into subtitle.")
                                    } else {
                                        onShowToast("Clipboard is empty.")
                                    }
                                }) {
                                    Icon(Icons.Default.ContentPaste, contentDescription = "Paste subtitle")
                                }
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("subtitle_text_input")
                        )

                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(
                                value = startSec,
                                onValueChange = { startSec = it },
                                label = { Text("Start (s)") },
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                            OutlinedTextField(
                                value = endSec,
                                onValueChange = { endSec = it },
                                label = { Text("End (s)") },
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                        }

                        // Position & Font Controls
                        Text("Position", style = MaterialTheme.typography.labelLarge)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            SubtitlePosition.entries.forEach { pos ->
                                FilterChip(
                                    selected = position == pos,
                                    onClick = { position = pos },
                                    label = { Text(pos.label) },
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }

                        Text("Font Style", style = MaterialTheme.typography.labelLarge)
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(SubtitleFontStyle.entries) { st ->
                                FilterChip(
                                    selected = fontStyle == st,
                                    onClick = { fontStyle = st },
                                    label = { Text(st.label) }
                                )
                            }
                        }

                        Text("Caption Size: ${(fontSizeScale * 100).toInt()}%", style = MaterialTheme.typography.labelSmall)
                        Slider(
                            value = fontSizeScale,
                            onValueChange = { fontSizeScale = it },
                            valueRange = 0.75f..1.6f
                        )

                        Text("Text Color", style = MaterialTheme.typography.labelSmall)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf("#FFFFFF" to "White", "#FDE047" to "Yellow", "#22D3EE" to "Cyan", "#FB7185" to "Coral").forEach { (hex, label) ->
                                FilterChip(
                                    selected = textColorHex.equals(hex, true),
                                    onClick = { textColorHex = hex },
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

                        Text("Backdrop Box Color", style = MaterialTheme.typography.labelSmall)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf("#0A0F1A" to "Obsidian", "#1E293B" to "Slate", "#000000" to "Black", "#7C2D12" to "Warm").forEach { (hex, label) ->
                                FilterChip(
                                    selected = bgColorHex.equals(hex, true),
                                    onClick = { bgColorHex = hex },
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

                        // Live Visual Caption Preview
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(92.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(Color(0xFF131A29))
                                .padding(10.dp),
                            contentAlignment = when (position) {
                                SubtitlePosition.TOP -> Alignment.TopCenter
                                SubtitlePosition.CENTER -> Alignment.Center
                                SubtitlePosition.BOTTOM -> Alignment.BottomCenter
                            }
                        ) {
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(Color(android.graphics.Color.parseColor(bgColorHex)).copy(alpha = 0.82f))
                                    .padding(horizontal = 12.dp, vertical = 6.dp)
                            ) {
                                Text(
                                    text = text.ifBlank {
                                        when (language) {
                                            StudioLanguage.BENGALI -> "নমুনা সাবটাইটেল প্রিভিউ"
                                            StudioLanguage.HINDI -> "नमूना उपशीर्षक पूर्वावलोकन"
                                            StudioLanguage.ENGLISH -> "Sample Subtitle Preview"
                                        }
                                    },
                                    color = Color(android.graphics.Color.parseColor(textColorHex)),
                                    fontFamily = previewFontFamily,
                                    fontWeight = if (fontStyle == SubtitleFontStyle.DISPLAY_BOLD) FontWeight.Bold else FontWeight.Medium,
                                    fontSize = (14f * fontSizeScale).sp,
                                    textAlign = TextAlign.Center
                                )
                            }
                        }

                        Button(
                            onClick = {
                                val sMs = ((startSec.toFloatOrNull() ?: 0f) * 1000L).toLong().coerceAtLeast(0L)
                                val eMs = ((endSec.toFloatOrNull() ?: 3f) * 1000L).toLong().coerceAtLeast(sMs + 500L)
                                if (text.isNotBlank()) {
                                    onAddOrUpdateCue(
                                        SubtitleCue(
                                            id = editingCueId ?: UUID.randomUUID().toString(),
                                            startMs = sMs,
                                            endMs = eMs,
                                            text = text.trim(),
                                            language = language,
                                            fontStyle = fontStyle,
                                            fontSizeScale = fontSizeScale,
                                            textColorHex = textColorHex,
                                            bgColorHex = bgColorHex,
                                            position = position
                                        )
                                    )
                                    resetForm(nextStartMs = eMs)
                                }
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("add_subtitle_button")
                        ) {
                            Icon(
                                imageVector = if (editingCueId == null) Icons.Default.Add else Icons.Default.Save,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(if (editingCueId == null) "Add Subtitle Cue" else "Save Subtitle Changes")
                        }
                    }
                }
            }

            item {
                Text("Subtitle Timeline (${project.subtitles.size} cues)", style = MaterialTheme.typography.titleMedium)
            }

            items(project.subtitles, key = { it.id }) { cue ->
                Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "${String.format("%.1fs", cue.startMs / 1000f)} – ${String.format("%.1fs", cue.endMs / 1000f)} • ${cue.language.nativeLabel} • ${cue.position.label}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Text(cue.text, style = MaterialTheme.typography.bodyLarge)
                        }
                        IconButton(
                            onClick = {
                                if (StudioClipboardHelper.copyText(context, "Subtitle", cue.text)) {
                                    onShowToast("Copied subtitle text.")
                                }
                            }
                        ) {
                            Icon(Icons.Default.ContentCopy, contentDescription = "Copy subtitle cue")
                        }
                        IconButton(
                            onClick = { loadCueForEditing(cue) },
                            modifier = Modifier.testTag("edit_subtitle_${cue.id}")
                        ) {
                            Icon(Icons.Default.Edit, contentDescription = "Edit subtitle cue")
                        }
                        IconButton(onClick = {
                            if (editingCueId == cue.id) resetForm()
                            onDeleteCue(cue.id)
                        }) {
                            Icon(Icons.Default.Delete, contentDescription = "Delete subtitle cue")
                        }
                    }
                }
            }
        }
    }
}
