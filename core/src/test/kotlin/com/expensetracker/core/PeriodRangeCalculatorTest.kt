package com.expensetracker.core

import com.expensetracker.core.analytics.PeriodRangeCalculator
import com.expensetracker.core.model.DateFilterPreset
import com.expensetracker.core.model.StatsPeriod
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.time.LocalDate
import java.time.ZoneOffset

class PeriodRangeCalculatorTest {

    private val refDate = LocalDate.of(2026, 12, 2) // Wednesday
    private val utc = ZoneOffset.UTC

    @Test
    fun `daily range covers exact 24 hour window`() {
        val today = PeriodRangeCalculator.computeRange(StatsPeriod.DAILY, 0, refDate, utc)
        assertEquals(LocalDate.of(2026, 12, 2).atStartOfDay().toInstant(utc), today.startInclusive)
        assertEquals(LocalDate.of(2026, 12, 3).atStartOfDay().toInstant(utc), today.endExclusive)
        assertTrue(today.displayLabel.startsWith("Today"))

        val yesterday = PeriodRangeCalculator.computeRange(StatsPeriod.DAILY, -1, refDate, utc)
        assertTrue(yesterday.displayLabel.startsWith("Yesterday"))
    }

    @Test
    fun `weekly range starts Monday and spans 7 days`() {
        val week = PeriodRangeCalculator.computeRange(StatsPeriod.WEEKLY, 0, refDate, utc)
        assertEquals(LocalDate.of(2026, 11, 30).atStartOfDay().toInstant(utc), week.startInclusive)
        assertEquals(LocalDate.of(2026, 12, 7).atStartOfDay().toInstant(utc), week.endExclusive)
    }

    @Test
    fun `monthly range spans first day of month to first day of next month`() {
        val month = PeriodRangeCalculator.computeRange(StatsPeriod.MONTHLY, 0, refDate, utc)
        assertEquals(LocalDate.of(2026, 12, 1).atStartOfDay().toInstant(utc), month.startInclusive)
        assertEquals(LocalDate.of(2027, 1, 1).atStartOfDay().toInstant(utc), month.endExclusive)
        assertEquals("December 2026", month.displayLabel)

        val prevMonth = PeriodRangeCalculator.computeRange(StatsPeriod.MONTHLY, -1, refDate, utc)
        assertEquals("November 2026", prevMonth.displayLabel)
    }

    @Test
    fun `yearly range spans Jan 1 to next Jan 1`() {
        val year = PeriodRangeCalculator.computeRange(StatsPeriod.YEARLY, 0, refDate, utc)
        assertEquals(LocalDate.of(2026, 1, 1).atStartOfDay().toInstant(utc), year.startInclusive)
        assertEquals(LocalDate.of(2027, 1, 1).atStartOfDay().toInstant(utc), year.endExclusive)
        assertEquals("2026", year.displayLabel)
    }

    @Test
    fun `history date filter bounds handle presets and custom range`() {
        val (allStart, allEnd) = PeriodRangeCalculator.computeDateFilterBounds(DateFilterPreset.ALL, null, null, refDate, utc)
        assertNull(allStart)
        assertNull(allEnd)

        val (customStart, customEnd) = PeriodRangeCalculator.computeDateFilterBounds(
            DateFilterPreset.CUSTOM,
            LocalDate.of(2026, 12, 1),
            LocalDate.of(2026, 12, 2),
            refDate,
            utc
        )
        assertEquals(LocalDate.of(2026, 12, 1).atStartOfDay().toInstant(utc), customStart)
        assertEquals(LocalDate.of(2026, 12, 3).atStartOfDay().toInstant(utc), customEnd)
    }
}
