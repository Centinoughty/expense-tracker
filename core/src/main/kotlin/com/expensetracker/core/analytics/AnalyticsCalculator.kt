package com.expensetracker.core.analytics

import com.expensetracker.core.model.AnalyticsSummary
import com.expensetracker.core.model.TagAnalytics
import com.expensetracker.core.model.Transaction
import com.expensetracker.core.model.TransactionType
import java.math.BigDecimal
import java.math.RoundingMode

object AnalyticsCalculator {

    const val UNTAGGED_LABEL = "Untagged"
    const val OTHER_INCOME_LABEL = "Other"

    fun compute(transactions: List<Transaction>): AnalyticsSummary {
        val expenseBreakdown = computeCategoryBreakdown(
            transactions = transactions,
            type = TransactionType.EXPENSE,
            fallbackLabel = UNTAGGED_LABEL
        )
        val incomeBreakdown = computeCategoryBreakdown(
            transactions = transactions,
            type = TransactionType.INCOME,
            fallbackLabel = OTHER_INCOME_LABEL
        )
        val transferBreakdown = computeTransferBreakdown(transactions)

        val totalExpenses = expenseBreakdown.total
        val totalIncome = incomeBreakdown.total

        return AnalyticsSummary(
            totalIncome = totalIncome,
            totalExpenses = totalExpenses,
            netBalance = totalIncome.subtract(totalExpenses).setScale(2, RoundingMode.HALF_UP),
            totalTransfers = transferBreakdown.total,
            topSpendingCategory = expenseBreakdown.categories.firstOrNull(),
            spendingByTag = expenseBreakdown.categories,
            topIncomeSource = incomeBreakdown.categories.firstOrNull(),
            incomeBySource = incomeBreakdown.categories,
            topTransferRoute = transferBreakdown.categories.firstOrNull(),
            transfersByRoute = transferBreakdown.categories,
            expenseCount = expenseBreakdown.count,
            incomeCount = incomeBreakdown.count,
            transferCount = transferBreakdown.count
        )
    }

    private fun computeTransferBreakdown(transactions: List<Transaction>): BreakdownResult {
        var total = BigDecimal.ZERO
        var count = 0
        val buckets = LinkedHashMap<String, MutableCategoryBucket>()

        for (tx in transactions) {
            if (tx.type != TransactionType.TRANSFER) continue
            total = total.add(tx.amount)
            count++
            val routeLabel = "${tx.accountShortName} → ${tx.targetAccountShortName ?: "?"}"
            val key = routeLabel.lowercase()
            val bucket = buckets.getOrPut(key) { MutableCategoryBucket(routeLabel) }
            bucket.total = bucket.total.add(tx.amount)
            bucket.count++
        }

        val scaledTotal = total.setScale(2, RoundingMode.HALF_UP)
        val routes = if (scaledTotal > BigDecimal.ZERO) {
            buckets.values
                .map { bucket ->
                    val ratio = bucket.total
                        .multiply(BigDecimal(100))
                        .divide(scaledTotal, 2, RoundingMode.HALF_UP)
                        .toFloat()
                    TagAnalytics(
                        label = bucket.displayLabel,
                        totalAmount = bucket.total.setScale(2, RoundingMode.HALF_UP),
                        percentageOfTotal = ratio,
                        transactionCount = bucket.count
                    )
                }
                .sortedWith(
                    compareByDescending<TagAnalytics> { it.totalAmount }
                        .thenByDescending { it.transactionCount }
                        .thenBy { it.label }
                )
        } else {
            emptyList()
        }

        return BreakdownResult(scaledTotal, count, routes)
    }

    private fun computeCategoryBreakdown(
        transactions: List<Transaction>,
        type: TransactionType,
        fallbackLabel: String
    ): BreakdownResult {
        var total = BigDecimal.ZERO
        var count = 0
        val buckets = LinkedHashMap<String, MutableCategoryBucket>()

        for (tx in transactions) {
            if (tx.type != type) continue
            total = total.add(tx.amount)
            count++
            val displayLabel = tx.tagOrSource?.trim()?.takeIf { it.isNotEmpty() } ?: fallbackLabel
            val key = displayLabel.lowercase()
            val bucket = buckets.getOrPut(key) { MutableCategoryBucket(displayLabel) }
            bucket.total = bucket.total.add(tx.amount)
            bucket.count++
        }

        val scaledTotal = total.setScale(2, RoundingMode.HALF_UP)
        val categories = if (scaledTotal > BigDecimal.ZERO) {
            buckets.values
                .map { bucket ->
                    val ratio = bucket.total
                        .multiply(BigDecimal(100))
                        .divide(scaledTotal, 2, RoundingMode.HALF_UP)
                        .toFloat()
                    TagAnalytics(
                        label = bucket.displayLabel,
                        totalAmount = bucket.total.setScale(2, RoundingMode.HALF_UP),
                        percentageOfTotal = ratio,
                        transactionCount = bucket.count
                    )
                }
                .sortedWith(
                    compareByDescending<TagAnalytics> { it.totalAmount }
                        .thenByDescending { it.transactionCount }
                        .thenBy { it.label }
                )
        } else {
            emptyList()
        }

        return BreakdownResult(scaledTotal, count, categories)
    }

    /**
     * Filters stored tags as the user types, excluding exact case-insensitive matches.
     */
    fun filterTagSuggestions(
        availableTags: List<String>,
        query: String,
        limit: Int = 5
    ): List<String> {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) return emptyList()
        return availableTags
            .filter { tag ->
                tag.contains(trimmed, ignoreCase = true) &&
                    !tag.equals(trimmed, ignoreCase = true)
            }
            .sortedWith(
                compareByDescending<String> { it.startsWith(trimmed, ignoreCase = true) }
                    .thenBy { it.lowercase() }
            )
            .take(limit)
    }

    private class MutableCategoryBucket(val displayLabel: String) {
        var total: BigDecimal = BigDecimal.ZERO
        var count: Int = 0
    }

    private class BreakdownResult(
        val total: BigDecimal,
        val count: Int,
        val categories: List<TagAnalytics>
    )
}
