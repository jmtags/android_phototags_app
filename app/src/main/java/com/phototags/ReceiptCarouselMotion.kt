package com.phototags

import kotlin.math.roundToInt

/** Scroll coordinates increase toward the next receipt. No momentum overshoot. */
internal object ReceiptCarouselMotion {
    fun target(offset: Int, stride: Int, count: Int, velocity: Int = 0): Int {
        if (stride <= 0 || count <= 1) return 0
        val position = offset.toFloat() / stride
        val nearest = position.roundToInt()
        val projected = when {
            velocity > 400 -> maxOf(nearest, kotlin.math.floor(position).toInt() + 1)
            velocity < -400 -> minOf(nearest, kotlin.math.ceil(position).toInt() - 1)
            else -> nearest
        }
        return projected.coerceIn(0, count - 1)
    }

    fun cardWidth(viewport: Int, preferred: Int): Int =
        minOf(preferred, (viewport * 0.78f).roundToInt()).coerceAtLeast(1)
}
