package com.phototags

internal object NewspaperTypesetting {
    fun wrap(text: String, width: Float, measure: (String) -> Float): List<String> {
        require(width > 0f)
        val lines = mutableListOf<String>()
        var line = ""
        text.split(Regex("\\s+")).filter { it.isNotEmpty() }.forEach { word ->
            val next = if (line.isEmpty()) word else "$line $word"
            if (line.isNotEmpty() && measure(next) > width) {
                lines += line; line = word
            } else line = next
        }
        if (line.isNotEmpty()) lines += line
        return lines
    }
}
