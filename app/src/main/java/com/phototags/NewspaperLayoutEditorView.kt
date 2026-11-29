package com.phototags

import android.content.Context
import android.graphics.*
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View

/** Newspaper-only frame editor. Its bitmap is the actual A4 design with photos omitted. */
internal class NewspaperLayoutEditorView(
    context: Context,
    private val backgroundPage: Bitmap,
    layout: NewspaperAdminLayout,
    private val accent: Int,
    private val brandingName: String?,
    private val onChanged: (NewspaperAdminLayout) -> Unit,
) : View(context) {
    var layout: NewspaperAdminLayout = layout
        private set
    var selectedFrame = 0
        set(value) { field = value.coerceIn(0, layout.count - 1); invalidate() }
    private val page = RectF()
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private var dragging = false
    private var resizing = false
    private var lastX = 0f
    private var lastY = 0f

    init {
        isFocusable = true
        isFocusableInTouchMode = true
        contentDescription = "A4 newspaper layout editor. Drag a photo to move it or its lower-right handle to resize. Arrow keys move the selected frame; Shift and arrows resize."
    }

    private fun pageBounds() {
        val margin = 8f * resources.displayMetrics.density
        val scale = minOf((width - 2 * margin) / NewspaperLayout.WIDTH,
            (height - 2 * margin) / NewspaperLayout.HEIGHT).coerceAtLeast(0f)
        val w = NewspaperLayout.WIDTH * scale; val h = NewspaperLayout.HEIGHT * scale
        page.set((width - w) / 2, (height - h) / 2, (width + w) / 2, (height + h) / 2)
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        pageBounds()
        if (page.width() <= 0f) return
        paint.style = Paint.Style.FILL
        canvas.drawBitmap(backgroundPage, null, page, paint)
        canvas.save()
        canvas.translate(page.left, page.top)
        canvas.scale(page.width() / NewspaperLayout.WIDTH, page.height() / NewspaperLayout.HEIGHT)
        val captions = layout.elements("DATE", brandingName = brandingName).filterIsInstance<NewspaperPageDesign.Photo>()
        layout.frames.forEachIndexed { index, f ->
            paint.color = if (index == selectedFrame) Color.rgb(216, 235, 249) else Color.rgb(234, 230, 222)
            paint.style = Paint.Style.FILL
            canvas.drawRect(f.left, f.top, f.right, f.bottom, paint)
            paint.color = Color.DKGRAY
            paint.typeface = Typeface.DEFAULT_BOLD
            paint.textAlign = Paint.Align.CENTER
            paint.textSize = 70f
            canvas.drawText("PHOTO ${index + 1}", (f.left + f.right) / 2, (f.top + f.bottom) / 2, paint)
            paint.color = if (index == selectedFrame) accent else Color.BLACK
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = if (index == selectedFrame) 9f else 5f
            canvas.drawRect(f.left, f.top, f.right, f.bottom + NewspaperLayout.CAPTION_HEIGHT, paint)
            paint.style = Paint.Style.FILL
            paint.color = Color.BLACK
            paint.textAlign = Paint.Align.LEFT
            paint.textSize = 35f
            val caption = captions[index].caption
            val measured = paint.measureText(caption)
            if (measured > f.width - 36f) paint.textSize *= (f.width - 36f) / measured
            canvas.drawText(caption, f.left + 18f, f.bottom + 48f, paint)
            if (index == selectedFrame) {
                paint.color = accent
                canvas.drawRect(f.right - 72f, f.bottom - 72f, f.right, f.bottom, paint)
            }
        }
        canvas.restore()
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        pageBounds()
        if (page.width() <= 0f) return false
        val x = (event.x - page.left) * NewspaperLayout.WIDTH / page.width()
        val y = (event.y - page.top) * NewspaperLayout.HEIGHT / page.height()
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                val hit = layout.frames.indexOfLast { x in it.left..it.right && y in it.top..it.bottom }
                if (hit < 0) return false
                selectedFrame = hit
                requestFocus()
                dragging = true
                val f = layout.frames[hit]
                val grip = 32f * resources.displayMetrics.density * NewspaperLayout.WIDTH / page.width()
                resizing = x >= f.right - grip && y >= f.bottom - grip
                lastX = x; lastY = y
                parent?.requestDisallowInterceptTouchEvent(true)
                return true
            }
            MotionEvent.ACTION_MOVE -> if (dragging) {
                change(layout.adjustFrame(selectedFrame, x - lastX, y - lastY, resizing))
                lastX = x; lastY = y
                return true
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> if (dragging) {
                dragging = false
                parent?.requestDisallowInterceptTouchEvent(false)
                if (event.actionMasked == MotionEvent.ACTION_UP) performClick()
                return true
            }
        }
        return super.onTouchEvent(event)
    }

    private fun change(next: NewspaperAdminLayout) {
        if (next != layout) { layout = next; onChanged(next); invalidate() }
    }

    override fun performClick(): Boolean { super.performClick(); return true }

    override fun onKeyDown(keyCode: Int, event: KeyEvent): Boolean {
        val delta = when (keyCode) {
            KeyEvent.KEYCODE_DPAD_LEFT -> -16f to 0f
            KeyEvent.KEYCODE_DPAD_RIGHT -> 16f to 0f
            KeyEvent.KEYCODE_DPAD_UP -> 0f to -16f
            KeyEvent.KEYCODE_DPAD_DOWN -> 0f to 16f
            else -> return super.onKeyDown(keyCode, event)
        }
        change(layout.adjustFrame(selectedFrame, delta.first, delta.second, event.isShiftPressed))
        return true
    }

    override fun onDetachedFromWindow() {
        if (!backgroundPage.isRecycled) backgroundPage.recycle()
        super.onDetachedFromWindow()
    }
}
