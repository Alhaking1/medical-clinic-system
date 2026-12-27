package com.medical.clinic.utils

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.app.Activity
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.BitmapDrawable
import android.view.View
import android.view.ViewAnimationUtils
import android.view.animation.AccelerateDecelerateInterpolator
import androidx.core.view.doOnPreDraw
import kotlin.math.hypot
import kotlin.math.max

/**
 * انتقال دائري سلس (Circular Reveal) لتبديل الوضع الليلي والنهاري
 * ينطلق كدائرة تتوسع من تحت أيقونة التبديل دون وميض أسود.
 */
object ThemeRevealTransition {

    private var pendingBitmap: Bitmap? = null
    private var revealX: Int = 0
    private var revealY: Int = 0

    fun prepare(activity: Activity, anchorView: View?) {
        val decor = activity.window?.decorView ?: return
        val w = decor.width
        val h = decor.height
        if (w <= 0 || h <= 0) return

        try {
            pendingBitmap?.recycle()
            val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bmp)
            decor.draw(canvas)
            pendingBitmap = bmp

            if (anchorView != null) {
                val loc = IntArray(2)
                anchorView.getLocationInWindow(loc)
                revealX = loc[0] + anchorView.width / 2
                revealY = loc[1] + anchorView.height / 2
            } else {
                revealX = w / 2
                revealY = 0
            }
        } catch (_: Exception) {
            pendingBitmap = null
        }
    }

    fun playIfPending(activity: Activity) {
        val bmp = pendingBitmap ?: return
        pendingBitmap = null

        @Suppress("DEPRECATION")
        activity.overridePendingTransition(0, 0)

        val decor = activity.window?.decorView ?: run {
            bmp.recycle()
            return
        }
        val content = activity.findViewById<View>(android.R.id.content) ?: run {
            bmp.recycle()
            return
        }

        val previousBg = decor.background
        decor.background = BitmapDrawable(activity.resources, bmp)
        content.visibility = View.INVISIBLE

        content.doOnPreDraw {
            val w = content.width.coerceAtLeast(1)
            val h = content.height.coerceAtLeast(1)
            val cx = revealX.coerceIn(0, w)
            val cy = revealY.coerceIn(0, h)
            val finalRadius = hypot(
                max(cx, w - cx).toDouble(),
                max(cy, h - cy).toDouble()
            ).toFloat()

            content.visibility = View.VISIBLE
            try {
                val anim = ViewAnimationUtils.createCircularReveal(
                    content,
                    cx,
                    cy,
                    0f,
                    finalRadius
                ).apply {
                    duration = 520L
                    interpolator = AccelerateDecelerateInterpolator()
                    addListener(object : AnimatorListenerAdapter() {
                        override fun onAnimationEnd(animation: Animator) {
                            decor.background = previousBg
                            if (!bmp.isRecycled) bmp.recycle()
                        }

                        override fun onAnimationCancel(animation: Animator) {
                            decor.background = previousBg
                            if (!bmp.isRecycled) bmp.recycle()
                        }
                    })
                }
                anim.start()
            } catch (_: Exception) {
                decor.background = previousBg
                if (!bmp.isRecycled) bmp.recycle()
            }
        }
    }
}
