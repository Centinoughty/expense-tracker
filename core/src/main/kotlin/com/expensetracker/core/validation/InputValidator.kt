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
    private const val MAX_INTEGER_DIGITS = 7
    private const val MAX_DECIMAL_DIGITS = 2
    val MAX_AMOUNT: BigDecimal = BigDecimal("9999999.99")
    private val PHONE_PATTERN = Regex("^[+0-9()\\-\\s]*$")

    fun validateAmount(rawInput: String): ValidationResult<BigDecimal> {
        val cleaned = AmountExpressionEvaluator.normalizeOperators(rawInput)
        if (cleaned.isEmpty()) {
            return ValidationResult.Invalid("Please enter an amount")
        }
        val evalResult = AmountExpressionEvaluator.evaluate(cleaned)
        if (evalResult is ValidationResult.Invalid) {
            return evalResult
        }
        val parsed = (evalResult as ValidationResult.Valid).value

        if (parsed <= BigDecimal.ZERO) {
            return ValidationResult.Invalid("Amount must be greater than zero")
        }
        if (parsed > MAX_AMOUNT) {
            return ValidationResult.Invalid("Amount cannot exceed 9999999.99")
        }

        val scaled = parsed.setScale(2, RoundingMode.HALF_UP)
        return ValidationResult.Valid(scaled)
    }

    /**
     * Filters live decimal or inline math expression input (`+`, `-`, `*`, `/`, `%`, `(`, `)`)
     * while enforcing at most 7 integer digits and 2 decimal digits per number token.
     */
    fun filterDecimalInput(rawInput: String): String {
        val normalized = AmountExpressionEvaluator.normalizeOperators(rawInput)
        val result = StringBuilder()
        var hasDot = false
        var integerDigits = 0
        var decimalDigits = 0
        var openParens = 0

        fun lastChar(): Char? = if (result.isEmpty()) null else result[result.length - 1]
        fun isBinaryOp(c: Char): Boolean = c == '+' || c == '-' || c == '*' || c == '/'

        for (ch in normalized) {
            when {
                ch.isDigit() -> {
                    val last = lastChar()
                    if (last == ')' || last == '%') continue
                    if (!hasDot && integerDigits == 1 && last == '0') {
                        if (ch == '0') {
                            // Prevent two zeroes before decimal point (e.g. "00" or "00.5")
                            continue
                        } else {
                            // Replace standalone leading '0' with non-zero digit (e.g. "05" -> "5")
                            result.setCharAt(result.length - 1, ch)
                            continue
                        }
                    }
                    if (!hasDot && integerDigits >= MAX_INTEGER_DIGITS) continue
                    if (hasDot && decimalDigits >= MAX_DECIMAL_DIGITS) continue

                    // Enforce ceiling on standalone plain numbers
                    if (!AmountExpressionEvaluator.containsOperator(result.toString())) {
                        val parsed = (result.toString() + ch).toBigDecimalOrNull() ?: continue
                        if (parsed > MAX_AMOUNT) continue
                    }

                    result.append(ch)
                    if (hasDot) decimalDigits++ else integerDigits++
                }

                ch == '.' && !hasDot -> {
                    val last = lastChar()
                    if (last == ')' || last == '%') continue
                    if (last == null || isBinaryOp(last) || last == '(') {
                        result.append("0.")
                        integerDigits = 1
                    } else {
                        result.append('.')
                    }
                    hasDot = true
                    decimalDigits = 0
                }

                isBinaryOp(ch) -> {
                    val last = lastChar()
                    if (last == null || last == '(') {
                        if (ch == '-') {
                            result.append('-')
                            hasDot = false
                            integerDigits = 0
                            decimalDigits = 0
                        }
                    } else if (isBinaryOp(last)) {
                        // Replace trailing binary operator instead of duplicating (except leading '-')
                        if (result.length > 1 && result[result.length - 2] != '(') {
                            result.setCharAt(result.length - 1, ch)
                        }
                    } else if (last == '.') {
                        result.append('0').append(ch)
                        hasDot = false
                        integerDigits = 0
                        decimalDigits = 0
                    } else {
                        result.append(ch)
                        hasDot = false
                        integerDigits = 0
                        decimalDigits = 0
                    }
                }

                ch == '%' -> {
                    val last = lastChar()
                    if (last != null && (last.isDigit() || last == ')')) {
                        result.append('%')
                        hasDot = false
                        integerDigits = 0
                        decimalDigits = 0
                    }
                }

                ch == '(' -> {
                    val last = lastChar()
                    if (last == null || isBinaryOp(last) || last == '(') {
                        result.append('(')
                        openParens++
                        hasDot = false
                        integerDigits = 0
                        decimalDigits = 0
                    }
                }

                ch == ')' -> {
                    val last = lastChar()
                    if (openParens > 0 && last != null && (last.isDigit() || last == ')' || last == '%')) {
                        result.append(')')
                        openParens--
                        hasDot = false
                        integerDigits = 0
                        decimalDigits = 0
                    }
                }
            }
        }
        return result.toString()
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

    fun validateDayOfMonth(rawDay: String, label: String): ValidationResult<Int> {
        val trimmed = rawDay.trim()
        if (trimmed.isEmpty()) {
            return ValidationResult.Invalid("Please enter $label (1–31)")
        }
        val day = trimmed.toIntOrNull()
            ?: return ValidationResult.Invalid("$label must be a day between 1 and 31")
        if (day !in 1..31) {
            return ValidationResult.Invalid("$label must be between 1 and 31")
        }
        return ValidationResult.Valid(day)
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
