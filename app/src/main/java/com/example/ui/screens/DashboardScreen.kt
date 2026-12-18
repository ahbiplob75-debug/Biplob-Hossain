package com.example.ui.screens

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddCircle
import androidx.compose.material.icons.filled.Animation
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.ClosedCaption
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.Face
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.InstallMobile
import androidx.compose.material.icons.filled.MovieCreation
import androidx.compose.material.icons.filled.PlayCircleFilled
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.PrivacyTip
import androidx.compose.material.icons.filled.RecordVoiceOver
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Theaters
import androidx.compose.material.icons.filled.ViewInAr
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.domain.model.AspectRatioOption
import com.example.domain.model.StoryCategory
import com.example.domain.model.StudioLanguage
import com.example.domain.model.StudioMode
import com.example.domain.model.VideoProject
import com.example.localization.LocalizedStrings
import com.example.ui.components.HybridStatusBadge
import com.example.ui.components.LanguageSelectorRow
import com.example.ui.components.StudioClipboardHelper
import com.example.ui.navigation.StudioRoute

private data class StudioModuleCardData(
    val title: String,
    val subtitle: String,
    val icon: ImageVector,
    val accent: Color,
    val route: StudioRoute,
    val tag: String
)

@Composable
fun DashboardScreen(
    isHybridOnline: Boolean,
    uiLanguage: StudioLanguage,
    projects: List<VideoProject>,
    activeProject: VideoProject?,
    isWideScreen: Boolean,
    isBuildingCartoon: Boolean = false,
    onLanguageChange: (StudioLanguage) -> Unit,
    onCreateProject: (String, StudioMode, AspectRatioOption) -> Unit,
    onQuickMake2DCartoon: (String, StoryCategory, Boolean) -> Unit = { _, _, _ -> },
    onShowToast: (String) -> Unit = {},
    onOpenProject: (VideoProject) -> Unit,
    onNavigate: (StudioRoute) -> Unit
) {
    val context = LocalContext.current
    val strings = LocalizedStrings.get(uiLanguage)
    var showCreateDialog by remember { mutableStateOf(false) }
    var quickStoryText by remember { mutableStateOf("") }
    var quickCategory by remember { mutableStateOf(StoryCategory.MORAL_STORIES) }
    var quickAutoVoice by remember { mutableStateOf(true) }

    val modules = remember(uiLanguage, strings) {
        listOf(
            StudioModuleCardData(
                title = strings.modStoryAiTitle,
                subtitle = strings.modStoryAiDesc,
                icon = Icons.Default.AutoAwesome,
                accent = Color(0xFF22D3EE),
                route = StudioRoute.StoryWorkflow,
                tag = "mod_story_ai"
            ),
            StudioModuleCardData(
                title = strings.mod2dTitle,
                subtitle = strings.mod2dDesc,
                icon = Icons.Default.Animation,
                accent = Color(0xFFF59E0B),
                route = StudioRoute.Studio2D,
                tag = "mod_2d_studio"
            ),
            StudioModuleCardData(
                title = strings.mod3dTitle,
                subtitle = strings.mod3dDesc,
                icon = Icons.Default.ViewInAr,
                accent = Color(0xFF38BDF8),
                route = StudioRoute.Studio3D,
                tag = "mod_3d_studio"
            ),
            StudioModuleCardData(
                title = strings.modRealisticTitle,
                subtitle = strings.modRealisticDesc,
                icon = Icons.Default.Theaters,
                accent = Color(0xFFFB7185),
                route = StudioRoute.RealisticStudio,
                tag = "mod_realistic_studio"
            ),
            StudioModuleCardData(
                title = strings.modCharacterTitle,
                subtitle = strings.modCharacterDesc,
                icon = Icons.Default.Face,
                accent = Color(0xFF34D399),
                route = StudioRoute.CharacterLibrary,
                tag = "mod_character_creator"
            ),
            StudioModuleCardData(
                title = strings.modTtsTitle,
                subtitle = strings.modTtsDesc,
                icon = Icons.Default.RecordVoiceOver,
                accent = Color(0xFFA78BFA),
                route = StudioRoute.VoiceAudioStudio,
                tag = "mod_tts"
            ),
            StudioModuleCardData(
                title = strings.modVoiceTitle,
                subtitle = strings.modVoiceDesc,
                icon = Icons.Default.GraphicEq,
                accent = Color(0xFF60A5FA),
                route = StudioRoute.VoiceAudioStudio,
                tag = "mod_voice_narration"
            ),
            StudioModuleCardData(
                title = strings.modSubtitleTitle,
                subtitle = strings.modSubtitleDesc,
                icon = Icons.Default.ClosedCaption,
                accent = Color(0xFFFBBF24),
                route = StudioRoute.SubtitleEditor,
                tag = "mod_subtitles"
            ),
            StudioModuleCardData(
                title = strings.modTimelineTitle,
                subtitle = strings.modTimelineDesc,
                icon = Icons.Default.Tune,
                accent = Color(0xFF2DD4BF),
                route = StudioRoute.TimelineEditor,
                tag = "mod_timeline"
            ),
            StudioModuleCardData(
                title = strings.modProjectsTitle,
                subtitle = strings.modProjectsDesc,
                icon = Icons.Default.FolderOpen,
                accent = Color(0xFFF472B6),
                route = StudioRoute.ProjectsManager,
                tag = "mod_projects"
            ),
            StudioModuleCardData(
                title = strings.modExportTitle,
                subtitle = strings.modExportDesc,
                icon = Icons.Default.MovieCreation,
                accent = Color(0xFF4ADE80),
                route = StudioRoute.ExportScreen,
                tag = "mod_export"
            )
        )
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Header Row
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = strings.appTitle,
                        style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = strings.heroSubtitle,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Surface(
                        color = MaterialTheme.colorScheme.primaryContainer,
                        shape = RoundedCornerShape(50),
                        modifier = Modifier
                            .defaultMinSize(minHeight = 48.dp)
                            .clip(RoundedCornerShape(50))
                            .clickable { onNavigate(StudioRoute.SettingsAndPrivacy) }
                            .testTag("install_menu_button")
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.InstallMobile,
                                contentDescription = strings.installMenuTitle,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "APK / Install",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                    IconButton(
                        onClick = { onNavigate(StudioRoute.SettingsAndPrivacy) },
                        modifier = Modifier.testTag("settings_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Settings,
                            contentDescription = strings.privacyPolicyTitle
                        )
                    }
                }
            }
        }

        // Hybrid Mode Chip + Language Switcher
        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                HybridStatusBadge(
                    isHybridOnline = isHybridOnline,
                    offlineLabel = strings.offlineModeBadge,
                    onlineLabel = strings.onlineHybridBadge,
                    onClick = { onNavigate(StudioRoute.SettingsAndPrivacy) }
                )
                LanguageSelectorRow(
                    selectedLanguage = uiLanguage,
                    onSelect = onLanguageChange
                )
            }
        }

        // Hero Studio Banner + Prominent Create New Video Button
        item {
            ElevatedCard(
                shape = RoundedCornerShape(24.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(190.dp)
                ) {
                    Image(
                        painter = painterResource(id = R.drawable.img_studio_hero_1797430988688),
                        contentDescription = "Creative AI Studio workspace",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                Brush.verticalGradient(
                                    colors = listOf(
                                        Color.Black.copy(alpha = 0.25f),
                                        Color(0xFF0D111A).copy(alpha = 0.92f)
                                    )
                                )
                            )
                    )
                    Column(
                        modifier = Modifier
                            .align(Alignment.BottomStart)
                            .padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = strings.quickStatsOfflineNote,
                            style = MaterialTheme.typography.bodyMedium,
                            color = Color.White.copy(alpha = 0.92f)
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Button(
                                onClick = { showCreateDialog = true },
                                modifier = Modifier.testTag("create_video_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.AddCircle,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(strings.createNewVideo)
                            }
                            if (activeProject != null) {
                                Surface(
                                    color = Color.White.copy(alpha = 0.14f),
                                    shape = RoundedCornerShape(50),
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(50))
                                        .clickable { onNavigate(StudioRoute.TimelineEditor) }
                                        .testTag("resume_active_project_chip")
                                ) {
                                    Text(
                                        text = "${strings.resumeLabel}: ${activeProject.name.take(14)}",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = Color.White,
                                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // Instant Story Copy-Paste / Quick Form -> 2D Cartoon Card
        item {
            ElevatedCard(
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.elevatedCardColors(
                    containerColor = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.45f)
                ),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                imageVector = Icons.Default.AutoAwesome,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary
                            )
                            Text(
                                text = strings.instantCartoonTitle,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Row {
                            TextButton(
                                onClick = {
                                    val pasted = StudioClipboardHelper.pasteText(context)
                                    if (!pasted.isNullOrBlank()) {
                                        quickStoryText = pasted
                                        onShowToast("গল্প পেস্ট হয়েছে!")
                                    } else {
                                        onShowToast("ক্লিপবোর্ড খালি আছে")
                                    }
                                },
                                modifier = Modifier.testTag("quick_paste_story_button")
                            ) {
                                Icon(Icons.Default.ContentPaste, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(strings.pasteLabel)
                            }
                            if (quickStoryText.isNotBlank()) {
                                IconButton(
                                    onClick = { quickStoryText = "" },
                                    modifier = Modifier.testTag("quick_clear_story_button")
                                ) {
                                    Icon(Icons.Default.Clear, contentDescription = strings.clearLabel)
                                }
                            }
                        }
                    }

                    Text(
                        text = strings.instantCartoonHint,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    OutlinedTextField(
                        value = quickStoryText,
                        onValueChange = { quickStoryText = it },
                        placeholder = { Text(strings.instantCartoonPlaceholder) },
                        minLines = 3,
                        maxLines = 6,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("quick_story_input")
                    )

                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(StoryCategory.entries) { cat ->
                            FilterChip(
                                selected = quickCategory == cat,
                                onClick = { quickCategory = cat },
                                label = { Text(cat.label(uiLanguage)) }
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = strings.autoVoiceLabel,
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.weight(1f)
                        )
                        Switch(
                            checked = quickAutoVoice,
                            onCheckedChange = { quickAutoVoice = it }
                        )
                    }

                    Button(
                        onClick = { onQuickMake2DCartoon(quickStoryText, quickCategory, quickAutoVoice) },
                        enabled = !isBuildingCartoon,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("quick_make_2d_cartoon_button")
                    ) {
                        if (isBuildingCartoon) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                strokeWidth = 2.dp,
                                color = MaterialTheme.colorScheme.onPrimary
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(strings.creatingCartoonLabel)
                        } else {
                            Icon(Icons.Default.PlayCircleFilled, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(strings.make2dCartoonBtn)
                        }
                    }
                }
            }
        }

        // Recent Projects Strip
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = strings.recentProjects,
                        style = MaterialTheme.typography.titleLarge
                    )
                    TextButton(
                        onClick = { onNavigate(StudioRoute.ProjectsManager) },
                        modifier = Modifier.testTag("view_all_projects_button")
                    ) {
                        Text(strings.modProjectsTitle)
                    }
                }
                if (projects.isEmpty()) {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
                    ) {
                        Text(
                            text = strings.emptyProjectsTip,
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.padding(16.dp)
                        )
                    }
                } else {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        items(projects.take(6), key = { it.id }) { proj ->
                            val isActive = activeProject?.id == proj.id
                            Card(
                                colors = CardDefaults.cardColors(
                                    containerColor = if (isActive) {
                                        MaterialTheme.colorScheme.primaryContainer
                                    } else {
                                        MaterialTheme.colorScheme.surfaceVariant
                                    }
                                ),
                                modifier = Modifier
                                    .width(210.dp)
                                    .clip(RoundedCornerShape(16.dp))
                                    .clickable {
                                        onOpenProject(proj)
                                        onNavigate(StudioRoute.TimelineEditor)
                                    }
                                    .testTag("recent_project_${proj.id}")
                            ) {
                                Column(
                                    modifier = Modifier.padding(14.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Text(
                                        text = proj.name,
                                        style = MaterialTheme.typography.titleMedium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "${proj.studioMode.label} • ${proj.clips.size} clips • ${proj.language.nativeLabel}",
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

        // Creative Studios Grid (2 cols on compact, 3 cols on wide tablets)
        item {
            Text(
                text = strings.studioModulesTitle,
                style = MaterialTheme.typography.titleLarge
            )
        }

        val columns = if (isWideScreen) 3 else 2
        val chunked = modules.chunked(columns)
        items(chunked) { rowItems ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                rowItems.forEach { mod ->
                    ElevatedCard(
                        shape = RoundedCornerShape(18.dp),
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(18.dp))
                            .clickable { onNavigate(mod.route) }
                            .testTag(mod.tag)
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(40.dp)
                                    .background(mod.accent.copy(alpha = 0.16f), RoundedCornerShape(12.dp)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = mod.icon,
                                    contentDescription = mod.title,
                                    tint = mod.accent
                                )
                            }
                            Text(
                                text = mod.title,
                                style = MaterialTheme.typography.titleMedium,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = mod.subtitle,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
                repeat(columns - rowItems.size) {
                    Spacer(modifier = Modifier.weight(1f))
                }
            }
        }

        // Privacy & Free-First Guarantee Footer
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .clickable { onNavigate(StudioRoute.SettingsAndPrivacy) }
            ) {
                Row(
                    modifier = Modifier.padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.PrivacyTip,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(strings.privacyPolicyTitle, style = MaterialTheme.typography.titleMedium)
                        Text(
                            text = "${strings.privacyNoticeShort} ${strings.copyrightNotice}",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }

    if (showCreateDialog) {
        CreateProjectDialog(
            onDismiss = { showCreateDialog = false },
            onConfirm = { name, mode, aspect ->
                showCreateDialog = false
                onCreateProject(name, mode, aspect)
                val dest = when (mode) {
                    StudioMode.ANIMATION_2D -> StudioRoute.Studio2D
                    StudioMode.ANIMATION_3D -> StudioRoute.Studio3D
                    StudioMode.REALISTIC_VIDEO -> StudioRoute.RealisticStudio
                    StudioMode.HYBRID_STORY -> StudioRoute.StoryWorkflow
                }
                onNavigate(dest)
            }
        )
    }
}

@Composable
fun CreateProjectDialog(
    onDismiss: () -> Unit,
    onConfirm: (String, StudioMode, AspectRatioOption) -> Unit
) {
    var name by remember { mutableStateOf("My Studio Film") }
    var selectedMode by remember { mutableStateOf(StudioMode.HYBRID_STORY) }
    var selectedAspect by remember { mutableStateOf(AspectRatioOption.LANDSCAPE_16_9) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Create New Video Project") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Project Title") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Text("Studio Mode", style = MaterialTheme.typography.labelLarge)
                StudioMode.entries.forEach { mode ->
                    Surface(
                        color = if (selectedMode == mode) {
                            MaterialTheme.colorScheme.primaryContainer
                        } else {
                            MaterialTheme.colorScheme.surfaceVariant
                        },
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .clickable { selectedMode = mode }
                    ) {
                        Text(
                            text = mode.label,
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
                        )
                    }
                }
                Text("Aspect Ratio", style = MaterialTheme.typography.labelLarge)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    AspectRatioOption.entries.forEach { aspect ->
                        Surface(
                            color = if (selectedAspect == aspect) {
                                MaterialTheme.colorScheme.secondaryContainer
                            } else {
                                MaterialTheme.colorScheme.surfaceVariant
                            },
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(10.dp))
                                .clickable { selectedAspect = aspect }
                        ) {
                            Text(
                                text = aspect.label.substringBefore(" "),
                                style = MaterialTheme.typography.labelLarge,
                                modifier = Modifier.padding(10.dp)
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(name, selectedMode, selectedAspect) },
                modifier = Modifier.testTag("confirm_create_project_button")
            ) {
                Text("Start Studio")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}
