package com.expensetracker.core.validation

import java.math.BigDecimal
import java.math.MathContext
import java.math.RoundingMode

/**
 * Evaluates simple financial math expressions (`+`, `-`, `*`, `/`, `%`, parentheses)
 * used inline inside amount inputs.
 */
object AmountExpressionEvaluator {

    private val MATH_CTX = MathContext.DECIMAL64
    private val HUNDRED = BigDecimal("100")

    fun normalizeOperators(raw: String): String {
        return raw.trim()
            .replace(",", "")
            .replace("×", "*")
            .replace("x", "*")
            .replace("X", "*")
            .replace("÷", "/")
            .replace("−", "-")
    }

    fun containsOperator(raw: String): Boolean {
        val norm = normalizeOperators(raw)
        if (norm.isEmpty()) return false
        for (i in norm.indices) {
            val ch = norm[i]
            if (ch == '+' || ch == '*' || ch == '/' || ch == '%' || ch == '(' || ch == ')') {
                return true
            }
            if (ch == '-' && i > 0) {
                return true
            }
        }
        return false
    }

    fun evaluateOrNull(raw: String): BigDecimal? {
        return when (val result = evaluate(raw)) {
            is ValidationResult.Valid -> result.value
            is ValidationResult.Invalid -> null
        }
    }

    /** Formats a calculated decimal without trailing zeros or scientific notation for input fields. */
    fun formatPlainAmount(value: BigDecimal): String {
        val stripped = value.stripTrailingZeros()
        return if (stripped.scale() <= 0) {
            stripped.toBigInteger().toString()
        } else {
            stripped.toPlainString()
        }
    }

    fun evaluate(raw: String): ValidationResult<BigDecimal> {
        val expr = normalizeOperators(raw).replace(" ", "")
        if (expr.isEmpty()) {
            return ValidationResult.Invalid("Please enter an amount")
        }

        // Fast path for plain numbers
        if (!containsOperator(expr)) {
            val parsed = expr.toBigDecimalOrNull()
                ?: return ValidationResult.Invalid("Enter a valid numeric amount")
            return ValidationResult.Valid(parsed.setScale(2, RoundingMode.HALF_UP))
        }

        val parser = Parser(expr)
        return try {
            val (value, _) = parser.parseExpression()
            if (!parser.isAtEnd()) {
                return ValidationResult.Invalid("Enter a valid amount expression")
            }
            ValidationResult.Valid(value.setScale(2, RoundingMode.HALF_UP))
        } catch (e: IllegalArgumentException) {
            ValidationResult.Invalid(e.message ?: "Enter a valid amount expression")
        } catch (_: ArithmeticException) {
            ValidationResult.Invalid("Cannot divide by zero")
        }
    }

    private data class EvalNode(val value: BigDecimal, val isPercent: Boolean = false)

    private class Parser(private val src: String) {
        private var pos = 0

        fun isAtEnd(): Boolean = pos >= src.length

        private fun peek(): Char? = if (pos < src.length) src[pos] else null

        fun parseExpression(): EvalNode {
            var left = parseTerm()
            while (pos < src.length) {
                val op = peek()
                if (op != '+' && op != '-') break
                pos++
                val right = parseTerm()
                val nextVal = if (op == '+') {
                    if (right.isPercent) {
                        left.value.add(left.value.multiply(right.value, MATH_CTX), MATH_CTX)
                    } else {
                        left.value.add(right.value, MATH_CTX)
                    }
                } else {
                    if (right.isPercent) {
                        left.value.subtract(left.value.multiply(right.value, MATH_CTX), MATH_CTX)
                    } else {
                        left.value.subtract(right.value, MATH_CTX)
                    }
                }
                left = EvalNode(nextVal, isPercent = false)
            }
            return left
        }

        private fun parseTerm(): EvalNode {
            var left = parseFactor()
            while (pos < src.length) {
                val op = peek()
                if (op != '*' && op != '/') break
                pos++
                val right = parseFactor()
                val nextVal = if (op == '*') {
                    left.value.multiply(right.value, MATH_CTX)
                } else {
                    if (right.value.compareTo(BigDecimal.ZERO) == 0) {
                        throw ArithmeticException("Division by zero")
                    }
                    left.value.divide(right.value, MATH_CTX)
                }
                left = EvalNode(nextVal, isPercent = false)
            }
            return left
        }

        private fun parseFactor(): EvalNode {
            val ch = peek() ?: throw IllegalArgumentException("Complete the math expression")
            if (ch == '+') {
                pos++
                return parseFactor()
            }
            if (ch == '-') {
                pos++
                val inner = parseFactor()
                return EvalNode(inner.value.negate(), isPercent = false)
            }

            var node: EvalNode = if (ch == '(') {
                pos++
                val inner = parseExpression()
                if (peek() != ')') {
                    throw IllegalArgumentException("Missing closing parenthesis")
                }
                pos++
                EvalNode(inner.value, isPercent = false)
            } else {
                EvalNode(parseNumber(), isPercent = false)
            }

            while (peek() == '%') {
                pos++
                node = EvalNode(node.value.divide(HUNDRED, MATH_CTX), isPercent = true)
            }
            return node
        }

        private fun parseNumber(): BigDecimal {
            val start = pos
            var hasDot = false
            while (pos < src.length) {
                val c = src[pos]
                if (c.isDigit()) {
                    pos++
                } else if (c == '.' && !hasDot) {
                    hasDot = true
                    pos++
                } else {
                    break
                }
            }
            if (start == pos) {
                throw IllegalArgumentException("Complete the math expression")
            }
            val token = src.substring(start, pos)
            if (token == ".") {
                throw IllegalArgumentException("Enter a valid numeric amount")
            }
            return token.toBigDecimalOrNull()
                ?: throw IllegalArgumentException("Enter a valid numeric amount")
        }
    }
}
