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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.MovieFilter
import androidx.compose.material.icons.filled.VideoLibrary
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.domain.model.AspectRatioOption
import com.example.domain.model.CameraMovement
import com.example.domain.model.ClipType
import com.example.domain.model.ColorFilterPreset
import com.example.domain.model.TimelineClip
import com.example.domain.model.TransitionType
import com.example.domain.model.VideoProject
import com.example.ui.components.LiveClipPreviewCanvas
import com.example.ui.components.StudioTopBar

@Composable
fun RealisticVideoScreen(
    project: VideoProject,
    selectedClipIndex: Int,
    onBack: () -> Unit,
    onImportPhoto: (Uri) -> Unit,
    onCreateImageToVideo: (Uri, CameraMovement, Long, ColorFilterPreset) -> Unit,
    onImportVideo: (Uri) -> Unit,
    onUpdateClip: ((TimelineClip) -> TimelineClip) -> Unit,
    onUpdateAspectRatio: (AspectRatioOption) -> Unit,
    onExport: () -> Unit
) {
    val clip = project.clips.getOrElse(selectedClipIndex) {
        TimelineClip(title = "Cinematic Sequence", clipType = ClipType.PHOTO)
    }
    var i2vMotion by remember { mutableStateOf(CameraMovement.ZOOM_IN) }
    var i2vFilter by remember { mutableStateOf(ColorFilterPreset.WARM_CINEMA) }
    var i2vDurationSec by remember { mutableFloatStateOf(5f) }

    val i2vPhotoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            onCreateImageToVideo(uri, i2vMotion, (i2vDurationSec * 1000L).toLong(), i2vFilter)
        }
    }

    val photoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri -> if (uri != null) onImportPhoto(uri) }

    val videoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri -> if (uri != null) onImportVideo(uri) }

    Scaffold(
        topBar = {
            StudioTopBar(
                title = "Realistic Video Studio",
                subtitle = "Media Import, Color Grading & Motion",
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
                    language = project.language,
                    subtitles = project.subtitles,
                    allClips = project.clips
                )
            }

            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Button(
                        onClick = {
                            photoPicker.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                            )
                        },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("import_photo_clip_button")
                    ) {
                        Icon(Icons.Default.AddPhotoAlternate, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Import Photo")
                    }
                    OutlinedButton(
                        onClick = {
                            videoPicker.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly)
                            )
                        },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("import_video_clip_button")
                    ) {
                        Icon(Icons.Default.VideoLibrary, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Import Video")
                    }
                }
            }

            // Image-to-Video Motion Animator
            item {
                Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Image-to-Video Motion Builder", style = MaterialTheme.typography.titleMedium)
                        Text(
                            text = "Animate any photo locally with cinematic camera motion, color grading, and exact duration.",
                            style = MaterialTheme.typography.bodyMedium
                        )
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            items(CameraMovement.entries.filter { it != CameraMovement.STATIC }) { cam ->
                                FilterChip(
                                    selected = i2vMotion == cam,
                                    onClick = { i2vMotion = cam },
                                    label = { Text(cam.label) }
                                )
                            }
                        }
                        Text("Motion Clip Duration: ${i2vDurationSec.toInt()}s", style = MaterialTheme.typography.labelSmall)
                        Slider(
                            value = i2vDurationSec,
                            onValueChange = { i2vDurationSec = it },
                            valueRange = 2f..12f
                        )
                        Button(
                            onClick = {
                                i2vPhotoPicker.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                )
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("image_to_video_pick_button")
                        ) {
                            Icon(Icons.Default.MovieFilter, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Pick Image & Create Video Clip")
                        }
                    }
                }
            }

            // Aspect Ratio & Active Clip Duration
            item {
                Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Format & Active Clip Duration", style = MaterialTheme.typography.titleMedium)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            AspectRatioOption.entries.forEach { ar ->
                                FilterChip(
                                    selected = project.aspectRatio == ar,
                                    onClick = { onUpdateAspectRatio(ar) },
                                    label = { Text(ar.label.substringBefore(" ")) }
                                )
                            }
                        }
                        Text(
                            text = "Active Clip Duration: ${String.format("%.1fs", clip.durationMs / 1000f)}",
                            style = MaterialTheme.typography.labelSmall
                        )
                        Slider(
                            value = clip.durationMs.toFloat(),
                            onValueChange = { ms ->
                                onUpdateClip { it.copy(durationMs = ms.toLong(), trimEndMs = it.trimStartMs + ms.toLong()) }
                            },
                            valueRange = 1500f..15000f
                        )
                    }
                }
            }

            // Color Correction & Camera Movement
            item {
                Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("Color Correction & Filters", style = MaterialTheme.typography.titleMedium)
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(ColorFilterPreset.entries) { filter ->
                                FilterChip(
                                    selected = clip.colorFilter == filter,
                                    onClick = { onUpdateClip { it.copy(colorFilter = filter) } },
                                    label = { Text(filter.label) }
                                )
                            }
                        }
                        Text("Cinematic Camera Movement", style = MaterialTheme.typography.titleMedium)
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(CameraMovement.entries) { cam ->
                                FilterChip(
                                    selected = clip.cameraMovement == cam,
                                    onClick = { onUpdateClip { it.copy(cameraMovement = cam) } },
                                    label = { Text(cam.label) }
                                )
                            }
                        }
                        Text("Transition Effect", style = MaterialTheme.typography.titleMedium)
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(TransitionType.entries) { tr ->
                                FilterChip(
                                    selected = clip.transition == tr,
                                    onClick = { onUpdateClip { it.copy(transition = tr) } },
                                    label = { Text(tr.label) }
                                )
                            }
                        }
                    }
                }
            }

            // Crop, Resize & Background Chroma Cutout
            item {
                Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Crop, Zoom & Background Cutout", style = MaterialTheme.typography.titleMedium)
                        Text("Crop Zoom: ${String.format("%.2fx", clip.cropZoom)}", style = MaterialTheme.typography.labelSmall)
                        Slider(
                            value = clip.cropZoom,
                            onValueChange = { z -> onUpdateClip { it.copy(cropZoom = z) } },
                            valueRange = 1.0f..2.2f
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Solid-Edge Background Removal", style = MaterialTheme.typography.bodyLarge)
                                Text(
                                    "Removes uniform backdrop color from imported photos locally.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Switch(
                                checked = clip.removeBackgroundChroma,
                                onCheckedChange = { checked ->
                                    onUpdateClip { it.copy(removeBackgroundChroma = checked) }
                                }
                            )
                        }
                        OutlinedTextField(
                            value = clip.overlayText,
                            onValueChange = { txt -> onUpdateClip { it.copy(overlayText = txt) } },
                            label = { Text("Cinematic Title Overlay") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }
        }
    }
}
