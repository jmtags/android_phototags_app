package com.phototags

/** A device-local A4 layout; contains no device, payment or personal birth-date data. */
internal data class NewspaperAdminLayout(
    val template: NewspaperTemplate,
    val count: Int,
    val frames: List<NewspaperLayout.Frame>,
    val wording: Map<String, String> = emptyMap(),
) {
    data class Field(val key: String, val label: String, val original: String, val multiline: Boolean = false) {
        val maxLength get() = if (multiline) 500 else 120
    }

    fun fields(): List<Field> = NewspaperPageDesign.elements(template, count, "__DATE__").mapNotNull { e ->
        when (e) {
            is NewspaperPageDesign.Text -> if ((e.baseline < NewspaperLayout.photoArea(template).top || e.baseline == 3145f)
                && !e.value.contains("__DATE__")) Field(key(e), e.value, e.value) else null
            is NewspaperPageDesign.Masthead -> Field(key(e), "Main title", when (template) {
                NewspaperTemplate.FRONT_PAGE -> "The PhotoTags Times"
                NewspaperTemplate.WANTED -> "WANTED"
                else -> "PHOTOTAGS"
            })
            is NewspaperPageDesign.Photo -> Field("caption:${e.index}", "Photo ${e.index + 1} caption", e.caption)
            is NewspaperPageDesign.Paragraph -> if (e.box.bottom <= NewspaperLayout.photoArea(template).bottom)
                Field(key(e), "Story column", e.value, true) else null
            else -> null
        }
    }

    fun withText(key: String, value: String): NewspaperAdminLayout {
        val field = fields().firstOrNull { it.key == key } ?: return this
        val text = value.take(field.maxLength)
        return copy(wording = wording.toMutableMap().apply {
            if (text == field.original) remove(key) else put(key, text)
        })
    }

    fun withCount(count: Int): NewspaperAdminLayout {
        val next = create(template, count)
        val keys = next.fields().map { it.key }.toSet()
        return next.copy(wording = wording.filterKeys { it in keys })
    }

    /** Frames stay in the photo band, outside editorial copy, including their caption strips. */
    fun photoBounds(): NewspaperLayout.Frame {
        val a = NewspaperLayout.photoArea(template)
        return if (count == 1) a.copy(right = 1688f) else a
    }

    fun validFrames(candidate: List<NewspaperLayout.Frame>): Boolean {
        val a = photoBounds()
        if (count !in 1..4 || candidate.size != count) return false
        if (candidate.any { f ->
            listOf(f.left, f.top, f.right, f.bottom).any { !it.isFinite() } ||
                f.width < 180f || f.height < 180f || f.left < a.left || f.top < a.top ||
                f.right > a.right || f.bottom + NewspaperLayout.CAPTION_HEIGHT > a.bottom
        }) return false
        return candidate.indices.all { i -> (i + 1 until count).all { j ->
            val x = candidate[i]; val y = candidate[j]
            x.right + 8f <= y.left || y.right + 8f <= x.left ||
                x.bottom + NewspaperLayout.CAPTION_HEIGHT + 8f <= y.top ||
                y.bottom + NewspaperLayout.CAPTION_HEIGHT + 8f <= x.top
        } }
    }

    fun adjustFrame(index: Int, dx: Float, dy: Float, resize: Boolean): NewspaperAdminLayout {
        if (index !in frames.indices || !dx.isFinite() || !dy.isFinite()) return this
        val a = photoBounds()
        val old = frames[index]
        val changed = if (resize) old.copy(
            right = (old.right + dx).coerceIn(old.left + 180f, a.right),
            bottom = (old.bottom + dy).coerceIn(old.top + 180f, a.bottom - NewspaperLayout.CAPTION_HEIGHT),
        ) else {
            val left = (old.left + dx).coerceIn(a.left, a.right - old.width)
            val top = (old.top + dy).coerceIn(a.top, a.bottom - NewspaperLayout.CAPTION_HEIGHT - old.height)
            NewspaperLayout.Frame(left, top, left + old.width, top + old.height)
        }
        val candidate = frames.toMutableList().apply { set(index, changed) }
        return if (validFrames(candidate)) copy(frames = candidate) else this
    }

    fun elements(date: String, zodiac: NewspaperZodiac? = null, brandingName: String? = null): List<NewspaperPageDesign.Element> {
        require(validFrames(frames))
        val mastheads = NewspaperPageDesign.elements(template, count, date).filterIsInstance<NewspaperPageDesign.Masthead>()
        fun text(key: String, original: String) = TemplateBrandingText.replace(wording[key] ?: original, brandingName)
        return NewspaperPageDesign.elements(template, count, date, zodiac, brandingName).map { e ->
            when (e) {
                is NewspaperPageDesign.Photo -> e.copy(box = frames[e.index], caption = text("caption:${e.index}", e.caption))
                is NewspaperPageDesign.Text -> {
                    // A branded masthead is already converted to Text by the base design.
                    val masthead = mastheads.firstOrNull { it.box.left == e.x && it.box.width == e.width &&
                        kotlin.math.abs(it.box.top + it.box.height * .78f - e.baseline) < .1f }
                    val replacement = wording[key(e)] ?: masthead?.let { wording[key(it)] }
                    if (replacement == null) e else e.copy(value = TemplateBrandingText.replace(replacement, brandingName))
                }
                is NewspaperPageDesign.Paragraph -> e.copy(value = text(key(e), e.value))
                is NewspaperPageDesign.Masthead -> wording[key(e)]?.let {
                    NewspaperPageDesign.Text(TemplateBrandingText.replace(it, brandingName), e.box.left,
                        e.box.top + e.box.height * .78f, e.box.width, e.box.height * .72f,
                        NewspaperPageDesign.Font.BOLD, centered = true)
                } ?: e
                else -> e
            }
        }
    }

    fun toFields(): Map<String, String> = buildMap {
        put("base", template.name)
        put("count", count.toString())
        put("frames", frames.joinToString("|") { listOf(it.left, it.top, it.right, it.bottom).joinToString(",") })
        wording.forEach { (key, value) -> put("wording.$key", value) }
    }

    companion object {
        fun create(template: NewspaperTemplate = NewspaperTemplate.DAILY_MOMENT, count: Int = 4) =
            NewspaperAdminLayout(template, count, NewspaperLayout.frames(count, template))

        fun fromFields(fields: Map<String, String>): NewspaperAdminLayout {
            if (fields.isEmpty()) return create()
            val template = NewspaperTemplate.entries.first { it.name == fields["base"] }
            val count = requireNotNull(fields["count"]?.toIntOrNull()).also { require(it in 1..4) }
            val frames = requireNotNull(fields["frames"]).split("|").map { encoded ->
                val parts = encoded.split(",").map(String::toFloat)
                require(parts.size == 4)
                NewspaperLayout.Frame(parts[0], parts[1], parts[2], parts[3])
            }
            var layout = NewspaperAdminLayout(template, count, frames)
            require(layout.validFrames(frames))
            fields.filterKeys { it.startsWith("wording.") }.forEach { (key, value) ->
                layout = layout.withText(key.removePrefix("wording."), value)
            }
            return layout
        }

        private fun key(e: NewspaperPageDesign.Text) = "text:${e.x.toInt()}:${e.baseline.toInt()}"
        private fun key(e: NewspaperPageDesign.Paragraph) = "story:${e.box.left.toInt()}:${e.box.top.toInt()}"
        private fun key(e: NewspaperPageDesign.Masthead) = "masthead:${e.box.left.toInt()}:${e.box.top.toInt()}"
    }
}
