-- Expense Tracker Local SQLite Schema (expense_tracker.db, v3)
-- Created automatically on first launch by ExpenseDatabaseHelper.kt

CREATE TABLE IF NOT EXISTS transactions (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    type TEXT NOT NULL CHECK(type IN ('EXPENSE', 'INCOME')),
    amount TEXT NOT NULL,
    tag_or_source TEXT NULL,
    note TEXT NULL,
    created_at INTEGER NOT NULL
);

CREATE INDEX IF NOT EXISTS idx_transactions_created_at
    ON transactions (created_at DESC);

CREATE INDEX IF NOT EXISTS idx_transactions_type_tag
    ON transactions (type, tag_or_source);

CREATE TABLE IF NOT EXISTS tags (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    name TEXT NOT NULL COLLATE NOCASE UNIQUE,
    usage_count INTEGER NOT NULL DEFAULT 1,
    last_used_at INTEGER NOT NULL
);

CREATE TABLE IF NOT EXISTS categories (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    name TEXT NOT NULL COLLATE NOCASE,
    type TEXT NOT NULL CHECK(type IN ('EXPENSE', 'INCOME')),
    created_at INTEGER NOT NULL,
    UNIQUE(name, type)
);

CREATE TABLE IF NOT EXISTS budgets (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    budget_key TEXT NOT NULL UNIQUE,
    category_name TEXT NULL,
    monthly_limit TEXT NOT NULL,
    updated_at INTEGER NOT NULL
);

CREATE TABLE IF NOT EXISTS budget_alerts_sent (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    month_key TEXT NOT NULL,
    alert_key TEXT NOT NULL,
    created_at INTEGER NOT NULL,
    UNIQUE(month_key, alert_key)
);

CREATE TABLE IF NOT EXISTS user_settings (
    id INTEGER PRIMARY KEY CHECK(id = 1),
    user_name TEXT NOT NULL DEFAULT '',
    phone_number TEXT NOT NULL DEFAULT '',
    currency_symbol TEXT NOT NULL DEFAULT '₹',
    profile_image_path TEXT NOT NULL DEFAULT '',
    updated_at INTEGER NOT NULL
);

INSERT OR IGNORE INTO user_settings (id, user_name, phone_number, currency_symbol, profile_image_path, updated_at)
VALUES (1, '', '', '₹', '', 0);
