package com.phototags

import android.graphics.Bitmap
import android.graphics.Color
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class BundledTemplateWindowsTest {
    @Test
    fun testWindowsAreTransparentAndArtworkIsPreserved() {
        val source = Bitmap.createBitmap(100, 100, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.RED) }
        val result = BundledTemplateWindows.cutOut(source, listOf(
            PhotoLayoutComposer.PhotoFrame(0.1f, 0.1f, 0.2f, 0.2f),
            PhotoLayoutComposer.PhotoFrame(0.6f, 0.6f, 0.2f, 0.2f),
        ))
        try {
            assertEquals(Color.TRANSPARENT, result.getPixel(20, 20))
            assertEquals(Color.TRANSPARENT, result.getPixel(70, 70))
            assertEquals(Color.RED, result.getPixel(50, 50))
            assertEquals(Color.RED, source.getPixel(20, 20))
        } finally {
            result.recycle()
            source.recycle()
        }
    }

    @Test
    fun testRotatedWindowUsesFrameCenter() {
        val source = Bitmap.createBitmap(100, 100, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.BLUE) }
        val result = BundledTemplateWindows.cutOut(source, listOf(
            PhotoLayoutComposer.PhotoFrame(0.4f, 0.3f, 0.2f, 0.4f, 90f),
        ))
        try {
            assertEquals(Color.TRANSPARENT, result.getPixel(33, 50))
            assertEquals(Color.BLUE, result.getPixel(50, 33))
        } finally {
            result.recycle()
            source.recycle()
        }
    }
}
