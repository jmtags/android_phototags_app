package com.phototags

import java.util.Locale

/** Only the baked PhotoTags labels are replaced; artwork and Admin edits stay intact. */
internal object ReceiptTemplateBranding {
    enum class Style { SANS_BOLD, SERIF_BOLD, MONO_BOLD }

    data class Region(
        val fieldId: String,
        val original: String,
        val left: Float,
        val top: Float,
        val right: Float,
        val bottom: Float,
        val style: Style = Style.SANS_BOLD,
    )

    private val token = Regex("\\bphototags\\b", RegexOption.IGNORE_CASE)

    fun companyName(enabled: Boolean, businessName: String): String? =
        businessName.replace(Regex("\\s+"), " ").trim().takeIf { enabled && it.isNotEmpty() }

    fun text(original: String, companyName: String?): String {
        if (companyName.isNullOrBlank()) return original
        return token.replace(original) { match ->
            if (match.value == match.value.uppercase(Locale.ROOT)) companyName.uppercase(Locale.ROOT) else companyName
        }
    }

    // Normalized bounds exclude photo frames, nearby rules, and decorative artwork.
    val regions: Map<String, List<Region>> = mapOf(
        "SUPER_SNAP" to listOf(
            Region("publisher", "PHOTOTAGS", .049f, .014f, .207f, .034f),
            Region("credit", "CAPTURED BY PHOTOTAGS", .291f, .969f, .710f, .987f),
        ),
        "SNAP_HERO" to listOf(
            Region("collection", "PHOTOTAGS COLLECTION", .135f, .879f, .607f, .900f),
        ),
        "PHOTOTAGS_TIMES" to listOf(
            Region("masthead", "The PhotoTags Times", .045f, .015f, .955f, .076f, Style.SERIF_BOLD),
            Region("credit", "CAPTURED & PRINTED WITH PHOTOTAGS", .170f, .971f, .830f, .986f, Style.SERIF_BOLD),
        ),
        "WANTED" to listOf(
            Region("sheriff", "PHOTOTAGS SHERIFF OFFICE", .230f, .032f, .770f, .055f, Style.SERIF_BOLD),
            Region("credit", "CAPTURED BY PHOTOTAGS", .310f, .940f, .690f, .957f, Style.SERIF_BOLD),
        ),
        "FASHION" to listOf(
            Region("masthead", "PHOTOTAGS", .060f, .025f, .940f, .148f, Style.SERIF_BOLD),
            Region("footer", "PRINTED WITH PHOTOTAGS", .060f, .960f, .510f, .975f, Style.SERIF_BOLD),
        ),
        "IRON_THRONE" to listOf(
            Region("brand", "PHOTOTAGS", .250f, .006f, .750f, .021f, Style.SERIF_BOLD),
            Region("credit", "CAPTURED BY PHOTOTAGS", .240f, .978f, .760f, .988f, Style.SERIF_BOLD),
        ),
        "STAR_JEDI" to listOf(
            Region("brand", "PHOTOTAGS", .300f, .006f, .700f, .031f),
            Region("credit", "CAPTURED BY PHOTOTAGS", .280f, .973f, .720f, .984f),
        ),
        "HUNTERS_GUILD" to listOf(
            Region("brand", "PHOTOTAGS", .378f, .011f, .626f, .028f, Style.SERIF_BOLD),
            Region("credit", "CAPTURED BY PHOTOTAGS", .290f, .975f, .710f, .987f, Style.SERIF_BOLD),
        ),
        "CAPTAIN_SNAP" to listOf(
            Region("crew", "PHOTOTAGS PIRATE CREW", .258f, .856f, .748f, .873f, Style.SERIF_BOLD),
        ),
        "WIZARDING_WORLD" to listOf(
            Region("brand", "PHOTOTAGS", .359f, .012f, .641f, .027f, Style.SERIF_BOLD),
            Region("credit", "A MAGICAL MEMORY BY PHOTOTAGS", .190f, .975f, .810f, .985f, Style.SERIF_BOLD),
        ),
        "I_WANT_YOU" to listOf(
            Region("brand", "PHOTOTAGS", .315f, .024f, .685f, .050f),
            Region("credit", "CAPTURED BY PHOTOTAGS", .275f, .960f, .725f, .975f, Style.MONO_BOLD),
        ),
        "VOTE_FOR_ME" to listOf(
            Region("brand", "PHOTOTAGS", .305f, .012f, .695f, .040f),
            Region("credit", "CAPTURED BY PHOTOTAGS", .280f, .976f, .720f, .990f, Style.MONO_BOLD),
        ),
    )
}
