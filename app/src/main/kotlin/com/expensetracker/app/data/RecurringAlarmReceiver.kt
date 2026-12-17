package com.expensetracker.app.data

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.expensetracker.core.analytics.BudgetAlertEvaluator
import com.expensetracker.core.analytics.PeriodRangeCalculator
import com.expensetracker.core.data.ExpenseRepository
import com.expensetracker.core.model.StatsPeriod
import com.expensetracker.core.model.TransactionType
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime

object RecurringScheduler {

    private const val ACTION_DAILY_CHECK = "com.expensetracker.app.ACTION_DAILY_RECURRING_CHECK"
    private const val REQUEST_CODE = 4091

    fun scheduleDailyCheck(context: Context) {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager
            ?: return
        val pendingIntent = createAlarmPendingIntent(context)
        val zone = ZoneId.systemDefault()
        val now = ZonedDateTime.now(zone)
        var nextTrigger = now.toLocalDate().atTime(LocalTime.of(9, 0)).atZone(zone)
        if (!nextTrigger.isAfter(now)) {
            nextTrigger = nextTrigger.plusDays(1)
        }
        alarmManager.setAndAllowWhileIdle(
            AlarmManager.RTC_WAKEUP,
            nextTrigger.toInstant().toEpochMilli(),
            pendingIntent
        )
    }

    suspend fun runCheckAndNotify(
        context: Context,
        repository: ExpenseRepository,
        configStore: ConfigPreferences
    ) {
        val result = repository.processDueRecurringTransactions(
            today = LocalDate.now(),
            zoneId = ZoneId.systemDefault()
        ).getOrNull() ?: return

        val currency = repository.getUserSettings().getOrNull()?.currencySymbol
            ?: configStore.loadCachedUserSettings().currencySymbol

        val creditCardReminders = repository.processDueCreditCardReminders(LocalDate.now()).getOrElse { emptyList() }
        if (creditCardReminders.isNotEmpty()) {
            BudgetNotificationHelper.showCreditCardReminders(
                context = context,
                reminders = creditCardReminders,
                currencySymbol = currency
            )
        }

        if (result.dayBeforeReminders.isNotEmpty()) {
            BudgetNotificationHelper.showRecurringReminders(
                context = context,
                reminders = result.dayBeforeReminders,
                currencySymbol = currency
            )
        }

        val hasNewExpense = result.createdTransactions.any { it.type == TransactionType.EXPENSE }
        if (hasNewExpense) {
            val budgets = repository.getBudgets().getOrNull().orEmpty()
            if (budgets.isNotEmpty()) {
                val range = PeriodRangeCalculator.computeRange(StatsPeriod.MONTHLY, 0)
                val monthTx = repository.getTransactionsInRange(
                    startInclusive = range.startInclusive,
                    endExclusive = range.endExclusive
                ).getOrElse { emptyList() }
                val monthKey = PeriodRangeCalculator.currentMonthKey()
                val alreadyNotified = repository.getNotifiedThresholds(monthKey).getOrElse { emptySet() }
                val alerts = BudgetAlertEvaluator.evaluateAlerts(
                    monthTransactions = monthTx,
                    budgets = budgets,
                    alreadyNotifiedKeys = alreadyNotified
                )
                if (alerts.isNotEmpty()) {
                    val keys = alerts.flatMap { BudgetAlertEvaluator.keysToMarkNotified(it) }
                    repository.markThresholdsNotified(monthKey, keys)
                    BudgetNotificationHelper.showBudgetAlerts(context, alerts, currency)
                }
            }
        }
    }

    private fun createAlarmPendingIntent(context: Context): PendingIntent {
        val intent = Intent(context, RecurringAlarmReceiver::class.java).apply {
            action = ACTION_DAILY_CHECK
        }
        return PendingIntent.getBroadcast(
            context,
            REQUEST_CODE,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }
}

class RecurringAlarmReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent?) {
        val appContext = context.applicationContext
        val pendingResult = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                RecurringScheduler.runCheckAndNotify(
                    context = appContext,
                    repository = SqliteExpenseRepository(appContext),
                    configStore = ConfigPreferences(appContext)
                )
                RecurringScheduler.scheduleDailyCheck(appContext)
            } finally {
                pendingResult.finish()
            }
        }
    }
}
