package com.expensetracker.core.analytics

import com.expensetracker.core.model.Budget
import com.expensetracker.core.model.BudgetAlert
import com.expensetracker.core.model.BudgetProgress
import com.expensetracker.core.model.Transaction
import com.expensetracker.core.model.TransactionType
import java.math.BigDecimal
import java.math.RoundingMode

object BudgetAlertEvaluator {

    val THRESHOLDS = listOf(50, 75, 90, 100)
    const val OVERALL_KEY = "__overall__"

    fun budgetKey(categoryName: String?): String {
        val clean = categoryName?.trim()?.takeIf { it.isNotEmpty() }
        return clean?.lowercase() ?: OVERALL_KEY
    }

    fun alertStorageKey(budgetKey: String, threshold: Int, isExceeded: Boolean = false): String {
        return if (isExceeded) "$budgetKey:crossed" else "$budgetKey:$threshold"
    }

    fun computeProgress(
        monthTransactions: List<Transaction>,
        budgets: List<Budget>
    ): List<BudgetProgress> {
        var totalExpenses = BigDecimal.ZERO
        val spentByCategory = HashMap<String, BigDecimal>()

        for (tx in monthTransactions) {
            if (tx.type != TransactionType.EXPENSE) continue
            totalExpenses = totalExpenses.add(tx.amount)
            val cat = tx.tagOrSource?.trim()?.takeIf { it.isNotEmpty() }?.lowercase() ?: continue
            spentByCategory[cat] = (spentByCategory[cat] ?: BigDecimal.ZERO).add(tx.amount)
        }

        return budgets
            .sortedWith(compareByDescending<Budget> { it.isOverall }.thenBy { it.categoryName?.lowercase() })
            .map { budget ->
                val spent = if (budget.isOverall) {
                    totalExpenses
                } else {
                    spentByCategory[budgetKey(budget.categoryName)] ?: BigDecimal.ZERO
                }
                val pct = if (budget.monthlyLimit > BigDecimal.ZERO) {
                    spent.multiply(BigDecimal(100))
                        .divide(budget.monthlyLimit, 2, RoundingMode.HALF_UP)
                        .toFloat()
                } else {
                    0f
                }
                BudgetProgress(
                    budget = budget,
                    spentAmount = spent.setScale(2, RoundingMode.HALF_UP),
                    percentageUsed = pct
                )
            }
    }

    /**
     * Evaluates newly triggered budget warnings at 50%, 75%, 90%, and 100%.
     *
     * Rule: If the overall monthly budget is crossed (>= 100%), ONLY the overall warning is returned
     * and all other warnings (lower overall thresholds and category warnings) are hidden.
     */
    fun evaluateAlerts(
        monthTransactions: List<Transaction>,
        budgets: List<Budget>,
        alreadyNotifiedKeys: Set<String>,
        affectedCategory: String? = null
    ): List<BudgetAlert> {
        if (budgets.isEmpty()) return emptyList()

        val progressList = computeProgress(monthTransactions, budgets)
        val overallProgress = progressList.firstOrNull { it.budget.isOverall }

        // Check overall monthly budget first
        if (overallProgress != null && overallProgress.budget.monthlyLimit > BigDecimal.ZERO) {
            val overallPct = overallProgress.percentageUsed
            val overallCrossed = overallProgress.spentAmount > overallProgress.budget.monthlyLimit
            val overallAtOrOver100 = overallPct >= 100f || overallCrossed

            if (overallAtOrOver100) {
                val crossedKey = alertStorageKey(OVERALL_KEY, 100, isExceeded = overallCrossed)
                val exact100Key = alertStorageKey(OVERALL_KEY, 100, isExceeded = false)
                val shouldNotify = if (overallCrossed) {
                    crossedKey !in alreadyNotifiedKeys
                } else {
                    exact100Key !in alreadyNotifiedKeys
                }

                // Hide all other warnings whenever the overall budget is reached/crossed
                return if (shouldNotify) {
                    listOf(
                        BudgetAlert(
                            key = crossedKey,
                            categoryName = null,
                            thresholdPercent = 100,
                            spentAmount = overallProgress.spentAmount,
                            limitAmount = overallProgress.budget.monthlyLimit,
                            isOverall = true,
                            isExceeded = overallCrossed
                        )
                    )
                } else {
                    emptyList()
                }
            }
        }

        val alerts = mutableListOf<BudgetAlert>()

        // Check overall budget thresholds below 100% (50%, 75%, 90%)
        if (overallProgress != null && overallProgress.budget.monthlyLimit > BigDecimal.ZERO) {
            findHighestNewThresholdAlert(
                progress = overallProgress,
                alreadyNotifiedKeys = alreadyNotifiedKeys
            )?.let { alerts.add(it) }
        }

        // Check category budgets (either matching affectedCategory or any newly crossed category)
        val targetCategoryKey = affectedCategory?.trim()?.takeIf { it.isNotEmpty() }?.lowercase()
        for (progress in progressList) {
            if (progress.budget.isOverall) continue
            if (progress.budget.monthlyLimit <= BigDecimal.ZERO) continue
            val catKey = budgetKey(progress.budget.categoryName)
            if (targetCategoryKey != null && catKey != targetCategoryKey) continue

            findHighestNewThresholdAlert(
                progress = progress,
                alreadyNotifiedKeys = alreadyNotifiedKeys
            )?.let { alerts.add(it) }
        }

        return alerts
    }

    /**
     * Returns all threshold keys up to the alert's threshold so lower skipped milestones are marked handled.
     */
    fun keysToMarkNotified(alert: BudgetAlert): List<String> {
        val baseKey = budgetKey(alert.categoryName)
        val keys = THRESHOLDS
            .filter { it <= alert.thresholdPercent }
            .map { alertStorageKey(baseKey, it, isExceeded = false) }
            .toMutableList()
        if (alert.isExceeded) {
            keys.add(alertStorageKey(baseKey, 100, isExceeded = true))
        }
        return keys
    }

    private fun findHighestNewThresholdAlert(
        progress: BudgetProgress,
        alreadyNotifiedKeys: Set<String>
    ): BudgetAlert? {
        val key = budgetKey(progress.budget.categoryName)
        val isExceeded = progress.spentAmount > progress.budget.monthlyLimit
        val reachedThreshold = THRESHOLDS.lastOrNull { progress.percentageUsed >= it.toFloat() }
            ?: return null

        val alertKey = alertStorageKey(
            budgetKey = key,
            threshold = reachedThreshold,
            isExceeded = reachedThreshold == 100 && isExceeded
        )
        if (alertKey in alreadyNotifiedKeys) return null

        return BudgetAlert(
            key = alertKey,
            categoryName = progress.budget.categoryName,
            thresholdPercent = reachedThreshold,
            spentAmount = progress.spentAmount,
            limitAmount = progress.budget.monthlyLimit,
            isOverall = progress.budget.isOverall,
            isExceeded = reachedThreshold == 100 && isExceeded
        )
    }
}
