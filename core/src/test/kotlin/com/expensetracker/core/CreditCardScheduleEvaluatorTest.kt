package com.expensetracker.core

import com.expensetracker.core.analytics.CreditCardScheduleEvaluator
import com.expensetracker.core.model.Account
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.math.BigDecimal
import java.time.LocalDate
import java.time.YearMonth

class CreditCardScheduleEvaluatorTest {

    @Test
    fun `resolveDayOfMonth clamps 31 to month length including leap years`() {
        assertEquals(
            LocalDate.of(2026, 2, 28),
            CreditCardScheduleEvaluator.resolveDayOfMonth(YearMonth.of(2026, 2), 31)
        )
        assertEquals(
            LocalDate.of(2024, 2, 29),
            CreditCardScheduleEvaluator.resolveDayOfMonth(YearMonth.of(2024, 2), 31)
        )
        assertEquals(
            LocalDate.of(2026, 4, 30),
            CreditCardScheduleEvaluator.resolveDayOfMonth(YearMonth.of(2026, 4), 31)
        )
    }

    @Test
    fun `resolveCycleDates computes same-month and next-month settlement deadlines`() {
        val sameMonth = CreditCardScheduleEvaluator.resolveCycleDates(
            billingDay = 5,
            settlementDay = 20,
            today = LocalDate.of(2026, 6, 17)
        )
        assertEquals(LocalDate.of(2026, 7, 5), sameMonth.billingDate)
        assertEquals(LocalDate.of(2026, 6, 20), sameMonth.settlementDate)

        val crossMonth = CreditCardScheduleEvaluator.resolveCycleDates(
            billingDay = 20,
            settlementDay = 5,
            today = LocalDate.of(2026, 6, 2)
        )
        assertEquals(LocalDate.of(2026, 6, 20), crossMonth.billingDate)
        assertEquals(LocalDate.of(2026, 6, 5), crossMonth.settlementDate)
    }

    @Test
    fun `evaluateReminders fires strictly 3 2 and 1 days prior only when unsettled balance is positive`() {
        val plannedWallet = Account(
            id = 1L,
            serialNumber = 1,
            name = "Salary Bank",
            shortName = "SAL",
            balance = BigDecimal("25000.00"),
            isDefault = true
        )
        val unpaidCard = Account(
            id = 2L,
            serialNumber = 2,
            name = "Visa Gold",
            shortName = "VISA",
            balance = BigDecimal("4200.00"),
            isCreditCard = true,
            creditLimit = BigDecimal("50000.00"),
            billingDay = 5,
            settlementDay = 20,
            plannedSettlementAccountId = 1L
        )
        val settledCard = unpaidCard.copy(
            id = 3L,
            serialNumber = 3,
            name = "Paid Card",
            shortName = "PAID",
            balance = BigDecimal.ZERO
        )
        val accounts = listOf(plannedWallet, unpaidCard, settledCard)

        // 4 days before due date -> no reminders
        assertTrue(
            CreditCardScheduleEvaluator.evaluateReminders(
                accounts = accounts,
                alreadySentKeys = emptySet(),
                today = LocalDate.of(2026, 6, 16)
            ).isEmpty()
        )

        val sentKeys = mutableSetOf<String>()
        listOf(
            LocalDate.of(2026, 6, 17) to 3,
            LocalDate.of(2026, 6, 18) to 2,
            LocalDate.of(2026, 6, 19) to 1
        ).forEach { (date, expectedDays) ->
            val due = CreditCardScheduleEvaluator.evaluateReminders(
                accounts = accounts,
                alreadySentKeys = sentKeys,
                today = date
            )
            assertEquals(1, due.size)
            assertEquals(unpaidCard.id, due.first().accountId)
            assertEquals(expectedDays, due.first().daysRemaining)
            assertEquals("#1 Salary Bank", due.first().plannedSettlementAccountName)

            sentKeys.add(due.first().key)
            // Re-evaluating the same day must not duplicate
            assertTrue(
                CreditCardScheduleEvaluator.evaluateReminders(
                    accounts = accounts,
                    alreadySentKeys = sentKeys,
                    today = date
                ).isEmpty()
            )
        }
    }
}
