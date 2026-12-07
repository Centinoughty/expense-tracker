package com.expensetracker.core

import com.expensetracker.core.analytics.RecurringScheduleEvaluator
import com.expensetracker.core.model.RecurrenceInterval
import com.expensetracker.core.model.RecurringTransaction
import com.expensetracker.core.model.TransactionType
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.math.BigDecimal
import java.time.LocalDate

class RecurringScheduleEvaluatorTest {

    @Test
    fun `collectDueDates gathers occurred dates up to today and advances next date`() {
        val start = LocalDate.of(2026, 10, 5)
        val today = LocalDate.of(2026, 12, 7)

        val (dueDates, nextDue) = RecurringScheduleEvaluator.collectDueDates(
            nextDueDate = start,
            interval = RecurrenceInterval.MONTHLY,
            intervalCount = 1,
            today = today
        )

        assertEquals(
            listOf(
                LocalDate.of(2026, 10, 5),
                LocalDate.of(2026, 11, 5),
                LocalDate.of(2026, 12, 5)
            ),
            dueDates
        )
        assertEquals(LocalDate.of(2027, 1, 5), nextDue)
    }

    @Test
    fun `collectDueDates executes on exact due date and supports multi-week pattern`() {
        val today = LocalDate.of(2026, 12, 7)

        val (dueDates, nextDue) = RecurringScheduleEvaluator.collectDueDates(
            nextDueDate = today,
            interval = RecurrenceInterval.WEEKLY,
            intervalCount = 2,
            today = today
        )

        assertEquals(listOf(today), dueDates)
        assertEquals(LocalDate.of(2026, 12, 21), nextDue)
    }

    @Test
    fun `shouldSendDayBeforeReminder triggers only one day before due date once per occurrence`() {
        val today = LocalDate.of(2026, 12, 7)
        val tomorrowRule = RecurringTransaction(
            id = 1L,
            title = "Rent",
            type = TransactionType.EXPENSE,
            amount = BigDecimal("12000.00"),
            interval = RecurrenceInterval.MONTHLY,
            intervalCount = 1,
            nextDueDate = LocalDate.of(2026, 12, 8),
            lastRemindedDate = null
        )

        assertTrue(RecurringScheduleEvaluator.shouldSendDayBeforeReminder(tomorrowRule, today))
        assertFalse(
            RecurringScheduleEvaluator.shouldSendDayBeforeReminder(
                tomorrowRule.copy(lastRemindedDate = LocalDate.of(2026, 12, 8)),
                today
            )
        )
        assertFalse(
            RecurringScheduleEvaluator.shouldSendDayBeforeReminder(
                tomorrowRule.copy(nextDueDate = LocalDate.of(2026, 12, 9)),
                today
            )
        )
    }
}
