package com.expensetracker.core

import com.expensetracker.core.analytics.AnalyticsCalculator
import com.expensetracker.core.model.Transaction
import com.expensetracker.core.model.TransactionType
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test
import java.math.BigDecimal

class AnalyticsCalculatorTest {

    @Test
    fun `compute handles empty transaction list`() {
        val summary = AnalyticsCalculator.compute(emptyList())
        assertEquals(BigDecimal("0.00"), summary.totalIncome)
        assertEquals(BigDecimal("0.00"), summary.totalExpenses)
        assertEquals(BigDecimal("0.00"), summary.netBalance)
        assertNull(summary.topSpendingCategory)
        assertNull(summary.topIncomeSource)
        assertEquals(0, summary.spendingByTag.size)
        assertEquals(0, summary.incomeBySource.size)
    }

    @Test
    fun `compute identifies top spending tag and top income source`() {
        val transactions = listOf(
            Transaction(id = 1, type = TransactionType.INCOME, amount = BigDecimal("3000.00"), tagOrSource = "Salary"),
            Transaction(id = 2, type = TransactionType.INCOME, amount = BigDecimal("1000.00"), tagOrSource = "Freelance"),
            Transaction(id = 3, type = TransactionType.EXPENSE, amount = BigDecimal("45.00"), tagOrSource = "Food"),
            Transaction(id = 4, type = TransactionType.EXPENSE, amount = BigDecimal("55.00"), tagOrSource = "food"),
            Transaction(id = 5, type = TransactionType.EXPENSE, amount = BigDecimal("60.00"), tagOrSource = "Transport"),
            Transaction(id = 6, type = TransactionType.EXPENSE, amount = BigDecimal("40.00"), tagOrSource = null)
        )

        val summary = AnalyticsCalculator.compute(transactions)

        assertEquals(BigDecimal("4000.00"), summary.totalIncome)
        assertEquals(BigDecimal("200.00"), summary.totalExpenses)
        assertEquals(BigDecimal("3800.00"), summary.netBalance)
        assertEquals(4, summary.expenseCount)
        assertEquals(2, summary.incomeCount)

        val topExpense = summary.topSpendingCategory!!
        assertEquals("Food", topExpense.label)
        assertEquals(BigDecimal("100.00"), topExpense.totalAmount)
        assertEquals(50.0f, topExpense.percentageOfTotal)
        assertEquals(2, topExpense.transactionCount)

        val topIncome = summary.topIncomeSource!!
        assertEquals("Salary", topIncome.label)
        assertEquals(BigDecimal("3000.00"), topIncome.totalAmount)
        assertEquals(75.0f, topIncome.percentageOfTotal)

        assertEquals(3, summary.spendingByTag.size)
        assertEquals(2, summary.incomeBySource.size)
        assertEquals(AnalyticsCalculator.UNTAGGED_LABEL, summary.spendingByTag[2].label)
    }

    @Test
    fun `filterTagSuggestions prioritizes prefix matches and hides blank or exact queries`() {
        val stored = listOf("Fast Food", "Food", "Coffee", "Groceries")

        assertEquals(emptyList<String>(), AnalyticsCalculator.filterTagSuggestions(stored, ""))
        assertEquals(emptyList<String>(), AnalyticsCalculator.filterTagSuggestions(stored, "   "))
        assertEquals(listOf("food", "fast-food"), AnalyticsCalculator.filterTagSuggestions(stored, "fo"))
        assertEquals(listOf("fast-food"), AnalyticsCalculator.filterTagSuggestions(stored, "Food"))
    }

    @Test
    fun `compute separates transfer volume and route breakdown from expenses and income`() {
        val transactions = listOf(
            Transaction(id = 1, type = TransactionType.INCOME, amount = BigDecimal("1000.00"), tagOrSource = "Salary"),
            Transaction(id = 2, type = TransactionType.EXPENSE, amount = BigDecimal("200.00"), tagOrSource = "Food"),
            Transaction(
                id = 3,
                type = TransactionType.TRANSFER,
                amount = BigDecimal("300.00"),
                accountId = 1L,
                accountSerialNumber = 1,
                accountShortName = "MN",
                targetAccountId = 2L,
                targetAccountSerialNumber = 2,
                targetAccountShortName = "SB"
            )
        )

        val summary = AnalyticsCalculator.compute(transactions)
        assertEquals(BigDecimal("1000.00"), summary.totalIncome)
        assertEquals(BigDecimal("200.00"), summary.totalExpenses)
        assertEquals(BigDecimal("800.00"), summary.netBalance)
        assertEquals(BigDecimal("300.00"), summary.totalTransfers)
        assertEquals(1, summary.transferCount)
        assertEquals("MN → SB", summary.topTransferRoute?.label)
    }

    @Test
    fun `compute excludes debt repayments from ordinary expenses and net expense totals`() {
        val transactions = listOf(
            Transaction(id = 1, type = TransactionType.INCOME, amount = BigDecimal("2000.00"), tagOrSource = "Salary"),
            Transaction(id = 2, type = TransactionType.EXPENSE, amount = BigDecimal("150.00"), tagOrSource = "Food"),
            Transaction(
                id = 3,
                type = TransactionType.DEBT_REPAYMENT,
                amount = BigDecimal("500.00"),
                tagOrSource = "Debt · Alex",
                accountId = 1L,
                targetAccountId = 2L
            ),
            Transaction(
                id = 4,
                type = TransactionType.DEBT_BORROWING,
                amount = BigDecimal("900.00"),
                tagOrSource = "Borrowed · Alex",
                accountId = 1L,
                targetAccountId = 2L
            )
        )

        val summary = AnalyticsCalculator.compute(transactions)
        assertEquals(BigDecimal("2000.00"), summary.totalIncome)
        assertEquals(BigDecimal("150.00"), summary.totalExpenses)
        assertEquals(BigDecimal("1850.00"), summary.netBalance)
        assertEquals(BigDecimal("500.00"), summary.totalDebtRepayments)
        assertEquals(1, summary.debtRepaymentCount)
        assertEquals(1, summary.spendingByTag.size)
        assertEquals("Food", summary.topSpendingCategory?.label)
    }
}
