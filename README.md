# Expense Tracker

This is a vibe coded project — a simple Android app for tracking your daily expenses and income right on your phone.

## What it does

- **Quick expense entry**: Opens on a plain black screen so you can type what you spent in `₹`, add a tag if you want, and tap the blue arrow to save. Any new tag you enter gets saved and suggested as you type next time.
- **Easy view switch**: Tap the button at the top right to flip between adding an expense and viewing your details.
- **History**: Lists your saved entries with search and filters, loaded in pages from the local database.
- **Income**: Lets you record income along with its source.
- **Analytics**: Shows where your money goes across daily, weekly, monthly (default), and yearly views, with separate tabs for expenses and income.
- **Settings**: Lets you set your name, pick a currency symbol, view your local database details, and export a backup file to `Downloads/expense-tracker`.

## Storage

Everything is stored locally on your phone in an SQLite database file (`expense_tracker.db`). You do not need any server or internet connection to use it.

## Build and test

```bash
./gradlew :core:test :app:testDebugUnitTest :app:assembleDebug
```

The APK is saved at `app/build/outputs/apk/debug/app-debug.apk`.
