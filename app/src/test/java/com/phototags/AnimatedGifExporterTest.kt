package com.phototags

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Test

class AnimatedGifExporterTest {
    @Test
    fun stripAlpha_preservesFlatRowMajorPixelOrder() {
        val rgb = AnimatedGifExporter.stripAlpha(
            intArrayOf(
                0xFF112233.toInt(),
                0xFF445566.toInt(),
                0xFF778899.toInt(),
                0xFFAABBCC.toInt(),
                0xFFDDEEFF.toInt(),
                0xFF010203.toInt(),
            ),
        )

        assertEquals(6, rgb.size)
        assertArrayEquals(
            intArrayOf(0x112233, 0x445566, 0x778899, 0xAABBCC, 0xDDEEFF, 0x010203),
            rgb,
        )
    }
}
