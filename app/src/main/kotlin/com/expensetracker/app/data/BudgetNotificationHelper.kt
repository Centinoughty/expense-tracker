package com.expensetracker.app.data

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.ContextCompat
import com.expensetracker.app.MainActivity
import com.expensetracker.app.R
import com.expensetracker.app.ui.components.formatCurrency
import com.expensetracker.core.model.BudgetAlert
import com.expensetracker.core.model.CreditCardReminder
import com.expensetracker.core.model.RecurringTransaction
import com.expensetracker.core.model.TransactionType
import java.time.format.DateTimeFormatter
import java.util.Locale

object BudgetNotificationHelper {

    private const val CHANNEL_ID = "budget_alerts"
    private const val CHANNEL_NAME = "Budget Alerts"

    private const val RECURRING_CHANNEL_ID = "recurring_reminders"
    private const val RECURRING_CHANNEL_NAME = "Recurring Reminders"

    private const val CREDIT_CARD_CHANNEL_ID = "credit_card_reminders"
    private const val CREDIT_CARD_CHANNEL_NAME = "Credit Card Reminders"

    private val REMINDER_DATE_FMT = DateTimeFormatter.ofPattern("d MMMM yyyy", Locale.ENGLISH)

    fun ensureChannel(context: Context) {
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
            ?: return
        if (manager.getNotificationChannel(CHANNEL_ID) == null) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                CHANNEL_NAME,
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Warnings when overall or category monthly spending reaches 80% or 100%."
            }
            manager.createNotificationChannel(channel)
        }
        if (manager.getNotificationChannel(RECURRING_CHANNEL_ID) == null) {
            val recurringChannel = NotificationChannel(
                RECURRING_CHANNEL_ID,
                RECURRING_CHANNEL_NAME,
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Reminders sent one day before scheduled recurring transactions."
            }
            manager.createNotificationChannel(recurringChannel)
        }
        if (manager.getNotificationChannel(CREDIT_CARD_CHANNEL_ID) == null) {
            val ccChannel = NotificationChannel(
                CREDIT_CARD_CHANNEL_ID,
                CREDIT_CARD_CHANNEL_NAME,
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Reminders sent 3, 2, and 1 day before unsettled credit card settlement deadlines."
            }
            manager.createNotificationChannel(ccChannel)
        }
    }

    fun hasNotificationPermission(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    fun showBudgetAlerts(
        context: Context,
        alerts: List<BudgetAlert>,
        currencySymbol: String
    ): Boolean {
        if (alerts.isEmpty() || !hasNotificationPermission(context)) return false
        ensureChannel(context)

        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
            ?: return false

        val pendingIntent = createLaunchPendingIntent(context)
        alerts.forEach { alert ->
            val notification = Notification.Builder(context, CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_launcher_foreground)
                .setContentTitle(alert.title)
                .setContentText(alert.formatMessage(currencySymbol))
                .setStyle(Notification.BigTextStyle().bigText(alert.formatMessage(currencySymbol)))
                .setContentIntent(pendingIntent)
                .setAutoCancel(true)
                .build()

            manager.notify(alert.key.hashCode(), notification)
        }
        return true
    }

    fun showRecurringReminders(
        context: Context,
        reminders: List<RecurringTransaction>,
        currencySymbol: String
    ): Boolean {
        if (reminders.isEmpty() || !hasNotificationPermission(context)) return false
        ensureChannel(context)

        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
            ?: return false

        val pendingIntent = createLaunchPendingIntent(context)
        reminders.forEach { rule ->
            val kind = if (rule.type == TransactionType.INCOME) "Income" else "Payment"
            val formattedAmount = formatCurrency(rule.amount, currencySymbol)
            val dateLabel = REMINDER_DATE_FMT.format(rule.nextDueDate)
            val title = "Upcoming Recurring $kind: ${rule.title}"
            val body = "$formattedAmount (${rule.patternLabel}) is scheduled for tomorrow ($dateLabel)."

            val notification = Notification.Builder(context, RECURRING_CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_launcher_foreground)
                .setContentTitle(title)
                .setContentText(body)
                .setStyle(Notification.BigTextStyle().bigText(body))
                .setContentIntent(pendingIntent)
                .setAutoCancel(true)
                .build()

            manager.notify("recurring:${rule.id}:${rule.nextDueDate}".hashCode(), notification)
        }
        return true
    }

    fun showCreditCardReminders(
        context: Context,
        reminders: List<CreditCardReminder>,
        currencySymbol: String
    ): Boolean {
        if (reminders.isEmpty() || !hasNotificationPermission(context)) return false
        ensureChannel(context)

        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
            ?: return false

        val pendingIntent = createLaunchPendingIntent(context)
        reminders.forEach { reminder ->
            val formattedAmount = formatCurrency(reminder.amountDue, currencySymbol)
            val dateLabel = REMINDER_DATE_FMT.format(reminder.settlementDate)
            val timingLabel = when (reminder.daysRemaining) {
                1 -> "Tomorrow"
                else -> "in ${reminder.daysRemaining} Days"
            }
            val title = "${reminder.accountName} Settlement Due $timingLabel"
            val planSuffix = reminder.plannedSettlementAccountName?.let { " Planned: $it." }.orEmpty()
            val body = "$formattedAmount unsettled, last date $dateLabel.$planSuffix"

            val notification = Notification.Builder(context, CREDIT_CARD_CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_launcher_foreground)
                .setContentTitle(title)
                .setContentText(body)
                .setStyle(Notification.BigTextStyle().bigText(body))
                .setContentIntent(pendingIntent)
                .setAutoCancel(true)
                .build()

            manager.notify(reminder.key.hashCode(), notification)
        }
        return true
    }

    private fun createLaunchPendingIntent(context: Context): PendingIntent {
        val launchIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        return PendingIntent.getActivity(
            context,
            0,
            launchIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }
}
