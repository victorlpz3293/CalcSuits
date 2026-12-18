package com.calcsuits.domain.usecase

import com.calcsuits.domain.model.converter.ConversionUnit
import java.math.BigDecimal
import java.math.MathContext
import java.math.RoundingMode
import java.text.DecimalFormatSymbols
import java.text.NumberFormat
import java.util.Locale
import javax.inject.Inject
import kotlin.math.abs

class ConvertUnitsUseCase @Inject constructor() {

    private val mathContext = MathContext(12, RoundingMode.HALF_UP)

    fun isBelowAbsoluteZero(value: Double, unit: ConversionUnit): Boolean {
        if (!unit.isTemperature || !value.isFinite()) return false
        return when (unit.symbol) {
            "°C" -> value < ABSOLUTE_ZERO_CELSIUS - ABSOLUTE_ZERO_EPSILON
            "°F" -> value < ABSOLUTE_ZERO_FAHRENHEIT - ABSOLUTE_ZERO_EPSILON
            "K" -> value < -ABSOLUTE_ZERO_EPSILON
            else -> false
        }
    }

    operator fun invoke(
        value: Double,
        from: ConversionUnit,
        to: ConversionUnit,
        fixedDecimals: Int? = null,
        locale: Locale = Locale.getDefault()
    ): String {
        if (from.isTemperature && isBelowAbsoluteZero(value, from)) return ""
        if (!from.isTemperature || !to.isTemperature) {
            val fromFactor = from.factorToBase
            val toFactor = to.factorToBase
            if (fromFactor == null || toFactor == null ||
                !fromFactor.isFinite() || !toFactor.isFinite() ||
                fromFactor <= 0.0 || toFactor <= 0.0
            ) {
                return ""
            }
        }
        if (from.symbol == to.symbol) return formatDouble(value, fixedDecimals, locale, IDENTITY_SIGNIFICANT_DIGITS)

        if (from.isTemperature && to.isTemperature) {
            val celsius = when (from.symbol) {
                "°C" -> value
                "°F" -> (value - 32.0) * 5.0 / 9.0
                "K" -> value - 273.15
                else -> value
            }
            val converted = when (to.symbol) {
                "°C" -> celsius
                "°F" -> celsius * 9.0 / 5.0 + 32.0
                "K" -> celsius + 273.15
                else -> celsius
            }
            return formatDouble(converted, fixedDecimals, locale)
        }

        if (value == 0.0) {
            return formatBigDecimal(BigDecimal.ZERO, fixedDecimals, locale)
        }

        val fromFactor = from.factorToBase ?: return ""
        val toFactor = to.factorToBase ?: return ""
        val baseValue = BigDecimal.valueOf(value)
            .multiply(BigDecimal.valueOf(fromFactor), mathContext)
        val result = baseValue.divide(BigDecimal.valueOf(toFactor), mathContext)
        return formatBigDecimal(result, fixedDecimals, locale)
    }

    private fun formatDouble(
        value: Double,
        fixedDecimals: Int?,
        locale: Locale,
        significantDigits: Int = RESULT_SIGNIFICANT_DIGITS
    ): String {
        if (!value.isFinite()) return ""
        val cleaned = if (abs(value) < 1e-12) 0.0 else value
        return formatBigDecimal(BigDecimal.valueOf(cleaned), fixedDecimals, locale, significantDigits)
    }

    private fun formatBigDecimal(
        value: BigDecimal,
        fixedDecimals: Int?,
        locale: Locale,
        significantDigits: Int = RESULT_SIGNIFICANT_DIGITS
    ): String {
        val numberFormat = NumberFormat.getNumberInstance(locale).apply {
            roundingMode = RoundingMode.HALF_UP
            isGroupingUsed = fixedDecimals != null
        }
        if (fixedDecimals != null) {
            numberFormat.minimumFractionDigits = fixedDecimals
            numberFormat.maximumFractionDigits = fixedDecimals
            return numberFormat.format(value.setScale(fixedDecimals, RoundingMode.HALF_UP))
        }
        if (value.compareTo(BigDecimal.ZERO) == 0) {
            numberFormat.minimumFractionDigits = 0
            numberFormat.maximumFractionDigits = 0
            return numberFormat.format(0)
        }
        val absVal = value.abs()
        if (absVal >= BigDecimal("1E11") || (absVal > BigDecimal.ZERO && absVal < BigDecimal("1E-6"))) {
            return formatScientific(value, maxDecimals = 6, locale = locale)
        }
        // Cifras significativas (no decimales fijos) para no perder precisión en magnitudes pequeñas
        // (p. ej. 1 m -> mi = 0.0006213712 y no 0.000621).
        val rounded = value.round(MathContext(significantDigits, RoundingMode.HALF_UP)).stripTrailingZeros()
        numberFormat.minimumFractionDigits = 0
        numberFormat.maximumFractionDigits = maxOf(0, rounded.scale())
        return numberFormat.format(rounded)
    }

    private fun formatScientific(value: BigDecimal, maxDecimals: Int, locale: Locale): String {
        val rounded = value.round(MathContext(maxDecimals + 1, RoundingMode.HALF_UP))
        if (rounded.compareTo(BigDecimal.ZERO) == 0) return "0"
        val exponent = rounded.precision().toLong() - rounded.scale().toLong() - 1L
        val mantissa = BigDecimal(rounded.unscaledValue(), rounded.precision() - 1).stripTrailingZeros()
        val decimalSeparator = DecimalFormatSymbols.getInstance(locale).decimalSeparator
        val mantissaText = if (mantissa.compareTo(BigDecimal.ZERO) == 0) {
            "0"
        } else {
            mantissa.toPlainString().replace('.', decimalSeparator)
        }
        val sign = if (exponent >= 0L) "+" else ""
        return "${mantissaText}E${sign}$exponent"
    }

    private companion object {
        /** Cifras significativas mostradas en una conversión entre unidades distintas. */
        const val RESULT_SIGNIFICANT_DIGITS = 7

        /** Si la unidad origen y destino coinciden, se respeta el valor escrito por el usuario. */
        const val IDENTITY_SIGNIFICANT_DIGITS = 15

        const val ABSOLUTE_ZERO_CELSIUS = -273.15
        const val ABSOLUTE_ZERO_FAHRENHEIT = -459.67
        const val ABSOLUTE_ZERO_EPSILON = 1e-9
    }
}
