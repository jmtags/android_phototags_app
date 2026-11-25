package com.phototags

internal enum class NewspaperTemplate(
    val displayName: String,
    val description: String,
    val assetName: String,
    val sourceWidth: Int,
    val sourceHeight: Int,
) {
    DAILY_MOMENT("The Daily Moment", "1–4 photos · Your memory, front page news",
        "newspaper_daily_moment.png", 2480, 3508),
    FRONT_PAGE("The PhotoTags Times", "1–4 photos · Local stars steal the spotlight",
        "newspaper_front_page.png", 809, 1944),
    WANTED("Wanted", "1–4 photos · Wanted for looking this good",
        "newspaper_wanted.png", 809, 1944),
    EVERYDAY_ICON("The Everyday Icon", "1–4 photos · Your moments, your cover",
        "newspaper_everyday_icon.png", 809, 1944);

    val frameCounts: List<Int> get() = (1..4).toList()
    val defaultFrameCount: Int get() = frameCounts.last()

    companion object {
        fun restore(name: String?): NewspaperTemplate = entries.firstOrNull { it.name == name } ?: DAILY_MOMENT
    }
}
