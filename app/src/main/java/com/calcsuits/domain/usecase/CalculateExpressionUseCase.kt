/*
 * CalcSuits — Suite matemática y técnica de precisión para Android
 * Copyright (C) 2026 Victor R. Lopez
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program.  If not, see <https://www.gnu.org/licenses/>.
 */

package com.calcsuits.domain.usecase

import java.math.BigDecimal
import java.math.MathContext
import java.math.RoundingMode
import javax.inject.Inject

/**
 * Delegates full expression evaluation to [MathExpressionEvaluator] (single source of truth)
 * while retaining full [BigDecimal] precision internally and formatting only for display.
 */
class CalculateExpressionUseCase @Inject constructor() {

    private val mathContext = MathContext(INTERNAL_PRECISION, RoundingMode.HALF_UP)

    fun evaluateBigDecimal(
        expression: String,
        useRadians: Boolean = false
    ): Result<BigDecimal> = try {
        val evaluator = MathExpressionEvaluator(mathContext, useRadians)
        Result.success(evaluator.evaluate(expression))
    } catch (e: Exception) {
        Result.failure(e)
    }

    fun evaluate(
        expression: String,
        useRadians: Boolean = false,
        maxDecimals: Int = 10
    ): Result<String> = evaluateBigDecimal(expression, useRadians)
        .map { formatResult(it, maxDecimals) }

    fun formatResult(result: BigDecimal, maxDecimals: Int = 10): String {
        if (result.compareTo(BigDecimal.ZERO) == 0) return "0"
        val clampedDecimals = maxDecimals.coerceIn(2, 12)
        val absVal = result.abs()
        if (absVal >= SCIENTIFIC_UPPER_THRESHOLD || absVal < SCIENTIFIC_LOWER_THRESHOLD) {
            return formatScientific(result, clampedDecimals)
        }
        val rounded = result.setScale(clampedDecimals, RoundingMode.HALF_UP).stripTrailingZeros()
        if (rounded.compareTo(BigDecimal.ZERO) == 0) return "0"
        if (rounded.abs() >= SCIENTIFIC_UPPER_THRESHOLD) {
            return formatScientific(rounded, clampedDecimals)
        }
        return rounded.toPlainString()
    }

    private fun formatScientific(value: BigDecimal, maxDecimals: Int): String {
        val significantDigits = maxDecimals + 1
        val rounded = value.round(MathContext(significantDigits, RoundingMode.HALF_UP))
        if (rounded.compareTo(BigDecimal.ZERO) == 0) return "0"
        val exponent = rounded.precision().toLong() - rounded.scale().toLong() - 1L
        val mantissa = BigDecimal(rounded.unscaledValue(), rounded.precision() - 1).stripTrailingZeros()
        val mantissaText = if (mantissa.compareTo(BigDecimal.ZERO) == 0) "0" else mantissa.toPlainString()
        val sign = if (exponent >= 0L) "+" else ""
        return "${mantissaText}e${sign}$exponent"
    }

    companion object {
        const val INTERNAL_PRECISION = 34
        val SCIENTIFIC_UPPER_THRESHOLD: BigDecimal = BigDecimal("1E14")
        val SCIENTIFIC_LOWER_THRESHOLD: BigDecimal = BigDecimal("1E-7")
    }
}
