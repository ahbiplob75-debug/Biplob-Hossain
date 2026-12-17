package com.example.engine

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.media.Image
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaCodecList
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import android.media.MediaMuxer
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.transformer.Composition
import androidx.media3.transformer.EditedMediaItem
import androidx.media3.transformer.EditedMediaItemSequence
import androidx.media3.transformer.ExportException
import androidx.media3.transformer.ExportResult
import androidx.media3.transformer.Transformer
import com.example.domain.model.ClipType
import com.example.domain.model.ResolutionOption
import com.example.domain.model.VideoProject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.io.File
import java.nio.ByteBuffer
import kotlin.coroutines.resume

data class ExportCapabilities(
    val supports480p: Boolean = true,
    val supports720p: Boolean = true,
    val supports1080p: Boolean
)

data class ExportOutcome(
    val filePath: String,
    val galleryUri: Uri?,
    val fileSizeBytes: Long,
    val durationMs: Long
)

class VideoExportEngine(private val context: Context) {

    fun checkDeviceCapabilities(): ExportCapabilities {
        val supports1080 = runCatching {
            val codecs = MediaCodecList(MediaCodecList.REGULAR_CODECS).codecInfos
            codecs.any { info ->
                info.isEncoder && info.supportedTypes.any { it.equals(MediaFormat.MIMETYPE_VIDEO_AVC, true) } &&
                    info.getCapabilitiesForType(MediaFormat.MIMETYPE_VIDEO_AVC)
                        ?.videoCapabilities?.isSizeSupported(1920, 1080) == true
            }
        }.getOrDefault(false)
        return ExportCapabilities(supports1080p = supports1080)
    }

    /**
     * Renders the full project timeline (2D keyframes, 3D scenes, photos, video clips,
     * filters, camera movements, overlays, and styled subtitles) locally using MediaCodec +
     * MediaMuxer with exact frame presentation timestamps, then mixes all unmuted audio
     * tracks (narration, voice recordings, background music, SFX) via MediaAudioMixer + Media3 Transformer.
     */
    suspend fun exportProjectToMp4(
        project: VideoProject,
        outputFile: File,
        saveToGallery: Boolean,
        onProgress: (Float, String) -> Unit
    ): Result<ExportOutcome> = withContext(Dispatchers.Default) {
        runCatching {
            outputFile.parentFile?.mkdirs()
            val rawVideoFile = File(context.cacheDir, "raw_${System.currentTimeMillis()}.mp4")
            val (width, height) = project.aspectRatio.outputSize(project.resolution)
            val fps = 24
            val frameDurationUs = 1_000_000L / fps
            val renderer = StudioCanvasRenderer(context)

            val bitRate = when (project.resolution) {
                ResolutionOption.P480 -> 1_800_000
                ResolutionOption.P720 -> 3_500_000
                ResolutionOption.P1080 -> 6_000_000
            }

            val useYuvBufferMode = supportsFlexibleYuv420()
            val encodedOk = if (useYuvBufferMode) {
                encodeTimelineWithBufferTimestamps(
                    project = project,
                    rawVideoFile = rawVideoFile,
                    width = width,
                    height = height,
                    fps = fps,
                    frameDurationUs = frameDurationUs,
                    bitRate = bitRate,
                    renderer = renderer,
                    onProgress = onProgress
                )
            } else false

            if (!encodedOk) {
                encodeTimelineWithSurfaceFallback(
                    project = project,
                    rawVideoFile = rawVideoFile,
                    width = width,
                    height = height,
                    fps = fps,
                    frameDurationUs = frameDurationUs,
                    bitRate = bitRate,
                    renderer = renderer,
                    onProgress = onProgress
                )
            }

            // Mix all unmuted local audio tracks (narration, voice recordings, music, SFX)
            val mixedAudioWav = File(context.cacheDir, "mixed_audio_${System.currentTimeMillis()}.wav")
            val hasMixedAudio = runCatching {
                onProgress(0.82f, "Mixing narration, music & SFX audio tracks...")
                MediaAudioMixer.mixAudioTracksToWav(
                    tracks = project.audioTracks,
                    totalDurationMs = project.totalDurationMs,
                    outWavFile = mixedAudioWav
                )
            }.getOrDefault(false)

            if (hasMixedAudio && mixedAudioWav.exists()) {
                onProgress(0.88f, "Muxing video + audio with Media3 Transformer...")
                val mixedOk = muxWithMedia3Transformer(rawVideoFile, mixedAudioWav, outputFile)
                if (!mixedOk) {
                    rawVideoFile.copyTo(outputFile, overwrite = true)
                }
            } else {
                rawVideoFile.copyTo(outputFile, overwrite = true)
            }
            mixedAudioWav.delete()
            rawVideoFile.delete()

            onProgress(0.95f, "Finalizing MP4 file...")
            val galleryUri = if (saveToGallery) copyMp4ToMediaStore(outputFile, project.name) else null
            onProgress(1f, "Export complete!")

            ExportOutcome(
                filePath = outputFile.absolutePath,
                galleryUri = galleryUri,
                fileSizeBytes = outputFile.length(),
                durationMs = project.totalDurationMs
            )
        }
    }

    private fun supportsFlexibleYuv420(): Boolean {
        return runCatching {
            val encoder = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_VIDEO_AVC)
            val supported = encoder.codecInfo
                .getCapabilitiesForType(MediaFormat.MIMETYPE_VIDEO_AVC)
                .colorFormats
                .contains(MediaCodecInfo.CodecCapabilities.COLOR_FormatYUV420Flexible)
            encoder.release()
            supported
        }.getOrDefault(false)
    }

    private fun encodeTimelineWithBufferTimestamps(
        project: VideoProject,
        rawVideoFile: File,
        width: Int,
        height: Int,
        fps: Int,
        frameDurationUs: Long,
        bitRate: Int,
        renderer: StudioCanvasRenderer,
        onProgress: (Float, String) -> Unit
    ): Boolean {
        val format = MediaFormat.createVideoFormat(MediaFormat.MIMETYPE_VIDEO_AVC, width, height).apply {
            setInteger(MediaFormat.KEY_COLOR_FORMAT, MediaCodecInfo.CodecCapabilities.COLOR_FormatYUV420Flexible)
            setInteger(MediaFormat.KEY_BIT_RATE, bitRate)
            setInteger(MediaFormat.KEY_FRAME_RATE, fps)
            setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 1)
        }

        val encoder = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_VIDEO_AVC)
        val muxer = MediaMuxer(rawVideoFile.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
        var trackIndex = -1
        var muxerStarted = false
        val bufferInfo = MediaCodec.BufferInfo()

        val frameBitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val frameCanvas = Canvas(frameBitmap)
        val argbPixels = IntArray(width * height)

        fun drainOutput(endOfStream: Boolean) {
            while (true) {
                val outIndex = encoder.dequeueOutputBuffer(bufferInfo, if (endOfStream) 10_000 else 0)
                when {
                    outIndex == MediaCodec.INFO_TRY_AGAIN_LATER -> {
                        if (!endOfStream) break
                    }
                    outIndex == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                        if (!muxerStarted) {
                            trackIndex = muxer.addTrack(encoder.outputFormat)
                            muxer.start()
                            muxerStarted = true
                        }
                    }
                    outIndex >= 0 -> {
                        val encodedData: ByteBuffer? = encoder.getOutputBuffer(outIndex)
                        if (encodedData != null && (bufferInfo.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG) == 0 && bufferInfo.size > 0 && muxerStarted) {
                            encodedData.position(bufferInfo.offset)
                            encodedData.limit(bufferInfo.offset + bufferInfo.size)
                            muxer.writeSampleData(trackIndex, encodedData, bufferInfo)
                        }
                        encoder.releaseOutputBuffer(outIndex, false)
                        if ((bufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) break
                    }
                }
            }
        }

        return try {
            encoder.configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
            encoder.start()

            val clips = project.clips
            val totalFramesAll = clips.sumOf {
                val effectiveMs = ((it.trimEndMs - it.trimStartMs).coerceAtLeast(500L) / it.speed.coerceAtLeast(0.25f)).toLong()
                ((effectiveMs * fps) / 1000L).toInt().coerceAtLeast(1)
            }.coerceAtLeast(1)

            var globalFrame = 0
            var globalTimeMs = 0L

            for (clip in clips) {
                val effectiveMs = ((clip.trimEndMs - clip.trimStartMs).coerceAtLeast(500L) / clip.speed.coerceAtLeast(0.25f)).toLong()
                val clipFrames = ((effectiveMs * fps) / 1000L).toInt().coerceAtLeast(1)

                val retriever = if (clip.clipType == ClipType.VIDEO && !clip.mediaUri.isNullOrBlank()) {
                    runCatching { MediaMetadataRetriever().apply { setDataSource(clip.mediaUri) } }.getOrNull()
                } else null

                try {
                    for (f in 0 until clipFrames) {
                        val progress = if (clipFrames <= 1) 1f else f.toFloat() / (clipFrames - 1)
                        val frameTimeMs = globalTimeMs + (f * 1000L) / fps
                        val activeSub = project.subtitles.firstOrNull { frameTimeMs in it.startMs..it.endMs }
                        val videoBmp: Bitmap? = retriever?.let { r ->
                            val us = (clip.trimStartMs + (f * 1000L / fps * clip.speed).toLong()) * 1000L
                            runCatching { r.getFrameAtTime(us, MediaMetadataRetriever.OPTION_CLOSEST_SYNC) }.getOrNull()
                        }

                        renderer.renderClipFrame(
                            canvas = frameCanvas,
                            width = width,
                            height = height,
                            clip = clip,
                            progress = progress,
                            timeSec = f.toFloat() / fps,
                            language = project.language,
                            activeSubtitle = activeSub,
                            videoFrameOverride = videoBmp
                        )
                        videoBmp?.recycle()

                        val inIndex = encoder.dequeueInputBuffer(20_000)
                        if (inIndex < 0) {
                            // Encoder input unavailable right now; fall back if first frame fails
                            if (globalFrame == 0) return false
                            drainOutput(false)
                            continue
                        }
                        val inputImage: Image? = runCatching { encoder.getInputImage(inIndex) }.getOrNull()
                        if (inputImage == null) {
                            encoder.queueInputBuffer(inIndex, 0, 0, 0L, 0)
                            if (globalFrame == 0) return false
                        } else {
                            frameBitmap.getPixels(argbPixels, 0, width, 0, 0, width, height)
                            writeArgbToYuv420Image(argbPixels, width, height, inputImage)
                            val cap = encoder.getInputBuffer(inIndex)?.capacity() ?: (width * height * 3 / 2)
                            encoder.queueInputBuffer(inIndex, 0, cap, globalFrame * frameDurationUs, 0)
                        }

                        drainOutput(false)
                        globalFrame++
                        if (globalFrame % 4 == 0 || globalFrame == totalFramesAll) {
                            onProgress(
                                (globalFrame.toFloat() / totalFramesAll) * 0.8f,
                                "Rendering frames ($globalFrame / $totalFramesAll)..."
                            )
                        }
                    }
                } finally {
                    runCatching { retriever?.release() }
                }
                globalTimeMs += effectiveMs
            }

            val eosIndex = encoder.dequeueInputBuffer(20_000)
            if (eosIndex >= 0) {
                encoder.queueInputBuffer(
                    eosIndex, 0, 0, globalFrame * frameDurationUs, MediaCodec.BUFFER_FLAG_END_OF_STREAM
                )
            }
            drainOutput(true)
            true
        } catch (_: Exception) {
            false
        } finally {
            frameBitmap.recycle()
            runCatching { encoder.stop(); encoder.release() }
            runCatching { if (muxerStarted) muxer.stop(); muxer.release() }
        }
    }

    private fun writeArgbToYuv420Image(argb: IntArray, width: Int, height: Int, image: Image) {
        val planes = image.planes
        val yBuf = planes[0].buffer
        val uBuf = planes[1].buffer
        val vBuf = planes[2].buffer
        val yRowStride = planes[0].rowStride
        val yPixelStride = planes[0].pixelStride
        val uvRowStride = planes[1].rowStride
        val uvPixelStride = planes[1].pixelStride

        for (j in 0 until height) {
            val yRowOffset = j * yRowStride
            val uvRowOffset = (j shr 1) * uvRowStride
            for (i in 0 until width) {
                val px = argb[j * width + i]
                val r = (px shr 16) and 0xFF
                val g = (px shr 8) and 0xFF
                val b = px and 0xFF

                val yVal = (((66 * r + 129 * g + 25 * b + 128) shr 8) + 16).coerceIn(0, 255)
                yBuf.put(yRowOffset + i * yPixelStride, yVal.toByte())

                if ((j and 1) == 0 && (i and 1) == 0) {
                    val uVal = (((-38 * r - 74 * g + 112 * b + 128) shr 8) + 128).coerceIn(0, 255)
                    val vVal = (((112 * r - 94 * g - 18 * b + 128) shr 8) + 128).coerceIn(0, 255)
                    val uvOffset = uvRowOffset + (i shr 1) * uvPixelStride
                    uBuf.put(uvOffset, uVal.toByte())
                    vBuf.put(uvOffset, vVal.toByte())
                }
            }
        }
    }

    private fun encodeTimelineWithSurfaceFallback(
        project: VideoProject,
        rawVideoFile: File,
        width: Int,
        height: Int,
        fps: Int,
        frameDurationUs: Long,
        bitRate: Int,
        renderer: StudioCanvasRenderer,
        onProgress: (Float, String) -> Unit
    ) {
        val format = MediaFormat.createVideoFormat(MediaFormat.MIMETYPE_VIDEO_AVC, width, height).apply {
            setInteger(MediaFormat.KEY_COLOR_FORMAT, MediaCodecInfo.CodecCapabilities.COLOR_FormatSurface)
            setInteger(MediaFormat.KEY_BIT_RATE, bitRate)
            setInteger(MediaFormat.KEY_FRAME_RATE, fps)
            setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 1)
        }
        val encoder = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_VIDEO_AVC)
        encoder.configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
        val inputSurface = encoder.createInputSurface()
        encoder.start()

        val muxer = MediaMuxer(rawVideoFile.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
        var trackIndex = -1
        var muxerStarted = false
        val bufferInfo = MediaCodec.BufferInfo()
        var frameIdxForPts = 0L

        fun drainEncoder(endOfStream: Boolean) {
            if (endOfStream) encoder.signalEndOfInputStream()
            while (true) {
                val outIndex = encoder.dequeueOutputBuffer(bufferInfo, 10_000)
                when {
                    outIndex == MediaCodec.INFO_TRY_AGAIN_LATER -> if (!endOfStream) break
                    outIndex == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                        if (!muxerStarted) {
                            trackIndex = muxer.addTrack(encoder.outputFormat)
                            muxer.start()
                            muxerStarted = true
                        }
                    }
                    outIndex >= 0 -> {
                        val encodedData = encoder.getOutputBuffer(outIndex)
                        if (encodedData != null && (bufferInfo.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG) == 0 && bufferInfo.size > 0 && muxerStarted) {
                            bufferInfo.presentationTimeUs = frameIdxForPts * frameDurationUs
                            frameIdxForPts++
                            encodedData.position(bufferInfo.offset)
                            encodedData.limit(bufferInfo.offset + bufferInfo.size)
                            muxer.writeSampleData(trackIndex, encodedData, bufferInfo)
                        }
                        encoder.releaseOutputBuffer(outIndex, false)
                        if ((bufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) break
                    }
                }
            }
        }

        val clips = project.clips
        val totalFramesAll = clips.sumOf {
            val effectiveMs = ((it.trimEndMs - it.trimStartMs).coerceAtLeast(500L) / it.speed.coerceAtLeast(0.25f)).toLong()
            ((effectiveMs * fps) / 1000L).toInt().coerceAtLeast(1)
        }.coerceAtLeast(1)
        var globalFrame = 0
        var globalTimeMs = 0L

        try {
            for (clip in clips) {
                val effectiveMs = ((clip.trimEndMs - clip.trimStartMs).coerceAtLeast(500L) / clip.speed.coerceAtLeast(0.25f)).toLong()
                val clipFrames = ((effectiveMs * fps) / 1000L).toInt().coerceAtLeast(1)
                val retriever = if (clip.clipType == ClipType.VIDEO && !clip.mediaUri.isNullOrBlank()) {
                    runCatching { MediaMetadataRetriever().apply { setDataSource(clip.mediaUri) } }.getOrNull()
                } else null
                try {
                    for (f in 0 until clipFrames) {
                        val progress = if (clipFrames <= 1) 1f else f.toFloat() / (clipFrames - 1)
                        val frameTimeMs = globalTimeMs + (f * 1000L) / fps
                        val activeSub = project.subtitles.firstOrNull { frameTimeMs in it.startMs..it.endMs }
                        val videoBmp = retriever?.let { r ->
                            val us = (clip.trimStartMs + (f * 1000L / fps * clip.speed).toLong()) * 1000L
                            runCatching { r.getFrameAtTime(us, MediaMetadataRetriever.OPTION_CLOSEST_SYNC) }.getOrNull()
                        }
                        val canvas = inputSurface.lockCanvas(null)
                        try {
                            renderer.renderClipFrame(
                                canvas = canvas,
                                width = width,
                                height = height,
                                clip = clip,
                                progress = progress,
                                timeSec = f.toFloat() / fps,
                                language = project.language,
                                activeSubtitle = activeSub,
                                videoFrameOverride = videoBmp
                            )
                        } finally {
                            inputSurface.unlockCanvasAndPost(canvas)
                        }
                        videoBmp?.recycle()
                        drainEncoder(false)
                        globalFrame++
                        if (globalFrame % 4 == 0 || globalFrame == totalFramesAll) {
                            onProgress((globalFrame.toFloat() / totalFramesAll) * 0.8f, "Rendering frames ($globalFrame / $totalFramesAll)...")
                        }
                    }
                } finally {
                    runCatching { retriever?.release() }
                }
                globalTimeMs += effectiveMs
            }
            drainEncoder(true)
        } finally {
            runCatching { encoder.stop(); encoder.release() }
            runCatching { inputSurface.release() }
            runCatching { if (muxerStarted) muxer.stop(); muxer.release() }
        }
    }

    private suspend fun muxWithMedia3Transformer(
        videoFile: File,
        audioFile: File,
        outputFile: File
    ): Boolean = suspendCancellableCoroutine { cont ->
        val mainHandler = Handler(Looper.getMainLooper())
        mainHandler.post {
            runCatching {
                val videoItem = EditedMediaItem.Builder(MediaItem.fromUri(Uri.fromFile(videoFile))).build()
                val audioItem = EditedMediaItem.Builder(MediaItem.fromUri(Uri.fromFile(audioFile))).build()
                val videoSeq = EditedMediaItemSequence.withVideoFrom(listOf(videoItem))
                val audioSeq = EditedMediaItemSequence.withAudioFrom(listOf(audioItem))
                    .buildUpon()
                    .setIsLooping(false)
                    .build()
                val composition = Composition.Builder(videoSeq, audioSeq).build()

                val transformer = Transformer.Builder(context)
                    .setVideoMimeType(MimeTypes.VIDEO_H264)
                    .setAudioMimeType(MimeTypes.AUDIO_AAC)
                    .addListener(object : Transformer.Listener {
                        override fun onCompleted(composition: Composition, result: ExportResult) {
                            if (cont.isActive) cont.resume(true)
                        }

                        override fun onError(
                            composition: Composition,
                            result: ExportResult,
                            exception: ExportException
                        ) {
                            if (cont.isActive) cont.resume(false)
                        }
                    })
                    .build()

                if (outputFile.exists()) outputFile.delete()
                transformer.start(composition, outputFile.absolutePath)
                cont.invokeOnCancellation { mainHandler.post { transformer.cancel() } }
            }.onFailure {
                if (cont.isActive) cont.resume(false)
            }
        }
    }

    fun copyFileToUri(mp4File: File, destUri: Uri): Boolean {
        return runCatching {
            if (!mp4File.exists()) return false
            context.contentResolver.openOutputStream(destUri)?.use { out ->
                mp4File.inputStream().use { input -> input.copyTo(out) }
            } != null
        }.getOrDefault(false)
    }

    private fun copyMp4ToMediaStore(mp4File: File, title: String): Uri? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return null
        return runCatching {
            val safeName = title.replace(Regex("[^a-zA-Z0-9._-]"), "_").take(32)
            val values = ContentValues().apply {
                put(MediaStore.Video.Media.DISPLAY_NAME, "${safeName}_${System.currentTimeMillis()}.mp4")
                put(MediaStore.Video.Media.MIME_TYPE, "video/mp4")
                put(MediaStore.Video.Media.RELATIVE_PATH, "${Environment.DIRECTORY_MOVIES}/CreativeAIStudio")
                put(MediaStore.Video.Media.IS_PENDING, 1)
            }
            val resolver = context.contentResolver
            val uri = resolver.insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, values) ?: return null
            resolver.openOutputStream(uri)?.use { out ->
                mp4File.inputStream().use { input -> input.copyTo(out) }
            }
            values.clear()
            values.put(MediaStore.Video.Media.IS_PENDING, 0)
            resolver.update(uri, values, null, null)
            uri
        }.getOrNull()
    }
}
