package com.example.ui.components

import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.MovieCreation
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.RecordVoiceOver
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.domain.model.AspectRatioOption
import com.example.domain.model.CharacterAction
import com.example.domain.model.CharacterProfile
import com.example.domain.model.ClipType
import com.example.domain.model.FacialExpression
import com.example.domain.model.Layer2DItem
import com.example.domain.model.StudioLanguage
import com.example.domain.model.SubtitleCue
import com.example.domain.model.TimelineClip
import com.example.engine.StudioCanvasRenderer
import com.example.ui.theme.BengaliFontFamily
import com.example.ui.theme.BodyFontFamily
import com.example.ui.theme.EmeraldSuccess
import com.example.ui.theme.HindiFontFamily
import com.example.ui.theme.WarningAmber
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

@Composable
fun HybridStatusBadge(
    isHybridOnline: Boolean,
    offlineLabel: String,
    onlineLabel: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val containerColor = if (isHybridOnline) {
        MaterialTheme.colorScheme.primaryContainer
    } else {
        MaterialTheme.colorScheme.surfaceVariant
    }
    val dotColor = if (isHybridOnline) EmeraldSuccess else WarningAmber

    Surface(
        color = containerColor,
        shape = RoundedCornerShape(50),
        modifier = modifier
            .clip(RoundedCornerShape(50))
            .clickable(onClick = onClick)
            .testTag("hybrid_status_badge")
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .background(dotColor, CircleShape)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Icon(
                imageVector = if (isHybridOnline) Icons.Default.CloudDone else Icons.Default.CloudOff,
                contentDescription = if (isHybridOnline) onlineLabel else offlineLabel,
                modifier = Modifier.size(16.dp)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = if (isHybridOnline) onlineLabel else offlineLabel,
                style = MaterialTheme.typography.labelLarge,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
fun LanguageSelectorRow(
    selectedLanguage: StudioLanguage,
    onSelect: (StudioLanguage) -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        StudioLanguage.entries.forEach { lang ->
            val font = when (lang) {
                StudioLanguage.BENGALI -> BengaliFontFamily
                StudioLanguage.HINDI -> HindiFontFamily
                StudioLanguage.ENGLISH -> BodyFontFamily
            }
            FilterChip(
                selected = selectedLanguage == lang,
                onClick = { onSelect(lang) },
                label = {
                    Text(
                        text = lang.nativeLabel,
                        fontFamily = font,
                        fontWeight = FontWeight.SemiBold
                    )
                },
                modifier = Modifier.testTag("lang_chip_${lang.code}")
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StudioTopBar(
    title: String,
    subtitle: String? = null,
    onBack: (() -> Unit)? = null,
    onExportClick: (() -> Unit)? = null
) {
    TopAppBar(
        colors = TopAppBarDefaults.topAppBarColors(
            containerColor = MaterialTheme.colorScheme.surface
        ),
        navigationIcon = {
            if (onBack != null) {
                IconButton(
                    onClick = onBack,
                    modifier = Modifier.testTag("back_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = "Back"
                    )
                }
            }
        },
        title = {
            Column {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleLarge,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (!subtitle.isNullOrBlank()) {
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        },
        actions = {
            if (onExportClick != null) {
                IconButton(
                    onClick = onExportClick,
                    modifier = Modifier.testTag("topbar_export_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.MovieCreation,
                        contentDescription = "Export MP4",
                        tint = MaterialTheme.colorScheme.primary
                    )
                }
            }
        }
    )
}

@Composable
fun CharacterAvatarCanvas(
    profile: CharacterProfile,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val renderer = remember(context) { StudioCanvasRenderer(context) }
    val previewClip = remember(
        profile.id,
        profile.skinColorHex,
        profile.primaryColorHex,
        profile.hairColorHex,
        profile.headScale,
        profile.bodyWidthScale,
        profile.proportionsScale,
        profile.referenceImageUri
    ) {
        TimelineClip(
            title = profile.name,
            clipType = ClipType.SCENE_2D,
            bundledBackdropKey = "studio",
            backgroundHex = "#162238",
            layers2D = listOf(
                Layer2DItem(
                    name = profile.name,
                    customImageUri = profile.referenceImageUri,
                    skinColorHex = profile.skinColorHex,
                    outfitColorHex = profile.primaryColorHex,
                    hairColorHex = profile.hairColorHex,
                    headScale = profile.headScale,
                    bodyWidthScale = profile.bodyWidthScale,
                    scale = profile.proportionsScale.coerceIn(0.75f, 1.35f) * 1.15f,
                    x = 0.5f,
                    y = 0.72f,
                    action = CharacterAction.WAVE,
                    expression = FacialExpression.HAPPY
                )
            )
        )
    }

    Canvas(modifier = modifier.clip(RoundedCornerShape(12.dp))) {
        drawIntoCanvas { canvas ->
            renderer.renderClipFrame(
                canvas = canvas.nativeCanvas,
                width = size.width.toInt().coerceAtLeast(1),
                height = size.height.toInt().coerceAtLeast(1),
                clip = previewClip,
                progress = 0.5f,
                timeSec = 1.2f,
                language = StudioLanguage.ENGLISH
            )
        }
    }
}

@Composable
fun LiveClipPreviewCanvas(
    clip: TimelineClip,
    aspectRatio: AspectRatioOption,
    language: StudioLanguage,
    subtitles: List<SubtitleCue> = emptyList(),
    clipStartOffsetMs: Long = 0L,
    allClips: List<TimelineClip> = emptyList(),
    defaultFullSequence: Boolean = false,
    onSpeakText: ((String) -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val renderer = remember(context) { StudioCanvasRenderer(context) }
    val strings = com.example.localization.LocalizedStrings.get(language)
    var isPlaying by remember { mutableStateOf(true) }
    var previewFullSequence by remember(allClips.size, defaultFullSequence) {
        mutableStateOf(defaultFullSequence && allClips.size > 1)
    }
    var progress by remember(clip.id, previewFullSequence) { mutableFloatStateOf(0f) }

    val sequenceClips = if (previewFullSequence && allClips.isNotEmpty()) allClips else listOf(clip)
    val sequenceDurations = remember(sequenceClips) {
        sequenceClips.map { (it.durationMs / it.speed.coerceAtLeast(0.25f)).toLong().coerceAtLeast(600L) }
    }
    val totalSequenceMs = remember(sequenceDurations) { sequenceDurations.sum().coerceAtLeast(600L) }

    LaunchedEffect(isPlaying, clip.id, previewFullSequence, totalSequenceMs) {
        val frameMs = 16L
        while (isPlaying) {
            delay(frameMs)
            val delta = frameMs / totalSequenceMs.toFloat()
            progress = (progress + delta).let { if (it >= 1f) 0f else it }
        }
    }

    val currentTimeMs = (progress * totalSequenceMs).toLong()
    var activeClip = clip
    var activeLocalProgress = progress
    var activeLocalTimeSec = progress * (totalSequenceMs / 1000f)
    var globalSubtitleTimeMs = clipStartOffsetMs + currentTimeMs
    var activeClipIndex = 0

    if (previewFullSequence && sequenceClips.isNotEmpty()) {
        var acc = 0L
        for (i in sequenceClips.indices) {
            val dur = sequenceDurations[i]
            if (currentTimeMs <= acc + dur || i == sequenceClips.lastIndex) {
                activeClip = sequenceClips[i]
                activeClipIndex = i
                val localMs = (currentTimeMs - acc).coerceIn(0L, dur)
                activeLocalProgress = (localMs.toFloat() / dur.toFloat()).coerceIn(0f, 1f)
                activeLocalTimeSec = localMs / 1000f
                globalSubtitleTimeMs = currentTimeMs
                break
            }
            acc += dur
        }
    }

    // Real video frame extraction when active clip is ClipType.VIDEO
    var videoFrameBitmap by remember(activeClip.id, activeClip.mediaUri) { mutableStateOf<Bitmap?>(null) }
    val videoBucketMs = ((activeLocalTimeSec * 8f).toInt() * 125L) // ~8fps preview scrubbing for smooth low-end perf
    val activeVideoUri = if (activeClip.clipType == ClipType.VIDEO) activeClip.mediaUri else null
    val retriever = remember(activeVideoUri) {
        if (!activeVideoUri.isNullOrBlank()) {
            runCatching { MediaMetadataRetriever().apply { setDataSource(activeVideoUri) } }.getOrNull()
        } else null
    }
    DisposableEffect(retriever) {
        onDispose { runCatching { retriever?.release() } }
    }
    LaunchedEffect(retriever, videoBucketMs, activeClip.trimStartMs, activeClip.speed) {
        if (retriever != null) {
            val targetUs = (activeClip.trimStartMs + (videoBucketMs * activeClip.speed).toLong()) * 1000L
            val bmp = withContext(Dispatchers.IO) {
                runCatching {
                    retriever.getFrameAtTime(targetUs, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                }.getOrNull()
            }
            if (bmp != null) {
                videoFrameBitmap = bmp
            }
        } else {
            videoFrameBitmap = null
        }
    }

    val ratio = aspectRatio.widthRatio.toFloat() / aspectRatio.heightRatio.toFloat()
    val activeSub = subtitles.firstOrNull { globalSubtitleTimeMs in it.startMs..it.endMs }
    val speakable = activeClip.speechBubbleText.ifBlank { activeSub?.text.orEmpty() }

    Column(modifier = modifier) {
        if (allClips.size > 1) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(bottom = 6.dp)
            ) {
                FilterChip(
                    selected = !previewFullSequence,
                    onClick = { previewFullSequence = false },
                    label = { Text(strings.activeClipLabel) },
                    modifier = Modifier.testTag("preview_active_clip_chip")
                )
                FilterChip(
                    selected = previewFullSequence,
                    onClick = { previewFullSequence = true },
                    label = { Text("${strings.fullSequenceLabel} (${allClips.size})") },
                    modifier = Modifier.testTag("preview_full_sequence_chip")
                )
                if (previewFullSequence) {
                    Text(
                        text = "${activeClipIndex + 1}/${sequenceClips.size}",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant)
                .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(16.dp))
                .padding(8.dp),
            contentAlignment = Alignment.Center
        ) {
            val constrainedRatio = ratio.coerceIn(0.56f, 1.85f)
            Canvas(
                modifier = Modifier
                    .fillMaxWidth(if (aspectRatio == AspectRatioOption.PORTRAIT_9_16) 0.56f else 1f)
                    .aspectRatio(constrainedRatio)
                    .clip(RoundedCornerShape(12.dp))
            ) {
                drawIntoCanvas { canvas ->
                    renderer.renderClipFrame(
                        canvas = canvas.nativeCanvas,
                        width = size.width.toInt().coerceAtLeast(1),
                        height = size.height.toInt().coerceAtLeast(1),
                        clip = activeClip,
                        progress = activeLocalProgress,
                        timeSec = activeLocalTimeSec,
                        language = language,
                        activeSubtitle = activeSub,
                        videoFrameOverride = videoFrameBitmap
                    )
                }
            }
        }
        Spacer(modifier = Modifier.height(6.dp))
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth()
        ) {
            IconButton(
                onClick = { isPlaying = !isPlaying },
                modifier = Modifier.testTag("preview_play_pause_button")
            ) {
                Icon(
                    imageVector = if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                    contentDescription = if (isPlaying) "Pause preview" else "Play preview"
                )
            }
            Slider(
                value = progress,
                onValueChange = {
                    isPlaying = false
                    progress = it
                },
                modifier = Modifier.weight(1f)
            )
            if (onSpeakText != null && speakable.isNotBlank()) {
                IconButton(
                    onClick = { onSpeakText(speakable) },
                    modifier = Modifier.testTag("preview_speak_button")
                ) {
                    Icon(
                        imageVector = androidx.compose.material.icons.Icons.Default.RecordVoiceOver,
                        contentDescription = strings.speakPreviewLabel,
                        tint = MaterialTheme.colorScheme.primary
                    )
                }
            }
            Spacer(modifier = Modifier.width(4.dp))
            Text(
                text = String.format("%.1fs / %.1fs", currentTimeMs / 1000f, totalSequenceMs / 1000f),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
