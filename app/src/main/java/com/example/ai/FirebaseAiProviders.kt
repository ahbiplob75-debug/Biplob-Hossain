package com.example.ai

import android.graphics.Bitmap
import android.util.Log
import com.example.domain.model.CharacterProfile
import com.example.domain.model.StoryCategory
import com.example.domain.model.StoryScriptData
import com.example.domain.model.StoryboardScene
import com.example.domain.model.StudioLanguage
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.ImagePart
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.ResponseModality
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withTimeout
import org.json.JSONObject

private const val TAG = "FirebaseAiProviders"
private const val PRIMARY_TIMEOUT_MS = 25_000L
private const val FALLBACK_TIMEOUT_MS = 35_000L
private const val IMAGE_TIMEOUT_MS = 60_000L

private val TRANSIENT_HTTP_REGEX = Regex("\\b(?:429|503|504)\\b")
private val NON_TRANSIENT_HTTP_REGEX = Regex("\\b(?:400|401|403)\\b")
private val TRANSIENT_PHRASES = listOf(
    "unavailable",
    "overloaded",
    "high demand",
    "resource exhausted",
    "resource_exhausted",
    "quota",
    "rate limit",
    "too many requests",
    "deadline exceeded"
)

private fun isTransientFailure(e: Exception): Boolean {
    if (e is RequestTimeoutException || e is QuotaExceededException) return true
    if (e is ServerException) {
        val msg = e.message.orEmpty().lowercase()
        if ("app check" in msg || NON_TRANSIENT_HTTP_REGEX.containsMatchIn(msg)) return false
        return TRANSIENT_HTTP_REGEX.containsMatchIn(msg) ||
            TRANSIENT_PHRASES.any { it in msg }
    }
    return false
}

private suspend fun <T> runWithFailover(
    primary: GenerativeModel,
    fallback: GenerativeModel,
    block: suspend (GenerativeModel) -> T
): T {
    try {
        return withTimeout(PRIMARY_TIMEOUT_MS) { block(primary) }
    } catch (e: TimeoutCancellationException) {
        currentCoroutineContext().ensureActive()
        Log.w(TAG, "Primary model timed out; failing over to flash-lite", e)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        if (!isTransientFailure(e)) throw e
        Log.w(TAG, "Primary model hit transient error; failing over to flash-lite", e)
    }
    return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallback) }
}

class FirebaseAiStoryProvider : AiStoryProvider, AiCharacterProvider {
    override val providerName: String = "Gemini (Firebase AI Logic)"

    private val storySchema = Schema.obj(
        properties = mapOf(
            "title" to Schema.string(description = "Catchy story title in target language"),
            "synopsis" to Schema.string(description = "2-sentence summary in target language"),
            "characters" to Schema.array(
                items = Schema.obj(
                    properties = mapOf(
                        "name" to Schema.string(),
                        "description" to Schema.string(),
                        "clothing" to Schema.string(),
                        "hairstyle" to Schema.string(),
                        "primaryColorHex" to Schema.string(description = "Hex color like #22D3EE"),
                        "secondaryColorHex" to Schema.string(description = "Hex color like #F59E0B")
                    )
                )
            ),
            "scenes" to Schema.array(
                items = Schema.obj(
                    properties = mapOf(
                        "sceneNumber" to Schema.integer(),
                        "title" to Schema.string(),
                        "narration" to Schema.string(description = "Voiceover narration in target language"),
                        "dialogue" to Schema.string(description = "Character spoken dialogue in target language"),
                        "visualPrompt" to Schema.string(description = "Detailed visual scene prompt in English"),
                        "durationSec" to Schema.integer(),
                        "backdropKey" to Schema.enumeration(listOf("village", "fantasy", "park", "night", "city", "room", "studio"))
                    )
                )
            )
        )
    )

    private fun storyConfig(level: ThinkingLevel) = generationConfig {
        responseMimeType = "application/json"
        responseSchema = storySchema
        maxOutputTokens = 4096
        thinkingConfig = thinkingConfig { thinkingLevel = level }
    }

    private val primaryStoryModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-4-hydrogen",
            generationConfig = storyConfig(ThinkingLevel.LOW),
            systemInstruction = content {
                text(
                    "You are an animation film writer and storyboard director. " +
                        "Write family-friendly, culturally respectful original scripts in the exact requested language " +
                        "(Bengali বাংলা script for bn, Hindi हिंदी Devanagari script for hi, or English for en). " +
                        "Keep visual prompts descriptive for consistent characters across scenes."
                )
            }
        )
    }

    private val fallbackStoryModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-3.5-flash-lite",
            generationConfig = storyConfig(ThinkingLevel.MINIMAL),
            systemInstruction = content {
                text(
                    "You are an animation film writer and storyboard director. " +
                        "Write family-friendly, culturally respectful original scripts in the exact requested language " +
                        "(Bengali বাংলা script for bn, Hindi हिंदी Devanagari script for hi, or English for en)."
                )
            }
        )
    }

    private val characterSchema = Schema.obj(
        properties = mapOf(
            "name" to Schema.string(),
            "description" to Schema.string(),
            "clothing" to Schema.string(),
            "hairstyle" to Schema.string(),
            "primaryColorHex" to Schema.string(),
            "secondaryColorHex" to Schema.string(),
            "skinColorHex" to Schema.string(),
            "hairColorHex" to Schema.string()
        )
    )

    private fun characterConfig(level: ThinkingLevel) = generationConfig {
        responseMimeType = "application/json"
        responseSchema = characterSchema
        maxOutputTokens = 2048
        thinkingConfig = thinkingConfig { thinkingLevel = level }
    }

    private val primaryCharacterModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-4-hydrogen",
            generationConfig = characterConfig(ThinkingLevel.LOW)
        )
    }

    private val fallbackCharacterModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-3.5-flash-lite",
            generationConfig = characterConfig(ThinkingLevel.MINIMAL)
        )
    }

    override suspend fun generateStoryAndStoryboard(
        idea: String,
        category: StoryCategory,
        language: StudioLanguage,
        sceneCount: Int
    ): Result<GeneratedStoryResult> {
        return try {
            val isLongSeed = idea.trim().length > 100 || idea.contains('\n')
            val prompt = """
                Convert this ${if (isLongSeed) "pasted story" else "story idea"} into an expressive 2D cartoon storyboard.
                ${if (isLongSeed) "Preserve the user's plot, characters, and events faithfully while formatting them into vivid cartoon scenes with natural spoken dialogues." else "Expand the idea into a vivid animated story."}
                Language: ${language.englishName} (${language.nativeLabel}, code=${language.code}).
                Write title, synopsis, character descriptions, narration, and dialogue in ${language.englishName} (${language.nativeLabel}).
                Category: ${category.labelEn}
                Number of scenes: $sceneCount
                User Story / Seed: $idea
            """.trimIndent()

            val jsonText = runWithFailover(primaryStoryModel, fallbackStoryModel) { model ->
                val sb = StringBuilder()
                model.generateContentStream(prompt).collect { chunk ->
                    sb.append(chunk.text.orEmpty())
                }
                sb.toString()
            }

            if (jsonText.isBlank()) {
                return Result.failure(IllegalStateException("Gemini returned an empty response."))
            }

            val root = JSONObject(jsonText)
            val title = root.optString("title", "Untitled Story")
            val synopsis = root.optString("synopsis", "")

            val charsJson = root.optJSONArray("characters")
            val characters = buildList {
                if (charsJson != null) {
                    for (i in 0 until charsJson.length()) {
                        val c = charsJson.getJSONObject(i)
                        add(
                            CharacterProfile(
                                name = c.optString("name", "Character ${i + 1}"),
                                description = c.optString("description", ""),
                                clothing = c.optString("clothing", "Casual studio outfit"),
                                hairstyle = c.optString("hairstyle", "Short dark hair"),
                                primaryColorHex = sanitizeHex(c.optString("primaryColorHex"), "#22D3EE"),
                                secondaryColorHex = sanitizeHex(c.optString("secondaryColorHex"), "#F59E0B"),
                                styleTag = "AI Story Cast"
                            )
                        )
                    }
                }
            }

            val scenesJson = root.optJSONArray("scenes")
            val charNames = characters.map { it.name }
            val scenes = buildList {
                if (scenesJson != null) {
                    for (i in 0 until scenesJson.length()) {
                        val s = scenesJson.getJSONObject(i)
                        add(
                            StoryboardScene(
                                sceneNumber = s.optInt("sceneNumber", i + 1),
                                title = s.optString("title", "Scene ${i + 1}"),
                                narration = s.optString("narration", ""),
                                dialogue = s.optString("dialogue", ""),
                                visualPrompt = s.optString("visualPrompt", ""),
                                durationSec = s.optInt("durationSec", 4).coerceIn(2, 15),
                                characterNames = charNames,
                                backdropKey = s.optString("backdropKey", "village")
                            )
                        )
                    }
                }
            }

            val fullScript = scenes.joinToString("\n\n") { sc ->
                "Scene ${sc.sceneNumber}: ${sc.title}\n" +
                    "Narration: ${sc.narration}\n" +
                    "Dialogue: ${sc.dialogue}"
            }

            Result.success(
                GeneratedStoryResult(
                    story = StoryScriptData(
                        idea = idea,
                        category = category,
                        language = language,
                        title = title,
                        synopsis = synopsis,
                        fullScript = fullScript,
                        scenes = scenes,
                        generatedByAi = true
                    ),
                    suggestedCharacters = characters,
                    providerUsed = providerName
                )
            )
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "Story generation timed out", e)
            Result.failure(IllegalStateException("AI request timed out. Check connection or use Offline Story Builder."))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Story generation failed", e)
            Result.failure(e)
        }
    }

    override suspend fun generateCharacterSheet(
        prompt: String,
        language: StudioLanguage,
        styleTag: String
    ): Result<CharacterProfile> {
        return try {
            val fullPrompt = "Design a consistent animation character sheet in ${language.englishName} " +
                "for style '$styleTag' based on: $prompt. Provide valid 6-digit #RRGGBB hex colors."

            val jsonText = runWithFailover(primaryCharacterModel, fallbackCharacterModel) { model ->
                val sb = StringBuilder()
                model.generateContentStream(fullPrompt).collect { chunk ->
                    sb.append(chunk.text.orEmpty())
                }
                sb.toString()
            }

            val obj = JSONObject(jsonText)
            Result.success(
                CharacterProfile(
                    name = obj.optString("name", "Hero"),
                    description = obj.optString("description", prompt),
                    clothing = obj.optString("clothing", "Adventure jacket"),
                    hairstyle = obj.optString("hairstyle", "Layered hair"),
                    primaryColorHex = sanitizeHex(obj.optString("primaryColorHex"), "#22D3EE"),
                    secondaryColorHex = sanitizeHex(obj.optString("secondaryColorHex"), "#F59E0B"),
                    skinColorHex = sanitizeHex(obj.optString("skinColorHex"), "#E6A87C"),
                    hairColorHex = sanitizeHex(obj.optString("hairColorHex"), "#1E293B"),
                    styleTag = styleTag
                )
            )
        } catch (e: TimeoutCancellationException) {
            Result.failure(IllegalStateException("Character generation timed out."))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Character sheet generation failed", e)
            Result.failure(e)
        }
    }

    private fun sanitizeHex(raw: String, fallback: String): String {
        val trimmed = raw.trim()
        return if (Regex("^#[0-9A-Fa-f]{6}$").matches(trimmed)) trimmed else fallback
    }
}

class FirebaseAiImageProvider : AiImageProvider {
    override val providerName: String = "Gemini Nano Banana 2.1"

    private val imageModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-nano-banana-2.1",
            generationConfig = generationConfig {
                responseModalities = listOf(ResponseModality.IMAGE)
            }
        )
    }

    override suspend fun generateSceneImage(prompt: String): Result<Bitmap> {
        return try {
            val bitmap = withTimeout(IMAGE_TIMEOUT_MS) {
                val response = imageModel.generateContent(prompt)
                response.candidates.firstOrNull()
                    ?.content?.parts?.filterIsInstance<ImagePart>()
                    ?.firstOrNull()?.image
            }
            if (bitmap != null) {
                Result.success(bitmap)
            } else {
                Result.failure(IllegalStateException("No image returned by Gemini image model."))
            }
        } catch (e: TimeoutCancellationException) {
            Result.failure(IllegalStateException("Image generation timed out after 60 seconds."))
        } catch (e: QuotaExceededException) {
            Result.failure(IllegalStateException("Free-tier / Blaze image quota reached. Try later or upload your own photo."))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "AI image generation failed", e)
            Result.failure(e)
        }
    }
}
