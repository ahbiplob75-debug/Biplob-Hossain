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
            val lines = segment.split(":").map { it.trim() }
            val hasDialogueSpeaker = lines.size >= 2 && lines[0].length in 2..22 && !lines[0].contains(' ')
            val narration = if (hasDialogueSpeaker) "" else segment
            val dialogue = if (hasDialogueSpeaker) segment else ""
            val dur = (segment.length / 22).coerceIn(4, 12)
            StoryboardScene(
                sceneNumber = sceneNum,
                title = defaultTitle,
                narration = narration,
                dialogue = dialogue,
                visualPrompt = "${category.labelEn} animated scene $sceneNum: ${segment.take(120)}",
                durationSec = dur,
                characterNames = castNames,
                backdropKey = if (sceneNum % 2 == 1) "village" else "fantasy"
            )
        }

        val firstLine = rawSegments.firstOrNull().orEmpty().take(36)
        val title = firstLine.ifBlank { category.label(language) }
        val synopsis = when (language) {
            StudioLanguage.BENGALI -> "ব্যবহারকারীর লেখা/পেস্ট করা গল্প (${scenes.size}টি দৃশ্য)"
            StudioLanguage.HINDI -> "उपयोगकर्ता की लिखी/पेस्ट की गई कहानी (${scenes.size} दृश्य)"
            StudioLanguage.ENGLISH -> "User script split into ${scenes.size} storyboard scenes."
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
}
