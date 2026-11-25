package com.phototags

import java.time.LocalDate
import org.junit.Assert.*
import org.junit.Test

class NewspaperBirthDateOptionsTest {
    private val today = LocalDate.of(2026, 11, 26)

    @Test fun incompleteSelectionsCannotContinue() {
        assertNull(NewspaperBirthDateOptions.date(null, null, null, today))
        assertNull(NewspaperBirthDateOptions.date(2000, null, null, today))
        assertNull(NewspaperBirthDateOptions.date(2000, 2, null, today))
        assertTrue(NewspaperBirthDateOptions.days(null, 2, today).isEmpty())
    }

    @Test fun februaryAndMonthLengthsFollowTheSelectedYear() {
        assertEquals(29, NewspaperBirthDateOptions.days(2000, 2, today).last())
        assertEquals(28, NewspaperBirthDateOptions.days(1900, 2, today).last())
        assertEquals(28, NewspaperBirthDateOptions.days(2025, 2, today).last())
        assertEquals(30, NewspaperBirthDateOptions.days(2000, 4, today).last())
        assertEquals(31, NewspaperBirthDateOptions.days(2000, 1, today).last())
        assertNull(NewspaperBirthDateOptions.date(1900, 2, 29, today))
        assertNull(NewspaperBirthDateOptions.date(2000, 4, 31, today))
    }

    @Test fun noFutureBirthDateIsOfferedOrAccepted() {
        assertEquals(2026, NewspaperBirthDateOptions.years(today).first())
        assertEquals(11, NewspaperBirthDateOptions.months(2026, today).last())
        assertEquals(26, NewspaperBirthDateOptions.days(2026, 11, today).last())
        assertTrue(NewspaperBirthDateOptions.months(2027, today).isEmpty())
        assertNull(NewspaperBirthDateOptions.date(2026, 11, 27, today))
        assertNull(NewspaperBirthDateOptions.date(2026, 12, 1, today))
        assertEquals(today, NewspaperBirthDateOptions.date(2026, 11, 26, today))
    }

    @Test fun olderDatesStillReachTheExistingManualAnimalFallback() {
        assertEquals(1800, NewspaperBirthDateOptions.years(today).last())
        val date = NewspaperBirthDateOptions.date(1800, 1, 1, today)
        assertEquals(LocalDate.of(1800, 1, 1), date)
        assertNull(NewspaperOutlook.animalForBirthDate(requireNotNull(date)))
        assertNull(NewspaperBirthDateOptions.date(1799, 12, 31, today))
    }

    @Test fun selectedDateKeepsTheExistingChineseNewYearBoundary() {
        val before = NewspaperBirthDateOptions.date(2000, 2, 4, today)
        val after = NewspaperBirthDateOptions.date(2000, 2, 5, today)
        assertEquals(NewspaperZodiac.RABBIT, NewspaperOutlook.animalForBirthDate(requireNotNull(before)))
        assertEquals(NewspaperZodiac.DRAGON, NewspaperOutlook.animalForBirthDate(requireNotNull(after)))
    }
}
