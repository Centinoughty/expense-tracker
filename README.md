# Expense Tracker (Android Kotlin + Local SQLite `.db` File)

A minimal, offline-ready Android expense tracker written in **Kotlin** with **Jetpack Compose (Material 3)** that stores all expenses, tags, income, and settings in a local **`expense_tracker.db`** file on the device — no server required.

## Features

### View 1 — Minimal Black Home Page (`#000000`)
- Pure `#000000` black background with a top-right button to flip to the second view.
- Borderless, centered large bold **`₹`** + **`0`** light-white placeholder amount input (typing `.` first places the cursor cleanly at `0.`).
- Centered, small, borderless **`tag`** input directly below the amount input with non-shifting inline tag suggestions as you type (new tags are automatically stored in the `tags` table in `expense_tracker.db`).
- Pill-shaped blue right-arrow enter button beneath the suggestion slot, with a fixed-height error slot so the UI never shifts.

### View 2 — Details Hub (`#000000` Black, Keyboard-Scrollable, 4 Pages)
Ordered **History → Income → Analytics → Settings**, with a top-right button to flip back to Quick Expense Entry:
1. **History (`TransactionsPage`)**: Paginated retrieval (`LIMIT` / `OFFSET`) from `expense_tracker.db`, filterable (`All`, `Expenses`, `Income`), searchable, and deletable.
2. **Add Income (`AddIncomePage`)**: Record income amount and source with quick-select chips.
3. **Analytics (`AnalyticsPage`)**: Daily, Weekly, **Monthly (default)**, and Yearly breakdown with separate **Expense** and **Income** views, period navigation, spotlight card, donut chart, and ranked bars.
4. **Settings (`SettingsPage`)**: Set your **Name**, choose your **Currency**, inspect the **Local Database** (`expense_tracker.db`), and **Export Backup** directly to `Downloads/expense-tracker/`.

## Running Tests & Building APK

```bash
./gradlew :core:test :app:testDebugUnitTest :app:assembleDebug
```
Output APK: `app/build/outputs/apk/debug/app-debug.apk`
