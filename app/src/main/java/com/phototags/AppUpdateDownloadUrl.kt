package com.phototags

import java.net.URI
import java.util.Locale

internal object AppUpdateDownloadUrl {
    const val DEFAULT = "https://www.phototags.app/PhotoTags.apk"

    /** Old version.json responses may still contain the previous PhotoTags host. */
    fun resolve(value: String?): String {
        val candidate = value?.trim().orEmpty()
        val uri = runCatching { URI(candidate) }.getOrNull() ?: return DEFAULT
        val host = uri.host?.lowercase(Locale.ROOT) ?: return DEFAULT
        if (uri.scheme?.lowercase(Locale.ROOT) !in setOf("http", "https")) return DEFAULT
        if (host !in setOf("phototags.vercel.app", "phototags.app", "www.phototags.app")) return candidate
        return buildString {
            append("https://www.phototags.app")
            append(uri.rawPath.orEmpty().ifEmpty { "/PhotoTags.apk" })
            uri.rawQuery?.let { append('?'); append(it) }
            uri.rawFragment?.let { append('#'); append(it) }
        }
    }
}
