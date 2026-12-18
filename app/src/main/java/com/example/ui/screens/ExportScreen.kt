package com.example.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.MovieCreation
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.MediaItem
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import com.example.domain.model.AspectRatioOption
import com.example.domain.model.ResolutionOption
import com.example.domain.model.StudioLanguage
import com.example.domain.model.VideoProject
import com.example.engine.ExportCapabilities
import com.example.localization.LocalizedStrings
import com.example.ui.ExportUiState
import com.example.ui.components.StudioTopBar
import java.io.File

@Composable
fun ExportScreen(
    project: VideoProject,
    capabilities: ExportCapabilities,
    exportUiState: ExportUiState,
    uiLanguage: StudioLanguage = project.language,
    onBack: () -> Unit,
    onUpdateExportConfig: (AspectRatioOption, ResolutionOption) -> Unit,
    onStartExport: (Boolean) -> Unit,
    onDownloadSaveAs: (String, Uri) -> Unit,
    onBuildShareIntent: (String) -> Intent?
) {
    val context = LocalContext.current
    val strings = LocalizedStrings.get(uiLanguage)
    var saveToGallery by remember { mutableStateOf(true) }
    var pendingDownloadPath by remember { mutableStateOf<String?>(null) }

    val saveAsLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("video/mp4")
    ) { destUri ->
        val src = pendingDownloadPath
        if (destUri != null && src != null) {
            onDownloadSaveAs(src, destUri)
        }
    }

    Scaffold(
        topBar = {
            StudioTopBar(
                title = strings.exportScreenTitle,
                subtitle = strings.exportScreenSubtitle,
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
                        Text("Export Presets & Aspect Ratio", style = MaterialTheme.typography.titleMedium)
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(AspectRatioOption.entries) { ar ->
                                val presetLabel = when (ar) {
                                    AspectRatioOption.PORTRAIT_9_16 -> "9:16 YouTube Shorts"
                                    AspectRatioOption.LANDSCAPE_16_9 -> "16:9 YouTube Long"
                                    AspectRatioOption.SQUARE_1_1 -> "1:1 Square"
                                }
                                FilterChip(
                                    selected = project.aspectRatio == ar,
                                    onClick = { onUpdateExportConfig(ar, project.resolution) },
                                    label = { Text(presetLabel) }
                                )
                            }
                        }

                        Text("Resolution (Device Verified)", style = MaterialTheme.typography.titleMedium)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            ResolutionOption.entries.forEach { res ->
                                val supported = res != ResolutionOption.P1080 || capabilities.supports1080p
                                FilterChip(
                                    selected = project.resolution == res,
                                    enabled = supported,
                                    onClick = { onUpdateExportConfig(project.aspectRatio, res) },
                                    label = {
                                        Text(if (supported) res.label else "${res.label} (N/A)")
                                    }
                                )
                            }
                        }
                        val (w, h) = project.aspectRatio.outputSize(project.resolution)
                        Text(
                            text = "Output: MP4 (H.264 / AAC) • ${w}x${h} • ${project.clips.size} clips • ${(project.totalDurationMs / 1000f).let { String.format("%.1fs", it) }}",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = strings.saveToGalleryLabel,
                                style = MaterialTheme.typography.bodyLarge,
                                modifier = Modifier.weight(1f)
                            )
                            Switch(checked = saveToGallery, onCheckedChange = { saveToGallery = it })
                        }

                        Button(
                            onClick = { onStartExport(saveToGallery) },
                            enabled = exportUiState !is ExportUiState.Exporting,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("start_export_button")
                        ) {
                            Icon(Icons.Default.MovieCreation, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(if (exportUiState is ExportUiState.Exporting) strings.renderingMp4Btn else strings.renderExportMp4Btn)
                        }
                    }
                }
            }

            when (exportUiState) {
                is ExportUiState.Exporting -> {
                    item {
                        Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
                            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                LinearProgressIndicator(
                                    progress = { exportUiState.progress },
                                    modifier = Modifier.fillMaxWidth()
                                )
                                Text(exportUiState.message, style = MaterialTheme.typography.bodyMedium)
                            }
                        }
                    }
                }
                is ExportUiState.Completed -> {
                    val outcome = exportUiState.outcome
                    item {
                        Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)) {
                            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Icon(Icons.Default.CheckCircle, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                    Text(strings.exportCompleteTitle, style = MaterialTheme.typography.titleMedium)
                                }
                                Text(
                                    text = "Size: ${outcome.fileSizeBytes / 1024} KB" +
                                        if (outcome.galleryUri != null) " • Saved to Movies/CreativeAIStudio" else "",
                                    style = MaterialTheme.typography.bodyMedium
                                )
                                ExoPlayerPreviewBox(filePath = outcome.filePath)
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Button(
                                        onClick = {
                                            pendingDownloadPath = outcome.filePath
                                            val safeName = project.name.replace(Regex("[^a-zA-Z0-9._-]"), "_").take(24).ifBlank { "studio_video" }
                                            saveAsLauncher.launch("${safeName}.mp4")
                                        },
                                        modifier = Modifier
                                            .weight(1f)
                                            .testTag("download_mp4_button")
                                    ) {
                                        Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(strings.downloadMp4Btn)
                                    }
                                    OutlinedButton(
                                        onClick = {
                                            onBuildShareIntent(outcome.filePath)?.let { intent ->
                                                context.startActivity(Intent.createChooser(intent, "Share to YouTube, Facebook, WhatsApp"))
                                            }
                                        },
                                        modifier = Modifier
                                            .weight(1f)
                                            .testTag("share_exported_video_button")
                                    ) {
                                        Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(strings.shareVideoBtn)
                                    }
                                }
                            }
                        }
                    }
                }
                is ExportUiState.Error -> {
                    item {
                        Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer)) {
                            Text(
                                text = "Export Error: ${exportUiState.message}",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onErrorContainer,
                                modifier = Modifier.padding(16.dp)
                            )
                        }
                    }
                }
                ExportUiState.Idle -> {}
            }
        }
    }
}

@Composable
private fun ExoPlayerPreviewBox(filePath: String) {
    val context = LocalContext.current
    val player = remember(filePath) {
        ExoPlayer.Builder(context).build().apply {
            setMediaItem(MediaItem.fromUri(android.net.Uri.fromFile(File(filePath))))
            prepare()
            playWhenReady = false
        }
    }
    DisposableEffect(player) {
        onDispose { player.release() }
    }
    AndroidView(
        factory = { ctx ->
            PlayerView(ctx).apply { this.player = player }
        },
        modifier = Modifier
            .fillMaxWidth()
            .aspectRatio(16f / 9f)
            .clip(RoundedCornerShape(12.dp))
    )
}
