-- Expense Tracker Local SQLite Schema (expense_tracker.db, v11)
-- Created automatically on first launch by ExpenseDatabaseHelper.kt

CREATE TABLE IF NOT EXISTS accounts (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    serial_number INTEGER NOT NULL UNIQUE,
    name TEXT NOT NULL COLLATE NOCASE UNIQUE,
    short_name TEXT NOT NULL,
    is_default INTEGER NOT NULL DEFAULT 0,
    is_active INTEGER NOT NULL DEFAULT 1,
    is_debt INTEGER NOT NULL DEFAULT 0,
    is_credit_card INTEGER NOT NULL DEFAULT 0,
    credit_limit TEXT NULL,
    billing_day INTEGER NULL,
    settlement_day INTEGER NULL,
    planned_settlement_account_id INTEGER NULL,
    created_at INTEGER NOT NULL
);

INSERT OR IGNORE INTO accounts (id, serial_number, name, short_name, is_default, is_active, is_debt, is_credit_card, created_at)
VALUES (1, 1, 'Main', 'MN', 1, 1, 0, 0, 0);

INSERT OR IGNORE INTO accounts (serial_number, name, short_name, is_default, is_active, is_debt, is_credit_card, created_at)
VALUES (0, 'Debt Account', 'DEBT', 0, 1, 1, 0, 0);

CREATE TABLE IF NOT EXISTS transactions (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    type TEXT NOT NULL CHECK(type IN ('EXPENSE', 'INCOME', 'TRANSFER', 'DEBT_REPAYMENT', 'DEBT_LENDING', 'DEBT_COLLECTION', 'DEBT_BORROWING', 'CREDIT_CARD_SETTLEMENT')),
    amount TEXT NOT NULL,
    tag_or_source TEXT NULL,
    note TEXT NULL,
    account_id INTEGER NOT NULL DEFAULT 1,
    target_account_id INTEGER NULL,
    created_at INTEGER NOT NULL
);

CREATE INDEX IF NOT EXISTS idx_transactions_created_at
    ON transactions (created_at DESC);

CREATE INDEX IF NOT EXISTS idx_transactions_created_id
    ON transactions (created_at DESC, id DESC);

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

CREATE TABLE IF NOT EXISTS recurring_transactions (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    title TEXT NOT NULL,
    type TEXT NOT NULL CHECK(type IN ('EXPENSE', 'INCOME')),
    amount TEXT NOT NULL,
    interval_unit TEXT NOT NULL CHECK(interval_unit IN ('DAILY', 'WEEKLY', 'MONTHLY', 'YEARLY')),
    interval_count INTEGER NOT NULL DEFAULT 1,
    next_due_date TEXT NOT NULL,
    last_reminded_date TEXT NULL,
    account_id INTEGER NOT NULL DEFAULT 1,
    is_active INTEGER NOT NULL DEFAULT 1,
    created_at INTEGER NOT NULL
);

CREATE TABLE IF NOT EXISTS debt_borrowings (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    direction TEXT NOT NULL DEFAULT 'BORROWED' CHECK(direction IN ('BORROWED', 'LENT')),
    source_name TEXT NOT NULL,
    amount TEXT NOT NULL,
    borrow_date TEXT NOT NULL,
    due_date TEXT NULL,
    note TEXT NULL,
    account_id INTEGER NULL,
    lending_transaction_id INTEGER NULL,
    is_settled INTEGER NOT NULL DEFAULT 0,
    settled_at INTEGER NULL,
    created_at INTEGER NOT NULL
);

CREATE TABLE IF NOT EXISTS debt_repayments (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    borrowing_id INTEGER NOT NULL,
    account_id INTEGER NOT NULL,
    amount TEXT NOT NULL,
    repayment_date TEXT NOT NULL,
    note TEXT NULL,
    transaction_id INTEGER NULL,
    created_at INTEGER NOT NULL
);

CREATE TABLE IF NOT EXISTS credit_card_reminders_sent (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    account_id INTEGER NOT NULL,
    settlement_date TEXT NOT NULL,
    days_before INTEGER NOT NULL,
    created_at INTEGER NOT NULL,
    UNIQUE(account_id, settlement_date, days_before)
);
