package com.example.ui.screens

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AudioFile
import androidx.compose.material.icons.filled.AutoStories
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.RecordVoiceOver
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.VolumeOff
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.domain.model.AudioKind
import com.example.domain.model.AudioTrackItem
import com.example.domain.model.StudioLanguage
import com.example.domain.model.VideoProject
import com.example.engine.TtsLanguageStatus
import com.example.ui.components.LanguageSelectorRow
import com.example.ui.components.StudioClipboardHelper
import com.example.ui.components.StudioTopBar

@Composable
fun VoiceAudioScreen(
    project: VideoProject,
    ttsStatusMap: Map<StudioLanguage, TtsLanguageStatus>,
    isRecording: Boolean,
    onBack: () -> Unit,
    onRefreshTts: () -> Unit,
    onPreviewTts: (String, StudioLanguage, Float, Float, String?) -> Unit,
    onSynthesizeTts: (String, StudioLanguage, Float, Float, String?) -> Unit,
    onToggleRecording: () -> Unit,
    onImportAudio: (Uri) -> Unit,
    onAddBuiltinAudio: (String, AudioKind) -> Unit,
    onPlayFile: (String) -> Unit,
    onStopPlayback: () -> Unit,
    onUpdateTrack: (String, (AudioTrackItem) -> AudioTrackItem) -> Unit,
    onDeleteTrack: (String) -> Unit,
    onShowToast: (String) -> Unit = {}
) {
    val context = LocalContext.current
    var ttsLanguage by remember(project.id) { mutableStateOf(project.language) }
    var selectedVoiceName by remember(ttsLanguage) { mutableStateOf<String?>(null) }
    var ttsText by remember(project.id) {
        mutableStateOf(
            project.storyData.scenes.firstOrNull()?.narration?.ifBlank {
                "Welcome to Creative AI Studio!"
            } ?: "Welcome to Creative AI Studio!"
        )
    }
    var pitch by remember { mutableFloatStateOf(1.0f) }
    var rate by remember { mutableFloatStateOf(1.0f) }
    var micPermissionError by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(Unit) { onRefreshTts() }

    val micLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            micPermissionError = null
            onToggleRecording()
        } else {
            micPermissionError = "Microphone permission is needed only to record your voiceover."
        }
    }

    val audioPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri -> if (uri != null) onImportAudio(uri) }

    val langStatus = ttsStatusMap[ttsLanguage]

    Scaffold(
        topBar = {
            StudioTopBar(
                title = "Voice, TTS & Audio Studio",
                subtitle = "Offline Bengali / English / Hindi Voices & Mix",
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
            // Text-to-Speech Section
            item {
                Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("Offline Text-to-Speech (Android TTS)", style = MaterialTheme.typography.titleMedium)
                        LanguageSelectorRow(
                            selectedLanguage = ttsLanguage,
                            onSelect = { ttsLanguage = it }
                        )

                        val availMsg = when {
                            langStatus == null -> "Checking device voice packs..."
                            langStatus.isAvailableOnDevice ->
                                "${ttsLanguage.englishName} TTS available (${langStatus.installedVoicesCount} voices on device)."
                            else ->
                                "${ttsLanguage.englishName} voice pack is not installed on this device. Install via Android TTS Settings or record voice directly."
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = availMsg,
                                style = MaterialTheme.typography.bodyMedium,
                                color = if (langStatus?.isAvailableOnDevice == true) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.error
                                },
                                modifier = Modifier.weight(1f)
                            )
                            if (langStatus?.isAvailableOnDevice == false) {
                                TextButton(onClick = {
                                    runCatching {
                                        context.startActivity(Intent("com.android.settings.TTS_SETTINGS"))
                                    }
                                }) {
                                    Text("TTS Settings")
                                }
                            }
                        }

                        if (!langStatus?.voices.isNullOrEmpty()) {
                            Text("Select Voice:", style = MaterialTheme.typography.labelLarge)
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                item {
                                    FilterChip(
                                        selected = selectedVoiceName == null,
                                        onClick = { selectedVoiceName = null },
                                        label = { Text("System Default") }
                                    )
                                }
                                items(langStatus!!.voices, key = { it.name }) { voice ->
                                    FilterChip(
                                        selected = selectedVoiceName == voice.name,
                                        onClick = { selectedVoiceName = voice.name },
                                        label = { Text(voice.displayLabel) }
                                    )
                                }
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            TextButton(
                                onClick = {
                                    val pasted = StudioClipboardHelper.pasteText(context)
                                    if (!pasted.isNullOrBlank()) {
                                        ttsText = pasted
                                        onShowToast("Pasted text into Voice Narration.")
                                    } else {
                                        onShowToast("Clipboard is empty.")
                                    }
                                },
                                modifier = Modifier.testTag("tts_paste_button")
                            ) {
                                Icon(Icons.Default.ContentPaste, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Paste")
                            }
                            TextButton(
                                onClick = {
                                    if (StudioClipboardHelper.copyText(context, "Narration", ttsText)) {
                                        onShowToast("Copied narration text.")
                                    }
                                }
                            ) {
                                Icon(Icons.Default.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Copy")
                            }
                            val storyFull = project.storyData.fullScript.ifBlank { project.storyData.idea }
                            if (storyFull.isNotBlank()) {
                                TextButton(
                                    onClick = {
                                        ttsText = storyFull
                                        onShowToast("Loaded story script into TTS.")
                                    }
                                ) {
                                    Icon(Icons.Default.AutoStories, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("From Story")
                                }
                            }
                        }

                        OutlinedTextField(
                            value = ttsText,
                            onValueChange = { ttsText = it },
                            label = { Text("Narration or Dialogue Text") },
                            minLines = 3,
                            maxLines = 7,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("tts_text_input")
                        )

                        Text("Pitch: ${String.format("%.2f", pitch)} • Speed: ${String.format("%.2f", rate)}", style = MaterialTheme.typography.labelSmall)
                        Slider(value = pitch, onValueChange = { pitch = it }, valueRange = 0.6f..1.6f)
                        Slider(value = rate, onValueChange = { rate = it }, valueRange = 0.6f..1.6f)

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedButton(
                                onClick = { onPreviewTts(ttsText, ttsLanguage, pitch, rate, selectedVoiceName) },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("tts_preview_button")
                            ) {
                                Icon(Icons.Default.RecordVoiceOver, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Speak")
                            }
                            Button(
                                onClick = { onSynthesizeTts(ttsText, ttsLanguage, pitch, rate, selectedVoiceName) },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("tts_add_timeline_button")
                            ) {
                                Text("Add to Timeline")
                            }
                        }
                    }
                }
            }

            // Voice Recording & Media Import
            item {
                Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("Record Voiceover & Import Audio", style = MaterialTheme.typography.titleMedium)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Button(
                                onClick = {
                                    val granted = ContextCompat.checkSelfPermission(
                                        context,
                                        Manifest.permission.RECORD_AUDIO
                                    ) == PackageManager.PERMISSION_GRANTED
                                    if (granted) {
                                        onToggleRecording()
                                    } else {
                                        micLauncher.launch(Manifest.permission.RECORD_AUDIO)
                                    }
                                },
                                colors = if (isRecording) {
                                    ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                                } else {
                                    ButtonDefaults.buttonColors()
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("record_voice_button")
                            ) {
                                Icon(if (isRecording) Icons.Default.Stop else Icons.Default.Mic, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(if (isRecording) "Stop Recording" else "Record Voice")
                            }
                            OutlinedButton(
                                onClick = { audioPicker.launch(arrayOf("audio/*")) },
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Default.AudioFile, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Import Audio")
                            }
                        }
                        if (micPermissionError != null) {
                            Text(micPermissionError!!, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.error)
                        }

                        Text("Copyright-Safe Built-In Music & SFX (Generated Locally):", style = MaterialTheme.typography.labelSmall)
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(
                                listOf(
                                    "Warm Village Flute" to AudioKind.MUSIC,
                                    "Fantasy Chime" to AudioKind.MUSIC,
                                    "Suspense Drone" to AudioKind.MUSIC,
                                    "Sparkle SFX" to AudioKind.SFX
                                )
                            ) { (preset, kind) ->
                                OutlinedButton(onClick = { onAddBuiltinAudio(preset, kind) }) {
                                    Icon(Icons.Default.MusicNote, contentDescription = null, modifier = Modifier.size(14.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(preset)
                                }
                            }
                        }
                    }
                }
            }

            // Audio Timeline Tracks
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Audio Timeline (${project.audioTracks.size})", style = MaterialTheme.typography.titleMedium)
                    TextButton(onClick = onStopPlayback) { Text("Stop All") }
                }
            }

            items(project.audioTracks, key = { it.id }) { track ->
                Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(track.title, style = MaterialTheme.typography.titleMedium)
                                Text(
                                    "${track.kind.label} • Start ${String.format("%.1fs", track.startMs / 1000f)} • ${track.durationMs / 1000f}s",
                                    style = MaterialTheme.typography.labelSmall
                                )
                            }
                            if (!track.sourceUri.isNullOrBlank()) {
                                IconButton(onClick = { onPlayFile(track.sourceUri) }) {
                                    Icon(Icons.Default.PlayArrow, contentDescription = "Play track")
                                }
                            }
                            IconButton(onClick = {
                                onUpdateTrack(track.id) { it.copy(isMuted = !it.isMuted) }
                            }) {
                                Icon(
                                    if (track.isMuted) Icons.Default.VolumeOff else Icons.Default.VolumeUp,
                                    contentDescription = "Mute toggle"
                                )
                            }
                            IconButton(onClick = { onDeleteTrack(track.id) }) {
                                Icon(Icons.Default.Delete, contentDescription = "Delete audio track")
                            }
                        }
                        Text("Volume: ${(track.volume * 100).toInt()}%", style = MaterialTheme.typography.labelSmall)
                        Slider(
                            value = track.volume,
                            onValueChange = { v -> onUpdateTrack(track.id) { it.copy(volume = v) } },
                            valueRange = 0f..1f
                        )
                        Text("Start Time Offset: ${String.format("%.1fs", track.startMs / 1000f)}", style = MaterialTheme.typography.labelSmall)
                        Slider(
                            value = track.startMs.toFloat(),
                            onValueChange = { ms -> onUpdateTrack(track.id) { it.copy(startMs = ms.toLong()) } },
                            valueRange = 0f..project.totalDurationMs.coerceAtLeast(5000L).toFloat()
                        )
                    }
                }
            }
        }
    }
}
