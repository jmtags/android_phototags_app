package com.phototags

import java.util.Locale

/** Shared literal replacement rules for optional booth-template branding. */
internal object TemplateBrandingText {
    private val token = Regex("\\bphototags\\b", RegexOption.IGNORE_CASE)

    fun companyName(enabled: Boolean, businessName: String): String? =
        businessName.replace(Regex("\\s+"), " ").trim().takeIf { enabled && it.isNotEmpty() }

    fun replace(original: String, companyName: String?): String {
        if (companyName.isNullOrBlank()) return original
        return token.replace(original) { match ->
            if (match.value == match.value.uppercase(Locale.ROOT)) companyName.uppercase(Locale.ROOT) else companyName
        }
    }
}
