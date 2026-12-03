package com.expensetracker.core

import com.expensetracker.core.validation.InputValidator
import com.expensetracker.core.validation.ValidationResult
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.math.BigDecimal

class InputValidatorTest {

    @Test
    fun `validateAmount accepts valid decimals and normalizes scale`() {
        val result = InputValidator.validateAmount(" 42.5 ")
        assertTrue(result is ValidationResult.Valid)
        assertEquals(BigDecimal("42.50"), (result as ValidationResult.Valid).value)
    }

    @Test
    fun `validateAmount strips commas in formatted numbers`() {
        val result = InputValidator.validateAmount("1,250.75")
        assertTrue(result is ValidationResult.Valid)
        assertEquals(BigDecimal("1250.75"), (result as ValidationResult.Valid).value)
    }

    @Test
    fun `validateAmount rejects blank zero negative and non-numeric inputs`() {
        assertTrue(InputValidator.validateAmount("") is ValidationResult.Invalid)
        assertTrue(InputValidator.validateAmount("0") is ValidationResult.Invalid)
        assertTrue(InputValidator.validateAmount("-12.00") is ValidationResult.Invalid)
        assertTrue(InputValidator.validateAmount("abc") is ValidationResult.Invalid)
    }

    @Test
    fun `normalizeOptionalTag returns null for blank tag and trims non-blank`() {
        val blankResult = InputValidator.normalizeOptionalTag("   ")
        assertTrue(blankResult is ValidationResult.Valid)
        assertNull((blankResult as ValidationResult.Valid).value)

        val validResult = InputValidator.normalizeOptionalTag("  Coffee  ")
        assertTrue(validResult is ValidationResult.Valid)
        assertEquals("Coffee", (validResult as ValidationResult.Valid).value)
    }

    @Test
    fun `validateIncomeSource requires non-blank source`() {
        assertTrue(InputValidator.validateIncomeSource("   ") is ValidationResult.Invalid)
        val valid = InputValidator.validateIncomeSource("  Salary ")
        assertTrue(valid is ValidationResult.Valid)
        assertEquals("Salary", (valid as ValidationResult.Valid).value)
    }

    @Test
    fun `validatePhoneNumber and validateCategoryName enforce constraints`() {
        assertTrue(InputValidator.validatePhoneNumber("") is ValidationResult.Valid)
        assertTrue(InputValidator.validatePhoneNumber("+91 98765-43210") is ValidationResult.Valid)
        assertTrue(InputValidator.validatePhoneNumber("abc123") is ValidationResult.Invalid)

        assertTrue(InputValidator.validateCategoryName("  ") is ValidationResult.Invalid)
        val cat = InputValidator.validateCategoryName("  Groceries ")
        assertTrue(cat is ValidationResult.Valid)
        assertEquals("Groceries", (cat as ValidationResult.Valid).value)
    }
}
