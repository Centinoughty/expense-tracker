# Expense Tracker

This is a vibe coded project — an offline Android app for tracking your daily expenses, income, wallets, credit cards, debts, and budgets right on your phone.

Everything lives on your device in a local SQLite database. There is no server, no account sign-up, and no internet connection needed.

## Features

### Quick Expense Entry
- Opens straight to a plain black screen so you can log an expense in seconds.
- Pick which active wallet or credit card you are paying from, type the amount, and add an expense category or tag.
- Saved categories appear as suggestions while you type, and new categories are saved automatically.

### Easy View Switch
- Tap the switch button in the top-right corner at any time to flip between Quick Expense Entry and the main details view (**Money**, **Analytics**, and **Profile**).

### Money Tab (Wallets, Credit Cards, Income, and History)
- **Wallets**: See all active wallets and their current balances. Tap any wallet to add income into it, or transfer money between wallets.
- **Credit Cards**: Track card usage against your credit limit, see billing and due dates with countdown badges, set a planned settlement wallet, and settle card bills from any regular wallet.
- **Debt Shortcut**: Jump straight to Debt Management from the Money tab.
- **Transaction History**: Browse saved entries loaded in pages from the local database, search by name, category, or amount, and filter by type (All, Expenses, Income, Transfers, Debt) or date (All Dates, Today, This Week, This Month, or a Custom date range).

### Analytics Tab
- View income, expenses, and balance across **Daily**, **Weekly**, **Monthly** (default), and **Yearly** periods.
- Switch between **Expense**, **Income**, and **Transfers** breakdowns with top category highlights and percentage charts.
- Internal transfers, debt repayments, and credit card settlements are shown separately so they do not inflate your regular expense totals.

### Profile & Settings Tab
- **Profile**: Set your name, phone number, currency symbol (defaults to `₹`), and an offline profile photo.
- **Manage Accounts**: Add, edit, activate, or deactivate regular wallets, and configure credit cards (credit limit, billing day, settlement due day, and planned settlement wallet). Includes a built-in Debt Account.
- **Debt Management**: Track money you borrowed or lent, grouped by person or source, with optional due dates, notes, and wallet-linked repayments or collections.
- **Recurring**: Schedule daily, weekly, monthly, or yearly reminders for repeat expenses or income, backed by daily notifications that survive device reboots.
- **Categories**: Add or remove expense and income categories separately.
- **Budgets**: Set an overall monthly spending limit and per-category monthly limits, with local notifications at 80% and 100% (or when crossed).
- **Security**: Lock the app with a local PIN and optional fingerprint/biometric unlock.
- **Database**: View your local database file path and entry count, export a `.db` backup to `Downloads/expense-tracker`, or permanently wipe all local data using a hold-to-confirm reset.

## Local Storage and Privacy

- **Database**: Stored locally in `expense_tracker.db` (SQLite schema v9, documented in `database/schema.sql`).
- **Preferences & Photos**: Basic preferences (`expense_tracker_prefs`) and cropped profile photos stay inside the app's private storage on your phone.
- **Permissions used**:
  - `POST_NOTIFICATIONS` (Android 13+): Optional, used for budget alerts, recurring reminders, and credit card due-date reminders.
  - `RECEIVE_BOOT_COMPLETED`: Re-schedules daily reminders after your phone restarts.
  - `USE_BIOMETRIC` / `USE_FINGERPRINT`: Optional, used only if you turn on biometric unlock.
  - `WRITE_EXTERNAL_STORAGE` (Android 8-9 only): Used to export database backups into `Downloads/expense-tracker`.

## Project Structure

- `app/`: Android application module (Jetpack Compose, Material 3, ViewModel, SQLite helper, backup exporter, notifications, and app lock).
- `core/`: Pure Kotlin module containing data models, input validation, analytics calculations, budget alert checks, recurring schedules, and credit card date logic.
- `database/`: Reference SQLite schema (`database/schema.sql`).

## Requirements and Building

- **Android version**: Android 8.0 (API 26) or higher (`minSdk = 26`, `targetSdk = 35`).
- **Tooling**: Android Studio / Gradle with Kotlin `2.0.21`, Android Gradle Plugin `8.7.3`, and JDK 17 (or 21).

### Run Unit Tests
```bash
./gradlew test
```

### Build a Debug APK
```bash
./gradlew assembleDebug
```

### Build a Signed Release APK
The release build (`./gradlew assembleRelease`) enables R8 code/resource shrinking and outputs `app/build/outputs/apk/release/expense-tracker.apk`.

To sign a release build, provide keystore details in any of these ways (both `keystore.properties` and `*.jks` files are ignored by git):
1. A `keystore.properties` file in the project root, or
2. A backup file at `~/.android/keystores/expense-tracker/keystore.properties`, or
3. Environment variables: `KEYSTORE_FILE`, `KEYSTORE_PASSWORD`, `KEY_ALIAS`, and `KEY_PASSWORD`.

Example `keystore.properties`:
```properties
storeFile=expense-tracker-release.jks
storePassword=your-store-password
keyAlias=your-key-alias
keyPassword=your-key-password
```

## Installing from Releases

If you just want to try the app on an Android phone without building from source, download `expense-tracker.apk` from the **Releases** page and open it on your device (allow installing from unknown apps if Android asks).
