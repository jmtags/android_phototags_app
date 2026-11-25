package com.phototags

/** A4 coordinates shared by previews, photo gestures and final print composition. */
internal object NewspaperLayout {
    const val WIDTH = 2480
    const val HEIGHT = 3508
    const val MIN_FRAMES = 1
    const val MAX_FRAMES = 4
    const val CAPTION_HEIGHT = 72f
    const val LEFT = 128f
    const val RIGHT = 2352f

    data class Frame(val left: Float, val top: Float, val right: Float, val bottom: Float) {
        val width get() = right - left
        val height get() = bottom - top
    }

    fun artworkBounds(template: NewspaperTemplate): Frame = Frame(0f, 0f, WIDTH.toFloat(), HEIGHT.toFloat())

    fun photoArea(template: NewspaperTemplate): Frame = when (template) {
        NewspaperTemplate.DAILY_MOMENT -> Frame(LEFT, 800f, RIGHT, 2260f)
        NewspaperTemplate.FRONT_PAGE -> Frame(LEFT, 1020f, RIGHT, 2440f)
        NewspaperTemplate.WANTED -> Frame(LEFT, 1170f, RIGHT, 2460f)
        NewspaperTemplate.EVERYDAY_ICON -> Frame(LEFT, 1130f, RIGHT, 2530f)
    }

    fun frames(count: Int, template: NewspaperTemplate = NewspaperTemplate.DAILY_MOMENT): List<Frame> {
        require(count in template.frameCounts)
        val a = photoArea(template)
        val gap = 40f
        fun photo(l: Float, t: Float, r: Float, b: Float) = Frame(l, t, r, b - CAPTION_HEIGHT)
        return when (count) {
            1 -> listOf(photo(a.left, a.top, 1688f, a.bottom))
            2 -> {
                val middle = (a.left + a.right) / 2f
                listOf(photo(a.left, a.top, middle - gap / 2f, a.bottom),
                    photo(middle + gap / 2f, a.top, a.right, a.bottom))
            }
            3 -> {
                val split = 1576f
                val middle = (a.top + a.bottom) / 2f
                listOf(photo(a.left, a.top, split, a.bottom),
                    photo(split + gap, a.top, a.right, middle - gap / 2f),
                    photo(split + gap, middle + gap / 2f, a.right, a.bottom))
            }
            else -> {
                val mx = (a.left + a.right) / 2f
                val my = (a.top + a.bottom) / 2f
                listOf(photo(a.left, a.top, mx - gap / 2f, my - gap / 2f),
                    photo(mx + gap / 2f, a.top, a.right, my - gap / 2f),
                    photo(a.left, my + gap / 2f, mx - gap / 2f, a.bottom),
                    photo(mx + gap / 2f, my + gap / 2f, a.right, a.bottom))
            }
        }
    }

    fun editorialRail(template: NewspaperTemplate): Frame {
        val area = photoArea(template)
        return Frame(1760f, area.top, RIGHT, area.bottom)
    }
}
