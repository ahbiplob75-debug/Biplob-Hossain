package com.example.ui.screens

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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.FileOpen
import androidx.compose.material.icons.filled.Key
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.domain.model.AspectRatioOption
import com.example.domain.model.ClipType
import com.example.domain.model.Keyframe3D
import com.example.domain.model.Mesh3DPreset
import com.example.domain.model.Scene3DObject
import com.example.domain.model.TimelineClip
import com.example.domain.model.VideoProject
import com.example.ui.components.LiveClipPreviewCanvas
import com.example.ui.components.StudioTopBar

@Composable
fun Studio3DScreen(
    project: VideoProject,
    selectedClipIndex: Int,
    onBack: () -> Unit,
    onSelectClip: (Int) -> Unit,
    onAdd3DClip: (TimelineClip) -> Unit,
    onUpdateClip: ((TimelineClip) -> TimelineClip) -> Unit,
    onUpdateAspectRatio: (AspectRatioOption) -> Unit,
    onImportGlbUri: (Uri) -> Unit,
    onExport: () -> Unit
) {
    val clip = project.clips.getOrElse(selectedClipIndex) {
        TimelineClip(title = "3D Stage", clipType = ClipType.SCENE_3D)
    }
    var selectedObjIdx by remember(clip.id) { mutableIntStateOf(0) }
    val activeObj = clip.objects3D.getOrNull(selectedObjIdx)

    val glbPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) onImportGlbUri(uri)
    }

    Scaffold(
        topBar = {
            StudioTopBar(
                title = "3D Animation Studio",
                subtitle = "GLB/glTF 2.0 Viewer & Keyframes • Offline",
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
                    clip = clip.copy(clipType = ClipType.SCENE_3D),
                    aspectRatio = project.aspectRatio,
                    language = project.language,
                    subtitles = project.subtitles,
                    allClips = project.clips
                )
            }

            // 3D Scene Tabs & Duration / Aspect Ratio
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
                            onAdd3DClip(
                                TimelineClip(
                                    title = "3D Stage ${project.clips.size + 1}",
                                    clipType = ClipType.SCENE_3D,
                                    objects3D = listOf(Scene3DObject(name = "Kino Bot", meshPreset = Mesh3DPreset.HERO_BOT))
                                )
                            )
                        },
                        modifier = Modifier.testTag("add_3d_scene_button")
                    ) {
                        Icon(Icons.Default.Add, contentDescription = "Add 3D scene", modifier = Modifier.size(16.dp))
                        Text("Scene")
                    }
                }
            }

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

            // Import GLB/glTF & Add 3D Presets
            item {
                Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("3D Models & GLB/glTF", style = MaterialTheme.typography.titleMedium)
                            Button(
                                onClick = { glbPicker.launch(arrayOf("*/*")) },
                                modifier = Modifier.testTag("import_glb_button")
                            ) {
                                Icon(Icons.Default.FileOpen, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Import .GLB")
                            }
                        }
                        Text(
                            text = "Real GLB/glTF 2.0 mesh parser + open-source 3D presets. Static 2D images are not converted into fake 3D meshes.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(Mesh3DPreset.entries) { preset ->
                                OutlinedButton(
                                    onClick = {
                                        onUpdateClip { c ->
                                            c.copy(
                                                clipType = ClipType.SCENE_3D,
                                                objects3D = c.objects3D + Scene3DObject(
                                                    name = preset.label,
                                                    meshPreset = preset
                                                )
                                            )
                                        }
                                        selectedObjIdx = clip.objects3D.size
                                    }
                                ) {
                                    Text("+ ${preset.label}")
                                }
                            }
                        }
                        if (clip.objects3D.isNotEmpty()) {
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                itemsIndexed(clip.objects3D) { idx, obj ->
                                    FilterChip(
                                        selected = idx == selectedObjIdx,
                                        onClick = { selectedObjIdx = idx },
                                        label = { Text(obj.name) }
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Selected 3D Object Transform & Keyframes
            if (activeObj != null) {
                item {
                    fun updateActiveObj(transform: (Scene3DObject) -> Scene3DObject) {
                        onUpdateClip { c ->
                            val list = c.objects3D.toMutableList()
                            if (selectedObjIdx in list.indices) {
                                list[selectedObjIdx] = transform(list[selectedObjIdx])
                            }
                            c.copy(clipType = ClipType.SCENE_3D, objects3D = list)
                        }
                    }

                    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("Transform: ${activeObj.name}", style = MaterialTheme.typography.titleMedium)
                                IconButton(onClick = {
                                    onUpdateClip { c ->
                                        c.copy(objects3D = c.objects3D.filterIndexed { i, _ -> i != selectedObjIdx })
                                    }
                                    selectedObjIdx = 0
                                }) {
                                    Icon(Icons.Default.Delete, contentDescription = "Delete 3D object")
                                }
                            }
                            Text("Position X: ${String.format("%.2f", activeObj.posX)}", style = MaterialTheme.typography.labelSmall)
                            Slider(value = activeObj.posX, onValueChange = { v -> updateActiveObj { it.copy(posX = v) } }, valueRange = -2.2f..2.2f)
                            Text("Position Y: ${String.format("%.2f", activeObj.posY)}", style = MaterialTheme.typography.labelSmall)
                            Slider(value = activeObj.posY, onValueChange = { v -> updateActiveObj { it.copy(posY = v) } }, valueRange = -1.5f..1.5f)
                            Text("Rotation Y: ${activeObj.rotY.toInt()}°", style = MaterialTheme.typography.labelSmall)
                            Slider(value = activeObj.rotY, onValueChange = { v -> updateActiveObj { it.copy(rotY = v) } }, valueRange = -180f..180f)
                            Text("Rotation X: ${activeObj.rotX.toInt()}°", style = MaterialTheme.typography.labelSmall)
                            Slider(value = activeObj.rotX, onValueChange = { v -> updateActiveObj { it.copy(rotX = v) } }, valueRange = -90f..90f)
                            Text("Scale: ${String.format("%.2fx", activeObj.scale)}", style = MaterialTheme.typography.labelSmall)
                            Slider(value = activeObj.scale, onValueChange = { v -> updateActiveObj { it.copy(scale = v) } }, valueRange = 0.3f..2.4f)

                            Text("3D Keyframes (${activeObj.keyframes.size})", style = MaterialTheme.typography.labelLarge)
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                listOf(0f to "Start 0%", 1f to "End 100%").forEach { (frac, label) ->
                                    Button(
                                        onClick = {
                                            updateActiveObj { o ->
                                                val kf = Keyframe3D(
                                                    timeFraction = frac,
                                                    posX = o.posX, posY = o.posY, posZ = o.posZ,
                                                    rotX = o.rotX, rotY = o.rotY, rotZ = o.rotZ,
                                                    scale = o.scale
                                                )
                                                val rest = o.keyframes.filterNot { kotlin.math.abs(it.timeFraction - frac) < 0.05f }
                                                o.copy(keyframes = (rest + kf).sortedBy { it.timeFraction })
                                            }
                                        },
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Icon(Icons.Default.Key, contentDescription = null, modifier = Modifier.size(14.dp))
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text(label)
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Camera Orbit & Lighting
            item {
                Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Camera & Lighting Controls", style = MaterialTheme.typography.titleMedium)
                        Text("Camera Yaw: ${clip.camera3D.yawDeg.toInt()}°", style = MaterialTheme.typography.labelSmall)
                        Slider(
                            value = clip.camera3D.yawDeg,
                            onValueChange = { v -> onUpdateClip { it.copy(camera3D = it.camera3D.copy(yawDeg = v)) } },
                            valueRange = -180f..180f
                        )
                        Text("Camera Distance: ${String.format("%.1f", clip.camera3D.distance)}", style = MaterialTheme.typography.labelSmall)
                        Slider(
                            value = clip.camera3D.distance,
                            onValueChange = { v -> onUpdateClip { it.copy(camera3D = it.camera3D.copy(distance = v)) } },
                            valueRange = 2.0f..8.0f
                        )
                        Text("Auto Orbit Speed: ${String.format("%.1f", clip.camera3D.autoOrbitSpeed)}", style = MaterialTheme.typography.labelSmall)
                        Slider(
                            value = clip.camera3D.autoOrbitSpeed,
                            onValueChange = { v -> onUpdateClip { it.copy(camera3D = it.camera3D.copy(autoOrbitSpeed = v)) } },
                            valueRange = 0f..2.5f
                        )
                        Text("Light Intensity: ${String.format("%.1f", clip.lighting3D.intensity)}", style = MaterialTheme.typography.labelSmall)
                        Slider(
                            value = clip.lighting3D.intensity,
                            onValueChange = { v -> onUpdateClip { it.copy(lighting3D = it.lighting3D.copy(intensity = v)) } },
                            valueRange = 0.2f..1.5f
                        )
                    }
                }
            }
        }
    }
}
