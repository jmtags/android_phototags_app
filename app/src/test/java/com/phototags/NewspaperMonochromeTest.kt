package com.phototags

import org.junit.Assert.*
import org.junit.Test

class NewspaperMonochromeTest {
    @Test fun primaryColorsUseTheSameLuminanceAsThePreviewFilter() {
        assertEquals(0xff363636.toInt(), NewspaperMonochrome.argb(0xffff0000.toInt()))
        assertEquals(0xffb6b6b6.toInt(), NewspaperMonochrome.argb(0xff00ff00.toInt()))
        assertEquals(0xff121212.toInt(), NewspaperMonochrome.argb(0xff0000ff.toInt()))
    }

    @Test fun allNeutralShadesAndAlphaValuesArePreserved() {
        for (alpha in listOf(0, 1, 127, 255)) for (gray in 0..255) {
            val color = (alpha shl 24) or (gray shl 16) or (gray shl 8) or gray
            assertEquals(color, NewspaperMonochrome.argb(color))
        }
    }

    @Test fun coloredSignaturesAndIconsBecomeNeutralWithoutLosingTransparency() {
        for (color in listOf(0x80ff8000.toInt(), 0x7f3a95d0, 0x01204c84, 0xffcd237a.toInt())) {
            val result = NewspaperMonochrome.argb(color)
            assertEquals(color ushr 24, result ushr 24)
            assertEquals((result ushr 16) and 255, (result ushr 8) and 255)
            assertEquals((result ushr 8) and 255, result and 255)
        }
    }
}
