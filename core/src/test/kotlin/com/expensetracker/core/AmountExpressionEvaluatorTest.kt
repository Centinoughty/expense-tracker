package com.expensetracker.core

import com.expensetracker.core.validation.AmountExpressionEvaluator
import com.expensetracker.core.validation.InputValidator
import com.expensetracker.core.validation.ValidationResult
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.math.BigDecimal

class AmountExpressionEvaluatorTest {

    @Test
    fun `evaluates arithmetic expressions with operator precedence and parentheses`() {
        assertEquals(BigDecimal("310.00"), AmountExpressionEvaluator.evaluateOrNull("250+60"))
        assertEquals(BigDecimal("370.00"), AmountExpressionEvaluator.evaluateOrNull("250+60*2"))
        assertEquals(BigDecimal("620.00"), AmountExpressionEvaluator.evaluateOrNull("(250+60)*2"))
        assertEquals(BigDecimal("33.33"), AmountExpressionEvaluator.evaluateOrNull("100/3"))
        assertEquals(BigDecimal("190.50"), AmountExpressionEvaluator.evaluateOrNull("200-9.5"))
        assertEquals(BigDecimal("300.00"), AmountExpressionEvaluator.evaluateOrNull("25×12"))
        assertEquals(BigDecimal("25.00"), AmountExpressionEvaluator.evaluateOrNull("100÷4"))
    }

    @Test
    fun `evaluates tax and discount percentage expressions cleanly`() {
        assertEquals(BigDecimal("1180.00"), AmountExpressionEvaluator.evaluateOrNull("1000+18%"))
        assertEquals(BigDecimal("900.00"), AmountExpressionEvaluator.evaluateOrNull("1000-10%"))
        assertEquals(BigDecimal("36.00"), AmountExpressionEvaluator.evaluateOrNull("200*18%"))
    }

    @Test
    fun `rejects invalid expressions and division by zero`() {
        assertNull(AmountExpressionEvaluator.evaluateOrNull("250+"))
        assertNull(AmountExpressionEvaluator.evaluateOrNull("(250+60"))
        assertTrue(AmountExpressionEvaluator.evaluate("100/0") is ValidationResult.Invalid)
        assertTrue(InputValidator.validateAmount("10-20") is ValidationResult.Invalid)
    }

    @Test
    fun `filterDecimalInput allows math operators and validates expressions`() {
        assertEquals("250+60*2", InputValidator.filterDecimalInput("250+60×2"))
        assertEquals("1000+18%", InputValidator.filterDecimalInput("1000++18%"))
        assertEquals("12.34+5.67", InputValidator.filterDecimalInput("12.345+5.678"))

        val result = InputValidator.validateAmount("250+60")
        assertTrue(result is ValidationResult.Valid)
        assertEquals(BigDecimal("310.00"), (result as ValidationResult.Valid).value)
    }

    @Test
    fun `formatPlainAmount strips trailing zeros without scientific notation`() {
        assertEquals("310", AmountExpressionEvaluator.formatPlainAmount(BigDecimal("310.00")))
        assertEquals("100", AmountExpressionEvaluator.formatPlainAmount(BigDecimal("100.00")))
        assertEquals("12.5", AmountExpressionEvaluator.formatPlainAmount(BigDecimal("12.50")))
        assertEquals("0.25", AmountExpressionEvaluator.formatPlainAmount(BigDecimal("0.25")))
        assertEquals("0", AmountExpressionEvaluator.formatPlainAmount(BigDecimal("0.00")))
    }
}
