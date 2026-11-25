package com.phototags

import android.animation.ValueAnimator
import android.content.Context
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.animation.PathInterpolator
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import kotlin.math.abs

/** Native dragging with a single interruptible, deterministic settling animation. */
internal class ReceiptTemplateCarousel(
    context: Context,
    private val preferredWidth: Int,
    private val gap: Int,
    initialIndex: Int,
) : HorizontalScrollView(context) {
    val track = LinearLayout(context).apply {
        orientation = LinearLayout.HORIZONTAL
        layoutDirection = View.LAYOUT_DIRECTION_LTR
        clipChildren = false
    }
    var onSelected: ((Int) -> Unit)? = null
    var selectedIndex = initialIndex
        private set
    private var stride = 1
    private var measuredViewport = -1
    private var centerAfterLayout = true
    private var settling: ValueAnimator? = null
    private var handledFling = false
    private var downX = 0f
    private var downY = 0f
    private val slop = ViewConfiguration.get(context).scaledTouchSlop

    init {
        layoutDirection = View.LAYOUT_DIRECTION_LTR
        isHorizontalScrollBarEnabled = false
        overScrollMode = View.OVER_SCROLL_NEVER
        isSmoothScrollingEnabled = false
        clipChildren = false
        addView(track, LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.MATCH_PARENT))
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val viewport = MeasureSpec.getSize(widthMeasureSpec)
        if (viewport > 0 && viewport != measuredViewport) {
            settling?.cancel()
            measuredViewport = viewport
            val cardWidth = ReceiptCarouselMotion.cardWidth(viewport, preferredWidth)
            stride = cardWidth + gap
            val gutter = (viewport - cardWidth) / 2
            track.setPadding(gutter, 0, viewport - cardWidth - gutter, 0)
            for (index in 0 until track.childCount) {
                val card = track.getChildAt(index)
                card.layoutParams = (card.layoutParams as LinearLayout.LayoutParams).apply {
                    width = cardWidth
                    leftMargin = if (index == 0) 0 else gap
                }
            }
            centerAfterLayout = true
        }
        super.onMeasure(widthMeasureSpec, heightMeasureSpec)
    }

    override fun onLayout(changed: Boolean, l: Int, t: Int, r: Int, b: Int) {
        super.onLayout(changed, l, t, r, b)
        if (centerAfterLayout) {
            centerAfterLayout = false
            scrollTo(selectedIndex * stride, 0)
        }
        refreshDepth()
    }

    fun select(index: Int) {
        if (track.childCount == 0) return
        settling?.cancel()
        val next = index.coerceIn(0, track.childCount - 1)
        val changed = next != selectedIndex
        selectedIndex = next
        if (changed) onSelected?.invoke(next)
        val destination = next * stride
        if (scrollX == destination) return
        settling = ValueAnimator.ofInt(scrollX, destination).apply {
            duration = (180 + 120 * abs(destination - scrollX) / stride).coerceIn(180, 340).toLong()
            interpolator = PathInterpolator(0.22f, 1f, 0.36f, 1f)
            addUpdateListener { scrollTo(it.animatedValue as Int, 0) }
            start()
        }
    }

    override fun fling(velocityX: Int) {
        handledFling = true
        select(ReceiptCarouselMotion.target(scrollX, stride, track.childCount, velocityX))
    }

    override fun onInterceptTouchEvent(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                settling?.cancel()
                downX = event.x
                downY = event.y
                parent?.requestDisallowInterceptTouchEvent(true)
            }
            MotionEvent.ACTION_MOVE -> {
                if (abs(event.y - downY) > slop && abs(event.y - downY) > abs(event.x - downX)) {
                    parent?.requestDisallowInterceptTouchEvent(false)
                }
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> parent?.requestDisallowInterceptTouchEvent(false)
        }
        return super.onInterceptTouchEvent(event)
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (event.actionMasked == MotionEvent.ACTION_DOWN) settling?.cancel()
        handledFling = false
        val consumed = super.onTouchEvent(event)
        if (event.actionMasked == MotionEvent.ACTION_UP || event.actionMasked == MotionEvent.ACTION_CANCEL) {
            parent?.requestDisallowInterceptTouchEvent(false)
            if (!handledFling) select(ReceiptCarouselMotion.target(scrollX, stride, track.childCount))
        }
        return consumed
    }

    override fun onScrollChanged(l: Int, t: Int, oldl: Int, oldt: Int) {
        super.onScrollChanged(l, t, oldl, oldt)
        refreshDepth()
    }

    private fun refreshDepth() {
        for (index in 0 until track.childCount) {
            val card = track.getChildAt(index)
            val focus = (1f - abs(index * stride - scrollX).toFloat() / stride).coerceIn(0f, 1f)
            val eased = focus * focus * (3f - 2f * focus)
            card.scaleX = 0.95f + 0.05f * eased
            card.scaleY = card.scaleX
            card.alpha = 0.76f + 0.24f * eased
        }
    }

    override fun onDetachedFromWindow() {
        settling?.cancel()
        settling = null
        super.onDetachedFromWindow()
    }
}
