package com.example.ai

import com.example.domain.model.CharacterProfile
import com.example.domain.model.StoryCategory
import com.example.domain.model.StoryScriptData
import com.example.domain.model.StoryboardHelper
import com.example.domain.model.StoryboardScene
import com.example.domain.model.StudioLanguage

class OfflineStoryEngine : AiStoryProvider {
    override val providerName: String = "Offline Creative Story Builder"

    override suspend fun generateStoryAndStoryboard(
        idea: String,
        category: StoryCategory,
        language: StudioLanguage,
        sceneCount: Int
    ): Result<GeneratedStoryResult> {
        val cleanIdea = idea.trim().ifBlank { category.label(language) }
        val count = sceneCount.coerceIn(2, 6)

        val characters = when (language) {
            StudioLanguage.BENGALI -> listOf(
                CharacterProfile(
                    name = "আরিফ",
                    description = "কৌতূহলী ও সৎ প্রধান চরিত্র।",
                    clothing = "নীল পাঞ্জাবি ও ফতুয়া",
                    hairstyle = "ছোট কালো চুল",
                    primaryColorHex = "#22D3EE",
                    secondaryColorHex = "#F59E0B",
                    styleTag = "Offline Cast"
                ),
                CharacterProfile(
                    name = "মীরা",
                    description = "বুদ্ধিমতী ও সহায়ক বন্ধু।",
                    clothing = "সোনালি ওড়না ও জামা",
                    hairstyle = "বেণী করা চুল",
                    primaryColorHex = "#F59E0B",
                    secondaryColorHex = "#FB7185",
                    styleTag = "Offline Cast"
                )
            )
            StudioLanguage.HINDI -> listOf(
                CharacterProfile(
                    name = "आरव",
                    description = "ईमानदार और जिज्ञासु मुख्य किरदार।",
                    clothing = "नीला कुर्ता और जैकेट",
                    hairstyle = "छोटे काले बाल",
                    primaryColorHex = "#22D3EE",
                    secondaryColorHex = "#F59E0B",
                    styleTag = "Offline Cast"
                ),
                CharacterProfile(
                    name = "अनन्या",
                    description = "समझदार और मददगार दोस्त।",
                    clothing = "सुनहरी चुनरी और पोशाक",
                    hairstyle = "चोटी",
                    primaryColorHex = "#F59E0B",
                    secondaryColorHex = "#FB7185",
                    styleTag = "Offline Cast"
                )
            )
            StudioLanguage.ENGLISH -> listOf(
                CharacterProfile(
                    name = "Aarav",
                    description = "Curious and kind-hearted lead character.",
                    clothing = "Cyan studio vest and rolled sleeves",
                    hairstyle = "Short dark curls",
                    primaryColorHex = "#22D3EE",
                    secondaryColorHex = "#F59E0B",
                    styleTag = "Offline Cast"
                ),
                CharacterProfile(
                    name = "Ananya",
                    description = "Thoughtful friend who guides the team.",
                    clothing = "Amber tunic and indigo scarf",
                    hairstyle = "Braided twin tails",
                    primaryColorHex = "#F59E0B",
                    secondaryColorHex = "#FB7185",
                    styleTag = "Offline Cast"
                )
            )
        }

        val isFullPastedStory = cleanIdea.contains('\n') || cleanIdea.length > 140
        if (isFullPastedStory) {
            val splitStory = StoryboardHelper.splitPastedStoryToStoryboard(
                rawStory = cleanIdea,
                category = category,
                language = language,
                castNames = characters.map { it.name }
            )
            return Result.success(
                GeneratedStoryResult(
                    story = splitStory,
                    suggestedCharacters = characters,
                    providerUsed = providerName
                )
            )
        }

        val scenes = (1..count).map { index ->
            buildScene(index, count, cleanIdea, category, language, characters.map { it.name })
        }

        val title = when (language) {
            StudioLanguage.BENGALI -> "${category.labelBn}: ${cleanIdea.take(28)}"
            StudioLanguage.HINDI -> "${category.labelHi}: ${cleanIdea.take(28)}"
            StudioLanguage.ENGLISH -> "${category.labelEn}: ${cleanIdea.take(28)}"
        }

        val synopsis = when (language) {
            StudioLanguage.BENGALI -> "অফলাইন টেমপ্লেট থেকে তৈরি ${count}টি দৃশ্যের গল্প — \"$cleanIdea\"।"
            StudioLanguage.HINDI -> "ऑफ़लाइन टेम्पलेट से बनी $count दृश्यों की कहानी — \"$cleanIdea\"।"
            StudioLanguage.ENGLISH -> "Offline $count-scene storyboard built around \"$cleanIdea\"."
        }

        val fullScript = scenes.joinToString("\n\n") { sc ->
            "${sc.sceneNumber}. ${sc.title}\n${sc.narration}\n${sc.dialogue}"
        }

        return Result.success(
            GeneratedStoryResult(
                story = StoryScriptData(
                    idea = cleanIdea,
                    category = category,
                    language = language,
                    title = title,
                    synopsis = synopsis,
                    fullScript = fullScript,
                    scenes = scenes,
                    generatedByAi = false
                ),
                suggestedCharacters = characters,
                providerUsed = providerName
            )
        )
    }

    private fun buildScene(
        index: Int,
        total: Int,
        idea: String,
        category: StoryCategory,
        language: StudioLanguage,
        cast: List<String>
    ): StoryboardScene {
        val backdrop = StoryboardHelper.detectBackdropKey("$idea $index", index)
        return when (language) {
            StudioLanguage.BENGALI -> {
                val (scTitle, narr, dial) = when (index) {
                    1 -> Triple(
                        "সূচনা দৃশ্য",
                        "গল্পের শুরু হয় শান্ত এক পরিবেশে: $idea।",
                        "${cast.first()}: চলো, আজ আমরা নতুন কিছু শিখি এবং দেখি।"
                    )
                    total -> Triple(
                        "সমাপ্তি ও শিক্ষা",
                        "সবশেষে তারা বুঝতে পারে সত্য, ধৈর্য ও ভালোবাসাই আসল শক্তি।",
                        "${cast.last()}: আমরা একসাথে থাকলে যেকোনো বাধা পেরোতে পারি!"
                    )
                    else -> Triple(
                        "দৃশ্য $index: মূল ঘটনা",
                        "${category.labelBn}-এর পথে নতুন এক মোড় দেখা দেয়।",
                        "${cast.first()}: দেখো, এই মুহূর্তটি আমাদের জন্য কতটা গুরুত্বপূর্ণ!"
                    )
                }
                StoryboardScene(
                    sceneNumber = index,
                    title = scTitle,
                    narration = narr,
                    dialogue = dial,
                    visualPrompt = "2D animated scene $index for ${category.labelEn}: $idea",
                    durationSec = 4,
                    characterNames = cast,
                    backdropKey = backdrop
                )
            }
            StudioLanguage.HINDI -> {
                val (scTitle, narr, dial) = when (index) {
                    1 -> Triple(
                        "शुरुआती दृश्य",
                        "कहानी की शुरुआत शांत माहौल में होती है: $idea।",
                        "${cast.first()}: चलो आज मिलकर कुछ नया सीखते हैं।"
                    )
                    total -> Triple(
                        "निष्कर्ष और सीख",
                        "अंत में उन्हें समझ आता है कि धैर्य और सहयोग ही सच्ची ताकत है।",
                        "${cast.last()}: साथ मिलकर हम हर मुश्किल पार कर सकते हैं!"
                    )
                    else -> Triple(
                        "दृश्य $index: मुख्य मोड़",
                        "${category.labelHi} की यात्रा में एक नया मोड़ आता है।",
                        "${cast.first()}: देखो, यह पल हमारे लिए कितना खास है!"
                    )
                }
                StoryboardScene(
                    sceneNumber = index,
                    title = scTitle,
                    narration = narr,
                    dialogue = dial,
                    visualPrompt = "2D animated scene $index for ${category.labelEn}: $idea",
                    durationSec = 4,
                    characterNames = cast,
                    backdropKey = backdrop
                )
            }
            StudioLanguage.ENGLISH -> {
                val (scTitle, narr, dial) = when (index) {
                    1 -> Triple(
                        "Opening Scene",
                        "Our story begins with a bright morning: $idea.",
                        "${cast.first()}: Look closely—every small step starts a great journey."
                    )
                    total -> Triple(
                        "Resolution & Takeaway",
                        "At the end of the day, kindness and teamwork shine brightest.",
                        "${cast.last()}: Together we turned a simple idea into something unforgettable!"
                    )
                    else -> Triple(
                        "Scene $index: Turning Point",
                        "As the ${category.labelEn} unfolds, an unexpected moment changes their plan.",
                        "${cast.first()}: Let's stay calm and figure this out step by step."
                    )
                }
                StoryboardScene(
                    sceneNumber = index,
                    title = scTitle,
                    narration = narr,
                    dialogue = dial,
                    visualPrompt = "2D animated scene $index for ${category.labelEn}: $idea",
                    durationSec = 4,
                    characterNames = cast,
                    backdropKey = backdrop
                )
            }
        }
    }
}
