package com.example.domain.model

import kotlinx.serialization.Serializable

@Serializable
enum class StudioLanguage(
    val code: String,
    val englishName: String,
    val nativeLabel: String,
    val ttsLanguageTag: String
) {
    ENGLISH("en", "English", "English", "en-US"),
    BENGALI("bn", "Bengali", "বাংলা", "bn-BD"),
    HINDI("hi", "Hindi", "हिंदी", "hi-IN")
}

@Serializable
enum class ThemePreference {
    DARK, LIGHT, SYSTEM
}

@Serializable
enum class StoryCategory(
    val id: String,
    val labelEn: String,
    val labelBn: String,
    val labelHi: String
) {
    KIDS_ANIMATION("kids", "Kids Animation", "শিশুতোষ অ্যানিমেশন", "बच्चों का एनिमेशन"),
    MORAL_STORIES("moral", "Moral Stories", "নৈতিক গল্প", "नैतिक कहानियाँ"),
    VILLAGE_LIFE("village", "Village Life Stories", "গ্রামের জীবনের গল্প", "गाँव के जीवन की कहानियाँ"),
    NOSTALGIC("nostalgic", "Nostalgic Stories", "স্মৃতিকাতর গল্প", "पुरानी यादों की कहानियाँ"),
    EMOTIONAL("emotional", "Emotional Stories", "আবেগঘন গল্প", "भावनात्मक कहानियाँ"),
    FAMILY_DRAMA("family", "Family Drama", "পারিবারিক নাটক", "पारिवारिक ड्रामा"),
    COMEDY("comedy", "Comedy", "কমেডি", "कॉमेडी"),
    HORROR_MYSTERY("horror", "Horror & Mystery", "ভৌতিক ও রহস্য", "हॉरर और रहस्य"),
    ADVENTURE("adventure", "Adventure", "অ্যাডভেঞ্চার", "एडवेंचर"),
    FANTASY("fantasy", "Fantasy", "ফ্যান্টাসি", "फैंटेसी"),
    EDUCATIONAL("educational", "Educational Videos", "শিক্ষামূলক ভিডিও", "शैक्षिक वीडियो"),
    ISLAMIC_EDUCATIONAL("islamic", "Islamic Educational", "ইসলামিক শিক্ষামূলক", "इस्लामिक शैक्षिक"),
    MOTIVATIONAL("motivational", "Motivational Stories", "অনুপ্রেরণামূলক গল্প", "प्रेरणादायक कहानियाँ"),
    ROMANTIC("romantic", "Romantic Stories", "রোমান্টিক গল্প", "रोमांटिक कहानियाँ"),
    SHORT_FILMS("short_film", "Short Films", "শর্ট ফিল্ম", "लघु फिल्म"),
    DOCUMENTARY("documentary", "Documentary", "ডকুমেন্টারি", "डॉक्यूमेंट्री"),
    REALISTIC_CINEMATIC("cinematic", "Realistic Cinematic", "বাস্তবসম্মত সিনেমাটিক", "यथार्थवादी सिनेमाई"),
    YOUTUBE_SHORTS("yt_shorts", "YouTube Shorts", "ইউটিউব শর্টস", "यूट्यूब शॉर्ट्स"),
    YOUTUBE_LONG("yt_long", "YouTube Long Videos", "ইউটিউব লং ভিডিও", "यूट्यूब लॉन्ग वीडियो");

    fun label(lang: StudioLanguage): String = when (lang) {
        StudioLanguage.ENGLISH -> labelEn
        StudioLanguage.BENGALI -> labelBn
        StudioLanguage.HINDI -> labelHi
    }
}

@Serializable
enum class StudioMode(val label: String) {
    ANIMATION_2D("2D Animation"),
    ANIMATION_3D("3D Animation"),
    REALISTIC_VIDEO("Realistic Video"),
    HYBRID_STORY("Story to Video")
}

@Serializable
enum class AspectRatioOption(val label: String, val widthRatio: Int, val heightRatio: Int) {
    LANDSCAPE_16_9("16:9 Landscape", 16, 9),
    PORTRAIT_9_16("9:16 Vertical", 9, 16),
    SQUARE_1_1("1:1 Square", 1, 1);

    fun outputSize(res: ResolutionOption): Pair<Int, Int> {
        val base = res.shortSide
        return when (this) {
            LANDSCAPE_16_9 -> ((base * 16f / 9f).toInt() and 0xFFFE) to base
            PORTRAIT_9_16 -> base to ((base * 16f / 9f).toInt() and 0xFFFE)
            SQUARE_1_1 -> base to base
        }
    }
}

@Serializable
enum class ResolutionOption(val label: String, val shortSide: Int) {
    P480("480p", 480),
    P720("720p", 720),
    P1080("1080p", 1080)
}

@Serializable
enum class CharacterAction(val label: String) {
    IDLE("Idle"),
    WALK("Walk"),
    RUN("Run"),
    TALK("Talk"),
    WAVE("Wave"),
    JUMP("Jump")
}

@Serializable
enum class FacialExpression(val label: String) {
    NEUTRAL("Neutral"),
    HAPPY("Happy"),
    SAD("Sad"),
    SURPRISED("Surprised"),
    ANGRY("Angry"),
    SPEAKING("Speaking")
}

@Serializable
enum class TransitionType(val label: String) {
    NONE("Cut"),
    CROSSFADE("Crossfade"),
    SLIDE_LEFT("Slide Left"),
    ZOOM_IN("Zoom Transition"),
    WIPE("Wipe"),
    FADE_BLACK("Fade to Black")
}

@Serializable
enum class CameraMovement(val label: String) {
    STATIC("Static"),
    PAN_LEFT("Pan Left"),
    PAN_RIGHT("Pan Right"),
    ZOOM_IN("Slow Zoom In"),
    ZOOM_OUT("Slow Zoom Out"),
    HANDHELD("Cinematic Drift")
}

@Serializable
enum class ColorFilterPreset(val label: String) {
    NATURAL("Natural"),
    WARM_CINEMA("Warm Golden"),
    COOL_NIGHT("Cool Twilight"),
    VINTAGE_FILM("Vintage Film"),
    HIGH_CONTRAST("Dramatic Contrast"),
    MONOCHROME("B&W Cinema")
}

@Serializable
enum class TextAnimationStyle(val label: String) {
    NONE("Static"),
    FADE_IN("Fade In"),
    SLIDE_UP("Slide Up"),
    TYPEWRITER("Typewriter"),
    POP_SCALE("Pop Scale")
}

@Serializable
enum class ClipType {
    SCENE_2D, SCENE_3D, PHOTO, VIDEO
}

@Serializable
enum class AudioKind(val label: String) {
    NARRATION("Narration / TTS"),
    VOICE_RECORDING("Recorded Voice"),
    MUSIC("Background Music"),
    SFX("Sound Effect")
}

@Serializable
enum class Mesh3DPreset(val label: String) {
    HERO_BOT("Stylized 3D Robot"),
    VILLAGE_HUT("Village Cottage"),
    LANTERN_TOWER("Lantern Pillar"),
    EXPLORER_CRAFT("Explorer Shuttle"),
    SCENIC_TREE("Banyan Tree"),
    STAGE_CUBE("Prism Cube")
}

@Serializable
enum class SubtitlePosition(val label: String) {
    TOP("Top"),
    CENTER("Center"),
    BOTTOM("Bottom")
}

@Serializable
enum class SubtitleFontStyle(val label: String) {
    MODERN_SANS("Modern Sans"),
    DISPLAY_BOLD("Bold Display"),
    CLASSIC_SERIF("Classic Serif")
}
