package com.phototags

import kotlin.math.abs
import kotlin.math.max

/** Session-only positioning of a captured image, never of the template/frame. */
data class ReceiptPhotoPlacement(val offsetX: Float = 0f, val offsetY: Float = 0f, val zoom: Float = 1f)

object ReceiptPhotoGeometry {
    data class Bounds(val left: Float, val top: Float, val width: Float, val height: Float)

    fun constrain(sourceWidth: Int, sourceHeight: Int, frameWidth: Float, frameHeight: Float,
                  placement: ReceiptPhotoPlacement): ReceiptPhotoPlacement {
        require(sourceWidth > 0 && sourceHeight > 0 && frameWidth > 0 && frameHeight > 0)
        val zoom = placement.zoom.takeIf { it.isFinite() }?.coerceIn(0.5f, 4f) ?: 1f
        val scale = max(frameWidth / sourceWidth, frameHeight / sourceHeight) * zoom
        val maxX = abs(sourceWidth * scale - frameWidth) / (2f * frameWidth)
        val maxY = abs(sourceHeight * scale - frameHeight) / (2f * frameHeight)
        return ReceiptPhotoPlacement(
            placement.offsetX.takeIf { it.isFinite() }?.coerceIn(-maxX, maxX) ?: 0f,
            placement.offsetY.takeIf { it.isFinite() }?.coerceIn(-maxY, maxY) ?: 0f, zoom,
        )
    }

    fun bounds(sourceWidth: Int, sourceHeight: Int, frameWidth: Float, frameHeight: Float,
               placement: ReceiptPhotoPlacement): Bounds {
        val safe = constrain(sourceWidth, sourceHeight, frameWidth, frameHeight, placement)
        val scale = max(frameWidth / sourceWidth, frameHeight / sourceHeight) * safe.zoom
        val width = sourceWidth * scale
        val height = sourceHeight * scale
        return Bounds((frameWidth - width) / 2f + safe.offsetX * frameWidth,
            (frameHeight - height) / 2f + safe.offsetY * frameHeight, width, height)
    }
}
