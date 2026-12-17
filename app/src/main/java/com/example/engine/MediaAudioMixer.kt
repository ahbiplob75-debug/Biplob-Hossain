package com.example.engine

import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import com.example.domain.model.AudioTrackItem
import java.io.File
import java.io.FileOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.roundToInt
import kotlin.math.tanh

data class PcmTrackSegment(
    val samples: ShortArray,
    val startMs: Long,
    val volume: Float
)

object MediaAudioMixer {
    const val OUTPUT_SAMPLE_RATE = 44100

    /**
     * Pure-Kotlin PCM mixer (unit-testable on JVM) that combines narration,
     * voice recordings, background music, and SFX tracks with volume & timing offsets.
     */
    fun mixPcmTracks(
        segments: List<PcmTrackSegment>,
        totalDurationMs: Long,
        sampleRate: Int = OUTPUT_SAMPLE_RATE
    ): ShortArray {
        val totalSamples = ((totalDurationMs.coerceAtLeast(500L) * sampleRate) / 1000L).toInt().coerceAtLeast(1)
        val mixBuffer = FloatArray(totalSamples)

        for (seg in segments) {
            if (seg.samples.isEmpty() || seg.volume <= 0.001f) continue
            val startIdx = ((seg.startMs.coerceAtLeast(0L) * sampleRate) / 1000L).toInt()
            val vol = seg.volume.coerceIn(0f, 1.5f)
            for (i in seg.samples.indices) {
                val outIdx = startIdx + i
                if (outIdx >= totalSamples) break
                mixBuffer[outIdx] += (seg.samples[i] / 32768f) * vol
            }
        }

        val out = ShortArray(totalSamples)
        for (i in out.indices) {
            val v = mixBuffer[i]
            val limited = if (v > 0.95f || v < -0.95f) tanh(v.toDouble()).toFloat() else v
            out[i] = (limited * 32767f).roundToInt().coerceIn(-32767, 32767).toShort()
        }
        return out
    }

    fun mixAudioTracksToWav(
        tracks: List<AudioTrackItem>,
        totalDurationMs: Long,
        outWavFile: File
    ): Boolean {
        val activeTracks = tracks.filter { !it.isMuted && !it.sourceUri.isNullOrBlank() && File(it.sourceUri).exists() }
        if (activeTracks.isEmpty()) return false

        val segments = activeTracks.mapNotNull { track ->
            val file = File(track.sourceUri!!)
            val decoded = decodeFileToMono44100Pcm(file)
            if (decoded != null && decoded.isNotEmpty()) {
                PcmTrackSegment(
                    samples = decoded,
                    startMs = track.startMs,
                    volume = track.volume
                )
            } else null
        }

        if (segments.isEmpty()) return false
        val mixed = mixPcmTracks(segments, totalDurationMs, OUTPUT_SAMPLE_RATE)
        writeMonoWav(outWavFile, mixed, OUTPUT_SAMPLE_RATE)
        return outWavFile.exists() && outWavFile.length() > 44
    }

    private fun decodeFileToMono44100Pcm(file: File): ShortArray? {
        if (file.extension.equals("wav", ignoreCase = true)) {
            parseWavPcm(file)?.let { (pcm, rate, channels) ->
                return normalizeToMono44100(pcm, rate, channels)
            }
        }
        return decodeCompressedWithMediaCodec(file)
    }

    fun parseWavPcm(file: File): Triple<ShortArray, Int, Int>? {
        return runCatching {
            val bytes = file.readBytes()
            if (bytes.size < 44) return null
            val bb = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
            if (String(bytes, 0, 4) != "RIFF" || String(bytes, 8, 4) != "WAVE") return null
            var pos = 12
            var sampleRate = 44100
            var channels = 1
            var bitsPerSample = 16
            var dataStart = -1
            var dataSize = 0
            while (pos + 8 <= bytes.size) {
                val id = String(bytes, pos, 4)
                val size = bb.getInt(pos + 4)
                if (id == "fmt " && pos + 24 <= bytes.size) {
                    channels = bb.getShort(pos + 10).toInt().coerceAtLeast(1)
                    sampleRate = bb.getInt(pos + 12).coerceAtLeast(8000)
                    bitsPerSample = bb.getShort(pos + 22).toInt()
                } else if (id == "data") {
                    dataStart = pos + 8
                    dataSize = size.coerceAtMost(bytes.size - dataStart)
                    break
                }
                pos += 8 + size + (size % 2)
            }
            if (dataStart < 0 || dataSize <= 0 || bitsPerSample != 16) return null
            val sampleCount = dataSize / 2
            val out = ShortArray(sampleCount)
            bb.position(dataStart)
            for (i in 0 until sampleCount) {
                out[i] = bb.short
            }
            Triple(out, sampleRate, channels)
        }.getOrNull()
    }

    private fun decodeCompressedWithMediaCodec(file: File): ShortArray? {
        val extractor = MediaExtractor()
        var codec: MediaCodec? = null
        return try {
            extractor.setDataSource(file.absolutePath)
            var audioTrackIndex = -1
            var format: MediaFormat? = null
            for (i in 0 until extractor.trackCount) {
                val fmt = extractor.getTrackFormat(i)
                val mime = fmt.getString(MediaFormat.KEY_MIME) ?: ""
                if (mime.startsWith("audio/")) {
                    audioTrackIndex = i
                    format = fmt
                    break
                }
            }
            if (audioTrackIndex < 0 || format == null) return null
            extractor.selectTrack(audioTrackIndex)
            val mime = format.getString(MediaFormat.KEY_MIME)!!
            var sampleRate = if (format.containsKey(MediaFormat.KEY_SAMPLE_RATE)) format.getInteger(MediaFormat.KEY_SAMPLE_RATE) else 44100
            var channels = if (format.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) format.getInteger(MediaFormat.KEY_CHANNEL_COUNT) else 1

            codec = MediaCodec.createDecoderByType(mime)
            codec.configure(format, null, null, 0)
            codec.start()

            val decodedChunks = ArrayList<Short>()
            val info = MediaCodec.BufferInfo()
            var inputDone = false
            var outputDone = false
            val maxSamples = OUTPUT_SAMPLE_RATE * 180 // cap 3 mins to keep memory safe

            while (!outputDone && decodedChunks.size < maxSamples) {
                if (!inputDone) {
                    val inIdx = codec.dequeueInputBuffer(10_000)
                    if (inIdx >= 0) {
                        val inBuf = codec.getInputBuffer(inIdx)!!
                        val sampleSize = extractor.readSampleData(inBuf, 0)
                        if (sampleSize < 0) {
                            codec.queueInputBuffer(inIdx, 0, 0, 0L, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                            inputDone = true
                        } else {
                            codec.queueInputBuffer(inIdx, 0, sampleSize, extractor.sampleTime, 0)
                            extractor.advance()
                        }
                    }
                }
                val outIdx = codec.dequeueOutputBuffer(info, 10_000)
                when {
                    outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                        val outFmt = codec.outputFormat
                        if (outFmt.containsKey(MediaFormat.KEY_SAMPLE_RATE)) sampleRate = outFmt.getInteger(MediaFormat.KEY_SAMPLE_RATE)
                        if (outFmt.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) channels = outFmt.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
                    }
                    outIdx >= 0 -> {
                        val outBuf = codec.getOutputBuffer(outIdx)
                        if (outBuf != null && info.size > 0) {
                            outBuf.position(info.offset)
                            outBuf.limit(info.offset + info.size)
                            val shortBuf = outBuf.order(ByteOrder.LITTLE_ENDIAN).asShortBuffer()
                            while (shortBuf.hasRemaining() && decodedChunks.size < maxSamples) {
                                decodedChunks.add(shortBuf.get())
                            }
                        }
                        codec.releaseOutputBuffer(outIdx, false)
                        if ((info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                            outputDone = true
                        }
                    }
                }
            }
            if (decodedChunks.isEmpty()) return null
            normalizeToMono44100(decodedChunks.toShortArray(), sampleRate, channels)
        } catch (_: Exception) {
            null
        } finally {
            runCatching { codec?.stop(); codec?.release() }
            runCatching { extractor.release() }
        }
    }

    fun normalizeToMono44100(pcm: ShortArray, srcRate: Int, channels: Int): ShortArray {
        val ch = channels.coerceAtLeast(1)
        val monoLen = pcm.size / ch
        if (monoLen == 0) return ShortArray(0)
        val mono = ShortArray(monoLen) { idx ->
            var sum = 0
            for (c in 0 until ch) sum += pcm[idx * ch + c]
            (sum / ch).toShort()
        }
        if (srcRate == OUTPUT_SAMPLE_RATE) return mono
        val ratio = srcRate.toDouble() / OUTPUT_SAMPLE_RATE.toDouble()
        val outLen = (monoLen / ratio).toInt().coerceAtLeast(1)
        return ShortArray(outLen) { i ->
            val srcPos = i * ratio
            val i0 = srcPos.toInt().coerceIn(0, monoLen - 1)
            val i1 = (i0 + 1).coerceIn(0, monoLen - 1)
            val frac = (srcPos - i0).toFloat()
            (mono[i0] * (1f - frac) + mono[i1] * frac).roundToInt().toShort()
        }
    }

    fun writeMonoWav(file: File, pcm: ShortArray, sampleRate: Int = OUTPUT_SAMPLE_RATE) {
        file.parentFile?.mkdirs()
        val dataSize = pcm.size * 2
        val header = ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN).apply {
            put("RIFF".toByteArray())
            putInt(36 + dataSize)
            put("WAVE".toByteArray())
            put("fmt ".toByteArray())
            putInt(16)
            putShort(1)
            putShort(1)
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
}
