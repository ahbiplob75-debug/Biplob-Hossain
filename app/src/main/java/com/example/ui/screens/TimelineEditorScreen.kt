package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.CallSplit
import androidx.compose.material.icons.automirrored.filled.Redo
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ClosedCaption
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Merge
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.domain.model.TimelineClip
import com.example.domain.model.VideoProject
import com.example.ui.components.LiveClipPreviewCanvas
import com.example.ui.components.StudioTopBar
import com.example.ui.navigation.StudioRoute

@Composable
fun TimelineEditorScreen(
    project: VideoProject,
    selectedClipIndex: Int,
    canUndo: Boolean,
    canRedo: Boolean,
    onBack: () -> Unit,
    onSelectClip: (Int) -> Unit,
    onUndo: () -> Unit,
    onRedo: () -> Unit,
    onSplitClip: () -> Unit,
    onMergeWithNext: () -> Unit,
    onMoveClip: (Int, Int) -> Unit,
    onDeleteClip: (Int) -> Unit,
    onUpdateClip: ((TimelineClip) -> TimelineClip) -> Unit,
    onImportPhoto: (Uri) -> Unit,
    onNavigate: (StudioRoute) -> Unit
) {
    val activeClip = project.clips.getOrElse(selectedClipIndex) {
        project.clips.firstOrNull() ?: TimelineClip(title = "Empty Clip")
    }
    val offsetMs = project.clips.take(selectedClipIndex).sumOf {
        (it.durationMs / it.speed.coerceAtLeast(0.25f)).toLong()
    }

    val photoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri -> if (uri != null) onImportPhoto(uri) }

    Scaffold(
        topBar = {
            StudioTopBar(
                title = "Multi-Track Timeline",
                subtitle = "${project.name} • ${(project.totalDurationMs / 1000f).let { String.format("%.1fs", it) }} total",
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
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                LiveClipPreviewCanvas(
                    clip = activeClip,
                    aspectRatio = project.aspectRatio,
                    language = project.language,
                    subtitles = project.subtitles,
                    clipStartOffsetMs = offsetMs,
                    allClips = project.clips
                )
            }

            // Undo / Redo + Quick Track Toolbar
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row {
                        IconButton(
                            onClick = onUndo,
                            enabled = canUndo,
                            modifier = Modifier.testTag("timeline_undo_button")
                        ) {
                            Icon(Icons.AutoMirrored.Filled.Undo, contentDescription = "Undo")
                        }
                        IconButton(
                            onClick = onRedo,
                            enabled = canRedo,
                            modifier = Modifier.testTag("timeline_redo_button")
                        ) {
                            Icon(Icons.AutoMirrored.Filled.Redo, contentDescription = "Redo")
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = {
                                photoPicker.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                )
                            }
                        ) {
                            Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Add Media")
                        }
                        Button(
                            onClick = { onNavigate(StudioRoute.ExportScreen) },
                            modifier = Modifier.testTag("timeline_export_button")
                        ) {
                            Text("Export MP4")
                        }
                    }
                }
            }

            // Track 1: Video / 2D / 3D / Image Clips
            item {
                Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Track 1 • Visual / Animation Clips (${project.clips.size})", style = MaterialTheme.typography.labelLarge)
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            itemsIndexed(project.clips) { idx, c ->
                                val selected = idx == selectedClipIndex
                                Box(
                                    modifier = Modifier
                                        .width(148.dp)
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(
                                            if (selected) MaterialTheme.colorScheme.primaryContainer
                                            else MaterialTheme.colorScheme.surface
                                        )
                                        .border(
                                            width = if (selected) 2.dp else 1.dp,
                                            color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
                                            shape = RoundedCornerShape(12.dp)
                                        )
                                        .clickable { onSelectClip(idx) }
                                        .padding(10.dp)
                                ) {
                                    Column {
                                        Text(
                                            text = "${idx + 1}. ${c.title}",
                                            style = MaterialTheme.typography.labelLarge,
                                            maxLines = 1
                                        )
                                        Text(
                                            text = "${c.clipType.name} • ${(c.durationMs / 1000f)}s • ${c.speed}x",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Track 2 & 3: Audio + Subtitles summary strips
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(14.dp))
                            .clickable { onNavigate(StudioRoute.VoiceAudioStudio) }
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(Icons.Default.GraphicEq, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            Column {
                                Text("Audio Track", style = MaterialTheme.typography.labelLarge)
                                Text("${project.audioTracks.size} clips", style = MaterialTheme.typography.labelSmall)
                            }
                        }
                    }
                    Card(
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(14.dp))
                            .clickable { onNavigate(StudioRoute.SubtitleEditor) }
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(Icons.Default.ClosedCaption, contentDescription = null, tint = MaterialTheme.colorScheme.secondary)
                            Column {
                                Text("Subtitle Track", style = MaterialTheme.typography.labelLarge)
                                Text("${project.subtitles.size} cues", style = MaterialTheme.typography.labelSmall)
                            }
                        }
                    }
                }
            }

            // Cut, Trim, Split, Merge, Reorder, Speed Controls for Selected Clip
            item {
                Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("Clip Tools: ${activeClip.title}", style = MaterialTheme.typography.titleMedium)

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedButton(
                                onClick = onSplitClip,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("split_clip_button")
                            ) {
                                Icon(Icons.AutoMirrored.Filled.CallSplit, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Split")
                            }
                            OutlinedButton(
                                onClick = onMergeWithNext,
                                enabled = selectedClipIndex < project.clips.lastIndex,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("merge_clip_button")
                            ) {
                                Icon(Icons.Default.Merge, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Merge")
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row {
                                IconButton(
                                    onClick = { onMoveClip(selectedClipIndex, -1) },
                                    enabled = selectedClipIndex > 0
                                ) {
                                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Move clip left")
                                }
                                IconButton(
                                    onClick = { onMoveClip(selectedClipIndex, 1) },
                                    enabled = selectedClipIndex < project.clips.lastIndex
                                ) {
                                    Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = "Move clip right")
                                }
                            }
                            IconButton(
                                onClick = { onDeleteClip(selectedClipIndex) },
                                enabled = project.clips.size > 1
                            ) {
                                Icon(Icons.Default.Delete, contentDescription = "Delete clip")
                            }
                        }

                        Text(
                            text = "Trim Duration: ${(activeClip.durationMs / 1000f).let { String.format("%.1fs", it) }}",
                            style = MaterialTheme.typography.labelSmall
                        )
                        Slider(
                            value = activeClip.durationMs.toFloat(),
                            onValueChange = { ms ->
                                onUpdateClip { it.copy(durationMs = ms.toLong(), trimEndMs = it.trimStartMs + ms.toLong()) }
                            },
                            valueRange = 1000f..15000f
                        )

                        Text(
                            text = "Playback Speed: ${String.format("%.2fx", activeClip.speed)}",
                            style = MaterialTheme.typography.labelSmall
                        )
                        Slider(
                            value = activeClip.speed,
                            onValueChange = { sp -> onUpdateClip { it.copy(speed = sp) } },
                            valueRange = 0.5f..2.0f
                        )
                    }
                }
            }
        }
    }
}
