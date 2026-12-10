package com.expensetracker.core.validation

import java.math.BigDecimal
import java.math.RoundingMode

sealed interface ValidationResult<out T> {
    data class Valid<T>(val value: T) : ValidationResult<T>
    data class Invalid(val errorMessage: String) : ValidationResult<Nothing>
}

object InputValidator {

    private const val MAX_TAG_LENGTH = 100
    private const val MAX_NOTE_LENGTH = 255
    private const val MAX_PHONE_LENGTH = 25
    private val MAX_AMOUNT = BigDecimal("999999999.99")
    private val PHONE_PATTERN = Regex("^[+0-9()\\-\\s]*$")

    fun validateAmount(rawInput: String): ValidationResult<BigDecimal> {
        val cleaned = rawInput.trim().replace(",", "")
        if (cleaned.isEmpty()) {
            return ValidationResult.Invalid("Please enter an amount")
        }
        val parsed = cleaned.toBigDecimalOrNull()
            ?: return ValidationResult.Invalid("Enter a valid numeric amount")

        if (parsed <= BigDecimal.ZERO) {
            return ValidationResult.Invalid("Amount must be greater than zero")
        }
        if (parsed > MAX_AMOUNT) {
            return ValidationResult.Invalid("Amount exceeds maximum supported limit")
        }

        val scaled = parsed.setScale(2, RoundingMode.HALF_UP)
        return ValidationResult.Valid(scaled)
    }

    /**
     * Live input formatting for category/tag fields:
     * lowercases text, turns spaces into hyphens, collapses duplicate hyphens, and strips leading hyphens.
     */
    fun formatCategoryLiveInput(rawInput: String): String {
        val replaced = rawInput.lowercase()
            .replace(Regex("\\s"), "-")
            .replace(Regex("-+"), "-")
            .trimStart('-')
        return if (replaced.length > MAX_TAG_LENGTH) replaced.take(MAX_TAG_LENGTH) else replaced
    }

    /**
     * Final normalization before saving:
     * lowercase, spaces -> single hyphens, trim leading/trailing spaces & hyphens.
     */
    fun normalizeCategoryName(rawInput: String?): String {
        return rawInput.orEmpty()
            .trim()
            .lowercase()
            .replace(Regex("\\s+"), "-")
            .replace(Regex("-+"), "-")
            .trim { it == '-' || it.isWhitespace() }
    }

    /**
     * Normalizes an optional expense tag. Blank/hyphen-only strings become null.
     */
    fun normalizeOptionalTag(rawTag: String?): ValidationResult<String?> {
        val normalized = normalizeCategoryName(rawTag)
        if (normalized.isEmpty()) {
            return ValidationResult.Valid(null)
        }
        if (normalized.length > MAX_TAG_LENGTH) {
            return ValidationResult.Invalid("Tag must be at most $MAX_TAG_LENGTH characters")
        }
        return ValidationResult.Valid(normalized)
    }

    /**
     * Income requires a non-blank source (e.g., "salary", "freelance").
     */
    fun validateIncomeSource(rawSource: String): ValidationResult<String> {
        val normalized = normalizeCategoryName(rawSource)
        if (normalized.isEmpty()) {
            return ValidationResult.Invalid("Please enter an income source")
        }
        if (normalized.length > MAX_TAG_LENGTH) {
            return ValidationResult.Invalid("Source must be at most $MAX_TAG_LENGTH characters")
        }
        return ValidationResult.Valid(normalized)
    }

    fun validateDebtSource(rawSource: String): ValidationResult<String> {
        val trimmed = rawSource.trim()
        if (trimmed.isEmpty()) {
            return ValidationResult.Invalid("Please enter lender / source name")
        }
        if (trimmed.length > MAX_TAG_LENGTH) {
            return ValidationResult.Invalid("Source name must be at most $MAX_TAG_LENGTH characters")
        }
        return ValidationResult.Valid(trimmed)
    }

    fun validateCategoryName(rawName: String): ValidationResult<String> {
        val normalized = normalizeCategoryName(rawName)
        if (normalized.isEmpty()) {
            return ValidationResult.Invalid("Category name cannot be empty")
        }
        if (normalized.length > MAX_TAG_LENGTH) {
            return ValidationResult.Invalid("Category must be at most $MAX_TAG_LENGTH characters")
        }
        return ValidationResult.Valid(normalized)
    }

    fun validatePhoneNumber(rawPhone: String): ValidationResult<String> {
        val trimmed = rawPhone.trim()
        if (trimmed.isEmpty()) {
            return ValidationResult.Valid("")
        }
        if (trimmed.length > MAX_PHONE_LENGTH) {
            return ValidationResult.Invalid("Phone number is too long")
        }
        if (!PHONE_PATTERN.matches(trimmed)) {
            return ValidationResult.Invalid("Enter a valid phone number")
        }
        return ValidationResult.Valid(trimmed)
    }

    fun validateAccountName(rawName: String): ValidationResult<String> {
        val trimmed = rawName.trim()
        if (trimmed.isEmpty()) {
            return ValidationResult.Invalid("Wallet name cannot be empty")
        }
        if (trimmed.length > 40) {
            return ValidationResult.Invalid("Wallet name must be at most 40 characters")
        }
        return ValidationResult.Valid(trimmed)
    }

    fun normalizeAccountShortName(rawShort: String, fullName: String): ValidationResult<String> {
        val trimmed = rawShort.trim().uppercase()
        if (trimmed.length > 8) {
            return ValidationResult.Invalid("Short name must be at most 8 characters")
        }
        if (trimmed.isNotEmpty()) {
            return ValidationResult.Valid(trimmed)
        }
        val words = fullName.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
        val autoAcronym = when {
            words.size >= 2 -> words.take(4).map { it.first().uppercaseChar() }.joinToString("")
            words.size == 1 -> words.first().take(3).uppercase()
            else -> "WL"
        }
        return ValidationResult.Valid(autoAcronym)
    }

    fun normalizeOptionalNote(rawNote: String?): ValidationResult<String?> {
        val trimmed = rawNote?.trim().orEmpty()
        if (trimmed.isEmpty()) {
            return ValidationResult.Valid(null)
        }
        if (trimmed.length > MAX_NOTE_LENGTH) {
            return ValidationResult.Invalid("Note must be at most $MAX_NOTE_LENGTH characters")
        }
        return ValidationResult.Valid(trimmed)
    }
}
