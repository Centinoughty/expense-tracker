package com.expensetracker.core.analytics

import com.expensetracker.core.model.PeriodRange
import com.expensetracker.core.model.StatsPeriod
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.temporal.TemporalAdjusters

object PeriodRangeCalculator {

    private val DAY_FORMAT = DateTimeFormatter.ofPattern("MMM d, yyyy")
    private val WEEK_BOUND_FORMAT = DateTimeFormatter.ofPattern("MMM d")
    private val MONTH_FORMAT = DateTimeFormatter.ofPattern("MMMM yyyy")

    fun computeRange(
        period: StatsPeriod,
        offset: Int = 0,
        referenceDate: LocalDate = LocalDate.now(),
        zoneId: ZoneId = ZoneId.systemDefault()
    ): PeriodRange {
        val safeOffset = offset.coerceAtMost(0).toLong()
        return when (period) {
            StatsPeriod.DAILY -> {
                val targetDay = referenceDate.plusDays(safeOffset)
                val start = targetDay.atStartOfDay(zoneId).toInstant()
                val end = targetDay.plusDays(1).atStartOfDay(zoneId).toInstant()
                val label = when (safeOffset) {
                    0L -> "Today · ${DAY_FORMAT.format(targetDay)}"
                    -1L -> "Yesterday · ${DAY_FORMAT.format(targetDay)}"
                    else -> DAY_FORMAT.format(targetDay)
                }
                PeriodRange(period, safeOffset.toInt(), start, end, label)
            }

            StatsPeriod.WEEKLY -> {
                val weekStart = referenceDate
                    .with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
                    .plusWeeks(safeOffset)
                val weekEndInclusive = weekStart.plusDays(6)
                val start = weekStart.atStartOfDay(zoneId).toInstant()
                val end = weekStart.plusWeeks(1).atStartOfDay(zoneId).toInstant()
                val label = "${WEEK_BOUND_FORMAT.format(weekStart)} – ${DAY_FORMAT.format(weekEndInclusive)}"
                PeriodRange(period, safeOffset.toInt(), start, end, label)
            }

            StatsPeriod.MONTHLY -> {
                val targetMonth = YearMonth.from(referenceDate).plusMonths(safeOffset)
                val startDay = targetMonth.atDay(1)
                val start = startDay.atStartOfDay(zoneId).toInstant()
                val end = targetMonth.plusMonths(1).atDay(1).atStartOfDay(zoneId).toInstant()
                PeriodRange(period, safeOffset.toInt(), start, end, MONTH_FORMAT.format(targetMonth))
            }

            StatsPeriod.YEARLY -> {
                val targetYear = referenceDate.year + safeOffset.toInt()
                val startDay = LocalDate.of(targetYear, 1, 1)
                val start = startDay.atStartOfDay(zoneId).toInstant()
                val end = startDay.plusYears(1).atStartOfDay(zoneId).toInstant()
                PeriodRange(period, safeOffset.toInt(), start, end, targetYear.toString())
            }
        }
    }
}
