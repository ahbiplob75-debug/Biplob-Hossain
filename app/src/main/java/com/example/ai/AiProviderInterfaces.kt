package com.example.ai

import android.graphics.Bitmap
import com.example.domain.model.CharacterProfile
import com.example.domain.model.StoryCategory
import com.example.domain.model.StoryScriptData
import com.example.domain.model.StudioLanguage

enum class ProviderHealth {
    ONLINE_READY,
    OFFLINE_MODE,
    CONSENT_REQUIRED,
    RATE_LIMITED,
    UNAVAILABLE_LOCAL_ONLY
}

data class AiProviderDescriptor(
    val id: String,
    val title: String,
    val capability: String,
    val health: ProviderHealth,
    val quotaSummary: String,
    val requiresConsentOrBlaze: Boolean = false
)

data class GeneratedStoryResult(
    val story: StoryScriptData,
    val suggestedCharacters: List<CharacterProfile>,
    val providerUsed: String
)

interface AiStoryProvider {
    val providerName: String
    suspend fun generateStoryAndStoryboard(
        idea: String,
        category: StoryCategory,
        language: StudioLanguage,
        sceneCount: Int = 4
    ): Result<GeneratedStoryResult>
}

interface AiCharacterProvider {
    val providerName: String
    suspend fun generateCharacterSheet(
        prompt: String,
        language: StudioLanguage,
        styleTag: String
    ): Result<CharacterProfile>
}

interface AiImageProvider {
    val providerName: String
    suspend fun generateSceneImage(prompt: String): Result<Bitmap>
}
