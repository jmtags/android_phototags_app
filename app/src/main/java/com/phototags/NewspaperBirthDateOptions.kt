package com.phototags

import java.time.LocalDate
import java.time.YearMonth

/** Calendar choices only; a customer's selection is never stored here. */
internal object NewspaperBirthDateOptions {
    const val MIN_YEAR = 1800

    fun years(today: LocalDate): List<Int> = (today.year downTo MIN_YEAR).toList()

    fun months(year: Int?, today: LocalDate): List<Int> {
        if (year == null || year !in MIN_YEAR..today.year) return emptyList()
        return (1..if (year == today.year) today.monthValue else 12).toList()
    }

    fun days(year: Int?, month: Int?, today: LocalDate): List<Int> {
        if (month == null || month !in months(year, today)) return emptyList()
        val last = if (year == today.year && month == today.monthValue) today.dayOfMonth
            else YearMonth.of(requireNotNull(year), month).lengthOfMonth()
        return (1..last).toList()
    }

    fun date(year: Int?, month: Int?, day: Int?, today: LocalDate): LocalDate? {
        if (day == null || day !in days(year, month, today)) return null
        return LocalDate.of(requireNotNull(year), requireNotNull(month), day)
    }
}
