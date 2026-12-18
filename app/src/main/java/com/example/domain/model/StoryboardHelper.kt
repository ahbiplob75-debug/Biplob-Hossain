package com.example.domain.model

object StoryboardHelper {

    fun renumberScenes(scenes: List<StoryboardScene>): List<StoryboardScene> =
        scenes.mapIndexed { idx, scene -> scene.copy(sceneNumber = idx + 1) }

    fun moveScene(scenes: List<StoryboardScene>, index: Int, delta: Int): List<StoryboardScene> {
        val target = index + delta
        if (index !in scenes.indices || target !in scenes.indices) return scenes
        val mutable = scenes.toMutableList()
        val item = mutable.removeAt(index)
        mutable.add(target, item)
        return renumberScenes(mutable)
    }

    fun deleteScene(scenes: List<StoryboardScene>, sceneId: String): List<StoryboardScene> {
        if (scenes.size <= 1) return scenes
        return renumberScenes(scenes.filterNot { it.id == sceneId })
    }

    fun addBlankScene(scenes: List<StoryboardScene>, language: StudioLanguage): List<StoryboardScene> {
        val nextNum = scenes.size + 1
        val title = when (language) {
            StudioLanguage.BENGALI -> "দৃশ্য $nextNum"
            StudioLanguage.HINDI -> "दृश्य $nextNum"
            StudioLanguage.ENGLISH -> "Scene $nextNum"
        }
        val newScene = StoryboardScene(
            sceneNumber = nextNum,
            title = title,
            dialogue = "",
            narration = "",
            visualPrompt = "Consistent animated scene $nextNum, expressive lighting",
            durationSec = 5,
            backdropKey = if (nextNum % 2 == 0) "fantasy" else "village"
        )
        return renumberScenes(scenes + newScene)
    }

    /**
     * Appends consistent character appearance, outfit, hairstyle, and color descriptors
     * from saved CharacterProfile entries into each scene's visualPrompt without duplicating tags.
     */
    fun applyCharacterConsistency(
        scenes: List<StoryboardScene>,
        characters: List<CharacterProfile>
    ): List<StoryboardScene> {
        if (characters.isEmpty()) return scenes
        return scenes.map { scene ->
            val matched = if (scene.characterNames.isNotEmpty()) {
                scene.characterNames.mapNotNull { cname ->
                    characters.firstOrNull { it.name.equals(cname, ignoreCase = true) }
                }
            } else emptyList()
            val cast = matched.ifEmpty { characters.take(2) }
            val sheetTag = cast.joinToString("; ") { ch ->
                "${ch.name} (${ch.styleTag}, outfit: ${ch.clothing}, hair: ${ch.hairstyle}, accent ${ch.primaryColorHex})"
            }
            val cleanedPrompt = scene.visualPrompt.substringBefore(" | Cast Continuity:").trim()
            val nextPrompt = if (cleanedPrompt.isBlank()) {
                "Scene ${scene.sceneNumber}: ${scene.title} | Cast Continuity: $sheetTag"
            } else {
                "$cleanedPrompt | Cast Continuity: $sheetTag"
            }
            scene.copy(
                visualPrompt = nextPrompt,
                characterNames = if (scene.characterNames.isEmpty()) cast.map { it.name } else scene.characterNames
            )
        }
    }

    /**
     * Converts a user-pasted story or script (Bengali, Hindi, or English) directly into
     * ordered StoryboardScene items without discarding or rewriting the user's text.
     */
    fun splitPastedStoryToStoryboard(
        rawStory: String,
        category: StoryCategory,
        language: StudioLanguage,
        castNames: List<String> = emptyList()
    ): StoryScriptData {
        val cleaned = rawStory.replace("\r\n", "\n").trim()
        val paragraphChunks = cleaned
            .split(Regex("\n+"))
            .map { it.trim() }
            .filter { it.isNotBlank() }

        val rawSegments = if (paragraphChunks.size >= 2) {
            paragraphChunks
        } else {
            // Split single block by Bengali/Hindi danda (।) or Latin sentence punctuation
            cleaned.split(Regex("(?<=[।.!?])\\s+"))
                .map { it.trim() }
                .filter { it.isNotBlank() }
        }.ifEmpty { listOf(cleaned) }

        // Group into at most 8 manageable scenes so long pasted stories fit cleanly on timeline
        val maxScenes = 8
        val groupedSegments = if (rawSegments.size <= maxScenes) {
            rawSegments
        } else {
            val chunkSize = (rawSegments.size + maxScenes - 1) / maxScenes
            rawSegments.chunked(chunkSize).map { it.joinToString(" ") }
        }

        val scenes = groupedSegments.mapIndexed { idx, segment ->
            val sceneNum = idx + 1
            val defaultTitle = when (language) {
                StudioLanguage.BENGALI -> "দৃশ্য $sceneNum"
                StudioLanguage.HINDI -> "दृश्य $sceneNum"
                StudioLanguage.ENGLISH -> "Scene $sceneNum"
            }
            val colonIdx = segment.indexOf(':')
            val hasDialogueSpeaker = colonIdx in 2..28 && !segment.substring(0, colonIdx).contains('\n')
            val narration = if (hasDialogueSpeaker) "" else segment
            val dialogue = if (hasDialogueSpeaker) segment else ""
            val dur = (segment.length / 20).coerceIn(4, 12)
            StoryboardScene(
                sceneNumber = sceneNum,
                title = defaultTitle,
                narration = narration,
                dialogue = dialogue,
                visualPrompt = "${category.labelEn} 2D cartoon scene $sceneNum: ${segment.take(120)}",
                durationSec = dur,
                characterNames = castNames,
                backdropKey = detectBackdropKey(segment, sceneNum)
            )
        }

        val firstLine = rawSegments.firstOrNull().orEmpty().take(36)
        val title = firstLine.ifBlank { category.label(language) }
        val synopsis = when (language) {
            StudioLanguage.BENGALI -> "আপনার লেখা/পেস্ট করা গল্প থেকে তৈরি ${scenes.size}টি ২ডি কার্টুন দৃশ্য"
            StudioLanguage.HINDI -> "आपकी लिखी/पेस्ट की गई कहानी से बने ${scenes.size} 2D कार्टून दृश्य"
            StudioLanguage.ENGLISH -> "User story converted into ${scenes.size} 2D cartoon scenes."
        }
        return StoryScriptData(
            idea = cleaned,
            category = category,
            language = language,
            title = title,
            synopsis = synopsis,
            fullScript = cleaned,
            scenes = scenes,
            generatedByAi = false
        )
    }

    fun detectBackdropKey(text: String, sceneNum: Int): String {
        val lower = text.lowercase()
        return when {
            listOf("রাত", "চাঁদ", "তারা", "অন্ধকার", "ভয়", "ভূত", "night", "moon", "star", "dark", "ghost", "रात", "चाँद", "अंधेरा").any { it in lower } -> "night"
            listOf("পার্ক", "বাগান", "মাঠ", "ফুল", "গাছ", "খেলা", "park", "garden", "playground", "flower", "पार्क", "बगीचा", "मैदान").any { it in lower } -> "park"
            listOf("শহর", "রাস্তা", "গাড়ি", "বাস", "দোকান", "বাজার", "city", "street", "road", "town", "car", "market", "शहर", "सड़क", "बाज़ार").any { it in lower } -> "city"
            listOf("ঘর", "বাড়ি", "রুম", "স্কুল", "ক্লাস", "টেবিল", "room", "house", "home", "school", "class", "कमरा", "घर", "स्कूल").any { it in lower } -> "room"
            listOf("বন", "জঙ্গল", "জাদু", "পরী", "স্বপ্ন", "লণ্ঠন", "forest", "magic", "lantern", "fairy", "dream", "जंगल", "जादू").any { it in lower } -> "fantasy"
            listOf("গ্রাম", "নদী", "নৌকা", "পুকুর", "কৃষক", "village", "river", "boat", "pond", "गाँव", "नदी").any { it in lower } -> "village"
            else -> when (sceneNum % 4) {
                1 -> "village"
                2 -> "park"
                3 -> "fantasy"
                else -> "city"
            }
        }
    }

    fun inferActionAndExpression(
        text: String,
        isSpeakingCharacter: Boolean
    ): Pair<CharacterAction, FacialExpression> {
        val lower = text.lowercase()
        val expression = when {
            listOf("খুশি", "হাসি", "আনন্দ", "মজা", "সুন্দর", "happy", "smile", "joy", "laugh", "fun", "खुश", "हँसी").any { it in lower } -> FacialExpression.HAPPY
            listOf("দুঃখ", "কান্না", "মন খারাপ", "কষ্ট", "sad", "cry", "sorry", "tear", "दुःख", "रो").any { it in lower } -> FacialExpression.SAD
            listOf("অবাক", "আশ্চর্য", "ভয়", "হঠাৎ", "wow", "surprise", "shock", "sudden", "!", "हैरान").any { it in lower } -> FacialExpression.SURPRISED
            listOf("রাগ", "রেগে", "বকা", "ঝগড়া", "angry", "mad", "shout", "गुस्सा").any { it in lower } -> FacialExpression.ANGRY
            isSpeakingCharacter -> FacialExpression.SPEAKING
            else -> FacialExpression.HAPPY
        }
        val action = when {
            listOf("দৌড়", "তাড়া", "পাল", "run", "chase", "sprint", "दौड़").any { it in lower } -> CharacterAction.RUN
            listOf("হাঁট", "চলো", "যাচ্ছে", "গেল", "walk", "go", "stroll", "चल").any { it in lower } -> CharacterAction.WALK
            listOf("লাফ", "খেলা", "নাচ", "উড়", "jump", "play", "dance", "leap", "कूद", "खेल").any { it in lower } -> CharacterAction.JUMP
            listOf("হাত", "ডাক", "বিদায়", "হ্যালো", "স্বাগত", "wave", "hello", "bye", "welcome", "नमस्ते").any { it in lower } -> CharacterAction.WAVE
            isSpeakingCharacter -> CharacterAction.TALK
            else -> CharacterAction.IDLE
        }
        return action to expression
    }
}
