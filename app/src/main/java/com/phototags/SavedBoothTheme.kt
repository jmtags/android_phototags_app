package com.phototags

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.util.Base64

/** Device-local layout presets. Contains no printer, camera, payment or licensing settings. */
data class SavedBoothTheme(
    val id: String,
    val name: String,
    val event: String,
    val mode: Mode,
    val visible: Boolean = true,
    val layout: Map<String, String>,
) {
    enum class Mode { PHOTOBOOTH, RECEIPTBOOTH, NEWSPAPER }
    val label: String get() = if (event.isBlank()) name else "$event • $name"
}

object SavedBoothThemes {
    fun choices(themes: List<SavedBoothTheme>, mode: SavedBoothTheme.Mode) =
        themes.filter { it.mode == mode && it.visible }

    fun upsert(themes: List<SavedBoothTheme>, theme: SavedBoothTheme): List<SavedBoothTheme> {
        require(theme.id.isNotBlank() && theme.name.isNotBlank())
        require(themes.none { it.id == theme.id && it.mode != theme.mode })
        return themes.filterNot { it.id == theme.id } + theme.copy(layout = theme.layout.toMap())
    }

    fun encode(themes: List<SavedBoothTheme>): String {
        require(themes.size <= 1000 && themes.map { it.id }.distinct().size == themes.size)
        val bytes = ByteArrayOutputStream()
        DataOutputStream(bytes).use { out ->
            out.writeInt(1)
            out.writeInt(themes.size)
            themes.forEach { theme ->
                out.writeUTF(theme.id)
                out.writeUTF(theme.name)
                out.writeUTF(theme.event)
                out.writeUTF(theme.mode.name)
                out.writeBoolean(theme.visible)
                out.writeInt(theme.layout.size)
                theme.layout.forEach { (key, value) ->
                    out.writeUTF(key)
                    val content = value.toByteArray(Charsets.UTF_8)
                    out.writeInt(content.size)
                    out.write(content)
                }
            }
        }
        return Base64.getEncoder().encodeToString(bytes.toByteArray())
    }

    /** Reject truncated/unknown data rather than loading a partially wrong layout. */
    fun decode(encoded: String?): List<SavedBoothTheme> {
        if (encoded.isNullOrBlank()) return emptyList()
        return DataInputStream(ByteArrayInputStream(Base64.getDecoder().decode(encoded))).use { input ->
            require(input.readInt() == 1) { "Unsupported theme library version" }
            val count = input.readInt().also { require(it in 0..1000) }
            val themes = List(count) {
                val id = input.readUTF()
                val name = input.readUTF()
                val event = input.readUTF()
                val mode = SavedBoothTheme.Mode.valueOf(input.readUTF())
                val visible = input.readBoolean()
                val fields = input.readInt().also { require(it in 1..64) }
                val layout = buildMap {
                    repeat(fields) {
                        val key = input.readUTF()
                        val size = input.readInt().also { require(it in 0..2_000_000 && it <= input.available()) }
                        val content = ByteArray(size)
                        input.readFully(content)
                        put(key, content.toString(Charsets.UTF_8))
                    }
                }
                require(id.isNotBlank() && name.isNotBlank())
                SavedBoothTheme(id, name, event, mode, visible, layout)
            }
            require(input.available() == 0 && themes.map { it.id }.distinct().size == themes.size)
            themes
        }
    }
}
