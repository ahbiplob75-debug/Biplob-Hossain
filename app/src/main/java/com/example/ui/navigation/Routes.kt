package com.example.ui.navigation

import kotlinx.serialization.Serializable

@Serializable
sealed interface StudioRoute {
    @Serializable data object Dashboard : StudioRoute
    @Serializable data object StoryWorkflow : StudioRoute
    @Serializable data object Studio2D : StudioRoute
    @Serializable data object Studio3D : StudioRoute
    @Serializable data object RealisticStudio : StudioRoute
    @Serializable data object CharacterLibrary : StudioRoute
    @Serializable data object VoiceAudioStudio : StudioRoute
    @Serializable data object SubtitleEditor : StudioRoute
    @Serializable data object TimelineEditor : StudioRoute
    @Serializable data object ProjectsManager : StudioRoute
    @Serializable data object ExportScreen : StudioRoute
    @Serializable data object SettingsAndPrivacy : StudioRoute
}
