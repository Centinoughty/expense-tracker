package com.expensetracker.core

import com.expensetracker.core.analytics.BudgetAlertEvaluator
import com.expensetracker.core.model.Budget
import com.expensetracker.core.model.Transaction
import com.expensetracker.core.model.TransactionType
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.math.BigDecimal

class BudgetAlertEvaluatorTest {

    @Test
    fun `emits alerts only at 80 percent and 100 percent when overall not crossed`() {
        val budgets = listOf(
            Budget(id = 1, categoryName = null, monthlyLimit = BigDecimal("1000.00")),
            Budget(id = 2, categoryName = "Food", monthlyLimit = BigDecimal("200.00"))
        )

        // Food hits 150/200 = 75% (below 80%) -> no alerts emitted
        val tx50And75 = listOf(
            Transaction(id = 1, type = TransactionType.EXPENSE, amount = BigDecimal("150.00"), tagOrSource = "Food")
        )
        assertTrue(BudgetAlertEvaluator.evaluateAlerts(tx50And75, budgets, emptySet(), "Food").isEmpty())

        // Food hits 160/200 = 80% -> emits Food 80% alert
        val txFood80 = listOf(
            Transaction(id = 1, type = TransactionType.EXPENSE, amount = BigDecimal("160.00"), tagOrSource = "Food")
        )
        val alerts1 = BudgetAlertEvaluator.evaluateAlerts(txFood80, budgets, emptySet(), "Food")
        assertEquals(1, alerts1.size)
        assertFalse(alerts1.first().isOverall)
        assertEquals("Food", alerts1.first().categoryName)
        assertEquals(80, alerts1.first().thresholdPercent)

        // Add 600 Transport -> Overall hits 760/1000 = 76% -> no overall alert yet
        val notified1 = BudgetAlertEvaluator.keysToMarkNotified(alerts1.first()).toSet()
        val txOverall76 = txFood80 + Transaction(
            id = 2,
            type = TransactionType.EXPENSE,
            amount = BigDecimal("600.00"),
            tagOrSource = "Transport"
        )
        assertTrue(BudgetAlertEvaluator.evaluateAlerts(txOverall76, budgets, notified1, "Transport").isEmpty())

        // Add 40 Rent -> Overall hits 800/1000 = 80% -> emits Overall 80% alert
        val txOverall80 = txOverall76 + Transaction(
            id = 3,
            type = TransactionType.EXPENSE,
            amount = BigDecimal("40.00"),
            tagOrSource = "Rent"
        )
        val alerts2 = BudgetAlertEvaluator.evaluateAlerts(txOverall80, budgets, notified1, "Rent")
        assertEquals(1, alerts2.size)
        assertTrue(alerts2.first().isOverall)
        assertEquals(80, alerts2.first().thresholdPercent)

        // Add 100 Utilities -> Overall hits 900/1000 = 90% -> no new alert until 100%
        val notified2 = notified1 + BudgetAlertEvaluator.keysToMarkNotified(alerts2.first())
        val txOverall90 = txOverall80 + Transaction(
            id = 4,
            type = TransactionType.EXPENSE,
            amount = BigDecimal("100.00"),
            tagOrSource = "Utilities"
        )
        assertTrue(BudgetAlertEvaluator.evaluateAlerts(txOverall90, budgets, notified2, "Utilities").isEmpty())
    }

    @Test
    fun `when overall budget is crossed only overall warning is emitted and category warnings are hidden`() {
        val budgets = listOf(
            Budget(id = 1, categoryName = null, monthlyLimit = BigDecimal("500.00")),
            Budget(id = 2, categoryName = "Food", monthlyLimit = BigDecimal("200.00"))
        )

        // Single 600 Food expense crosses both Food (300%) and Overall (120%)
        val transactions = listOf(
            Transaction(id = 1, type = TransactionType.EXPENSE, amount = BigDecimal("600.00"), tagOrSource = "Food")
        )

        val alerts = BudgetAlertEvaluator.evaluateAlerts(transactions, budgets, emptySet(), "Food")
        assertEquals(1, alerts.size)
        assertTrue(alerts.first().isOverall)
        assertTrue(alerts.first().isExceeded)
        assertEquals(100, alerts.first().thresholdPercent)
    }

    @Test
    fun `category 100 percent alert still fires when overall budget is not crossed`() {
        val budgets = listOf(
            Budget(id = 1, categoryName = null, monthlyLimit = BigDecimal("2000.00")),
            Budget(id = 2, categoryName = "Coffee", monthlyLimit = BigDecimal("100.00"))
        )
        val transactions = listOf(
            Transaction(id = 1, type = TransactionType.EXPENSE, amount = BigDecimal("120.00"), tagOrSource = "Coffee")
        )
        val alerts = BudgetAlertEvaluator.evaluateAlerts(transactions, budgets, emptySet(), "Coffee")
        assertEquals(1, alerts.size)
        assertFalse(alerts.first().isOverall)
        assertEquals("Coffee", alerts.first().categoryName)
        assertEquals(100, alerts.first().thresholdPercent)
        assertTrue(alerts.first().isExceeded)
    }
}
