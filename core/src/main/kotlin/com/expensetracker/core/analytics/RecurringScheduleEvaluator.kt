package com.expensetracker.core.analytics

import com.expensetracker.core.model.RecurrenceInterval
import com.expensetracker.core.model.RecurringTransaction
import java.time.LocalDate

object RecurringScheduleEvaluator {

    private const val MAX_CATCHUP_OCCURRENCES = 366

    fun advanceDate(
        date: LocalDate,
        interval: RecurrenceInterval,
        intervalCount: Int
    ): LocalDate {
        val step = intervalCount.coerceAtLeast(1).toLong()
        return when (interval) {
            RecurrenceInterval.DAILY -> date.plusDays(step)
            RecurrenceInterval.WEEKLY -> date.plusWeeks(step)
            RecurrenceInterval.MONTHLY -> date.plusMonths(step)
            RecurrenceInterval.YEARLY -> date.plusYears(step)
        }
    }

    /**
     * Collects all scheduled occurrence dates on or before [today] starting at [nextDueDate],
     * returning the list of due dates to execute and the updated future next due date.
     */
    fun collectDueDates(
        nextDueDate: LocalDate,
        interval: RecurrenceInterval,
        intervalCount: Int,
        today: LocalDate
    ): Pair<List<LocalDate>, LocalDate> {
        val dueDates = mutableListOf<LocalDate>()
        var cursor = nextDueDate
        var iterations = 0
        while (!cursor.isAfter(today) && iterations < MAX_CATCHUP_OCCURRENCES) {
            dueDates.add(cursor)
            cursor = advanceDate(cursor, interval, intervalCount)
            iterations++
        }
        return dueDates to cursor
    }

    /**
     * Returns true when [today] is the day immediately before [rule.nextDueDate]
     * and we have not yet sent a reminder for that occurrence date.
     */
    fun shouldSendDayBeforeReminder(
        rule: RecurringTransaction,
        today: LocalDate
    ): Boolean {
        if (!rule.isActive) return false
        val isDueTomorrow = rule.nextDueDate == today.plusDays(1)
        return isDueTomorrow && rule.lastRemindedDate != rule.nextDueDate
    }
}
