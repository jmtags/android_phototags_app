package com.phototags

import java.time.LocalDate

/** Newspaper-only, original entertainment copy. No personal date is retained in this model. */
internal enum class NewspaperZodiac(val displayName: String, val outlook: String, val theme: String, val luckyColor: String) {
    RAT("Rat", "Let your curiosity collect a few happy surprises in the Fire Goat year. A fresh hobby or a playful detour could make a lovely story.", "Curious little adventures", "Sky blue"),
    OX("Ox", "Bring your steady spirit to a gentler rhythm in the Fire Goat year. Leave a little room for picnics, laughter, and plans made just for fun.", "Enjoying the journey", "Sage green"),
    TIGER("Tiger", "Give your bold ideas a creative playground in the Fire Goat year. Gather your favorite people and turn an ordinary afternoon into a mini adventure.", "Brave and playful", "Coral"),
    RABBIT("Rabbit", "Make space for cozy company and little creative rituals in the Fire Goat year. A shared playlist or a handwritten note can brighten the everyday.", "Small joys, shared", "Lavender"),
    DRAGON("Dragon", "Let your big imagination sparkle in the Fire Goat year. Try a new pose, tell a colorful story, and cheer for the people creating memories beside you.", "Creative sparks", "Golden yellow"),
    SNAKE("Snake", "Follow the quieter delights of the Fire Goat year: a thoughtful conversation, a new sketch, or a favorite song. Your next good story can start small.", "Thoughtful discoveries", "Teal"),
    HORSE("Horse", "Bring your lively spirit along for the Fire Goat year, with time to pause and enjoy the view. A spontaneous outing makes a fine excuse for another photo.", "Adventure with a pause", "Sunset orange"),
    GOAT("Goat", "Celebrate your namesake Fire Goat year with a little extra creativity. Make something simply for the joy of it, and invite good company into the picture.", "Creating happy moments", "Rose pink"),
    MONKEY("Monkey", "Give your playful ideas a starring role in the Fire Goat year. Swap a funny story, invent a silly tradition, and leave room for a delightful surprise.", "Playful possibilities", "Lemon yellow"),
    ROOSTER("Rooster", "Add your own flourish to the Fire Goat year. A bright detail, a favorite outfit, or a cheerful gathering can turn an everyday moment into a special edition.", "Everyday flair", "Crimson"),
    DOG("Dog", "Put good company in the frame this Fire Goat year. Make time for familiar faces, shared jokes, and the small traditions that make everyone feel welcome.", "Together is a good place", "Cobalt blue"),
    PIG("Pig", "Savor the friendly side of the Fire Goat year. Bring a favorite snack, share a warm welcome, and collect the little moments that make a day feel generous.", "Simple pleasures", "Peach");
}

internal object NewspaperOutlook {
    const val GENERAL = "A fresh year brings new moments to enjoy, people to appreciate, and memories worth keeping. Make room for a little adventure and let the good times unfold."
    const val YEAR_NOTE = "2027 Fire Goat year begins February 6, 2027"
    const val ENTERTAINMENT = "Just for entertainment - a playful outlook, not a prediction or professional advice."

    /** Uses civil birth date and Chinese New Year, rather than the Li Chun solar-term boundary. */
    fun animalForBirthDate(date: LocalDate): NewspaperZodiac? {
        val newYear = NewspaperZodiacCalendar.newYear(date.year) ?: return null
        val zodiacYear = if (date < newYear) date.year - 1 else date.year
        return NewspaperZodiac.entries[Math.floorMod(zodiacYear - 4, 12)]
    }
}
