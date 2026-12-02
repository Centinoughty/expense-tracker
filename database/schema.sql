-- Expense Tracker Local SQLite Schema (expense_tracker.db)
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

CREATE INDEX IF NOT EXISTS idx_tags_usage
    ON tags (usage_count DESC, last_used_at DESC);

CREATE TABLE IF NOT EXISTS user_settings (
    id INTEGER PRIMARY KEY CHECK(id = 1),
    user_name TEXT NOT NULL DEFAULT '',
    currency_symbol TEXT NOT NULL DEFAULT '₹',
    updated_at INTEGER NOT NULL
);

INSERT OR IGNORE INTO user_settings (id, user_name, currency_symbol, updated_at)
VALUES (1, '', '₹', 0);
