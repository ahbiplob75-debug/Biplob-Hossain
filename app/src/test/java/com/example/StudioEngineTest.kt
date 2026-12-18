package com.example

import com.example.ai.OfflineStoryEngine
import com.example.domain.model.AspectRatioOption
import com.example.domain.model.CharacterAction
import com.example.domain.model.CharacterProfile
import com.example.domain.model.FacialExpression
import com.example.domain.model.ResolutionOption
import com.example.domain.model.StoryCategory
import com.example.domain.model.StoryboardHelper
import com.example.domain.model.StoryboardScene
import com.example.domain.model.StudioLanguage
import com.example.domain.model.SubtitleCue
import com.example.domain.model.SubtitleFontStyle
import com.example.domain.model.SubtitlePosition
import com.example.domain.model.TimelineClip
import com.example.engine.Engine3DRenderer
import com.example.engine.MediaAudioMixer
import com.example.engine.PcmTrackSegment
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.ByteBuffer
import java.nio.ByteOrder

class StudioEngineTest {

    @Test
    fun offlineStoryEngine_generatesBengaliEnglishHindiStoryboards() = runTest {
        val engine = OfflineStoryEngine()
        for (lang in StudioLanguage.entries) {
            val res = engine.generateStoryAndStoryboard(
                idea = "A kind lantern maker",
                category = StoryCategory.MORAL_STORIES,
                language = lang,
                sceneCount = 3
            )
            assertTrue("Expected success for $lang", res.isSuccess)
            val story = res.getOrThrow()
            assertEquals(3, story.story.scenes.size)
            assertTrue(story.suggestedCharacters.isNotEmpty())
            assertTrue(story.story.title.isNotBlank())
        }
    }

    @Test
    fun aspectRatio_computesEvenDimensionsForMediaCodec() {
        val (w16, h16) = AspectRatioOption.LANDSCAPE_16_9.outputSize(ResolutionOption.P720)
        assertEquals(1280, w16)
        assertEquals(720, h16)

        val (w9, h9) = AspectRatioOption.PORTRAIT_9_16.outputSize(ResolutionOption.P480)
        assertEquals(480, w9)
        assertTrue(h9 % 2 == 0)

        val (w1, h1) = AspectRatioOption.SQUARE_1_1.outputSize(ResolutionOption.P1080)
        assertEquals(1080, w1)
        assertEquals(1080, h1)
    }

    @Test
    fun glbParser_parsesMinimalValidGlbContainer() {
        val json = """{"asset":{"version":"2.0"},"buffers":[{"byteLength":44}],"bufferViews":[{"buffer":0,"byteOffset":0,"byteLength":36},{"buffer":0,"byteOffset":36,"byteLength":6}],"accessors":[{"bufferView":0,"componentType":5126,"count":3,"type":"VEC3"},{"bufferView":1,"componentType":5123,"count":3,"type":"SCALAR"}],"meshes":[{"primitives":[{"attributes":{"POSITION":0},"indices":1}]}]}"""
        val jsonBytes = json.toByteArray(Charsets.UTF_8)
        val jsonPad = (4 - (jsonBytes.size % 4)) % 4
        val jsonChunkLen = jsonBytes.size + jsonPad

        val binChunkLen = 44
        val totalLen = 12 + 8 + jsonChunkLen + 8 + binChunkLen
        val bb = ByteBuffer.allocate(totalLen).order(ByteOrder.LITTLE_ENDIAN)
        bb.putInt(0x46546C67)
        bb.putInt(2)
        bb.putInt(totalLen)
        bb.putInt(jsonChunkLen)
        bb.putInt(0x4E4F534A)
        bb.put(jsonBytes)
        repeat(jsonPad) { bb.put(0x20.toByte()) }
        bb.putInt(binChunkLen)
        bb.putInt(0x004E4942)
        bb.putFloat(0f); bb.putFloat(1f); bb.putFloat(0f)
        bb.putFloat(-1f); bb.putFloat(-1f); bb.putFloat(0f)
        bb.putFloat(1f); bb.putFloat(-1f); bb.putFloat(0f)
        bb.putShort(0); bb.putShort(1); bb.putShort(2)
        bb.putShort(0)

        val mesh = Engine3DRenderer.parseGlbBytes(bb.array())
        assertNotNull("GLB parser should parse valid triangle mesh", mesh)
        assertEquals(3, mesh!!.vertices.size)
        assertEquals(1, mesh.faces.size)
    }

    @Test
    fun storyboardHelper_reordersAddsDeletesAndAppliesCharacterConsistency() {
        val scenes = listOf(
            StoryboardScene(id = "s1", sceneNumber = 1, title = "Intro", dialogue = "", narration = "", visualPrompt = "Morning river"),
            StoryboardScene(id = "s2", sceneNumber = 2, title = "Climax", dialogue = "", narration = "", visualPrompt = "Night bridge")
        )
        val moved = StoryboardHelper.moveScene(scenes, 0, 1)
        assertEquals("s2", moved[0].id)
        assertEquals(1, moved[0].sceneNumber)
        assertEquals("s1", moved[1].id)
        assertEquals(2, moved[1].sceneNumber)

        val added = StoryboardHelper.addBlankScene(moved, StudioLanguage.BENGALI)
        assertEquals(3, added.size)
        assertEquals(3, added.last().sceneNumber)

        val deleted = StoryboardHelper.deleteScene(added, "s2")
        assertEquals(2, deleted.size)
        assertEquals(1, deleted[0].sceneNumber)

        val cast = listOf(
            CharacterProfile(
                name = "Aarav",
                description = "Curious boy",
                clothing = "Blue vest",
                hairstyle = "Short dark curls",
                primaryColorHex = "#22D3EE"
            )
        )
        val synced = StoryboardHelper.applyCharacterConsistency(deleted, cast)
        assertTrue(synced.all { it.visualPrompt.contains("Blue vest") })
        assertTrue(synced.all { it.characterNames.contains("Aarav") })
    }

    @Test
    fun mediaAudioMixer_combinesMultiTrackSegmentsWithOffsetsAndLimiting() {
        val sr = 1000
        val track1 = PcmTrackSegment(samples = ShortArray(500) { 10000 }, startMs = 0L, volume = 1.0f)
        val track2 = PcmTrackSegment(samples = ShortArray(500) { 20000 }, startMs = 200L, volume = 1.0f)

        val mixed = MediaAudioMixer.mixPcmTracks(listOf(track1, track2), totalDurationMs = 1000L, sampleRate = sr)
        assertEquals(1000, mixed.size)
        // Before offset: only track1 (~10000)
        assertTrue(mixed[50] in 9500..10500)
        // Overlap region: combined signal > track1 alone and clamped safely
        assertTrue(mixed[300] > 20000)
        // After both tracks end: silent
        assertEquals(0.toShort(), mixed[900])
    }

    @Test
    fun subtitleCue_backwardCompatibleDeserializationAndStyling() {
        val json = Json { ignoreUnknownKeys = true }
        val legacyPayload = """{"id":"c1","startMs":0,"endMs":2000,"text":"হ্যালো","language":"BENGALI"}"""
        val decoded = json.decodeFromString<SubtitleCue>(legacyPayload)
        assertEquals(SubtitlePosition.BOTTOM, decoded.position)
        assertEquals(SubtitleFontStyle.MODERN_SANS, decoded.fontStyle)
        assertEquals("#FFFFFF", decoded.textColorHex)
    }

    @Test
    fun pastedStorySplitter_preservesBengaliAndEnglishPastedText() {
        val bengaliStory = """
            একদিন গ্রামের এক ছোট ছেলে নদীর পাড়ে একটি আলোর লণ্ঠন পেল।
            আরিফ: দেখো মীরা, লণ্ঠনটা কত সুন্দর আলো দিচ্ছে!
            সবাই মিলে গ্রামের অন্ধকার পথ আলোকিত করল।
        """.trimIndent()

        val result = StoryboardHelper.splitPastedStoryToStoryboard(
            rawStory = bengaliStory,
            category = StoryCategory.VILLAGE_LIFE,
            language = StudioLanguage.BENGALI,
            castNames = listOf("আরিফ", "মীরা")
        )
        assertEquals(3, result.scenes.size)
        assertTrue(result.scenes[0].narration.contains("গ্রামের এক ছোট ছেলে"))
        assertTrue(result.scenes[1].dialogue.contains("আরিফ:"))
        assertEquals(bengaliStory, result.fullScript)
    }

    @Test
    fun backdropDetectorAndActionInference_mapsBengaliAndEnglishStoryCues() {
        assertEquals("night", StoryboardHelper.detectBackdropKey("রাতের আকাশে চাঁদ উঠেছে", 1))
        assertEquals("park", StoryboardHelper.detectBackdropKey("বাগানে ও পার্কে শিশুরা খেলছে", 2))
        assertEquals("city", StoryboardHelper.detectBackdropKey("busy city road with cars", 3))
        assertEquals("room", StoryboardHelper.detectBackdropKey("স্কুলের ঘরে বসে পড়ছে", 4))

        val (walkAct, happyExpr) = StoryboardHelper.inferActionAndExpression(
            "সে আনন্দে হাসি মুখে পার্কে হাঁটছে",
            isSpeakingCharacter = false
        )
        assertEquals(CharacterAction.WALK, walkAct)
        assertEquals(FacialExpression.HAPPY, happyExpr)

        val (talkAct, speakExpr) = StoryboardHelper.inferActionAndExpression(
            "আরিফ: তুমি কেমন আছো?",
            isSpeakingCharacter = true
        )
        assertEquals(CharacterAction.TALK, talkAct)
        assertEquals(FacialExpression.SPEAKING, speakExpr)

        val (runAct, _) = StoryboardHelper.inferActionAndExpression(
            "সে দ্রুত দৌড়ে পালাল",
            isSpeakingCharacter = false
        )
        assertEquals(CharacterAction.RUN, runAct)
    }

    @Test
    fun timelineClip_backwardCompatibleSpeechBubbleDeserialization() {
        val json = Json { ignoreUnknownKeys = true }
        val legacyClip = """{"id":"clip1","title":"Old Scene","clipType":"SCENE_2D"}"""
        val decoded = json.decodeFromString<TimelineClip>(legacyClip)
        assertEquals("", decoded.speechBubbleText)
        assertEquals("Old Scene", decoded.title)
    }
}
