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
        val blankResult = InputValidator.normalizeOptionalTag("  -  ")
        assertTrue(blankResult is ValidationResult.Valid)
        assertNull((blankResult as ValidationResult.Valid).value)

        val validResult = InputValidator.normalizeOptionalTag(" - Fast Food - ")
        assertTrue(validResult is ValidationResult.Valid)
        assertEquals("fast-food", (validResult as ValidationResult.Valid).value)
    }

    @Test
    fun `validateIncomeSource requires non-blank source`() {
        assertTrue(InputValidator.validateIncomeSource("  - ") is ValidationResult.Invalid)
        val valid = InputValidator.validateIncomeSource("  Side Hustle ")
        assertTrue(valid is ValidationResult.Valid)
        assertEquals("side-hustle", (valid as ValidationResult.Valid).value)
    }

    @Test
    fun `validatePhoneNumber and validateCategoryName enforce constraints`() {
        assertTrue(InputValidator.validatePhoneNumber("") is ValidationResult.Valid)
        assertTrue(InputValidator.validatePhoneNumber("+91 98765-43210") is ValidationResult.Valid)
        assertTrue(InputValidator.validatePhoneNumber("abc123") is ValidationResult.Invalid)

        assertTrue(InputValidator.validateCategoryName(" - ") is ValidationResult.Invalid)
        val cat = InputValidator.validateCategoryName(" - Groceries  Shop - ")
        assertTrue(cat is ValidationResult.Valid)
        assertEquals("groceries-shop", (cat as ValidationResult.Valid).value)
        assertEquals("fast-", InputValidator.formatCategoryLiveInput(" Fast "))
        assertEquals("fast-food", InputValidator.formatCategoryLiveInput(" Fast Food"))
    }

    @Test
    fun `filterDecimalInput and validateAmount enforce max 9999999_99 and 2 decimal places`() {
        assertEquals("1234567", InputValidator.filterDecimalInput("12345678"))
        assertEquals("12.34", InputValidator.filterDecimalInput("12.345"))
        assertEquals("0.56", InputValidator.filterDecimalInput(".567"))
        assertEquals("9999999", InputValidator.filterDecimalInput("9999999"))
        assertEquals("9999999.99", InputValidator.filterDecimalInput("9999999.999"))
        assertEquals("9999998.99", InputValidator.filterDecimalInput("9999998.999"))

        assertTrue(InputValidator.validateAmount("9999999.99") is ValidationResult.Valid)
        assertTrue(InputValidator.validateAmount("10000000") is ValidationResult.Invalid)
        assertTrue(InputValidator.validateAmount("10000000.00") is ValidationResult.Invalid)
    }

    @Test
    fun `filterDecimalInput prevents leading zero pairs and leading zero prefixes while allowing decimals and 100`() {
        assertEquals("0", InputValidator.filterDecimalInput("00"))
        assertEquals("0.5", InputValidator.filterDecimalInput("00.5"))
        assertEquals("0.50", InputValidator.filterDecimalInput("0.50"))
        assertEquals("5", InputValidator.filterDecimalInput("05"))
        assertEquals("50", InputValidator.filterDecimalInput("0050"))
        assertEquals("100", InputValidator.filterDecimalInput("100"))
        assertEquals("100.00", InputValidator.filterDecimalInput("100.00"))
        assertEquals("10+0", InputValidator.filterDecimalInput("10+00"))
        assertEquals("10+5", InputValidator.filterDecimalInput("10+05"))
        assertEquals("10+0.25", InputValidator.filterDecimalInput("10+0.25"))
    }
}
