package com.example.engine

import android.content.Context
import android.media.MediaPlayer
import android.media.MediaRecorder
import android.os.Build
import android.os.Bundle
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.speech.tts.Voice
import com.example.domain.model.StudioLanguage
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.suspendCancellableCoroutine
import java.io.File
import java.io.FileOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.Locale
import kotlin.coroutines.resume
import kotlin.math.PI
import kotlin.math.sin

data class TtsVoiceOption(
    val name: String,
    val displayLabel: String,
    val isNetworkRequired: Boolean
)

data class TtsLanguageStatus(
    val language: StudioLanguage,
    val isAvailableOnDevice: Boolean,
    val installedVoicesCount: Int,
    val sampleVoiceNames: List<String>,
    val voices: List<TtsVoiceOption> = emptyList()
)

class AudioStudioEngine(private val context: Context) {
    private var tts: TextToSpeech? = null
    private var ttsReady = false
    private var recorder: MediaRecorder? = null
    private var mediaPlayer: MediaPlayer? = null

    private val _ttsStatusMap = MutableStateFlow<Map<StudioLanguage, TtsLanguageStatus>>(emptyMap())
    val ttsStatusMap: StateFlow<Map<StudioLanguage, TtsLanguageStatus>> = _ttsStatusMap.asStateFlow()

    private val _isRecording = MutableStateFlow(false)
    val isRecording: StateFlow<Boolean> = _isRecording.asStateFlow()

    private val _isSpeaking = MutableStateFlow(false)
    val isSpeaking: StateFlow<Boolean> = _isSpeaking.asStateFlow()

    init {
        initTts()
    }

    private fun initTts() {
        runCatching {
            tts = TextToSpeech(context.applicationContext) { status ->
                ttsReady = status == TextToSpeech.SUCCESS
                if (ttsReady) {
                    refreshTtsLanguageStatuses()
                }
            }
        }
    }

    fun refreshTtsLanguageStatuses() {
        val engine = tts ?: return
        val voices = runCatching { engine.voices ?: emptySet<Voice>() }.getOrDefault(emptySet())
        val map = StudioLanguage.entries.associateWith { lang ->
            val locale = Locale.forLanguageTag(lang.ttsLanguageTag)
            val availability = runCatching { engine.isLanguageAvailable(locale) }
                .getOrDefault(TextToSpeech.LANG_NOT_SUPPORTED)
            val matchingVoices = voices.filter {
                it.locale.language.equals(lang.code, ignoreCase = true)
            }.sortedBy { it.isNetworkConnectionRequired }
            val voiceOptions = matchingVoices.mapIndexed { idx, v ->
                val modeTag = if (v.isNetworkConnectionRequired) "Net" else "Offline"
                val region = v.locale.country.ifBlank { lang.code.uppercase() }
                TtsVoiceOption(
                    name = v.name,
                    displayLabel = "Voice ${idx + 1} ($region • $modeTag)",
                    isNetworkRequired = v.isNetworkConnectionRequired
                )
            }
            val isAvail = availability >= TextToSpeech.LANG_AVAILABLE
            TtsLanguageStatus(
                language = lang,
                isAvailableOnDevice = isAvail,
                installedVoicesCount = matchingVoices.size,
                sampleVoiceNames = matchingVoices.take(8).map { it.name },
                voices = voiceOptions
            )
        }
        _ttsStatusMap.value = map
    }

    fun speakPreview(
        text: String,
        language: StudioLanguage,
        pitch: Float = 1.0f,
        rate: Float = 1.0f,
        voiceName: String? = null
    ): Boolean {
        val engine = tts ?: return false
        if (!ttsReady || text.isBlank()) return false
        engine.language = Locale.forLanguageTag(language.ttsLanguageTag)
        engine.setPitch(pitch.coerceIn(0.5f, 2.0f))
        engine.setSpeechRate(rate.coerceIn(0.5f, 2.0f))
        if (!voiceName.isNullOrBlank()) {
            engine.voices?.firstOrNull { it.name == voiceName }?.let { engine.voice = it }
        }
        _isSpeaking.value = true
        engine.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(utteranceId: String?) { _isSpeaking.value = true }
            override fun onDone(utteranceId: String?) { _isSpeaking.value = false }
            @Deprecated("Deprecated in Java")
            override fun onError(utteranceId: String?) { _isSpeaking.value = false }
        })
        val res = engine.speak(text, TextToSpeech.QUEUE_FLUSH, null, "preview_${System.currentTimeMillis()}")
        return res == TextToSpeech.SUCCESS
    }

    suspend fun synthesizeToWavFile(
        text: String,
        language: StudioLanguage,
        outFile: File,
        pitch: Float = 1.0f,
        rate: Float = 1.0f,
        voiceName: String? = null
    ): Boolean = suspendCancellableCoroutine { cont ->
        val engine = tts
        if (engine == null || !ttsReady || text.isBlank()) {
            cont.resume(false)
            return@suspendCancellableCoroutine
        }
        engine.language = Locale.forLanguageTag(language.ttsLanguageTag)
        engine.setPitch(pitch.coerceIn(0.5f, 2.0f))
        engine.setSpeechRate(rate.coerceIn(0.5f, 2.0f))
        if (!voiceName.isNullOrBlank()) {
            engine.voices?.firstOrNull { it.name == voiceName }?.let { engine.voice = it }
        }
        val uttId = "synth_${System.currentTimeMillis()}"
        engine.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(utteranceId: String?) {}
            override fun onDone(utteranceId: String?) {
                if (utteranceId == uttId && cont.isActive) cont.resume(outFile.exists() && outFile.length() > 44)
            }
            @Deprecated("Deprecated in Java")
            override fun onError(utteranceId: String?) {
                if (utteranceId == uttId && cont.isActive) cont.resume(false)
            }
        })
        val res = engine.synthesizeToFile(text, Bundle(), outFile, uttId)
        if (res != TextToSpeech.SUCCESS && cont.isActive) {
            cont.resume(false)
        }
    }

    fun startRecording(outputFile: File): Boolean {
        return try {
            stopRecording()
            outputFile.parentFile?.mkdirs()
            val rec = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                MediaRecorder(context)
            } else {
                @Suppress("DEPRECATION")
                MediaRecorder()
            }
            rec.apply {
                setAudioSource(MediaRecorder.AudioSource.MIC)
                setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
                setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
                setAudioEncodingBitRate(128000)
                setAudioSamplingRate(44100)
                setOutputFile(outputFile.absolutePath)
                prepare()
                start()
            }
            recorder = rec
            _isRecording.value = true
            true
        } catch (_: Exception) {
            _isRecording.value = false
            false
        }
    }

    fun stopRecording() {
        runCatching {
            recorder?.stop()
            recorder?.release()
        }
        recorder = null
        _isRecording.value = false
    }

    fun playAudioFile(path: String) {
        stopPlayback()
        runCatching {
            mediaPlayer = MediaPlayer().apply {
                setDataSource(path)
                prepare()
                start()
            }
        }
    }

    fun stopPlayback() {
        runCatching {
            tts?.stop()
            _isSpeaking.value = false
            mediaPlayer?.stop()
            mediaPlayer?.release()
        }
        mediaPlayer = null
    }

    /**
     * Generates a copyright-safe procedural WAV music/SFX clip offline so users
     * always have royalty-free audio beds without internet.
     */
    fun generateBuiltInAudioWav(presetName: String, outFile: File, durationSec: Int = 4): File {
        outFile.parentFile?.mkdirs()
        val sampleRate = 22050
        val totalSamples = sampleRate * durationSec
        val pcm = ShortArray(totalSamples)

        for (i in 0 until totalSamples) {
            val t = i.toFloat() / sampleRate
            val env = when {
                t < 0.08f -> t / 0.08f
                t > durationSec - 0.15f -> ((durationSec - t) / 0.15f).coerceAtLeast(0f)
                else -> 1f
            }
            val sample = when (presetName) {
                "Warm Village Flute" -> {
                    val note = when ((t * 2).toInt() % 4) {
                        0 -> 392.0 // G4
                        1 -> 440.0 // A4
                        2 -> 523.25 // C5
                        else -> 440.0
                    }
                    0.35 * sin(2.0 * PI * note * t) + 0.12 * sin(2.0 * PI * (note * 2) * t)
                }
                "Fantasy Chime" -> {
                    val pulse = sin(2.0 * PI * 2.0 * t).coerceAtLeast(0.0)
                    0.35 * pulse * sin(2.0 * PI * 659.25 * t) + 0.25 * sin(2.0 * PI * 329.63 * t)
                }
                "Suspense Drone" -> {
                    0.32 * sin(2.0 * PI * 110.0 * t) + 0.22 * sin(2.0 * PI * 116.54 * t)
                }
                else -> { // SFX Chime / Whoosh
                    val decay = kotlin.math.exp(-t * 3.0)
                    0.45 * decay * sin(2.0 * PI * 880.0 * t)
                }
            }
            pcm[i] = (sample * env * Short.MAX_VALUE).toInt().coerceIn(-32767, 32767).toShort()
        }

        writeWavHeaderAndPcm(outFile, pcm, sampleRate)
        return outFile
    }

    private fun writeWavHeaderAndPcm(file: File, pcm: ShortArray, sampleRate: Int) {
        val dataSize = pcm.size * 2
        val header = ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN).apply {
            put("RIFF".toByteArray())
            putInt(36 + dataSize)
            put("WAVE".toByteArray())
            put("fmt ".toByteArray())
            putInt(16)
            putShort(1) // PCM
            putShort(1) // Mono
            putInt(sampleRate)
            putInt(sampleRate * 2)
            putShort(2)
            putShort(16)
            put("data".toByteArray())
            putInt(dataSize)
        }
        FileOutputStream(file).use { out ->
            out.write(header.array())
            val bytes = ByteBuffer.allocate(dataSize).order(ByteOrder.LITTLE_ENDIAN)
            pcm.forEach { bytes.putShort(it) }
            out.write(bytes.array())
        }
    }

    fun release() {
        stopPlayback()
        stopRecording()
        runCatching { tts?.shutdown() }
    }
}
