package com.glassmask.android

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import android.util.AttributeSet
import android.view.View
import android.view.animation.DecelerateInterpolator
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.random.Random

/**
 * Custom Apple Liquid Glass style frosted overlay view.
 * Renders multi-layer frosted haze, crystalline grain texture, tint wash,
 * curved top specular reflection, and refractive glass rim highlights.
 */
class LiquidGlassMaskView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : View(context, attrs) {

    private var config: MaskConfig = MaskConfig()
    private var showResizeHandle: Boolean = true
    private var visibilityFactor: Float = 1f
    private var peekAnimator: ValueAnimator? = null

    private val density = resources.displayMetrics.density
    private val boundsRect = RectF()
    private val clipPath = Path()

    private val basePaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val frostHazePaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val noisePaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val sheenPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val bottomGlowPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val rimPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
    }
    private val outerBorderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 1f * density
    }
    private val gripPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeWidth = 2.4f * density
    }

    private val noiseBitmap: Bitmap = createFrostNoiseBitmap(96)
    private val noiseShader: BitmapShader = BitmapShader(
        noiseBitmap,
        Shader.TileMode.REPEAT,
        Shader.TileMode.REPEAT
    )

    init {
        setWillNotDraw(false)
        noisePaint.shader = noiseShader
    }

    fun updateConfig(newConfig: MaskConfig, showHandle: Boolean = !newConfig.isLocked) {
        config = newConfig.copy()
        showResizeHandle = showHandle
        invalidate()
    }

    fun setPeeking(peeking: Boolean, animate: Boolean = true) {
        val target = if (peeking) 0f else 1f
        peekAnimator?.cancel()
        if (!animate) {
            visibilityFactor = target
            invalidate()
            return
        }
        peekAnimator = ValueAnimator.ofFloat(visibilityFactor, target).apply {
            duration = if (peeking) 100L else 160L
            interpolator = DecelerateInterpolator()
            addUpdateListener { anim ->
                visibilityFactor = anim.animatedValue as Float
                invalidate()
            }
            start()
        }
    }

    fun isCurrentlyTransparent(): Boolean = visibilityFactor < 0.05f

    private fun createFrostNoiseBitmap(size: Int): Bitmap {
        val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val pixels = IntArray(size * size)
        val rng = Random(20261206)
        for (i in pixels.indices) {
            val v = rng.nextInt(155, 255)
            val a = rng.nextInt(25, 115)
            pixels[i] = Color.argb(a, v, v, v)
        }
        bmp.setPixels(pixels, 0, size, 0, 0, size, size)
        return bmp
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        if (visibilityFactor <= 0.01f) return

        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 2f || h <= 2f) return

        val inset = 1.5f * density
        boundsRect.set(inset, inset, w - inset, h - inset)

        val maxRadius = min(boundsRect.width(), boundsRect.height()) * 0.5f
        val radius = min(config.cornerRadiusDp * density, maxRadius)

        val masterAlpha = (config.opacityPercent / 100f) * visibilityFactor
        val frostRatio = config.frostPercent / 100f
        val tintRatio = config.tintAlphaPercent / 100f
        val hlRatio = config.highlightPercent / 100f

        val tintR = Color.red(config.tintColor)
        val tintG = Color.green(config.tintColor)
        val tintB = Color.blue(config.tintColor)
        val luminance = (0.299f * tintR + 0.587f * tintG + 0.114f * tintB) / 255f

        clipPath.reset()
        clipPath.addRoundRect(boundsRect, radius, radius, Path.Direction.CW)

        canvas.save()
        canvas.clipPath(clipPath)

        // 1. Frosted milky/dark haze backing (ensures subtitles are actually obscured smoothly)
        val hazeAlpha = ((0.18f + 0.68f * frostRatio) * masterAlpha * 255f).roundToInt().coerceIn(0, 255)
        val hazeBase = if (luminance > 0.45f) {
            Color.argb(hazeAlpha, 232, 240, 248)
        } else {
            Color.argb(hazeAlpha, 18, 24, 34)
        }
        frostHazePaint.color = hazeBase
        canvas.drawRect(boundsRect, frostHazePaint)

        // 2. Custom palette tint wash
        val tintAlpha = (tintRatio * masterAlpha * 255f).roundToInt().coerceIn(0, 255)
        basePaint.color = Color.argb(tintAlpha, tintR, tintG, tintB)
        canvas.drawRect(boundsRect, basePaint)

        // 3. Micro-crystalline frost noise texture
        if (frostRatio > 0.02f) {
            noisePaint.alpha = (frostRatio * masterAlpha * 140f).roundToInt().coerceIn(0, 255)
            canvas.drawRect(boundsRect, noisePaint)
        }

        // 4. Apple Liquid Glass top curved specular highlight band
        if (hlRatio > 0.02f) {
            val topAlpha = (hlRatio * masterAlpha * 145f).roundToInt().coerceIn(0, 255)
            val midAlpha = (hlRatio * masterAlpha * 38f).roundToInt().coerceIn(0, 255)
            sheenPaint.shader = LinearGradient(
                boundsRect.left,
                boundsRect.top,
                boundsRect.left,
                boundsRect.top + boundsRect.height() * 0.52f,
                intArrayOf(
                    Color.argb(topAlpha, 255, 255, 255),
                    Color.argb(midAlpha, 255, 255, 255),
                    Color.TRANSPARENT
                ),
                floatArrayOf(0f, 0.45f, 1f),
                Shader.TileMode.CLAMP
            )
            canvas.drawRect(boundsRect, sheenPaint)

            // Subtle bottom refractive bounce light
            val bottomAlpha = (hlRatio * masterAlpha * 60f).roundToInt().coerceIn(0, 255)
            bottomGlowPaint.shader = LinearGradient(
                boundsRect.left,
                boundsRect.bottom - boundsRect.height() * 0.25f,
                boundsRect.left,
                boundsRect.bottom,
                Color.TRANSPARENT,
                Color.argb(bottomAlpha, 255, 255, 255),
                Shader.TileMode.CLAMP
            )
            canvas.drawRect(boundsRect, bottomGlowPaint)
        }

        canvas.restore()

        // 5. Refractive Liquid Glass rim stroke (diagonal bright-to-soft gradient)
        if (hlRatio > 0.02f) {
            val rimStart = (hlRatio * masterAlpha * 235f).roundToInt().coerceIn(0, 255)
            val rimMid = (hlRatio * masterAlpha * 65f).roundToInt().coerceIn(0, 255)
            val rimEnd = (hlRatio * masterAlpha * 155f).roundToInt().coerceIn(0, 255)
            rimPaint.strokeWidth = (1.2f + hlRatio * 1.3f) * density
            rimPaint.shader = LinearGradient(
                boundsRect.left,
                boundsRect.top,
                boundsRect.right,
                boundsRect.bottom,
                intArrayOf(
                    Color.argb(rimStart, 255, 255, 255),
                    Color.argb(rimMid, 255, 255, 255),
                    Color.argb(rimEnd, 224, 242, 254)
                ),
                floatArrayOf(0f, 0.5f, 1f),
                Shader.TileMode.CLAMP
            )
            canvas.drawRoundRect(boundsRect, radius, radius, rimPaint)
        } else {
            outerBorderPaint.color = Color.argb((masterAlpha * 90f).roundToInt().coerceIn(0, 255), 255, 255, 255)
            canvas.drawRoundRect(boundsRect, radius, radius, outerBorderPaint)
        }

        // 6. Subtle bottom-right resize handle indicator when unlocked
        if (showResizeHandle) {
            val gripAlpha = (masterAlpha * 175f).roundToInt().coerceIn(40, 210)
            gripPaint.color = if (luminance > 0.55f) {
                Color.argb(gripAlpha, 30, 41, 59)
            } else {
                Color.argb(gripAlpha, 241, 245, 249)
            }
            val pad = 7f * density
            val len = 10f * density
            val rx = boundsRect.right - pad
            val by = boundsRect.bottom - pad
            canvas.drawLine(rx - len, by, rx, by - len, gripPaint)
            canvas.drawLine(rx - len * 0.45f, by, rx, by - len * 0.45f, gripPaint)
        }
    }
}
