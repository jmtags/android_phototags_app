package com.phototags

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.RectF

/** Makes a foreground copy without changing the original artwork or its saved frame geometry. */
internal object BundledTemplateWindows {
    fun cutOut(source: Bitmap, frames: List<PhotoLayoutComposer.PhotoFrame>): Bitmap {
        val result = requireNotNull(source.copy(Bitmap.Config.ARGB_8888, true))
        val canvas = Canvas(result)
        val clear = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            xfermode = PorterDuffXfermode(PorterDuff.Mode.CLEAR)
        }
        frames.forEach { frame ->
            val bounds = RectF(
                frame.left * result.width,
                frame.top * result.height,
                (frame.left + frame.width) * result.width,
                (frame.top + frame.height) * result.height,
            )
            val saved = canvas.save()
            canvas.rotate(frame.rotationDegrees, bounds.centerX(), bounds.centerY())
            canvas.drawRect(bounds, clear)
            canvas.restoreToCount(saved)
        }
        return result
    }
}
