package com.example.domain.model

import kotlinx.serialization.Serializable
import java.util.UUID

@Serializable
data class Keyframe2D(
    val id: String = UUID.randomUUID().toString(),
    val timeFraction: Float = 0f,
    val x: Float = 0.5f,
    val y: Float = 0.65f,
    val scale: Float = 1f,
    val rotationDeg: Float = 0f,
    val action: CharacterAction = CharacterAction.IDLE,
    val expression: FacialExpression = FacialExpression.NEUTRAL
)

@Serializable
data class Layer2DItem(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val characterId: String? = null,
    val customImageUri: String? = null,
    val skinColorHex: String = "#F2B880",
    val outfitColorHex: String = "#22D3EE",
    val hairColorHex: String = "#1E293B",
    val x: Float = 0.5f,
    val y: Float = 0.65f,
    val scale: Float = 1f,
    val rotationDeg: Float = 0f,
    val flipHorizontal: Boolean = false,
    val action: CharacterAction = CharacterAction.IDLE,
    val expression: FacialExpression = FacialExpression.NEUTRAL,
    val headScale: Float = 1.0f,
    val bodyWidthScale: Float = 1.0f,
    val keyframes: List<Keyframe2D> = emptyList()
)

@Serializable
data class Keyframe3D(
    val id: String = UUID.randomUUID().toString(),
    val timeFraction: Float = 0f,
    val posX: Float = 0f,
    val posY: Float = 0f,
    val posZ: Float = 0f,
    val rotX: Float = 12f,
    val rotY: Float = 25f,
    val rotZ: Float = 0f,
    val scale: Float = 1f
)

@Serializable
data class Scene3DObject(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val meshPreset: Mesh3DPreset = Mesh3DPreset.HERO_BOT,
    val glbUri: String? = null,
    val colorHex: String = "#22D3EE",
    val posX: Float = 0f,
    val posY: Float = 0f,
    val posZ: Float = 0f,
    val rotX: Float = 12f,
    val rotY: Float = 25f,
    val rotZ: Float = 0f,
    val scale: Float = 1f,
    val keyframes: List<Keyframe3D> = emptyList()
)

@Serializable
data class Lighting3DConfig(
    val azimuthDeg: Float = 35f,
    val elevationDeg: Float = 55f,
    val intensity: Float = 1.0f,
    val ambient: Float = 0.35f,
    val lightColorHex: String = "#FFF7ED"
)

@Serializable
data class Camera3DConfig(
    val yawDeg: Float = 20f,
    val pitchDeg: Float = 14f,
    val distance: Float = 4.2f,
    val autoOrbitSpeed: Float = 0f
)

@Serializable
data class TimelineClip(
    val id: String = UUID.randomUUID().toString(),
    val title: String,
    val clipType: ClipType = ClipType.SCENE_2D,
    val mediaUri: String? = null,
    val bundledBackdropKey: String = "village",
    val backgroundHex: String = "#142033",
    val durationMs: Long = 4000L,
    val trimStartMs: Long = 0L,
    val trimEndMs: Long = 4000L,
    val speed: Float = 1.0f,
    val transition: TransitionType = TransitionType.CROSSFADE,
    val cameraMovement: CameraMovement = CameraMovement.STATIC,
    val colorFilter: ColorFilterPreset = ColorFilterPreset.NATURAL,
    val cropZoom: Float = 1.0f,
    val panX: Float = 0f,
    val panY: Float = 0f,
    val removeBackgroundChroma: Boolean = false,
    val layers2D: List<Layer2DItem> = emptyList(),
    val objects3D: List<Scene3DObject> = emptyList(),
    val lighting3D: Lighting3DConfig = Lighting3DConfig(),
    val camera3D: Camera3DConfig = Camera3DConfig(),
    val overlayText: String = "",
    val speechBubbleText: String = "",
    val textAnimation: TextAnimationStyle = TextAnimationStyle.FADE_IN,
    val visualPrompt: String = ""
)

@Serializable
data class AudioTrackItem(
    val id: String = UUID.randomUUID().toString(),
    val title: String,
    val kind: AudioKind,
    val sourceUri: String? = null,
    val ttsText: String? = null,
    val language: StudioLanguage = StudioLanguage.ENGLISH,
    val voicePitch: Float = 1.0f,
    val voiceRate: Float = 1.0f,
    val startMs: Long = 0L,
    val durationMs: Long = 4000L,
    val volume: Float = 1.0f,
    val isMuted: Boolean = false,
    val builtinPreset: String? = null
)

@Serializable
data class SubtitleCue(
    val id: String = UUID.randomUUID().toString(),
    val startMs: Long,
    val endMs: Long,
    val text: String,
    val language: StudioLanguage = StudioLanguage.ENGLISH,
    val fontStyle: SubtitleFontStyle = SubtitleFontStyle.MODERN_SANS,
    val fontSizeScale: Float = 1.0f,
    val textColorHex: String = "#FFFFFF",
    val bgColorHex: String = "#0A0F1A",
    val position: SubtitlePosition = SubtitlePosition.BOTTOM
)

@Serializable
data class CharacterProfile(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val description: String,
    val clothing: String,
    val hairstyle: String,
    val primaryColorHex: String = "#22D3EE",
    val secondaryColorHex: String = "#F59E0B",
    val skinColorHex: String = "#F2B880",
    val hairColorHex: String = "#1E293B",
    val headScale: Float = 1.0f,
    val bodyWidthScale: Float = 1.0f,
    val proportionsScale: Float = 1.0f,
    val referenceImageUri: String? = null,
    val styleTag: String = "2D Cartoon",
    val createdAt: Long = System.currentTimeMillis()
)

@Serializable
data class StoryboardScene(
    val id: String = UUID.randomUUID().toString(),
    val sceneNumber: Int,
    val title: String,
    val dialogue: String,
    val narration: String,
    val visualPrompt: String,
    val durationSec: Int = 5,
    val characterNames: List<String> = emptyList(),
    val imageUri: String? = null,
    val backdropKey: String = "village"
)

@Serializable
data class StoryScriptData(
    val idea: String = "",
    val category: StoryCategory = StoryCategory.MORAL_STORIES,
    val language: StudioLanguage = StudioLanguage.ENGLISH,
    val title: String = "",
    val synopsis: String = "",
    val fullScript: String = "",
    val scenes: List<StoryboardScene> = emptyList(),
    val generatedByAi: Boolean = false
)

@Serializable
data class VideoProject(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val studioMode: StudioMode = StudioMode.HYBRID_STORY,
    val language: StudioLanguage = StudioLanguage.ENGLISH,
    val category: StoryCategory = StoryCategory.MORAL_STORIES,
    val aspectRatio: AspectRatioOption = AspectRatioOption.LANDSCAPE_16_9,
    val resolution: ResolutionOption = ResolutionOption.P720,
    val storyData: StoryScriptData = StoryScriptData(),
    val clips: List<TimelineClip> = emptyList(),
    val audioTracks: List<AudioTrackItem> = emptyList(),
    val subtitles: List<SubtitleCue> = emptyList(),
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
    val lastExportPath: String? = null,
    val workflowStep: Int = 0
) {
    val totalDurationMs: Long
        get() = clips.sumOf { (it.durationMs / it.speed.coerceAtLeast(0.25f)).toLong() }.coerceAtLeast(1000L)
}
