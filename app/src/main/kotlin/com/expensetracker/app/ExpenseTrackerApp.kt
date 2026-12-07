package com.expensetracker.app

import android.app.Application
import com.expensetracker.app.data.BudgetNotificationHelper
import com.expensetracker.app.data.ConfigPreferences
import com.expensetracker.app.data.RecurringScheduler
import com.expensetracker.app.data.SqliteExpenseRepository
import com.expensetracker.core.data.ExpenseRepository

class ExpenseTrackerApp : Application() {

    lateinit var configPreferences: ConfigPreferences
        private set

    lateinit var repository: ExpenseRepository
        private set

    override fun onCreate() {
        super.onCreate()
        configPreferences = ConfigPreferences(applicationContext)
        repository = SqliteExpenseRepository(applicationContext)
        BudgetNotificationHelper.ensureChannel(applicationContext)
        RecurringScheduler.scheduleDailyCheck(applicationContext)
    }
}
