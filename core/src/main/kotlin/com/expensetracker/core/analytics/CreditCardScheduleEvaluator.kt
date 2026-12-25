package com.expensetracker.core.analytics

import com.expensetracker.core.model.Account
import com.expensetracker.core.model.CreditCardCycleDates
import com.expensetracker.core.model.CreditCardReminder
import java.math.BigDecimal
import java.time.LocalDate
import java.time.YearMonth
import java.time.temporal.ChronoUnit

object CreditCardScheduleEvaluator {

    val REMINDER_DAYS_BEFORE = listOf(3, 2, 1)

    fun resolveDayOfMonth(yearMonth: YearMonth, day: Int): LocalDate {
        val clampedDay = day.coerceIn(1, yearMonth.lengthOfMonth())
        return yearMonth.atDay(clampedDay)
    }

    /**
     * Resolves the current upcoming settlement deadline (>= [today]) and the next upcoming billing date (>= [today]).
     */
    fun resolveCycleDates(
        billingDay: Int,
        settlementDay: Int,
        today: LocalDate
    ): CreditCardCycleDates {
        val baseMonth = YearMonth.from(today)

        val upcomingSettlementDate = listOf(baseMonth.minusMonths(1), baseMonth, baseMonth.plusMonths(1))
            .map { month ->
                val targetMonth = if (settlementDay > billingDay) month else month.plusMonths(1)
                resolveDayOfMonth(targetMonth, settlementDay)
            }
            .first { !it.isBefore(today) }

        val upcomingBillingDate = listOf(baseMonth, baseMonth.plusMonths(1))
            .map { month -> resolveDayOfMonth(month, billingDay) }
            .first { !it.isBefore(today) }

        return CreditCardCycleDates(
            billingDate = upcomingBillingDate,
            settlementDate = upcomingSettlementDate
        )
    }

    fun reminderStorageKey(accountId: Long, settlementDate: LocalDate, daysBefore: Int): String {
        return "cc:$accountId:$settlementDate:$daysBefore"
    }

    /**
     * Evaluates reminders for credit cards with an unsettled balance (`balance > 0`) when [today]
     * is exactly 3 days, 2 days, or 1 day prior to the settlement due date and the specific
     * reminder has not yet been sent.
     */
    fun evaluateReminders(
        accounts: List<Account>,
        alreadySentKeys: Set<String>,
        today: LocalDate
    ): List<CreditCardReminder> {
        val accountsById = accounts.associateBy { it.id }
        val reminders = mutableListOf<CreditCardReminder>()

        for (card in accounts) {
            if (!card.isCreditCard || card.isDebt) continue
            if (card.balance <= BigDecimal.ZERO) continue

            val billingDay = card.billingDay ?: continue
            val settlementDay = card.settlementDay ?: continue
            val cycle = resolveCycleDates(billingDay, settlementDay, today)
            val daysRemaining = ChronoUnit.DAYS.between(today, cycle.settlementDate).toInt()
            if (daysRemaining !in REMINDER_DAYS_BEFORE) continue

            val key = reminderStorageKey(card.id, cycle.settlementDate, daysRemaining)
            if (key in alreadySentKeys) continue

            val plannedName = card.plannedSettlementAccountId
                ?.let { accountsById[it] }
                ?.takeIf { !it.isDebt && !it.isCreditCard }
                ?.let { "${it.serialNumber}. ${it.name}" }

            reminders.add(
                CreditCardReminder(
                    key = key,
                    accountId = card.id,
                    accountName = card.name,
                    accountShortName = card.shortName,
                    amountDue = card.balance,
                    settlementDate = cycle.settlementDate,
                    daysRemaining = daysRemaining,
                    plannedSettlementAccountName = plannedName
                )
            )
        }
        return reminders
    }
}
