package com.phototags

import kotlin.math.roundToInt

/** Exact page height for phone newspaper previews, avoiding vertical letterboxing. */
internal object NewspaperEditorSizing {
    fun heightForWidth(width: Int, bitmapWidth: Int, bitmapHeight: Int): Int {
        require(width >= 0 && bitmapWidth > 0 && bitmapHeight > 0)
        return (width.toDouble() * bitmapHeight / bitmapWidth).roundToInt()
    }
}
