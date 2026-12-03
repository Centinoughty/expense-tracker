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
    fun `emits 50, 75, 90 percent alerts for category and overall when overall not crossed`() {
        val budgets = listOf(
            Budget(id = 1, categoryName = null, monthlyLimit = BigDecimal("1000.00")),
            Budget(id = 2, categoryName = "Food", monthlyLimit = BigDecimal("200.00"))
        )

        // Food hits 100/200 = 50%, Overall hits 100/1000 = 10%
        val tx1 = listOf(
            Transaction(id = 1, type = TransactionType.EXPENSE, amount = BigDecimal("100.00"), tagOrSource = "Food")
        )
        val alerts1 = BudgetAlertEvaluator.evaluateAlerts(tx1, budgets, emptySet(), "Food")
        assertEquals(1, alerts1.size)
        assertFalse(alerts1.first().isOverall)
        assertEquals("Food", alerts1.first().categoryName)
        assertEquals(50, alerts1.first().thresholdPercent)

        // Mark notified, then add 400 Transport -> Overall hits 500/1000 = 50%
        val notified1 = BudgetAlertEvaluator.keysToMarkNotified(alerts1.first()).toSet()
        val tx2 = tx1 + Transaction(id = 2, type = TransactionType.EXPENSE, amount = BigDecimal("400.00"), tagOrSource = "Transport")
        val alerts2 = BudgetAlertEvaluator.evaluateAlerts(tx2, budgets, notified1, "Transport")
        assertEquals(1, alerts2.size)
        assertTrue(alerts2.first().isOverall)
        assertEquals(50, alerts2.first().thresholdPercent)

        // Add 250 Rent -> Overall hits 750/1000 = 75%
        val notified2 = notified1 + BudgetAlertEvaluator.keysToMarkNotified(alerts2.first())
        val tx3 = tx2 + Transaction(id = 3, type = TransactionType.EXPENSE, amount = BigDecimal("250.00"), tagOrSource = "Rent")
        val alerts3 = BudgetAlertEvaluator.evaluateAlerts(tx3, budgets, notified2, "Rent")
        assertEquals(1, alerts3.size)
        assertTrue(alerts3.first().isOverall)
        assertEquals(75, alerts3.first().thresholdPercent)

        // Add 150 Utilities -> Overall hits 900/1000 = 90%
        val notified3 = notified2 + BudgetAlertEvaluator.keysToMarkNotified(alerts3.first())
        val tx4 = tx3 + Transaction(id = 4, type = TransactionType.EXPENSE, amount = BigDecimal("150.00"), tagOrSource = "Utilities")
        val alerts4 = BudgetAlertEvaluator.evaluateAlerts(tx4, budgets, notified3, "Utilities")
        assertEquals(1, alerts4.size)
        assertTrue(alerts4.first().isOverall)
        assertEquals(90, alerts4.first().thresholdPercent)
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
