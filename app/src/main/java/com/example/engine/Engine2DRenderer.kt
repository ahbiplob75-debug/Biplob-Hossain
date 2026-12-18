package com.example.engine

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import androidx.core.content.res.ResourcesCompat
import com.example.R
import com.example.domain.model.CameraMovement
import com.example.domain.model.CharacterAction
import com.example.domain.model.ClipType
import com.example.domain.model.ColorFilterPreset
import com.example.domain.model.FacialExpression
import com.example.domain.model.Keyframe2D
import com.example.domain.model.Layer2DItem
import com.example.domain.model.StudioLanguage
import com.example.domain.model.SubtitleCue
import com.example.domain.model.SubtitleFontStyle
import com.example.domain.model.SubtitlePosition
import com.example.domain.model.TextAnimationStyle
import com.example.domain.model.TimelineClip
import com.example.domain.model.TransitionType
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

class StudioCanvasRenderer(private val context: Context) {
    private val bitmapCache = object : LinkedHashMap<String, Bitmap>(16, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Bitmap>?): Boolean = size > 14
    }

    private val bengaliTypeface: Typeface? by lazy {
        runCatching { ResourcesCompat.getFont(context, R.font.noto_sans_bengali) }.getOrNull()
    }
    private val hindiTypeface: Typeface? by lazy {
        runCatching { ResourcesCompat.getFont(context, R.font.noto_sans_devanagari) }.getOrNull()
    }
    private val defaultTypeface: Typeface? by lazy {
        runCatching { ResourcesCompat.getFont(context, R.font.plus_jakarta_sans) }.getOrNull()
    }

    private val displayTypeface: Typeface? by lazy {
        runCatching { ResourcesCompat.getFont(context, R.font.space_grotesk) }.getOrNull()
    }

    fun typefaceFor(language: StudioLanguage, fontStyle: SubtitleFontStyle = SubtitleFontStyle.MODERN_SANS): Typeface {
        val base = when (language) {
            StudioLanguage.BENGALI -> bengaliTypeface ?: Typeface.DEFAULT
            StudioLanguage.HINDI -> hindiTypeface ?: Typeface.DEFAULT
            StudioLanguage.ENGLISH -> when (fontStyle) {
                SubtitleFontStyle.MODERN_SANS -> defaultTypeface ?: Typeface.SANS_SERIF
                SubtitleFontStyle.DISPLAY_BOLD -> displayTypeface ?: Typeface.DEFAULT_BOLD
                SubtitleFontStyle.CLASSIC_SERIF -> Typeface.SERIF
            }
        }
        return when (fontStyle) {
            SubtitleFontStyle.DISPLAY_BOLD -> Typeface.create(base, Typeface.BOLD)
            SubtitleFontStyle.CLASSIC_SERIF -> if (language == StudioLanguage.ENGLISH) Typeface.SERIF else base
            SubtitleFontStyle.MODERN_SANS -> base
        }
    }

    private fun loadCachedBitmap(key: String, loader: () -> Bitmap?): Bitmap? {
        bitmapCache[key]?.let { if (!it.isRecycled) return it }
        val bmp = runCatching { loader() }.getOrNull() ?: return null
        bitmapCache[key] = bmp
        return bmp
    }

    fun resolveBackdropBitmap(clip: TimelineClip): Bitmap? {
        if (!clip.mediaUri.isNullOrBlank() && clip.clipType != ClipType.VIDEO) {
            return loadCachedBitmap("file:${clip.mediaUri}") {
                val opts = BitmapFactory.Options().apply { inSampleSize = 1 }
                val raw = BitmapFactory.decodeFile(clip.mediaUri, opts) ?: return@loadCachedBitmap null
                if (clip.removeBackgroundChroma) stripEdgeChroma(raw) else raw
            }
        }
        val resId = when (clip.bundledBackdropKey) {
            "village" -> R.drawable.img_bg_village_1797430988570
            "fantasy" -> R.drawable.img_bg_fantasy_1797430987161
            else -> return null
        }
        return loadCachedBitmap("res:$resId") {
            BitmapFactory.decodeResource(context.resources, resId)
        }
    }

    private fun stripEdgeChroma(src: Bitmap): Bitmap {
        val w = src.width
        val h = src.height
        val out = src.copy(Bitmap.Config.ARGB_8888, true)
        val corner = out.getPixel(0, 0)
        val cr = Color.red(corner)
        val cg = Color.green(corner)
        val cb = Color.blue(corner)
        val pixels = IntArray(w * h)
        out.getPixels(pixels, 0, w, 0, 0, w, h)
        for (i in pixels.indices) {
            val p = pixels[i]
            val dr = abs(Color.red(p) - cr)
            val dg = abs(Color.green(p) - cg)
            val db = abs(Color.blue(p) - cb)
            if (dr + dg + db < 75) {
                pixels[i] = Color.TRANSPARENT
            }
        }
        out.setPixels(pixels, 0, w, 0, 0, w, h)
        return out
    }

    fun renderClipFrame(
        canvas: Canvas,
        width: Int,
        height: Int,
        clip: TimelineClip,
        progress: Float,
        timeSec: Float,
        language: StudioLanguage,
        activeSubtitle: SubtitleCue? = null,
        videoFrameOverride: Bitmap? = null
    ) {
        val w = width.toFloat()
        val h = height.toFloat()
        val clampedProgress = progress.coerceIn(0f, 1f)

        canvas.save()
        // Base background color
        val bgColor = parseColorSafe(clip.backgroundHex, Color.rgb(18, 26, 40))
        canvas.drawColor(bgColor)

        // Apply Camera Movement & Crop/Pan
        val (camScale, camTx, camTy) = computeCameraTransform(clip, clampedProgress, w, h)
        canvas.save()
        canvas.translate(w / 2f + camTx, h / 2f + camTy)
        canvas.scale(camScale, camScale)
        canvas.translate(-w / 2f, -h / 2f)

        val filterPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
            colorFilter = buildColorFilter(clip.colorFilter)
        }

        when {
            clip.clipType == ClipType.SCENE_3D -> {
                Engine3DRenderer.renderScene(
                    canvas = canvas,
                    width = width,
                    height = height,
                    objects = clip.objects3D,
                    lighting = clip.lighting3D,
                    camera = clip.camera3D,
                    progress = clampedProgress,
                    timeSec = timeSec,
                    loadGlb = { uri -> Engine3DRenderer.loadGlbCached(uri) }
                )
            }
            videoFrameOverride != null -> {
                drawBitmapCover(canvas, videoFrameOverride, w, h, filterPaint)
            }
            else -> {
                val backdrop = resolveBackdropBitmap(clip)
                if (backdrop != null) {
                    drawBitmapCover(canvas, backdrop, w, h, filterPaint)
                } else {
                    drawProcedural2DBackdrop(canvas, w, h, clip.bundledBackdropKey, bgColor, timeSec)
                }
            }
        }

        // Render 2D Layers & Cartoon Characters
        for (layer in clip.layers2D) {
            drawLayer2D(canvas, w, h, layer, clampedProgress, timeSec)
        }

        // Cartoon Speech Bubble above speaking character
        if (clip.speechBubbleText.isNotBlank()) {
            val speakerLayer = clip.layers2D.firstOrNull {
                it.action == CharacterAction.TALK || it.expression == FacialExpression.SPEAKING
            } ?: clip.layers2D.firstOrNull()
            val anchorPose = speakerLayer?.let { interpolateLayerPose(it, clampedProgress) }
            val anchorX = (anchorPose?.x ?: 0.5f) * w
            val anchorY = ((anchorPose?.y ?: 0.68f) * h) - (minOf(w, h) * 0.25f * (anchorPose?.scale ?: 1f))
            drawSpeechBubble(
                canvas = canvas,
                w = w,
                h = h,
                text = clip.speechBubbleText,
                anchorX = anchorX,
                anchorY = anchorY,
                progress = clampedProgress,
                language = language
            )
        }

        canvas.restore() // end camera transform

        // Transition vignette / fade effects at start/end of clip
        drawTransitionOverlay(canvas, w, h, clip.transition, clampedProgress)

        // Overlay Title Text with TextAnimationStyle
        if (clip.overlayText.isNotBlank()) {
            drawAnimatedOverlayText(
                canvas = canvas,
                w = w,
                h = h,
                text = clip.overlayText,
                style = clip.textAnimation,
                progress = clampedProgress,
                language = language
            )
        }

        // Burned-in Subtitle Banner
        if (activeSubtitle != null && activeSubtitle.text.isNotBlank()) {
            drawSubtitleBanner(canvas, w, h, activeSubtitle)
        }

        canvas.restore()
    }

    private fun computeCameraTransform(
        clip: TimelineClip,
        t: Float,
        w: Float,
        h: Float
    ): Triple<Float, Float, Float> {
        val baseZoom = clip.cropZoom.coerceIn(1f, 2.2f)
        val basePanX = clip.panX * w * 0.2f
        val basePanY = clip.panY * h * 0.2f
        return when (clip.cameraMovement) {
            CameraMovement.STATIC -> Triple(baseZoom, basePanX, basePanY)
            CameraMovement.PAN_LEFT -> Triple(baseZoom * 1.12f, basePanX + (0.06f - 0.12f * t) * w, basePanY)
            CameraMovement.PAN_RIGHT -> Triple(baseZoom * 1.12f, basePanX + (-0.06f + 0.12f * t) * w, basePanY)
            CameraMovement.ZOOM_IN -> Triple(baseZoom * (1.0f + 0.18f * t), basePanX, basePanY)
            CameraMovement.ZOOM_OUT -> Triple(baseZoom * (1.18f - 0.18f * t), basePanX, basePanY)
            CameraMovement.HANDHELD -> Triple(
                baseZoom * 1.06f,
                basePanX + sin(t * 2f * PI).toFloat() * w * 0.015f,
                basePanY + cos(t * 3f * PI).toFloat() * h * 0.012f
            )
        }
    }

    private fun buildColorFilter(preset: ColorFilterPreset): ColorMatrixColorFilter? {
        val cm = ColorMatrix()
        when (preset) {
            ColorFilterPreset.NATURAL -> return null
            ColorFilterPreset.WARM_CINEMA -> {
                cm.setScale(1.12f, 1.03f, 0.86f, 1f)
            }
            ColorFilterPreset.COOL_NIGHT -> {
                cm.setScale(0.86f, 0.96f, 1.16f, 1f)
            }
            ColorFilterPreset.VINTAGE_FILM -> {
                cm.setSaturation(0.7f)
                val warm = ColorMatrix()
                warm.setScale(1.1f, 1.02f, 0.82f, 1f)
                cm.postConcat(warm)
            }
            ColorFilterPreset.HIGH_CONTRAST -> {
                val c = 1.28f
                val t = (-0.5f * c + 0.5f) * 255f
                cm.set(
                    floatArrayOf(
                        c, 0f, 0f, 0f, t,
                        0f, c, 0f, 0f, t,
                        0f, 0f, c, 0f, t,
                        0f, 0f, 0f, 1f, 0f
                    )
                )
            }
            ColorFilterPreset.MONOCHROME -> {
                cm.setSaturation(0f)
            }
        }
        return ColorMatrixColorFilter(cm)
    }

    private fun drawBitmapCover(canvas: Canvas, bmp: Bitmap, w: Float, h: Float, paint: Paint) {
        val scale = maxOf(w / bmp.width.toFloat(), h / bmp.height.toFloat())
        val dw = bmp.width * scale
        val dh = bmp.height * scale
        val left = (w - dw) / 2f
        val top = (h - dh) / 2f
        canvas.drawBitmap(bmp, null, RectF(left, top, left + dw, top + dh), paint)
    }

    private fun drawProcedural2DBackdrop(
        canvas: Canvas,
        w: Float,
        h: Float,
        key: String,
        baseColor: Int,
        timeSec: Float
    ) {
        when (key) {
            "park" -> drawParkBackdrop(canvas, w, h, timeSec)
            "night" -> drawNightBackdrop(canvas, w, h, timeSec)
            "city" -> drawCityBackdrop(canvas, w, h, timeSec)
            "room" -> drawRoomBackdrop(canvas, w, h)
            else -> drawStudioGridBackdrop(canvas, w, h, baseColor)
        }
    }

    private fun drawParkBackdrop(canvas: Canvas, w: Float, h: Float, timeSec: Float) {
        val sky = Paint().apply {
            shader = LinearGradient(0f, 0f, 0f, h * 0.72f, Color.rgb(96, 185, 250), Color.rgb(209, 240, 255), Shader.TileMode.CLAMP)
        }
        canvas.drawRect(0f, 0f, w, h, sky)
        // Warm sun
        val sunPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(253, 224, 71) }
        val glowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(60, 253, 224, 71) }
        canvas.drawCircle(w * 0.84f, h * 0.18f, minOf(w, h) * 0.11f, glowPaint)
        canvas.drawCircle(w * 0.84f, h * 0.18f, minOf(w, h) * 0.07f, sunPaint)
        // Drifting cartoon clouds
        drawCartoonCloud(canvas, ((w * 0.2f + timeSec * 14f) % (w * 1.2f)) - w * 0.1f, h * 0.18f, minOf(w, h) * 0.09f)
        drawCartoonCloud(canvas, ((w * 0.6f + timeSec * 9f) % (w * 1.2f)) - w * 0.1f, h * 0.26f, minOf(w, h) * 0.07f)
        // Rolling green hills
        val backHill = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(74, 222, 128) }
        val frontHill = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(34, 197, 94) }
        canvas.drawOval(RectF(-w * 0.15f, h * 0.54f, w * 0.75f, h * 1.15f), backHill)
        canvas.drawOval(RectF(w * 0.25f, h * 0.58f, w * 1.15f, h * 1.18f), frontHill)
        canvas.drawRect(0f, h * 0.72f, w, h, Paint().apply { color = Color.rgb(22, 163, 74) })
        // Cartoon trees
        drawCartoonTree(canvas, w * 0.14f, h * 0.72f, minOf(w, h) * 0.16f)
        drawCartoonTree(canvas, w * 0.88f, h * 0.74f, minOf(w, h) * 0.14f)
    }

    private fun drawNightBackdrop(canvas: Canvas, w: Float, h: Float, timeSec: Float) {
        val sky = Paint().apply {
            shader = LinearGradient(0f, 0f, 0f, h, Color.rgb(15, 23, 42), Color.rgb(49, 46, 129), Shader.TileMode.CLAMP)
        }
        canvas.drawRect(0f, 0f, w, h, sky)
        // Crescent Moon
        val moonPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(254, 249, 195) }
        val cutPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(22, 28, 62) }
        val r = minOf(w, h) * 0.08f
        canvas.drawCircle(w * 0.82f, h * 0.18f, r, moonPaint)
        canvas.drawCircle(w * 0.82f + r * 0.35f, h * 0.18f - r * 0.15f, r * 0.88f, cutPaint)
        // Twinkling stars
        val starPaint = Paint(Paint.ANTI_ALIAS_FLAG)
        for (i in 0..16) {
            val sx = ((i * 73 + 29) % 94 + 3) / 100f * w
            val sy = ((i * 41 + 11) % 48 + 5) / 100f * h
            val alpha = (130 + (sin(timeSec * 3.5f + i) * 120)).toInt().coerceIn(40, 255)
            starPaint.color = Color.argb(alpha, 255, 255, 224)
            canvas.drawCircle(sx, sy, (minOf(w, h) * 0.005f).coerceAtLeast(2f), starPaint)
        }
        // Night meadow silhouettes + fireflies
        canvas.drawOval(RectF(-w * 0.1f, h * 0.68f, w * 1.1f, h * 1.25f), Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(17, 24, 39) })
        val fireflyPaint = Paint(Paint.ANTI_ALIAS_FLAG)
        for (i in 0..7) {
            val fx = w * (0.12f + i * 0.11f) + sin(timeSec * 1.6f + i) * w * 0.03f
            val fy = h * 0.62f + cos(timeSec * 2.1f + i * 2) * h * 0.06f
            fireflyPaint.color = Color.argb(180, 250, 204, 21)
            canvas.drawCircle(fx, fy, minOf(w, h) * 0.008f, fireflyPaint)
        }
    }

    private fun drawCityBackdrop(canvas: Canvas, w: Float, h: Float, timeSec: Float) {
        val sky = Paint().apply {
            shader = LinearGradient(0f, 0f, 0f, h * 0.72f, Color.rgb(56, 189, 248), Color.rgb(254, 240, 138), Shader.TileMode.CLAMP)
        }
        canvas.drawRect(0f, 0f, w, h, sky)
        drawCartoonCloud(canvas, ((w * 0.28f + timeSec * 11f) % (w * 1.2f)) - w * 0.1f, h * 0.15f, minOf(w, h) * 0.08f)
        // Cartoon skyline buildings
        val bPaint = Paint(Paint.ANTI_ALIAS_FLAG)
        val winPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(254, 240, 138) }
        val specs = listOf(0.05f to 0.36f, 0.18f to 0.26f, 0.33f to 0.42f, 0.50f to 0.30f, 0.67f to 0.38f, 0.82f to 0.28f)
        val colors = listOf(Color.rgb(51, 65, 85), Color.rgb(71, 85, 105), Color.rgb(30, 58, 138))
        specs.forEachIndexed { idx, (bx, topY) ->
            bPaint.color = colors[idx % colors.size]
            val bw = w * 0.14f
            canvas.drawRoundRect(RectF(w * bx, h * topY, w * bx + bw, h * 0.72f), 8f, 8f, bPaint)
            for (r in 0..3) {
                for (c in 0..1) {
                    canvas.drawRect(
                        w * bx + bw * (0.22f + c * 0.4f),
                        h * topY + h * (0.04f + r * 0.06f),
                        w * bx + bw * (0.42f + c * 0.4f),
                        h * topY + h * (0.07f + r * 0.06f),
                        winPaint
                    )
                }
            }
        }
        // Road & sidewalk
        canvas.drawRect(0f, h * 0.70f, w, h * 0.76f, Paint().apply { color = Color.rgb(148, 163, 184) })
        canvas.drawRect(0f, h * 0.76f, w, h, Paint().apply { color = Color.rgb(30, 41, 59) })
    }

    private fun drawRoomBackdrop(canvas: Canvas, w: Float, h: Float) {
        // Cozy cartoon wall & wooden floor
        canvas.drawRect(0f, 0f, w, h * 0.72f, Paint().apply { color = Color.rgb(254, 243, 199) })
        canvas.drawRect(0f, h * 0.72f, w, h, Paint().apply { color = Color.rgb(180, 120, 72) })
        // Window with sky view
        val winRect = RectF(w * 0.10f, h * 0.14f, w * 0.34f, h * 0.48f)
        canvas.drawRoundRect(winRect, 12f, 12f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(125, 211, 252) })
        val framePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(120, 53, 15)
            style = Paint.Style.STROKE
            strokeWidth = (minOf(w, h) * 0.015f).coerceAtLeast(3f)
        }
        canvas.drawRoundRect(winRect, 12f, 12f, framePaint)
        canvas.drawLine(winRect.centerX(), winRect.top, winRect.centerX(), winRect.bottom, framePaint)
        canvas.drawLine(winRect.left, winRect.centerY(), winRect.right, winRect.centerY(), framePaint)
        // Rug
        canvas.drawOval(RectF(w * 0.22f, h * 0.78f, w * 0.78f, h * 0.94f), Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(245, 158, 11) })
    }

    private fun drawCartoonCloud(canvas: Canvas, cx: Float, cy: Float, r: Float) {
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(235, 255, 255, 255) }
        canvas.drawCircle(cx, cy, r, p)
        canvas.drawCircle(cx - r * 0.8f, cy + r * 0.22f, r * 0.72f, p)
        canvas.drawCircle(cx + r * 0.85f, cy + r * 0.2f, r * 0.76f, p)
    }

    private fun drawCartoonTree(canvas: Canvas, cx: Float, groundY: Float, size: Float) {
        val trunk = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(120, 53, 15) }
        val leaf = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(21, 128, 61) }
        val leafHighlight = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(34, 197, 94) }
        canvas.drawRoundRect(RectF(cx - size * 0.14f, groundY - size * 0.8f, cx + size * 0.14f, groundY + size * 0.05f), 6f, 6f, trunk)
        canvas.drawCircle(cx, groundY - size * 1.05f, size * 0.52f, leaf)
        canvas.drawCircle(cx - size * 0.34f, groundY - size * 0.85f, size * 0.38f, leafHighlight)
        canvas.drawCircle(cx + size * 0.34f, groundY - size * 0.85f, size * 0.38f, leafHighlight)
    }

    private fun drawStudioGridBackdrop(canvas: Canvas, w: Float, h: Float, baseColor: Int) {
        val grad = Paint().apply {
            shader = LinearGradient(
                0f, 0f, 0f, h,
                baseColor,
                Color.rgb(10, 14, 24),
                Shader.TileMode.CLAMP
            )
        }
        canvas.drawRect(0f, 0f, w, h, grad)
        val gridPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(30, 34, 211, 238)
            strokeWidth = 1.5f
        }
        val step = (minOf(w, h) / 10f).coerceAtLeast(28f)
        var gx = 0f
        while (gx < w) {
            canvas.drawLine(gx, 0f, gx, h, gridPaint)
            gx += step
        }
        var gy = 0f
        while (gy < h) {
            canvas.drawLine(0f, gy, w, gy, gridPaint)
            gy += step
        }
    }

    private fun drawLayer2D(
        canvas: Canvas,
        w: Float,
        h: Float,
        layer: Layer2DItem,
        progress: Float,
        timeSec: Float
    ) {
        val pose = interpolateLayerPose(layer, progress)
        val cx = pose.x * w
        val cy = pose.y * h
        val baseSize = minOf(w, h) * 0.34f * pose.scale

        canvas.save()
        canvas.translate(cx, cy)
        canvas.rotate(pose.rotationDeg)
        if (layer.flipHorizontal) {
            canvas.scale(-1f, 1f)
        }

        if (!layer.customImageUri.isNullOrBlank()) {
            val customBmp = loadCachedBitmap("char:${layer.customImageUri}") {
                val raw = BitmapFactory.decodeFile(layer.customImageUri) ?: return@loadCachedBitmap null
                stripEdgeChroma(raw)
            }
            if (customBmp != null) {
                val bob = when (pose.action) {
                    CharacterAction.WALK -> sin(timeSec * 8f) * baseSize * 0.04f
                    CharacterAction.RUN -> sin(timeSec * 14f) * baseSize * 0.07f
                    CharacterAction.JUMP -> -abs(sin(timeSec * 5f)) * baseSize * 0.16f
                    else -> sin(timeSec * 2.5f) * baseSize * 0.015f
                }
                val aspect = customBmp.width.toFloat() / customBmp.height.coerceAtLeast(1)
                val drawH = baseSize * 1.15f
                val drawW = drawH * aspect
                canvas.drawBitmap(
                    customBmp,
                    null,
                    RectF(-drawW / 2f, -drawH * 0.72f + bob, drawW / 2f, drawH * 0.28f + bob),
                    Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
                )
                canvas.restore()
                return
            }
        }

        drawCartoonCharacter(canvas, baseSize, layer, pose.action, pose.expression, timeSec)
        canvas.restore()
    }

    private fun interpolateLayerPose(layer: Layer2DItem, progress: Float): Keyframe2D {
        val kfs = layer.keyframes.sortedBy { it.timeFraction }
        if (kfs.isEmpty()) {
            return Keyframe2D(
                timeFraction = progress,
                x = layer.x,
                y = layer.y,
                scale = layer.scale,
                rotationDeg = layer.rotationDeg,
                action = layer.action,
                expression = layer.expression
            )
        }
        if (progress <= kfs.first().timeFraction) return kfs.first()
        if (progress >= kfs.last().timeFraction) return kfs.last()
        for (i in 0 until kfs.size - 1) {
            val a = kfs[i]
            val b = kfs[i + 1]
            if (progress in a.timeFraction..b.timeFraction) {
                val span = (b.timeFraction - a.timeFraction).coerceAtLeast(0.0001f)
                val linearF = (progress - a.timeFraction) / span
                val easedF = ((1.0 - cos(linearF * PI)) / 2.0).toFloat()
                return Keyframe2D(
                    timeFraction = progress,
                    x = a.x + (b.x - a.x) * easedF,
                    y = a.y + (b.y - a.y) * easedF,
                    scale = a.scale + (b.scale - a.scale) * easedF,
                    rotationDeg = a.rotationDeg + (b.rotationDeg - a.rotationDeg) * easedF,
                    action = if (linearF < 0.5f) a.action else b.action,
                    expression = if (linearF < 0.5f) a.expression else b.expression
                )
            }
        }
        return kfs.last()
    }

    private fun drawCartoonCharacter(
        canvas: Canvas,
        size: Float,
        layer: Layer2DItem,
        action: CharacterAction,
        expression: FacialExpression,
        timeSec: Float
    ) {
        val skinColor = parseColorSafe(layer.skinColorHex, Color.rgb(242, 184, 128))
        val outfitColor = parseColorSafe(layer.outfitColorHex, Color.rgb(34, 211, 238))
        val hairColor = parseColorSafe(layer.hairColorHex, Color.rgb(30, 41, 59))

        val walkPhase = when (action) {
            CharacterAction.WALK -> sin(timeSec * 8f)
            CharacterAction.RUN -> sin(timeSec * 14f) * 1.4f
            else -> 0f
        }
        val bobY = when (action) {
            CharacterAction.WALK -> abs(walkPhase) * -size * 0.04f
            CharacterAction.RUN -> abs(walkPhase) * -size * 0.06f
            CharacterAction.JUMP -> -abs(sin(timeSec * 5f)) * size * 0.22f
            else -> sin(timeSec * 2.5f) * size * 0.012f
        }

        val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(15, 23, 42)
            style = Paint.Style.STROKE
            strokeWidth = (size * 0.03f).coerceAtLeast(2f)
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
        }

        // Ground shadow
        val shadowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(60, 0, 0, 0)
        }
        canvas.drawOval(RectF(-size * 0.28f, size * 0.28f, size * 0.28f, size * 0.36f), shadowPaint)

        canvas.save()
        canvas.translate(0f, bobY)

        // Legs & Shoes
        val legPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(30, 41, 59)
            style = Paint.Style.STROKE
            strokeWidth = (size * 0.11f).coerceAtLeast(6f)
            strokeCap = Paint.Cap.ROUND
        }
        val shoePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(15, 23, 42) }
        val leftFootX = -size * 0.11f + walkPhase * size * 0.18f
        val rightFootX = size * 0.11f - walkPhase * size * 0.18f
        canvas.drawLine(-size * 0.09f, size * 0.05f, leftFootX, size * 0.30f, legPaint)
        canvas.drawLine(size * 0.09f, size * 0.05f, rightFootX, size * 0.30f, legPaint)
        canvas.drawOval(RectF(leftFootX - size * 0.07f, size * 0.27f, leftFootX + size * 0.09f, size * 0.34f), shoePaint)
        canvas.drawOval(RectF(rightFootX - size * 0.07f, size * 0.27f, rightFootX + size * 0.09f, size * 0.34f), shoePaint)

        // Torso / Outfit (respects bodyWidthScale proportion)
        val bodyW = (layer.bodyWidthScale).coerceIn(0.7f, 1.4f)
        val torsoPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = outfitColor }
        val torsoRect = RectF(-size * 0.20f * bodyW, -size * 0.32f, size * 0.20f * bodyW, size * 0.08f)
        canvas.drawRoundRect(torsoRect, size * 0.10f, size * 0.10f, torsoPaint)
        canvas.drawRoundRect(torsoRect, size * 0.10f, size * 0.10f, strokePaint)
        // Collar / shirt accent
        val collarPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(110, 255, 255, 255) }
        canvas.drawArc(RectF(-size * 0.09f, -size * 0.35f, size * 0.09f, -size * 0.24f), 0f, 180f, true, collarPaint)

        // Arms
        val armPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = skinColor
            style = Paint.Style.STROKE
            strokeWidth = (size * 0.085f).coerceAtLeast(5f)
            strokeCap = Paint.Cap.ROUND
        }
        val leftArmAngle = -walkPhase * 28f
        val rightArmEndY = if (action == CharacterAction.WAVE) {
            -size * 0.56f + sin(timeSec * 9f) * size * 0.08f
        } else {
            -size * 0.02f - walkPhase * size * 0.12f
        }
        val rightArmEndX = if (action == CharacterAction.WAVE) size * 0.36f * bodyW else size * 0.28f * bodyW

        canvas.save()
        canvas.rotate(leftArmAngle, -size * 0.18f * bodyW, -size * 0.25f)
        canvas.drawLine(-size * 0.18f * bodyW, -size * 0.25f, -size * 0.30f * bodyW, -size * 0.02f, armPaint)
        canvas.restore()
        canvas.drawLine(size * 0.18f * bodyW, -size * 0.25f, rightArmEndX, rightArmEndY, armPaint)

        // Head (respects headScale proportion)
        val hScale = layer.headScale.coerceIn(0.75f, 1.45f)
        val headR = size * 0.23f * hScale
        val headY = -size * 0.32f - headR * 0.96f
        val skinPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = skinColor }
        canvas.drawCircle(0f, headY, headR, skinPaint)
        canvas.drawCircle(0f, headY, headR, strokePaint)

        // Hair cap & bangs
        val hairPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = hairColor }
        val hairRect = RectF(-headR * 1.04f, headY - headR * 1.08f, headR * 1.04f, headY + headR * 0.15f)
        canvas.drawArc(hairRect, 180f, 180f, true, hairPaint)

        // Expressive Cartoon Eyes with Sclera, Catchlight & Natural Blink
        val eyeY = headY - headR * 0.04f
        val eyeR = headR * 0.16f
        val isBlinking = (timeSec % 3.4f) > 3.22f
        if (isBlinking) {
            val blinkPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.rgb(15, 23, 42)
                strokeWidth = (size * 0.025f).coerceAtLeast(2f)
                strokeCap = Paint.Cap.ROUND
            }
            canvas.drawLine(-headR * 0.48f, eyeY, -headR * 0.24f, eyeY, blinkPaint)
            canvas.drawLine(headR * 0.24f, eyeY, headR * 0.48f, eyeY, blinkPaint)
        } else {
            val whitePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE }
            val pupilPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(15, 23, 42) }
            canvas.drawCircle(-headR * 0.36f, eyeY, eyeR, whitePaint)
            canvas.drawCircle(headR * 0.36f, eyeY, eyeR, whitePaint)
            canvas.drawCircle(-headR * 0.34f, eyeY, eyeR * 0.62f, pupilPaint)
            canvas.drawCircle(headR * 0.38f, eyeY, eyeR * 0.62f, pupilPaint)
            canvas.drawCircle(-headR * 0.39f, eyeY - eyeR * 0.22f, eyeR * 0.22f, whitePaint)
            canvas.drawCircle(headR * 0.33f, eyeY - eyeR * 0.22f, eyeR * 0.22f, whitePaint)
        }

        val browPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = hairColor
            strokeWidth = (size * 0.028f).coerceAtLeast(2f)
            strokeCap = Paint.Cap.ROUND
        }
        when (expression) {
            FacialExpression.ANGRY -> {
                canvas.drawLine(-headR * 0.52f, eyeY - headR * 0.34f, -headR * 0.18f, eyeY - headR * 0.20f, browPaint)
                canvas.drawLine(headR * 0.52f, eyeY - headR * 0.34f, headR * 0.18f, eyeY - headR * 0.20f, browPaint)
            }
            FacialExpression.SURPRISED -> {
                canvas.drawLine(-headR * 0.52f, eyeY - headR * 0.40f, -headR * 0.18f, eyeY - headR * 0.42f, browPaint)
                canvas.drawLine(headR * 0.18f, eyeY - headR * 0.42f, headR * 0.52f, eyeY - headR * 0.40f, browPaint)
            }
            else -> {
                canvas.drawLine(-headR * 0.50f, eyeY - headR * 0.28f, -headR * 0.20f, eyeY - headR * 0.31f, browPaint)
                canvas.drawLine(headR * 0.20f, eyeY - headR * 0.31f, headR * 0.50f, eyeY - headR * 0.28f, browPaint)
            }
        }

        // Mouth
        val mouthPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(180, 40, 60)
            style = Paint.Style.STROKE
            strokeWidth = (size * 0.032f).coerceAtLeast(2.5f)
            strokeCap = Paint.Cap.ROUND
        }
        val mouthY = headY + headR * 0.38f
        val talkOpen = if (action == CharacterAction.TALK || expression == FacialExpression.SPEAKING) {
            abs(sin(timeSec * 12f)) * headR * 0.22f
        } else 0f

        when {
            talkOpen > 0.01f -> {
                val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(185, 28, 60) }
                canvas.drawOval(
                    RectF(-headR * 0.26f, mouthY - talkOpen, headR * 0.26f, mouthY + talkOpen + headR * 0.08f),
                    fill
                )
            }
            expression == FacialExpression.HAPPY -> {
                val path = Path().apply {
                    moveTo(-headR * 0.32f, mouthY - headR * 0.05f)
                    quadTo(0f, mouthY + headR * 0.26f, headR * 0.32f, mouthY - headR * 0.05f)
                }
                canvas.drawPath(path, mouthPaint)
            }
            expression == FacialExpression.SAD -> {
                val path = Path().apply {
                    moveTo(-headR * 0.28f, mouthY + headR * 0.12f)
                    quadTo(0f, mouthY - headR * 0.14f, headR * 0.28f, mouthY + headR * 0.12f)
                }
                canvas.drawPath(path, mouthPaint)
            }
            expression == FacialExpression.SURPRISED -> {
                canvas.drawCircle(0f, mouthY, headR * 0.16f, mouthPaint)
            }
            else -> {
                canvas.drawLine(-headR * 0.24f, mouthY, headR * 0.24f, mouthY, mouthPaint)
            }
        }

        canvas.restore()
    }

    private fun drawTransitionOverlay(
        canvas: Canvas,
        w: Float,
        h: Float,
        transition: TransitionType,
        t: Float
    ) {
        if (transition == TransitionType.NONE) return
        val edge = minOf(t, 1f - t)
        if (edge >= 0.16f) return
        val fadeFraction = 1f - (edge / 0.16f)
        when (transition) {
            TransitionType.FADE_BLACK, TransitionType.CROSSFADE -> {
                val p = Paint().apply {
                    color = Color.argb((fadeFraction * 200).toInt().coerceIn(0, 255), 0, 0, 0)
                }
                canvas.drawRect(0f, 0f, w, h, p)
            }
            TransitionType.WIPE -> {
                val p = Paint().apply { color = Color.rgb(13, 17, 26) }
                if (t < 0.16f) {
                    canvas.drawRect(w * (t / 0.16f), 0f, w, h, p)
                }
            }
            else -> {}
        }
    }

    private fun drawAnimatedOverlayText(
        canvas: Canvas,
        w: Float,
        h: Float,
        text: String,
        style: TextAnimationStyle,
        progress: Float,
        language: StudioLanguage
    ) {
        val alpha = when (style) {
            TextAnimationStyle.FADE_IN -> (progress * 4f).coerceIn(0f, 1f)
            else -> 1f
        }
        val offsetY = when (style) {
            TextAnimationStyle.SLIDE_UP -> (1f - (progress * 4f).coerceIn(0f, 1f)) * h * 0.08f
            else -> 0f
        }
        val scale = when (style) {
            TextAnimationStyle.POP_SCALE -> 0.7f + 0.3f * (progress * 5f).coerceIn(0f, 1f)
            else -> 1f
        }
        val visibleText = if (style == TextAnimationStyle.TYPEWRITER) {
            val count = ((progress * 1.6f).coerceIn(0f, 1f) * text.length).toInt().coerceAtLeast(1)
            text.take(count)
        } else text

        val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb((alpha * 255).toInt(), 255, 255, 255)
            textSize = (minOf(w, h) * 0.065f).coerceIn(22f, 64f)
            typeface = Typeface.create(typefaceFor(language), Typeface.BOLD)
            textAlign = Paint.Align.CENTER
            setShadowLayer(8f, 0f, 3f, Color.argb(180, 0, 0, 0))
        }
        canvas.save()
        canvas.translate(w / 2f, h * 0.14f + offsetY)
        canvas.scale(scale, scale)
        canvas.drawText(visibleText, 0f, 0f, textPaint)
        canvas.restore()
    }

    private fun drawSubtitleBanner(
        canvas: Canvas,
        w: Float,
        h: Float,
        cue: SubtitleCue
    ) {
        val text = cue.text.trim()
        if (text.isEmpty()) return

        val baseSize = (minOf(w, h) * 0.044f).coerceIn(16f, 46f)
        val textSizePx = (baseSize * cue.fontSizeScale.coerceIn(0.65f, 1.8f)).coerceIn(14f, 68f)
        val textPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = parseColorSafe(cue.textColorHex, Color.WHITE)
            textSize = textSizePx
            typeface = typefaceFor(cue.language, cue.fontStyle)
            setShadowLayer(4f, 0f, 2f, Color.argb(170, 0, 0, 0))
        }

        val maxTextWidth = (w * 0.84f).toInt().coerceAtLeast(80)
        val layout = StaticLayout.Builder
            .obtain(text, 0, text.length, textPaint, maxTextWidth)
            .setAlignment(Layout.Alignment.ALIGN_CENTER)
            .setIncludePad(false)
            .setMaxLines(3)
            .build()

        var maxLineW = 0f
        for (line in 0 until layout.lineCount) {
            maxLineW = maxOf(maxLineW, layout.getLineWidth(line))
        }
        val padH = textSizePx * 0.85f
        val padV = textSizePx * 0.48f
        val boxW = (maxLineW + padH * 2f).coerceAtMost(w * 0.94f)
        val boxH = layout.height + padV * 2f

        val centerY = when (cue.position) {
            SubtitlePosition.TOP -> (h * 0.14f).coerceAtLeast(boxH / 2f + 12f)
            SubtitlePosition.CENTER -> h * 0.50f
            SubtitlePosition.BOTTOM -> (h * 0.88f).coerceAtMost(h - boxH / 2f - 12f)
        }

        val rawBg = parseColorSafe(cue.bgColorHex, Color.rgb(10, 15, 26))
        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(195, Color.red(rawBg), Color.green(rawBg), Color.blue(rawBg))
        }
        canvas.drawRoundRect(
            RectF(w / 2f - boxW / 2f, centerY - boxH / 2f, w / 2f + boxW / 2f, centerY + boxH / 2f),
            16f, 16f, bgPaint
        )

        canvas.save()
        canvas.translate(w / 2f - maxTextWidth / 2f, centerY - layout.height / 2f)
        layout.draw(canvas)
        canvas.restore()
    }

    private fun drawSpeechBubble(
        canvas: Canvas,
        w: Float,
        h: Float,
        text: String,
        anchorX: Float,
        anchorY: Float,
        progress: Float,
        language: StudioLanguage
    ) {
        val clean = text.trim()
        if (clean.isEmpty()) return
        val popScale = (progress * 5f).coerceIn(0f, 1f).let { 0.85f + 0.15f * it }

        val textSizePx = (minOf(w, h) * 0.038f).coerceIn(15f, 38f)
        val textPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(15, 23, 42)
            textSize = textSizePx
            typeface = Typeface.create(typefaceFor(language), Typeface.BOLD)
        }
        val maxTextW = (w * 0.48f).toInt().coerceAtLeast(100)
        val layout = StaticLayout.Builder
            .obtain(clean, 0, clean.length, textPaint, maxTextW)
            .setAlignment(Layout.Alignment.ALIGN_CENTER)
            .setIncludePad(false)
            .setMaxLines(3)
            .build()

        var maxLineW = 0f
        for (i in 0 until layout.lineCount) {
            maxLineW = maxOf(maxLineW, layout.getLineWidth(i))
        }
        val padH = textSizePx * 0.9f
        val padV = textSizePx * 0.55f
        val bubbleW = (maxLineW + padH * 2f).coerceIn(w * 0.20f, w * 0.60f)
        val bubbleH = layout.height + padV * 2f

        val cx = anchorX.coerceIn(bubbleW / 2f + 16f, w - bubbleW / 2f - 16f)
        val cy = (anchorY - bubbleH * 0.72f).coerceIn(bubbleH / 2f + 14f, h * 0.48f)
        val bubbleRect = RectF(cx - bubbleW / 2f, cy - bubbleH / 2f, cx + bubbleW / 2f, cy + bubbleH / 2f)

        val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(245, 255, 255, 255)
            setShadowLayer(8f, 0f, 3f, Color.argb(90, 0, 0, 0))
        }
        val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(15, 23, 42)
            style = Paint.Style.STROKE
            strokeWidth = (minOf(w, h) * 0.005f).coerceAtLeast(2f)
        }

        canvas.save()
        canvas.scale(popScale, popScale, cx, cy)
        // Pointer tail toward character
        val tailX = anchorX.coerceIn(bubbleRect.left + 18f, bubbleRect.right - 18f)
        val tailPath = Path().apply {
            moveTo(tailX - 12f, bubbleRect.bottom - 2f)
            lineTo(anchorX.coerceIn(20f, w - 20f), (bubbleRect.bottom + 18f).coerceAtMost(h * 0.7f))
            lineTo(tailX + 12f, bubbleRect.bottom - 2f)
            close()
        }
        canvas.drawPath(tailPath, fillPaint)
        canvas.drawRoundRect(bubbleRect, 20f, 20f, fillPaint)
        canvas.drawRoundRect(bubbleRect, 20f, 20f, borderPaint)

        canvas.save()
        canvas.translate(cx - maxTextW / 2f, cy - layout.height / 2f)
        layout.draw(canvas)
        canvas.restore()
        canvas.restore()
    }

    companion object {
        fun parseColorSafe(hex: String, fallback: Int): Int =
            runCatching { Color.parseColor(hex) }.getOrDefault(fallback)
    }
}
