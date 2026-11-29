package com.phototags

internal object NewspaperTypesetting {
    fun wrap(text: String, width: Float, measure: (String) -> Float): List<String> {
        require(width > 0f)
        val lines = mutableListOf<String>()
        var line = ""
        text.split(Regex("\\s+")).filter { it.isNotEmpty() }.forEach { word ->
            if (measure(word) > width) {
                if (line.isNotEmpty()) { lines += line; line = "" }
                // Custom story text can contain URLs or long words; keep them inside the column.
                word.codePoints().toArray().forEach { codePoint ->
                    val character = String(Character.toChars(codePoint))
                    if (line.isNotEmpty() && measure(line + character) > width) {
                        lines += line
                        line = character
                    } else line += character
                }
                return@forEach
            }
            val next = if (line.isEmpty()) word else "$line $word"
            if (line.isNotEmpty() && measure(next) > width) {
                lines += line; line = word
            } else line = next
        }
        if (line.isNotEmpty()) lines += line
        return lines
    }
}
