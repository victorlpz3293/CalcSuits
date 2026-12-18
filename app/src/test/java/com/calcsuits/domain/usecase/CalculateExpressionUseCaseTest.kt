package com.calcsuits.domain.usecase

import java.math.BigDecimal
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CalculateExpressionUseCaseTest {

    private val useCase = CalculateExpressionUseCase()

    @Test
    fun factorialsAreExactInternallyAndFormatScientificallyFrom15DigitsWithoutDoubleOverflow() {
        assertEquals("1", useCase.evaluate("0!", maxDecimals = 8).getOrThrow())
        assertEquals("120", useCase.evaluate("5!", maxDecimals = 8).getOrThrow())
        assertEquals("13", useCase.evaluate("2·3!+1", maxDecimals = 8).getOrThrow())

        // 20! and 21! keep exact BigDecimal internally and display in scientific notation (>= 15 digits)
        val fact20 = useCase.evaluateBigDecimal("20!").getOrThrow()
        assertEquals("2432902008176640000", fact20.toPlainString())
        assertEquals("2.43290201e+18", useCase.formatResult(fact20, maxDecimals = 8))

        val fact21 = useCase.evaluateBigDecimal("21!").getOrThrow()
        assertEquals("51090942171709440000", fact21.toPlainString())
        assertEquals("5.10909422e+19", useCase.formatResult(fact21, maxDecimals = 8))

        // 100! in scientific notation respecting precision
        val fact100 = useCase.evaluateBigDecimal("100!").getOrThrow()
        assertEquals(158, fact100.toPlainString().length)
        assertEquals("9.33262154e+157", useCase.formatResult(fact100, maxDecimals = 8))
        assertEquals("9.3326e+157", useCase.formatResult(fact100, maxDecimals = 4))

        // 1000! exceeds Double.MAX_VALUE (~1.8e308) and must format directly from BigDecimal
        val fact1000 = useCase.evaluateBigDecimal("1000!").getOrThrow()
        assertEquals(2568, fact1000.toPlainString().length)
        assertEquals("4.0238726e+2567", useCase.formatResult(fact1000, maxDecimals = 8))
        assertEquals("4.0238726e+2567", useCase.formatResult(fact1000, maxDecimals = 7))
        assertEquals("4.0239e+2567", useCase.formatResult(fact1000, maxDecimals = 4))
        assertEquals("4.0238726008e+2567", useCase.formatResult(fact1000, maxDecimals = 10))

        // 3248! (max supported, < 10^9999) formats cleanly without overflow
        val fact3248 = useCase.evaluateBigDecimal("3248!").getOrThrow()
        assertEquals(9998, fact3248.toPlainString().length)
        val formatted3248 = useCase.formatResult(fact3248, maxDecimals = 8)
        assertTrue("Expected exponent e+9997, got $formatted3248", formatted3248.endsWith("e+9997"))
        assertFalse(formatted3248.contains("Infinity", ignoreCase = true))
        assertFalse(formatted3248.contains("NaN", ignoreCase = true))
    }

    @Test
    fun invalidFactorialsFailWithFactorialRangeDomainError() {
        listOf("3249!", "(-1)!", "5.5!").forEach { expr ->
            val result = useCase.evaluate(expr, maxDecimals = 8)
            assertTrue("Expected failure for $expr", result.isFailure)
            val err = result.exceptionOrNull() as? MathEvaluationException
            assertEquals("Expected FactorialRange for $expr", MathError.FactorialRange, err?.error)
        }
    }

    @Test
    fun scientificNotationThresholdAppliesAt15DigitsAndHandlesNegativeAndSmallNumbers() {
        // 14 digits stays plain
        assertEquals("99999999999999", useCase.formatResult(BigDecimal("99999999999999"), maxDecimals = 8))
        // 15 digits switches to scientific
        assertEquals("1e+14", useCase.formatResult(BigDecimal("100000000000000"), maxDecimals = 8))
        // Negative huge and tiny values format cleanly without Double conversion
        assertEquals("-4.0238726e+2567", useCase.formatResult(useCase.evaluateBigDecimal("-1000!").getOrThrow(), maxDecimals = 8))
        assertEquals("-4.568e-8", useCase.formatResult(BigDecimal("-0.0000000456789"), maxDecimals = 3))
        assertEquals("1e+5000", useCase.formatResult(BigDecimal("1E5000"), maxDecimals = 6))
    }
}
