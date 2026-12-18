package com.calcsuits.domain.usecase

import com.calcsuits.domain.model.converter.ConversionCategory
import com.calcsuits.domain.model.converter.ConversionUnit
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import kotlin.math.abs

class ConvertUnitsUseCaseTest {

    private lateinit var useCase: ConvertUnitsUseCase

    @Before
    fun setUp() {
        useCase = ConvertUnitsUseCase()
    }

    @Test
    fun lengthKmToMilesAndRoundTrip() {
        val km = unitOf(ConversionCategory.Length, "km")
        val mi = unitOf(ConversionCategory.Length, "mi")

        val milesFormatted = useCase(10.0, km, mi, locale = Locale.US)
        assertEquals("6.213712", milesFormatted)
        assertRelativeEquals(6.213712, milesFormatted.toDouble())

        val backToKm = useCase(milesFormatted.toDouble(), mi, km, locale = Locale.US)
        assertEquals("10", backToKm)
        assertRelativeEquals(10.0, backToKm.toDouble())
    }

    @Test
    fun massKgToPoundsAndRoundTrip() {
        val kg = unitOf(ConversionCategory.Mass, "kg")
        val lb = unitOf(ConversionCategory.Mass, "lb")

        val poundsFormatted = useCase(5.0, kg, lb, locale = Locale.US)
        assertEquals("11.02311", poundsFormatted)
        assertRelativeEquals(11.02311, poundsFormatted.toDouble())

        val backToKg = useCase(poundsFormatted.toDouble(), lb, kg, locale = Locale.US)
        assertEquals("4.999999", backToKg)
        assertRelativeEquals(4.999999, backToKg.toDouble())
    }

    @Test
    fun temperatureCelsiusFahrenheitKelvinAndRoundTrip() {
        val c = unitOf(ConversionCategory.Temperature, "°C")
        val f = unitOf(ConversionCategory.Temperature, "°F")
        val k = unitOf(ConversionCategory.Temperature, "K")

        assertEquals("32", useCase(0.0, c, f, locale = Locale.US))
        assertEquals("212", useCase(100.0, c, f, locale = Locale.US))
        assertEquals("-40", useCase(-40.0, c, f, locale = Locale.US))
        assertEquals("273.15", useCase(0.0, c, k, locale = Locale.US))

        val fFormatted = useCase(37.0, c, f, locale = Locale.US)
        assertEquals("98.6", fFormatted)
        assertEquals("37", useCase(fFormatted.toDouble(), f, c, locale = Locale.US))

        val kFormatted = useCase(fFormatted.toDouble(), f, k, locale = Locale.US)
        assertEquals("310.15", kFormatted)
        assertEquals("37", useCase(kFormatted.toDouble(), k, c, locale = Locale.US))
    }

    @Test
    fun areaHectareToSquareMetersAndRoundTrip() {
        val ha = unitOf(ConversionCategory.Area, "ha")
        val m2 = unitOf(ConversionCategory.Area, "m²")

        val sqMeters = useCase(2.5, ha, m2, locale = Locale.US)
        assertEquals("25000", sqMeters)

        val backToHa = useCase(sqMeters.toDouble(), m2, ha, locale = Locale.US)
        assertEquals("2.5", backToHa)
    }

    @Test
    fun volumeUsGallonsToLitersAndRoundTrip() {
        val gal = unitOf(ConversionCategory.Volume, "gal")
        val liter = unitOf(ConversionCategory.Volume, "L")

        val litersFormatted = useCase(1.0, gal, liter, locale = Locale.US)
        assertEquals("3.785412", litersFormatted)
        assertRelativeEquals(3.785412, litersFormatted.toDouble())

        val backToGal = useCase(litersFormatted.toDouble(), liter, gal, locale = Locale.US)
        assertEquals("1", backToGal)
    }

    @Test
    fun speedMetersPerSecondToKmPerHourAndRoundTrip() {
        val ms = unitOf(ConversionCategory.Speed, "m/s")
        val kmh = unitOf(ConversionCategory.Speed, "km/h")

        val kmPerHour = useCase(10.0, ms, kmh, locale = Locale.US)
        assertEquals("36", kmPerHour)

        val backToMs = useCase(kmPerHour.toDouble(), kmh, ms, locale = Locale.US)
        assertEquals("10", backToMs)
    }

    @Test
    fun dataDistinguishesDecimalSiAndBinaryIecUnitsAccurately() {
        val b = unitOf(ConversionCategory.Data, "B")
        val kb = unitOf(ConversionCategory.Data, "KB")
        val kib = unitOf(ConversionCategory.Data, "KiB")
        val mb = unitOf(ConversionCategory.Data, "MB")
        val mib = unitOf(ConversionCategory.Data, "MiB")
        val gb = unitOf(ConversionCategory.Data, "GB")
        val gib = unitOf(ConversionCategory.Data, "GiB")

        // SI decimal (base 1000)
        assertEquals("1000", useCase(1.0, kb, b, locale = Locale.US))
        assertEquals("2000", useCase(2.0, gb, mb, locale = Locale.US))
        assertEquals("2", useCase(2000.0, mb, gb, locale = Locale.US))

        // IEC binary (base 1024)
        assertEquals("1024", useCase(1.0, kib, b, locale = Locale.US))
        assertEquals("2048", useCase(2.0, gib, mib, locale = Locale.US))
        assertEquals("2", useCase(2048.0, mib, gib, locale = Locale.US))
    }

    @Test
    fun timeWeeksToDaysAndHoursToSecondsRoundTrip() {
        val wk = unitOf(ConversionCategory.Time, "wk")
        val day = unitOf(ConversionCategory.Time, "d")
        val hour = unitOf(ConversionCategory.Time, "h")
        val sec = unitOf(ConversionCategory.Time, "s")

        val days = useCase(3.0, wk, day, locale = Locale.US)
        assertEquals("21", days)
        assertEquals("3", useCase(days.toDouble(), day, wk, locale = Locale.US))

        val seconds = useCase(2.0, hour, sec, locale = Locale.US)
        assertEquals("7200", seconds)
        assertEquals("2", useCase(seconds.toDouble(), sec, hour, locale = Locale.US))
    }

    @Test
    fun currencyUnitsHaveUsdBaseAndNoHardcodedNonUsdFactors() {
        val usd = unitOf(ConversionCategory.Currency, "USD")
        assertEquals(1.0, usd.factorToBase!!, 0.0)

        val nonUsd = ConversionCategory.Currency.units.filter { it.symbol != "USD" }
        assertEquals(listOf("EUR", "NIO", "MXN", "CRC", "GBP"), nonUsd.map { it.symbol })
        nonUsd.forEach { unit ->
            assertEquals("Expected no hardcoded factor for ${unit.symbol}", null, unit.factorToBase)
            assertEquals("", useCase(100.0, usd, unit, fixedDecimals = 2, locale = Locale.US))
            assertEquals("", useCase(100.0, unit, usd, fixedDecimals = 2, locale = Locale.US))
            assertEquals("", useCase(100.0, unit, unit, fixedDecimals = 2, locale = Locale.US))
            assertEquals("", useCase(0.0, usd, unit, fixedDecimals = 2, locale = Locale.US))
        }
    }

    @Test
    fun currencyUsdToEurWithFixedDecimalsAndRoundTrip() {
        val usd = unitOf(ConversionCategory.Currency, "USD")
        val eur = unitOf(ConversionCategory.Currency, "EUR").copy(factorToBase = 1.0 / 0.90)
        val nio = unitOf(ConversionCategory.Currency, "NIO").copy(factorToBase = 1.0 / 36.50)
        val mxn = unitOf(ConversionCategory.Currency, "MXN").copy(factorToBase = 1.0 / 19.50)

        val eurFormatted = useCase(100.0, usd, eur, fixedDecimals = 2, locale = Locale.US)
        assertEquals("90.00", eurFormatted)

        val backToUsd = useCase(eurFormatted.toDouble(), eur, usd, fixedDecimals = 2, locale = Locale.US)
        assertEquals("100.00", backToUsd)

        val largeNioFormatted = useCase(1000.0, usd, nio, fixedDecimals = 2, locale = Locale.US)
        assertEquals("36,500.00", largeNioFormatted)

        val mxnFormatted = useCase(100.0, usd, mxn, fixedDecimals = 2, locale = Locale.US)
        assertEquals("1,950.00", mxnFormatted)
    }

    @Test
    fun categoryOrderMatchesPhase3SpecificationAndPreservesAllUnits() {
        assertEquals(
            listOf(
                ConversionCategory.Length,
                ConversionCategory.Mass,
                ConversionCategory.Area,
                ConversionCategory.Volume,
                ConversionCategory.Temperature,
                ConversionCategory.Speed,
                ConversionCategory.Time,
                ConversionCategory.Data,
                ConversionCategory.Currency
            ),
            ConversionCategory.all
        )
        assertEquals(9, ConversionCategory.all.size)
        ConversionCategory.all.forEach { category ->
            assert(category.units.size >= 3) { "Expected at least 3 units in ${category.key}" }
        }
    }

    @Test
    fun temperatureAbsoluteZeroAndCrossScaleInverseConversionsAreAccurate() {
        val c = unitOf(ConversionCategory.Temperature, "°C")
        val f = unitOf(ConversionCategory.Temperature, "°F")
        val k = unitOf(ConversionCategory.Temperature, "K")

        assertEquals("-273.15", useCase(0.0, k, c, locale = Locale.US))
        assertEquals("-459.67", useCase(0.0, k, f, locale = Locale.US))
        assertEquals("0", useCase(-459.67, f, k, locale = Locale.US))
        assertEquals("0", useCase(-273.15, c, k, locale = Locale.US))
    }

    @Test
    fun temperatureRejectsValuesBelowAbsoluteZero() {
        val c = unitOf(ConversionCategory.Temperature, "°C")
        val f = unitOf(ConversionCategory.Temperature, "°F")
        val k = unitOf(ConversionCategory.Temperature, "K")

        assertFalse(useCase.isBelowAbsoluteZero(-273.15, c))
        assertFalse(useCase.isBelowAbsoluteZero(-459.67, f))
        assertFalse(useCase.isBelowAbsoluteZero(0.0, k))

        assertTrue(useCase.isBelowAbsoluteZero(-273.16, c))
        assertTrue(useCase.isBelowAbsoluteZero(-459.68, f))
        assertTrue(useCase.isBelowAbsoluteZero(-0.01, k))

        assertEquals("", useCase(-273.16, c, k, locale = Locale.US))
        assertEquals("", useCase(-459.68, f, c, locale = Locale.US))
        assertEquals("", useCase(-0.01, k, c, locale = Locale.US))
        assertEquals("", useCase(-300.0, c, c, locale = Locale.US))
    }

    @Test
    fun identityZeroAndNonFiniteInputsBehaveSafely() {
        val m = unitOf(ConversionCategory.Length, "m")
        val km = unitOf(ConversionCategory.Length, "km")

        assertEquals("42.5", useCase(42.5, m, m, locale = Locale.US))
        assertEquals("0", useCase(0.0, m, km, locale = Locale.US))
        assertEquals("0.00", useCase(0.0, m, km, fixedDecimals = 2, locale = Locale.US))
        assertEquals("", useCase(Double.NaN, m, m, locale = Locale.US))
        assertEquals("", useCase(Double.POSITIVE_INFINITY, m, m, locale = Locale.US))
    }

    @Test
    fun smallResultsKeepSignificantDigits() {
        val m = unitOf(ConversionCategory.Length, "m")
        val mi = unitOf(ConversionCategory.Length, "mi")
        val inch = unitOf(ConversionCategory.Length, "in")
        val km = unitOf(ConversionCategory.Length, "km")

        assertEquals("0.0006213712", useCase(1.0, m, mi, locale = Locale.US))
        assertEquals("0.0000254", useCase(1.0, inch, km, locale = Locale.US))
        assertEquals("62.13712", useCase(100.0, km, mi, locale = Locale.US))
    }

    @Test
    fun exactFactorsForKnotsAndOunces() {
        val kn = unitOf(ConversionCategory.Speed, "kn")
        val kmh = unitOf(ConversionCategory.Speed, "km/h")
        assertEquals("1.852", useCase(1.0, kn, kmh, locale = Locale.US))

        val oz = unitOf(ConversionCategory.Mass, "oz")
        val g = unitOf(ConversionCategory.Mass, "g")
        assertEquals("28.34952", useCase(1.0, oz, g, locale = Locale.US))
    }

    private fun assertRelativeEquals(expected: Double, actual: Double, relTol: Double = 1e-9) {
        val delta = maxOf(1e-12, abs(expected) * relTol)
        assertEquals(expected, actual, delta)
    }

    private fun unitOf(category: ConversionCategory, symbol: String): ConversionUnit =
        category.units.first { it.symbol == symbol }
}
