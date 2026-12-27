package com.medical.clinic.ui.views

import android.animation.ValueAnimator
import android.content.Context
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffColorFilter
import android.graphics.RadialGradient
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.util.AttributeSet
import android.view.View
import android.view.animation.OvershootInterpolator
import android.view.animation.PathInterpolator
import com.medical.clinic.R
import kotlin.math.PI
import kotlin.math.min
import kotlin.math.sin

/**
 * شاشة شعار «طبيبك» المتحرّكة باستخدام الصورة الأصلية المقطّعة بدقة:
 * 1) ظهور الدرع والسماعة وخط النبض على نفس لون خلفية الشاشة
 * 2) تعبئة القلب الأحمر بسلاسة من الأسفل إلى الأعلى
 * 3) نبض مزدوج خفيف (lub-dub) مع موجة نبض ناعمة
 * 4) لمعة ضوئية مائلة رقيقة عبر الشعار
 */
class TabeebakLogoRevealView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : View(context, attrs, defStyleAttr) {

    private val shieldBitmap: Bitmap? = BitmapFactory.decodeResource(resources, R.drawable.ic_tabeebak_shield)
    private val heartBitmap: Bitmap? = BitmapFactory.decodeResource(resources, R.drawable.ic_tabeebak_heart)

    private var progress = 0f
    private var animator: ValueAnimator? = null
    private var onComplete: (() -> Unit)? = null

    private val shieldPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val heartPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val glowPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val ringPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 3f
    }
    private val shimmerPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val dstRect = RectF()
    private val srcRect = Rect()
    private val heartSrc = Rect()
    private val heartDst = RectF()

    private val easeOut = PathInterpolator(0.22f, 1f, 0.36f, 1f)
    private val softSpring = OvershootInterpolator(1.3f)

    fun startReveal(durationMs: Long = 4600L, onFinished: (() -> Unit)? = null) {
        onComplete = onFinished
        animator?.cancel()
        animator = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = durationMs
            addUpdateListener { va ->
                progress = va.animatedValue as Float
                invalidate()
                if (progress >= 1f) {
                    val cb = onComplete
                    onComplete = null
                    cb?.invoke()
                }
            }
            start()
        }
    }

    override fun onDetachedFromWindow() {
        animator?.cancel()
        super.onDetachedFromWindow()
    }

    private fun seg(t: Float, s: Float, e: Float): Float = ((t - s) / (e - s)).coerceIn(0f, 1f)

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f) return

        val isDark = (context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
            Configuration.UI_MODE_NIGHT_YES

        val t = progress
        val cx = w / 2f
        val cy = h / 2f
        val drawSize = min(w, h) * 0.60f
        val left = cx - drawSize / 2f
        val top = cy - drawSize / 2f
        dstRect.set(left, top, left + drawSize, top + drawSize)

        // 0. Soft ambient glow matching screen palette
        val auraP = easeOut.getInterpolation(seg(t, 0f, 0.25f))
        glowPaint.shader = RadialGradient(
            cx, cy, min(w, h) * 0.48f,
            intArrayOf(
                Color.argb((auraP * if (isDark) 65 else 35).toInt(), 20, 184, 166),
                Color.TRANSPARENT
            ),
            floatArrayOf(0f, 1f),
            Shader.TileMode.CLAMP
        )
        canvas.drawCircle(cx, cy, min(w, h) * 0.5f, glowPaint)

        // Soft pulse rings synced with heartbeat (2.45s & 3.60s out of 4.6s)
        drawRing(canvas, cx, cy, min(w, h), seg(t, 0.53f, 0.85f), Color.rgb(200, 16, 16))
        drawRing(canvas, cx, cy, min(w, h), seg(t, 0.76f, 0.99f), Color.rgb(20, 184, 166))

        // 0.5 Liquid Glass Rounded Square Frame with Shadow & Luminous Border
        val frameAlpha = easeOut.getInterpolation(seg(t, 0f, 0.22f))
        val frameScale = 0.80f + 0.20f * softSpring.getInterpolation(seg(t, 0f, 0.26f)).coerceIn(0f, 1.05f)
        val frameSize = min(w, h) * 0.82f
        val fLeft = cx - frameSize / 2f
        val fTop = cy - frameSize / 2f
        val fRadius = frameSize * 0.27f
        val frameRect = RectF(fLeft, fTop, fLeft + frameSize, fTop + frameSize)

        if (frameAlpha > 0f) {
            canvas.save()
            canvas.scale(frameScale, frameScale, cx, cy)

            // Soft deep liquid shadow
            val shadowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.FILL
                color = Color.argb((frameAlpha * if (isDark) 130 else 58).toInt(), 8, 60, 62)
                maskFilter = android.graphics.BlurMaskFilter(frameSize * 0.08f, android.graphics.BlurMaskFilter.Blur.NORMAL)
            }
            val shadowRect = RectF(fLeft, fTop + frameSize * 0.055f, fLeft + frameSize, fTop + frameSize + frameSize * 0.055f)
            canvas.drawRoundRect(shadowRect, fRadius, fRadius, shadowPaint)

            // Liquid glass gradient body
            val bodyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.FILL
                shader = LinearGradient(
                    fLeft, fTop, fLeft + frameSize, fTop + frameSize,
                    if (isDark) {
                        intArrayOf(
                            Color.argb((frameAlpha * 240).toInt(), 13, 35, 52),
                            Color.argb((frameAlpha * 240).toInt(), 9, 24, 38),
                            Color.argb((frameAlpha * 240).toInt(), 11, 46, 52)
                        )
                    } else {
                        intArrayOf(
                            Color.argb((frameAlpha * 255).toInt(), 255, 255, 255),
                            Color.argb((frameAlpha * 255).toInt(), 240, 253, 250),
                            Color.argb((frameAlpha * 255).toInt(), 224, 245, 241)
                        )
                    },
                    floatArrayOf(0f, 0.55f, 1f),
                    Shader.TileMode.CLAMP
                )
            }
            canvas.drawRoundRect(frameRect, fRadius, fRadius, bodyPaint)

            // Luminous liquid edge border
            val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = 2.2f * resources.displayMetrics.density
                shader = LinearGradient(
                    fLeft, fTop, fLeft + frameSize, fTop + frameSize,
                    if (isDark) {
                        intArrayOf(
                            Color.argb((frameAlpha * 185).toInt(), 94, 234, 212),
                            Color.argb((frameAlpha * 90).toInt(), 13, 148, 136),
                            Color.argb((frameAlpha * 165).toInt(), 45, 212, 191)
                        )
                    } else {
                        intArrayOf(
                            Color.argb((frameAlpha * 220).toInt(), 255, 255, 255),
                            Color.argb((frameAlpha * 150).toInt(), 20, 184, 166),
                            Color.argb((frameAlpha * 195).toInt(), 15, 118, 110)
                        )
                    },
                    floatArrayOf(0f, 0.5f, 1f),
                    Shader.TileMode.CLAMP
                )
            }
            canvas.drawRoundRect(frameRect, fRadius, fRadius, borderPaint)
            canvas.restore()
        }

        // 1. Shield + Stethoscope + ECG line appears (0.00 -> 0.22)
        val shieldAlpha = easeOut.getInterpolation(seg(t, 0f, 0.20f))
        val shieldScale = 0.84f + 0.16f * softSpring.getInterpolation(seg(t, 0f, 0.24f)).coerceIn(0f, 1.05f)
        if (shieldBitmap != null && shieldAlpha > 0f) {
            canvas.save()
            canvas.scale(shieldScale, shieldScale, cx, cy)
            // In dark mode tint the dark pine teal shield lightly to luminous teal so it pops clearly on dark background
            shieldPaint.colorFilter = if (isDark) {
                PorterDuffColorFilter(Color.parseColor("#2DD4BF"), PorterDuff.Mode.SRC_IN)
            } else null
            shieldPaint.alpha = (shieldAlpha * 255).toInt()
            canvas.drawBitmap(shieldBitmap, null, dstRect, shieldPaint)
            canvas.restore()
        }

        // 2. Heart fills smoothly bottom -> top (0.19 -> 0.51) + Double heartbeat scale (0.53 -> 0.66)
        val fillP = easeOut.getInterpolation(seg(t, 0.19f, 0.51f))
        if (heartBitmap != null && fillP > 0f) {
            val beat1 = sin((seg(t, 0.53f, 0.60f) * PI).toFloat()) * 0.10f
            val beat2 = sin((seg(t, 0.60f, 0.66f) * PI).toFloat()) * 0.075f
            val beat3 = sin((seg(t, 0.78f, 0.85f) * PI).toFloat()) * 0.05f
            val hScale = 1f + beat1 + beat2 + beat3

            val bw = heartBitmap.width
            val bh = heartBitmap.height
            val cropTop = (bh * (1f - fillP)).toInt().coerceIn(0, bh - 1)
            srcRect.set(0, cropTop, bw, bh)
            val dstTop = top + drawSize * (1f - fillP)
            heartDst.set(left, dstTop, left + drawSize, top + drawSize)

            canvas.save()
            canvas.scale(hScale, hScale, cx, cy)
            heartPaint.alpha = (easeOut.getInterpolation(seg(t, 0.19f, 0.28f)) * 255).toInt()
            canvas.drawBitmap(heartBitmap, srcRect, heartDst, heartPaint)

            // 3. Soft crystal diagonal shimmer sweep (0.68 -> 0.88)
            val sweepP = seg(t, 0.68f, 0.88f)
            if (sweepP > 0f && sweepP < 1f) {
                val save = canvas.saveLayer(dstRect, null)
                heartPaint.alpha = 255
                canvas.drawBitmap(heartBitmap, null, dstRect, heartPaint)
                shimmerPaint.xfermode = android.graphics.PorterDuffXfermode(PorterDuff.Mode.SRC_ATOP)
                val sx = left - drawSize * 0.4f + easeOut.getInterpolation(sweepP) * drawSize * 1.8f
                shimmerPaint.shader = LinearGradient(
                    sx, top, sx + drawSize * 0.35f, top + drawSize,
                    intArrayOf(Color.TRANSPARENT, Color.argb(175, 255, 255, 255), Color.TRANSPARENT),
                    floatArrayOf(0f, 0.5f, 1f),
                    Shader.TileMode.CLAMP
                )
                canvas.drawRect(dstRect, shimmerPaint)
                shimmerPaint.xfermode = null
                canvas.restoreToCount(save)
            }
            canvas.restore()
        }
    }

    private fun drawRing(canvas: Canvas, cx: Float, cy: Float, size: Float, p: Float, rgb: Int) {
        if (p <= 0f || p >= 1f) return
        val e = easeOut.getInterpolation(p)
        val r = size * (0.26f + 0.23f * e)
        val a = ((1f - e) * 95).toInt().coerceIn(0, 255)
        ringPaint.color = Color.argb(a, Color.red(rgb), Color.green(rgb), Color.blue(rgb))
        ringPaint.strokeWidth = (3f * (1f - 0.5f * e)) * resources.displayMetrics.density
        canvas.drawCircle(cx, cy, r, ringPaint)
    }
}
