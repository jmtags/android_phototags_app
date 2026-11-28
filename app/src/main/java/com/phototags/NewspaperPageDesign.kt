package com.phototags

/** Print design expressed as page elements, also exported by host tests for visual review. */
internal object NewspaperPageDesign {
    enum class Font { SERIF, BOLD, ITALIC, SANS }
    sealed interface Element
    data class Text(val value: String, val x: Float, val baseline: Float, val width: Float,
                    val size: Float, val font: Font = Font.SERIF, val centered: Boolean = false) : Element
    data class Paragraph(val value: String, val box: NewspaperLayout.Frame, val size: Float = 42f) : Element
    data class Rule(val x: Float, val y: Float, val right: Float, val weight: Float = 3f) : Element
    data class Border(val box: NewspaperLayout.Frame, val weight: Float = 4f) : Element
    data class Masthead(val template: NewspaperTemplate, val crop: NewspaperLayout.Frame,
                        val box: NewspaperLayout.Frame) : Element
    data class Photo(val index: Int, val box: NewspaperLayout.Frame, val caption: String) : Element
    data class Star(val x: Float, val y: Float, val radius: Float) : Element
    data class ZodiacIcon(val animal: NewspaperZodiac, val box: NewspaperLayout.Frame) : Element

    fun elements(template: NewspaperTemplate, count: Int, date: String,
                 zodiac: NewspaperZodiac? = null, brandingName: String? = null): List<Element> {
        require(count in template.frameCounts)
        val out = mutableListOf<Element>()
        fun text(value: String, y: Float, size: Float = 42f, font: Font = Font.SERIF,
                 x: Float = 128f, width: Float = 2224f, center: Boolean = false) {
            out += Text(value, x, y, width, size, font, center)
        }
        fun rule(y: Float, weight: Float = 3f) { out += Rule(128f, y, 2352f, weight) }
        fun masthead(crop: NewspaperLayout.Frame, top: Float) {
            val height = crop.height * 2224f / crop.width
            out += Masthead(template, crop, NewspaperLayout.Frame(128f, top, 2352f, top + height))
        }
        fun signed(y: Float) {
            text("SIGNED WITH A SMILE", y, 30f, Font.SANS, width = 650f)
            out += Rule(128f, y + 70f, 1128f, 2f)
            text("A LITTLE NOTE FOR THE MEMORY BOOK", y, 30f, Font.SANS, x = 1320f, width = 1032f)
            out += Rule(1320f, y + 70f, 2352f, 2f)
        }

        if (template == NewspaperTemplate.WANTED) {
            out += Border(NewspaperLayout.Frame(64f, 64f, 2416f, 3444f), 9f)
            out += Border(NewspaperLayout.Frame(84f, 84f, 2396f, 3424f), 3f)
        } else out += Border(NewspaperLayout.Frame(80f, 80f, 2400f, 3428f), 3f)

        when (template) {
            NewspaperTemplate.DAILY_MOMENT -> {
                text("SPECIAL MEMORY EDITION", 166f, 36f, Font.BOLD)
                text("THE DAILY MOMENT", 380f, 208f, Font.BOLD, center = true)
                rule(422f, 7f); rule(440f, 2f)
                text("PEOPLE · PLACES · GOOD TIMES", 500f, 35f, Font.SANS, width = 1200f)
                text(date, 500f, 34f, x = 1370f, width = 982f, center = true)
                rule(532f)
                text("A DAY WORTH REMEMBERING", 665f, 112f, Font.BOLD)
                text("Good people. Great energy. Stories worth keeping.", 737f, 48f, Font.ITALIC)
            }
            NewspaperTemplate.FRONT_PAGE -> {
                masthead(NewspaperLayout.Frame(33f, 34f, 778f, 156f), 115f)
                rule(500f, 7f)
                text("GOOD NEWS DAILY", 565f, 49f, Font.BOLD, center = true)
                rule(595f, 3f)
                text("SPECIAL EDITION · PEOPLE WHO MAKE THE DAY", 650f, 32f, Font.SANS, width = 1370f)
                text(date, 650f, 32f, x = 1530f, width = 822f, center = true)
                text("LOCAL STARS", 820f, 185f, Font.BOLD, center = true)
                text("STEAL THE SPOTLIGHT", 963f, 149f, Font.BOLD, center = true)
            }
            NewspaperTemplate.WANTED -> {
                text("PHOTOTAGS SHERIFF'S OFFICE", 167f, 62f, Font.BOLD, center = true)
                text("SPECIAL KEEPSAKE BULLETIN · $date", 238f, 32f, Font.SANS, center = true)
                masthead(NewspaperLayout.Frame(48f, 128f, 760f, 380f), 275f)
                text("FOR LOOKING THIS GOOD", 1113f, 84f, Font.BOLD, center = true)
                rule(1140f, 6f)
                out += Star(110f, 165f, 20f); out += Star(2370f, 165f, 20f)
            }
            NewspaperTemplate.EVERYDAY_ICON -> {
                masthead(NewspaperLayout.Frame(48f, 54f, 762f, 282f), 116f)
                rule(870f, 3f)
                text("THE PHOTO ISSUE · YOUR MOMENT, YOUR COVER", 934f, 40f, Font.BOLD, center = true)
                rule(965f, 3f)
                text("MAIN CHARACTER", 1038f, 42f, Font.BOLD, width = 690f, center = true)
                text("STYLE · SMILES · MEMORIES", 1038f, 39f, Font.BOLD, x = 850f, width = 1502f, center = true)
                text(date, 1090f, 29f, Font.SANS, center = true)
            }
        }

        NewspaperLayout.frames(count, template).forEachIndexed { i, frame ->
            val label = when (template) {
                NewspaperTemplate.WANTED -> "EVIDENCE %02d · CAUGHT MAKING MEMORIES".format(i + 1)
                NewspaperTemplate.EVERYDAY_ICON -> "LOOK %02d · THE EVERYDAY EDIT".format(i + 1)
                else -> if (i == 0) "THE COVER MOMENT" else "MOMENT %02d · A STORY WORTH KEEPING".format(i + 1)
            }
            out += Photo(i, frame, label)
        }
        if (count == 1) {
            val rail = NewspaperLayout.editorialRail(template)
            val headings: List<String>
            val copy: List<String>
            when (template) {
                NewspaperTemplate.WANTED -> {
                    headings = listOf("ALIAS: THE SCENE STEALER", "LAST SEEN: HAVING A BLAST", "STATUS: UNFORGETTABLE")
                    copy = listOf("Known for turning ordinary days into excellent stories. Frequently spotted with great company, a bright smile, and absolutely no intention of leaving without a memory.",
                        "Witnesses report spontaneous laughter, excellent poses, and a remarkable talent for making everyone feel included. The evidence suggests a very good day was had by all.",
                        "Keep this case file close. Years from now, these little details will bring the whole scene back: the people, the feeling, and the story behind that smile.")
                }
                NewspaperTemplate.EVERYDAY_ICON -> {
                    headings = listOf("THE COVER STORY", "THE DETAILS THAT MATTER", "A MOMENT, WELL KEPT")
                    copy = listOf("No red carpet required. Today's cover celebrates the kind of presence that makes a room feel brighter: a familiar face, a real smile, and a little everyday magic.",
                        "Personal style is more than an outfit. It is the way you show up, the people beside you, and the confidence to make a moment completely your own.",
                        "A photograph catches the look. A keepsake holds the feeling. Save this issue for a future day when you need a reminder of just how good this one felt.")
                }
                else -> {
                    headings = listOf("THE PEOPLE", "THE LITTLE DETAILS", "THE FEELING")
                    copy = listOf("Some days become special because of the people in them. A familiar face, an unexpected laugh, and a little time together can make an ordinary afternoon worth remembering.",
                        "The best stories often begin between the big moments: a shared joke, a spontaneous pose, a look across the room. These are the details that make this edition yours.",
                        "A photograph keeps more than appearances. It holds a little of the joy, the company, and the feeling of being here. Keep this page close and let the story travel.")
                }
            }
            val module = rail.height / 3f
            repeat(3) { i ->
                val top = rail.top + i * module
                out += Rule(rail.left, top, rail.right, 4f)
                out += Text(headings[i], rail.left, top + 65f, rail.width, 39f, Font.BOLD)
                out += Paragraph(copy[i], NewspaperLayout.Frame(rail.left, top + 100f, rail.right, top + module - 25f), 39f)
            }
        }

        // Reserved editorial space below the photo/caption area in every A4 layout.
        // The same elements are used for the sample, captured-photo preview and output page.
        val top = NewspaperLayout.photoArea(template).bottom + 40f
        text(if (zodiac == null) "A FRESH CHAPTER" else "2027 CHINESE ZODIAC OUTLOOK",
            top + 56f, 64f, Font.BOLD)
        text(if (zodiac == null) "Good people. New moments. More stories to keep." else NewspaperOutlook.YEAR_NOTE,
            top + 108f, 36f, Font.ITALIC)
        rule(top + 135f, 4f)
        if (zodiac == null) {
            out += Paragraph(NewspaperOutlook.GENERAL,
                NewspaperLayout.Frame(128f, top + 170f, 2352f, top + 365f), 48f)
            text("MAKE ROOM FOR YOUR NEXT GOOD STORY.", top + 425f, 40f, Font.BOLD)
        } else {
            out += ZodiacIcon(zodiac, NewspaperLayout.Frame(138f, top + 190f, 298f, top + 350f))
            text(zodiac.displayName.uppercase(), top + 395f, 35f, Font.BOLD, x = 128f, width = 180f, center = true)
            text("${zodiac.displayName.uppercase()} - YOUR PLAYFUL OUTLOOK", top + 190f,
                37f, Font.BOLD, x = 360f, width = 1992f)
            out += Paragraph(zodiac.outlook, NewspaperLayout.Frame(360f, top + 215f, 2352f, top + 355f), 44f)
            text("THEME OF THE YEAR: ${zodiac.theme}", top + 405f, 37f, Font.BOLD, x = 360f, width = 1190f)
            text("LUCKY COLOR: ${zodiac.luckyColor}", top + 405f, 37f, Font.BOLD, x = 1600f, width = 752f)
            text(NewspaperOutlook.ENTERTAINMENT, top + 460f, 31f, Font.ITALIC)
        }
        val keepsakeLine = when (template) {
            NewspaperTemplate.DAILY_MOMENT -> "GOOD TIMES MAKE GOOD STORIES."
            NewspaperTemplate.FRONT_PAGE -> "YOU MADE THE FRONT PAGE!"
            NewspaperTemplate.WANTED -> "REWARD: ONE GREAT MEMORY"
            NewspaperTemplate.EVERYDAY_ICON -> "THE EVERYDAY ICON"
        }
        text(keepsakeLine, 3145f, 80f, Font.BOLD, center = true)
        signed(3210f)
        rule(3354f, 4f)
        text(template.displayName.uppercase(), 3400f, 28f, Font.BOLD, width = 1030f)
        text("$count FRAME${if (count == 1) "" else "S"} · PRINTED WITH PHOTOTAGS · KEEP THE STORY", 3400f,
            28f, Font.SANS, x = 1190f, width = 1162f, center = true)
        if (brandingName.isNullOrBlank()) return out
        return out.map { element ->
            when (element) {
                is Text -> element.copy(value = TemplateBrandingText.replace(element.value, brandingName))
                is Masthead -> {
                    // These two mastheads contain baked PhotoTags lettering. Keep their
                    // reserved area and use the existing newspaper bold-serif text style.
                    val original = when (element.template) {
                        NewspaperTemplate.FRONT_PAGE -> "The PhotoTags Times"
                        NewspaperTemplate.EVERYDAY_ICON -> "PHOTOTAGS"
                        else -> null
                    }
                    if (original == null) element else Text(
                        TemplateBrandingText.replace(original, brandingName), element.box.left,
                        element.box.top + element.box.height * .78f, element.box.width,
                        element.box.height * .72f, Font.BOLD, centered = true,
                    )
                }
                else -> element
            }
        }
    }
}
