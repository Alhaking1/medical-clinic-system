package com.medical.clinic.staff.ui.views

import android.animation.ValueAnimator
import android.content.Context
import android.content.res.ColorStateList
import android.content.res.Configuration
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.util.AttributeSet
import android.view.View
import android.view.ViewGroup
import android.view.animation.PathInterpolator
import androidx.core.content.ContextCompat
import com.google.android.material.bottomnavigation.BottomNavigationView
import com.medical.clinic.staff.R
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin

/**
 * شريط تنقل سفلي داخل إطار عائم بحواف دائرية مع انحناء علوي سائل (Liquid Physics)
 * مطابق تماماً لهوية تطبيق المريض.
 */
class CurvedBottomNavigationView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : BottomNavigationView(context, attrs, defStyleAttr) {

    private val framePath = Path()
    private val arcRect = RectF()

    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }
    private val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    private val dropletPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }

    private val density = resources.displayMetrics.density
    private val topOffsetPx = 10f * density
    private val cornerRadiusPx = 22f * density
    private val baseDepthPx = 31f * density
    private val iconLiftPx = -7f * density

    private var currentCurveCenterX = -1f
    private var startCurveX = -1f
    private var targetCurveX = -1f
    private var animProgress = 1f
    private var motionDirection = 0f

    private var animator: ValueAnimator? = null
    private var userListener: OnItemSelectedListener? = null
    private var lastTrackedItemId: Int = View.NO_ID

    private val liquidInterpolator = PathInterpolator(0.34f, 1.38f, 0.44f, 1.0f)

    init {
        setBackgroundColor(Color.TRANSPARENT)
        setWillNotDraw(false)
        clipChildren = false
        clipToPadding = false
        strokePaint.strokeWidth = 1.9f * density
        refreshNavColors()

        super.setOnItemSelectedListener { item ->
            val handled = userListener?.onNavigationItemSelected(item) ?: true
            if (handled) {
                animateToSelected(item.itemId)
            }
            handled
        }
    }

    override fun setOnItemSelectedListener(listener: OnItemSelectedListener?) {
        userListener = listener
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        refreshNavColors()
    }

    override fun onConfigurationChanged(newConfig: Configuration?) {
        super.onConfigurationChanged(newConfig)
        refreshNavColors()
        invalidate()
    }

    fun refreshNavColors() {
        val isNight = (context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
            Configuration.UI_MODE_NIGHT_YES
        val activeColor = if (isNight) Color.parseColor("#2DD4BF") else Color.parseColor("#5EEAD4")
        val pressedColor = Color.parseColor("#99F6E4")
        val inactiveColor = Color.parseColor("#E2E8F0")

        val states = arrayOf(
            intArrayOf(android.R.attr.state_checked),
            intArrayOf(android.R.attr.state_selected),
            intArrayOf(android.R.attr.state_pressed),
            intArrayOf()
        )
        val colors = intArrayOf(activeColor, activeColor, pressedColor, inactiveColor)
        val csl = ColorStateList(states, colors)
        itemIconTintList = csl
        itemTextColor = csl
    }

    override fun setSelectedItemId(itemId: Int) {
        super.setSelectedItemId(itemId)
        post { animateToSelected(itemId) }
    }

    fun resetCurveToSelected() {
        currentCurveCenterX = -1f
        lastTrackedItemId = View.NO_ID
        post {
            val targetX = findActiveTabCenterX(selectedItemId)
            if (targetX > 0f) {
                currentCurveCenterX = targetX
                startCurveX = targetX
                targetCurveX = targetX
                animProgress = 1f
                lastTrackedItemId = selectedItemId
                updateIconLifts(selectedItemId, animate = false)
                invalidate()
            }
        }
    }

    override fun onLayout(changed: Boolean, left: Int, top: Int, right: Int, bottom: Int) {
        super.onLayout(changed, left, top, right, bottom)
        val activeId = selectedItemId
        val targetX = findActiveTabCenterX(activeId)
        if (targetX > 0f && currentCurveCenterX < 0f) {
            currentCurveCenterX = targetX
            startCurveX = targetX
            targetCurveX = targetX
            animProgress = 1f
            lastTrackedItemId = activeId
            updateIconLifts(activeId, animate = false)
            invalidate()
        } else if (changed && targetX > 0f && (animator?.isRunning != true)) {
            currentCurveCenterX = targetX
            startCurveX = targetX
            targetCurveX = targetX
            animProgress = 1f
            invalidate()
        }
    }

    private fun animateToSelected(itemId: Int) {
        val destX = findActiveTabCenterX(itemId)
        if (destX <= 0f) return
        lastTrackedItemId = itemId
        updateIconLifts(itemId, animate = true)

        if (currentCurveCenterX < 0f) {
            currentCurveCenterX = destX
            startCurveX = destX
            targetCurveX = destX
            animProgress = 1f
            invalidate()
            return
        }

        startCurveX = currentCurveCenterX
        targetCurveX = destX
        val delta = targetCurveX - startCurveX
        motionDirection = when {
            delta > 1f -> 1f
            delta < -1f -> -1f
            else -> 0f
        }

        animator?.cancel()
        animator = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = 420L
            interpolator = liquidInterpolator
            addUpdateListener { va ->
                val t = va.animatedValue as Float
                animProgress = va.animatedFraction
                currentCurveCenterX = startCurveX + (targetCurveX - startCurveX) * t
                invalidate()
            }
            start()
        }
    }

    private fun findActiveTabCenterX(itemId: Int): Float {
        val menuView = getChildAt(0) as? ViewGroup ?: return -1f
        for (i in 0 until menuView.childCount) {
            val child = menuView.getChildAt(i)
            if (child.id == itemId) {
                return child.left + child.width / 2f
            }
        }
        return if (menuView.childCount > 0) {
            val first = menuView.getChildAt(0)
            first.left + first.width / 2f
        } else -1f
    }

    private fun updateIconLifts(activeItemId: Int, animate: Boolean) {
        val menuView = getChildAt(0) as? ViewGroup ?: return
        menuView.clipChildren = false
        menuView.clipToPadding = false
        for (i in 0 until menuView.childCount) {
            val itemView = menuView.getChildAt(i)
            (itemView as? ViewGroup)?.let {
                it.clipChildren = false
                it.clipToPadding = false
            }
            val iconView: View? = itemView.findViewById(com.google.android.material.R.id.navigation_bar_item_icon_view)
            val isSelected = itemView.id == activeItemId
            val targetY = if (isSelected) iconLiftPx else 0f
            val targetScale = if (isSelected) 1.15f else 1.0f
            if (iconView != null) {
                if (animate) {
                    iconView.animate()
                        .translationY(targetY)
                        .scaleX(targetScale)
                        .scaleY(targetScale)
                        .setDuration(300L)
                        .setInterpolator(liquidInterpolator)
                        .start()
                } else {
                    iconView.translationY = targetY
                    iconView.scaleX = targetScale
                    iconView.scaleY = targetScale
                }
            }
        }
    }

    override fun onDraw(canvas: Canvas) {
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f) {
            super.onDraw(canvas)
            return
        }

        if (selectedItemId != lastTrackedItemId && selectedItemId != View.NO_ID) {
            animateToSelected(selectedItemId)
        }

        // Match the top header bar gradient (#032827 -> #05403E -> #052F43)
        fillPaint.shader = android.graphics.LinearGradient(
            0f, 0f, w.toFloat(), h.toFloat(),
            intArrayOf(
                Color.parseColor("#032827"),
                Color.parseColor("#05403E"),
                Color.parseColor("#052F43")
            ),
            null,
            android.graphics.Shader.TileMode.CLAMP
        )
        val accentColor = Color.parseColor("#2DD4BF")
        strokePaint.color = accentColor
        dropletPaint.color = Color.parseColor("#5EEAD4")

        val inset = strokePaint.strokeWidth / 2f
        val left = inset
        val right = w - inset
        val topY = topOffsetPx
        val bottomY = h - inset
        val r = cornerRadiusPx.coerceAtMost((bottomY - topY) / 2f)

        val tabCount = (getChildAt(0) as? ViewGroup)?.childCount?.coerceAtLeast(1) ?: 4
        val tabWidth = w / tabCount.toFloat()
        val midpointHalfWidth = tabWidth * 0.5f

        val cx = (if (currentCurveCenterX > 0f) currentCurveCenterX else w / 2f)
            .coerceIn(left + r + 4f, right - r - 4f)

        val travelFactor = (abs(targetCurveX - startCurveX) / (w * 0.5f)).coerceIn(0f, 1f)
        val midWave = sin(animProgress.coerceIn(0f, 1f) * PI).toFloat() * travelFactor
        val settleBounce = sin((animProgress * 2.5f).coerceIn(0f, 1f) * PI).toFloat() * (1f - animProgress) * 0.14f

        val hw = midpointHalfWidth * (1f + 0.18f * midWave)
        val depth = baseDepthPx * (1f - 0.30f * midWave + settleBounce)
        val dipY = (topY + depth).coerceAtMost(bottomY - 12f * density)

        val skew = -motionDirection * midWave * 9f * density
        val valleyX = (cx + skew).coerceIn(left + r + 8f, right - r - 8f)

        val curveStartX = (cx - hw).coerceAtLeast(left + r)
        val curveEndX = (cx + hw).coerceAtMost(right - r)

        framePath.reset()
        arcRect.set(left, topY, left + 2f * r, topY + 2f * r)
        framePath.arcTo(arcRect, 180f, 90f, true)

        framePath.lineTo(curveStartX, topY)

        framePath.cubicTo(
            curveStartX + (valleyX - curveStartX) * 0.52f, topY,
            valleyX - hw * 0.42f, dipY,
            valleyX, dipY
        )
        framePath.cubicTo(
            valleyX + hw * 0.42f, dipY,
            curveEndX - (curveEndX - valleyX) * 0.52f, topY,
            curveEndX, topY
        )

        framePath.lineTo(right - r, topY)
        arcRect.set(right - 2f * r, topY, right, topY + 2f * r)
        framePath.arcTo(arcRect, 270f, 90f, false)

        framePath.lineTo(right, bottomY - r)
        arcRect.set(right - 2f * r, bottomY - 2f * r, right, bottomY)
        framePath.arcTo(arcRect, 0f, 90f, false)

        framePath.lineTo(left + r, bottomY)
        arcRect.set(left, bottomY - 2f * r, left + 2f * r, bottomY)
        framePath.arcTo(arcRect, 90f, 90f, false)

        framePath.close()

        canvas.drawPath(framePath, fillPaint)
        canvas.drawPath(framePath, strokePaint)
        canvas.drawCircle(valleyX, dipY + 3.2f * density, 2.3f * density, dropletPaint)

        super.onDraw(canvas)
    }
}
