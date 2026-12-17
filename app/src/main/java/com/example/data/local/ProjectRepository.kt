package com.example.data.local

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import android.provider.OpenableColumns
import com.example.domain.model.AudioKind
import com.example.domain.model.AudioTrackItem
import com.example.domain.model.CharacterAction
import com.example.domain.model.CharacterProfile
import com.example.domain.model.ClipType
import com.example.domain.model.FacialExpression
import com.example.domain.model.Keyframe2D
import com.example.domain.model.Layer2DItem
import com.example.domain.model.Mesh3DPreset
import com.example.domain.model.Scene3DObject
import com.example.domain.model.StoryCategory
import com.example.domain.model.StoryScriptData
import com.example.domain.model.StoryboardScene
import com.example.domain.model.StudioLanguage
import com.example.domain.model.StudioMode
import com.example.domain.model.SubtitleCue
import com.example.domain.model.TimelineClip
import com.example.domain.model.TransitionType
import com.example.domain.model.VideoProject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import java.io.File
import java.io.FileOutputStream
import java.util.UUID

class ProjectRepository(
    private val context: Context,
    private val dao: StudioDao
) {
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        prettyPrint = false
    }

    val projectsFlow: Flow<List<VideoProject>> = dao.observeProjects().map { list ->
        list.mapNotNull { entity ->
            runCatching { json.decodeFromString<VideoProject>(entity.payloadJson) }.getOrNull()
        }
    }

    val charactersFlow: Flow<List<CharacterProfile>> = dao.observeCharacters().map { list ->
        list.mapNotNull { entity ->
            runCatching { json.decodeFromString<CharacterProfile>(entity.payloadJson) }.getOrNull()
        }
    }

    val assetsFlow: Flow<List<ReusableAssetEntity>> = dao.observeAssets()

    suspend fun getProject(id: String): VideoProject? = withContext(Dispatchers.IO) {
        dao.getProjectById(id)?.let { entity ->
            runCatching { json.decodeFromString<VideoProject>(entity.payloadJson) }.getOrNull()
        }
    }

    suspend fun saveProject(project: VideoProject) = withContext(Dispatchers.IO) {
        val updated = project.copy(updatedAt = System.currentTimeMillis())
        val payload = json.encodeToString(VideoProject.serializer(), updated)
        dao.upsertProject(
            ProjectEntity(
                id = updated.id,
                name = updated.name,
                studioMode = updated.studioMode.name,
                languageCode = updated.language.code,
                categoryId = updated.category.id,
                updatedAt = updated.updatedAt,
                createdAt = updated.createdAt,
                lastExportPath = updated.lastExportPath,
                payloadJson = payload
            )
        )
    }

    suspend fun duplicateProject(project: VideoProject): VideoProject {
        val copy = project.copy(
            id = UUID.randomUUID().toString(),
            name = "${project.name} (Copy)",
            createdAt = System.currentTimeMillis(),
            updatedAt = System.currentTimeMillis(),
            lastExportPath = null
        )
        saveProject(copy)
        return copy
    }

    suspend fun deleteProject(id: String) = withContext(Dispatchers.IO) {
        dao.deleteProjectById(id)
    }

    suspend fun saveCharacter(character: CharacterProfile) = withContext(Dispatchers.IO) {
        val payload = json.encodeToString(CharacterProfile.serializer(), character)
        dao.upsertCharacter(
            CharacterEntity(
                id = character.id,
                name = character.name,
                styleTag = character.styleTag,
                createdAt = character.createdAt,
                payloadJson = payload
            )
        )
    }

    suspend fun deleteCharacter(id: String) = withContext(Dispatchers.IO) {
        dao.deleteCharacterById(id)
    }

    suspend fun saveReusableAsset(name: String, assetType: String, localPath: String) {
        dao.upsertAsset(
            ReusableAssetEntity(
                id = UUID.randomUUID().toString(),
                name = name,
                assetType = assetType,
                localPath = localPath,
                createdAt = System.currentTimeMillis()
            )
        )
    }

    suspend fun deleteAsset(id: String) {
        dao.deleteAssetById(id)
    }

    suspend fun copyUriToInternalMedia(
        uri: Uri,
        subFolder: String,
        fallbackExt: String
    ): Pair<String, String>? = withContext(Dispatchers.IO) {
        runCatching {
            val dir = File(context.filesDir, subFolder).apply { mkdirs() }
            val displayName = resolveDisplayName(uri) ?: "asset_${System.currentTimeMillis()}.$fallbackExt"
            val safeName = displayName.replace(Regex("[^a-zA-Z0-9._-]"), "_")
            val destFile = File(dir, "${System.currentTimeMillis()}_$safeName")
            context.contentResolver.openInputStream(uri)?.use { input ->
                FileOutputStream(destFile).use { output ->
                    input.copyTo(output)
                }
            } ?: return@withContext null
            destFile.absolutePath to displayName
        }.getOrNull()
    }

    suspend fun saveBitmapToInternalMedia(bitmap: Bitmap, prefix: String = "ai_scene"): String? =
        withContext(Dispatchers.IO) {
            runCatching {
                val dir = File(context.filesDir, "media").apply { mkdirs() }
                val file = File(dir, "${prefix}_${System.currentTimeMillis()}.png")
                FileOutputStream(file).use { out ->
                    bitmap.compress(Bitmap.CompressFormat.PNG, 95, out)
                }
                file.absolutePath
            }.getOrNull()
        }

    fun getExportsDir(): File = File(context.filesDir, "exports").apply { mkdirs() }

    fun getAudioDir(): File = File(context.filesDir, "audio").apply { mkdirs() }

    fun exportProjectJson(project: VideoProject): String =
        json.encodeToString(VideoProject.serializer(), project)

    private fun resolveDisplayName(uri: Uri): String? {
        if (uri.scheme == "file") return uri.lastPathSegment
        return context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
            val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
            if (idx >= 0 && cursor.moveToFirst()) cursor.getString(idx) else null
        }
    }

    suspend fun seedStarterLibraryIfEmpty() = withContext(Dispatchers.IO) {
        if (dao.countCharacters() == 0) {
            val starters = listOf(
                CharacterProfile(
                    id = "char_aarav",
                    name = "Aarav",
                    description = "Kind-hearted village boy carrying a sketchbook and lantern.",
                    clothing = "Teal kurta vest and rolled cotton trousers",
                    hairstyle = "Messy dark curls",
                    primaryColorHex = "#22D3EE",
                    secondaryColorHex = "#F59E0B",
                    skinColorHex = "#E6A87C",
                    hairColorHex = "#1E293B",
                    styleTag = "2D Storybook"
                ),
                CharacterProfile(
                    id = "char_ananya",
                    name = "Ananya",
                    description = "Resourceful young storyteller who loves science and nature.",
                    clothing = "Warm saffron tunic and indigo scarf",
                    hairstyle = "Braided twin tails",
                    primaryColorHex = "#F59E0B",
                    secondaryColorHex = "#FB7185",
                    skinColorHex = "#EEBA90",
                    hairColorHex = "#0F172A",
                    styleTag = "2D Cartoon"
                ),
                CharacterProfile(
                    id = "char_robo7",
                    name = "Kino Bot",
                    description = "Friendly pocket animation robot for sci-fi & kids explainers.",
                    clothing = "Titanium cyan shell with glowing visor",
                    hairstyle = "Dual antenna fins",
                    primaryColorHex = "#38BDF8",
                    secondaryColorHex = "#34D399",
                    skinColorHex = "#94A3B8",
                    hairColorHex = "#0284C7",
                    styleTag = "3D / Sci-Fi"
                )
            )
            starters.forEach { saveCharacter(it) }
        }

        if (dao.countProjects() == 0) {
            val sampleProject = VideoProject(
                id = "starter_village_tale",
                name = "Golden River Lantern (Starter)",
                studioMode = StudioMode.HYBRID_STORY,
                language = StudioLanguage.ENGLISH,
                category = StoryCategory.VILLAGE_LIFE,
                storyData = StoryScriptData(
                    idea = "Two friends release a paper lantern by the village river and learn about sharing.",
                    category = StoryCategory.VILLAGE_LIFE,
                    language = StudioLanguage.ENGLISH,
                    title = "Golden River Lantern",
                    synopsis = "A gentle animated tale set along a golden-hour village river.",
                    fullScript = "Scene 1: Aarav walks along the riverside path.\nScene 2: Ananya lights the lantern under the twilight sky.",
                    scenes = listOf(
                        StoryboardScene(
                            sceneNumber = 1,
                            title = "Riverside Walk",
                            dialogue = "Look how calm the river is this evening!",
                            narration = "At golden hour, Aarav strolled beside the old banyan tree.",
                            visualPrompt = "Golden hour South Asian riverside village, warm gouache style",
                            durationSec = 4,
                            characterNames = listOf("Aarav"),
                            backdropKey = "village"
                        ),
                        StoryboardScene(
                            sceneNumber = 2,
                            title = "Lantern Forest",
                            dialogue = "When we share our light, the whole forest glows.",
                            narration = "Together they watched the lanterns drift upward.",
                            visualPrompt = "Twilight enchanted forest with glowing paper lanterns",
                            durationSec = 4,
                            characterNames = listOf("Ananya", "Kino Bot"),
                            backdropKey = "fantasy"
                        )
                    ),
                    generatedByAi = false
                ),
                clips = listOf(
                    TimelineClip(
                        title = "Scene 1 • Riverside Walk",
                        clipType = ClipType.SCENE_2D,
                        bundledBackdropKey = "village",
                        durationMs = 4000L,
                        trimEndMs = 4000L,
                        transition = TransitionType.CROSSFADE,
                        overlayText = "Golden River Lantern",
                        layers2D = listOf(
                            Layer2DItem(
                                name = "Aarav",
                                characterId = "char_aarav",
                                skinColorHex = "#E6A87C",
                                outfitColorHex = "#22D3EE",
                                hairColorHex = "#1E293B",
                                x = 0.28f,
                                y = 0.68f,
                                action = CharacterAction.WALK,
                                expression = FacialExpression.HAPPY,
                                keyframes = listOf(
                                    Keyframe2D(timeFraction = 0f, x = 0.22f, y = 0.68f, action = CharacterAction.WALK, expression = FacialExpression.HAPPY),
                                    Keyframe2D(timeFraction = 1f, x = 0.62f, y = 0.68f, action = CharacterAction.WAVE, expression = FacialExpression.HAPPY)
                                )
                            )
                        )
                    ),
                    TimelineClip(
                        title = "Scene 2 • 3D Lantern Stage",
                        clipType = ClipType.SCENE_3D,
                        bundledBackdropKey = "fantasy",
                        durationMs = 4000L,
                        trimEndMs = 4000L,
                        transition = TransitionType.ZOOM_IN,
                        overlayText = "Sharing Light",
                        objects3D = listOf(
                            Scene3DObject(
                                name = "Kino Bot",
                                meshPreset = Mesh3DPreset.HERO_BOT,
                                colorHex = "#22D3EE"
                            )
                        )
                    )
                ),
                audioTracks = listOf(
                    AudioTrackItem(
                        title = "Scene 1 Narration (TTS)",
                        kind = AudioKind.NARRATION,
                        ttsText = "At golden hour, Aarav strolled beside the old banyan tree.",
                        language = StudioLanguage.ENGLISH,
                        startMs = 0L,
                        durationMs = 4000L
                    )
                ),
                subtitles = listOf(
                    SubtitleCue(
                        startMs = 0L,
                        endMs = 3800L,
                        text = "At golden hour, Aarav strolled beside the old banyan tree.",
                        language = StudioLanguage.ENGLISH
                    ),
                    SubtitleCue(
                        startMs = 4000L,
                        endMs = 7800L,
                        text = "When we share our light, the whole forest glows.",
                        language = StudioLanguage.ENGLISH
                    )
                )
            )
            saveProject(sampleProject)
        }
    }
}
