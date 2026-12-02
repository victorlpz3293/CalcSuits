package com.calcsuits.features.ai.domain

import com.calcsuits.domain.usecase.MathExpressionEvaluator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.math.MathContext
import java.math.RoundingMode

class MathIrNormalizerTest {

    private val degEvaluator = MathExpressionEvaluator(MathContext(14, RoundingMode.HALF_UP), useRadians = false)
    private val radEvaluator = MathExpressionEvaluator(MathContext(14, RoundingMode.HALF_UP), useRadians = true)

    @Test
    fun unaryMinusPowerPrecedenceMatchesMathConventionAndEvaluator() {
        val negPower = MathIrNormalizer.normalize("-2^2")
        assertTrue(negPower.ok)
        assertEquals("-(2^2)", negPower.normalized)
        assertEquals(-4.0, degEvaluator.evaluate(negPower.normalized).toDouble(), 1e-9)

        val parenNegPower = MathIrNormalizer.normalize("(-2)^2")
        assertTrue(parenNegPower.ok)
        assertEquals("(-2)^2", parenNegPower.normalized)
        assertEquals(4.0, degEvaluator.evaluate(parenNegPower.normalized).toDouble(), 1e-9)

        val rightAssocPower = MathIrNormalizer.normalize("2^{3^{2}}")
        assertTrue(rightAssocPower.ok)
        assertEquals("2^(3^2)", rightAssocPower.normalized)
        assertEquals(512.0, degEvaluator.evaluate(rightAssocPower.normalized).toDouble(), 1e-9)
    }

    @Test
    fun normalizesLatexFractionsRootsAndTrigIntoValidCalcSuitsSyntax() {
        val frac = MathIrNormalizer.normalize("""\[\frac{3x+2}{5}\]""")
        assertTrue(frac.ok)
        assertEquals(MathExpressionKind.GRAPHABLE_FUNCTION_OF_X, frac.kind)
        assertEquals("(3 * x + 2) / 5", frac.normalized)
        assertEquals(2.2, degEvaluator.evaluate(frac.normalized, 3.0).toDouble(), 1e-9)

        val root = MathIrNormalizer.normalize("""\sqrt{25+144}""")
        assertTrue(root.ok)
        assertEquals(MathExpressionKind.NUMERIC_EVALUABLE, root.kind)
        assertEquals("sqrt(25 + 144)", root.normalized)
        assertEquals(13.0, degEvaluator.evaluate(root.normalized).toDouble(), 1e-9)

        val trig = MathIrNormalizer.normalize("""\sin(30)+\cos(60)""")
        assertTrue(trig.ok)
        assertEquals("sin(30) + cos(60)", trig.normalized)
        assertEquals(1.0, degEvaluator.evaluate(trig.normalized).toDouble(), 1e-9)
        // Verify RAD differs from DEG on the exact same normalized expression
        val radVal = radEvaluator.evaluate(trig.normalized).toDouble()
        assertFalse(kotlin.math.abs(radVal - 1.0) < 1e-3)
    }

    @Test
    fun normalizesDarkModeOcrCaretLatexVariantCleanly() {
        val ocrDarkMode = MathIrNormalizer.normalize("""\[x^{ \wedge}2-5x+6=0\]""")
        assertTrue(ocrDarkMode.ok)
        assertEquals(MathExpressionKind.EQUATION_IN_X, ocrDarkMode.kind)
        assertEquals("x^2 - 5 * x + 6 = 0", ocrDarkMode.normalized)
    }

    @Test
    fun classifiesPercentagesAndMultiVariableExpressionsCorrectly() {
        val pct = MathIrNormalizer.normalize("""15\% \text{ de } 250""")
        assertTrue(pct.ok)
        assertEquals(MathExpressionKind.PERCENTAGE_OF, pct.kind)
        assertEquals(SolverCompatibility.COMPATIBLE, pct.compatibility)
        assertTrue(pct.isSolverCompatible)
        assertEquals("15% de 250", pct.normalized)

        val symbolicPct = MathIrNormalizer.normalize("""15\% \text{ de } x""")
        assertTrue(symbolicPct.ok)
        assertEquals(MathExpressionKind.UNSUPPORTED_VARIABLES, symbolicPct.kind)
        assertEquals(SolverCompatibility.SYMBOLIC_UNSUPPORTED, symbolicPct.compatibility)
        assertFalse(symbolicPct.isSolverCompatible)

        val multiVarEq = MathIrNormalizer.normalize("""\[2x^{2}+3y=0\]""")
        assertTrue(multiVarEq.ok)
        assertEquals(MathExpressionKind.UNSUPPORTED_EQUATION, multiVarEq.kind)
        assertEquals(SolverCompatibility.SYMBOLIC_UNSUPPORTED, multiVarEq.compatibility)
        assertFalse(multiVarEq.isSolverCompatible)
        assertEquals(listOf("x", "y"), multiVarEq.variables)

        val multiVarExpr = MathIrNormalizer.normalize("""2x + 3y""")
        assertTrue(multiVarExpr.ok)
        assertEquals(MathExpressionKind.UNSUPPORTED_VARIABLES, multiVarExpr.kind)
        assertEquals(SolverCompatibility.SYMBOLIC_UNSUPPORTED, multiVarExpr.compatibility)
        assertFalse(multiVarExpr.isSolverCompatible)
        assertEquals(listOf("x", "y"), multiVarExpr.variables)
    }

    @Test
    fun case1UnderlinePresentationMacroAndMultivariablePolynomial() {
        val res = MathIrNormalizer.normalize("""\underline{x^{4}-3x^{3}y+2x^{2}y^{2}+xy^{3}}""")
        assertTrue("Expected valid symbolic parse, got error=${res.error}", res.ok)
        assertEquals("x^4 - 3 * x^3 * y + 2 * x^2 * y^2 + x * y^3", res.normalized)
        assertEquals(listOf("x", "y"), res.variables)
        assertEquals(MathExpressionKind.UNSUPPORTED_VARIABLES, res.kind)
        assertEquals(SolverCompatibility.SYMBOLIC_UNSUPPORTED, res.compatibility)
        assertFalse(res.isSolverCompatible)

        // Round-trip idempotency (simulates editing/re-validating in OCR confirmation box)
        val roundTrip = MathIrNormalizer.normalize(res.normalized)
        assertTrue(roundTrip.ok)
        assertEquals(res.normalized, roundTrip.normalized)
        assertEquals(res.variables, roundTrip.variables)
        assertEquals(SolverCompatibility.SYMBOLIC_UNSUPPORTED, roundTrip.compatibility)

        // Presentation macros wrapping engine-compatible expressions remain COMPATIBLE
        val underlineEq = MathIrNormalizer.normalize("""\underline{x^{2}-5x+6=0}""")
        assertTrue(underlineEq.ok)
        assertEquals("x^2 - 5 * x + 6 = 0", underlineEq.normalized)
        assertEquals(MathExpressionKind.EQUATION_IN_X, underlineEq.kind)
        assertEquals(SolverCompatibility.COMPATIBLE, underlineEq.compatibility)

        val boxedEq = MathIrNormalizer.normalize("""\boxed{3x + 7 = 22}""")
        assertTrue(boxedEq.ok)
        assertEquals("3 * x + 7 = 22", boxedEq.normalized)
        assertEquals(SolverCompatibility.COMPATIBLE, boxedEq.compatibility)

        // Semantically meaningful accents must NOT be silently stripped
        val overline = MathIrNormalizer.normalize("""\overline{x} + 1""")
        assertFalse(overline.ok)
        assertEquals(SolverCompatibility.SYNTAX_ERROR, overline.compatibility)
        assertTrue(overline.error?.contains("UNKNOWN_MACRO") == true)
    }

    @Test
    fun case2LatexSubscriptsPreserveVariableIdentityAndClassifySymbolicFormula() {
        val res = MathIrNormalizer.normalize("""d = \left(0.5v_{t}-0.5v_{p}\right)t""")
        assertTrue("Expected valid symbolic parse, got error=${res.error}", res.ok)
        assertEquals("d = (0.5 * v_t - 0.5 * v_p) * t", res.normalized)
        assertEquals(listOf("d", "v_t", "v_p", "t"), res.variables)
        assertEquals(MathExpressionKind.UNSUPPORTED_EQUATION, res.kind)
        assertEquals(SolverCompatibility.SYMBOLIC_UNSUPPORTED, res.compatibility)
        assertFalse(res.isSolverCompatible)

        // Subscripts must never turn into multiplication (v * t) or disappear
        assertFalse(res.normalized.contains("v * t"))
        assertFalse(res.normalized.contains("v * p"))

        // Round-trip idempotency
        val roundTrip = MathIrNormalizer.normalize(res.normalized)
        assertTrue(roundTrip.ok)
        assertEquals(res.normalized, roundTrip.normalized)
        assertEquals(res.variables, roundTrip.variables)
        assertEquals(SolverCompatibility.SYMBOLIC_UNSUPPORTED, roundTrip.compatibility)
    }

    @Test
    fun recognizesMultiCharAndIndexedSubscriptsWithIdempotentRoundTrip() {
        val aMax = MathIrNormalizer.normalize("""a_{max} = \frac{v_{t}-v_{0}}{t}""")
        assertTrue("Error: ${aMax.error}", aMax.ok)
        assertEquals("a_max = (v_t - v_0) / t", aMax.normalized)
        assertEquals(listOf("a_max", "v_t", "v_0", "t"), aMax.variables)
        assertEquals(SolverCompatibility.SYMBOLIC_UNSUPPORTED, aMax.compatibility)
        assertEquals(aMax.normalized, MathIrNormalizer.normalize(aMax.normalized).normalized)

        val aMathRm = MathIrNormalizer.normalize("""a_{\mathrm{max}} + x_1""")
        assertTrue("Error: ${aMathRm.error}", aMathRm.ok)
        assertEquals("a_max + x_1", aMathRm.normalized)
        assertEquals(listOf("a_max", "x_1"), aMathRm.variables)

        // x_1 is NOT the free variable x -> must not pretend to solve as equation in x
        val xSubEq = MathIrNormalizer.normalize("""x_1 + 2 = 5""")
        assertTrue(xSubEq.ok)
        assertEquals("x_1 + 2 = 5", xSubEq.normalized)
        assertEquals(listOf("x_1"), xSubEq.variables)
        assertEquals(MathExpressionKind.UNSUPPORTED_EQUATION, xSubEq.kind)
        assertEquals(SolverCompatibility.SYMBOLIC_UNSUPPORTED, xSubEq.compatibility)

        // Superscript and subscript on the same variable (both orders)
        val subThenSup = MathIrNormalizer.normalize("""v_{t}^{2} + v^{2}_{p}""")
        assertTrue("Error: ${subThenSup.error}", subThenSup.ok)
        assertEquals("v_t^2 + v_p^2", subThenSup.normalized)
        assertEquals(listOf("v_t", "v_p"), subThenSup.variables)

        // Implicit product before subscripted variable: xy_{1} -> x * y_1
        val implicitSub = MathIrNormalizer.normalize("""xy_{1}""")
        assertTrue("Error: ${implicitSub.error}", implicitSub.ok)
        assertEquals("x * y_1", implicitSub.normalized)
        assertEquals(listOf("x", "y_1"), implicitSub.variables)

        // Braced compound subscripts preserved intact
        val matrixElem = MathIrNormalizer.normalize("""a_{i,j} + x_{n+1}""")
        assertTrue("Error: ${matrixElem.error}", matrixElem.ok)
        assertEquals("a_{i,j} + x_{n+1}", matrixElem.normalized)
        assertEquals(listOf("a_{i,j}", "x_{n+1}"), matrixElem.variables)
        assertEquals(matrixElem.normalized, MathIrNormalizer.normalize(matrixElem.normalized).normalized)
    }

    @Test
    fun rejectsMalformedSyntaxAndInvalidSubscriptsWithStructuredParseError() {
        val malformedCases = listOf(
            """\frac{1+}{""",
            """v_{}""",
            """v_{t""",
            """v_""",
            """v_ + 1""",
            """_1""",
            """v_{@}""",
            """log_{2}(x)""",
            """foo(2)""",
            """sec(x)""",
            """\unknownmacro{x}""",
            """2 + @""",
        )
        for (input in malformedCases) {
            val res = MathIrNormalizer.normalize(input)
            assertFalse("Expected SYNTAX_ERROR for '$input', but parsed as '${res.normalized}'", res.ok)
            assertEquals("Expected PARSE_ERROR for '$input'", MathExpressionKind.PARSE_ERROR, res.kind)
            assertEquals("Expected SYNTAX_ERROR for '$input'", SolverCompatibility.SYNTAX_ERROR, res.compatibility)
            assertFalse(res.isSolverCompatible)
        }
    }

    @Test
    fun visualPresentationMacrosStripOnlyVisualWrapping() {
        val underlineX2 = MathIrNormalizer.normalize("""\underline{x^2}""")
        assertTrue(underlineX2.ok)
        assertEquals("x^2", underlineX2.normalized)
        assertEquals(MathExpressionKind.GRAPHABLE_FUNCTION_OF_X, underlineX2.kind)
        assertEquals(SolverCompatibility.COMPATIBLE, underlineX2.compatibility)
        assertEquals(9.0, degEvaluator.evaluate(underlineX2.normalized, 3.0).toDouble(), 1e-9)

        val boxedXY = MathIrNormalizer.normalize("""\boxed{x+y}""")
        assertTrue(boxedXY.ok)
        assertEquals("x + y", boxedXY.normalized)
        assertEquals(listOf("x", "y"), boxedXY.variables)
        assertEquals(MathExpressionKind.UNSUPPORTED_VARIABLES, boxedXY.kind)
        assertEquals(SolverCompatibility.SYMBOLIC_UNSUPPORTED, boxedXY.compatibility)
        assertFalse(boxedXY.isSolverCompatible)
    }

    @Test
    fun operatorNamePreservesOperatorSemanticsWithoutInventingEquivalences() {
        // Unsupported localized operator \operatorname{sen}(x): keep operator meaning, never split or rewrite to sin(x)
        val sen = MathIrNormalizer.normalize("""\operatorname{sen}(x)""")
        assertTrue("Expected structured semantic AST, got error=${sen.error}", sen.ok)
        assertEquals("""\operatorname{sen}(x)""", sen.normalized)
        assertEquals(MathExpressionKind.UNSUPPORTED_SEMANTIC, sen.kind)
        assertEquals(SolverCompatibility.SYMBOLIC_UNSUPPORTED, sen.compatibility)
        assertFalse(sen.isSolverCompatible)
        assertFalse("Must not silently rewrite sen to sin", sen.normalized.contains("sin"))
        assertFalse("Must not split sen into product s * e * n", sen.normalized.contains("s * e * n"))
        assertEquals(listOf("x"), sen.variables)
        assertTrue(sen.warnings.contains("unsupported_operator:sen"))
        assertEquals(sen.normalized, MathIrNormalizer.normalize(sen.normalized).normalized)

        // Operator without parens: \operatorname{sen} x -> still operator, never s * e * n * x
        val senNoParen = MathIrNormalizer.normalize("""\operatorname{sen} x""")
        assertTrue(senNoParen.ok)
        assertEquals("""\operatorname{sen}(x)""", senNoParen.normalized)
        assertEquals(MathExpressionKind.UNSUPPORTED_SEMANTIC, senNoParen.kind)
        assertFalse(senNoParen.isSolverCompatible)

        // Exact supported operator: \operatorname{sin}(x) -> sin(x), COMPATIBLE
        val sinOp = MathIrNormalizer.normalize("""\operatorname{sin}(x)""")
        assertTrue(sinOp.ok)
        assertEquals("sin(x)", sinOp.normalized)
        assertEquals(MathExpressionKind.GRAPHABLE_FUNCTION_OF_X, sinOp.kind)
        assertEquals(SolverCompatibility.COMPATIBLE, sinOp.compatibility)
        assertEquals(0.5, degEvaluator.evaluate(sinOp.normalized, 30.0).toDouble(), 1e-9)
    }

    @Test
    fun semanticTextUnitAndVectorMacrosAreNotConvertedToVariables() {
        val textM = MathIrNormalizer.normalize("""\text{m}""")
        assertTrue(textM.ok)
        assertEquals("""\text{m}""", textM.normalized)
        assertTrue("Must not convert \\text{m} into math variable m", textM.variables.isEmpty())
        assertEquals(MathExpressionKind.UNSUPPORTED_SEMANTIC, textM.kind)
        assertEquals(SolverCompatibility.SYMBOLIC_UNSUPPORTED, textM.compatibility)
        assertFalse(textM.isSolverCompatible)
        assertEquals(textM.normalized, MathIrNormalizer.normalize(textM.normalized).normalized)

        val mboxKg = MathIrNormalizer.normalize("""\mbox{kg}""")
        assertTrue(mboxKg.ok)
        assertEquals("""\mbox{kg}""", mboxKg.normalized)
        assertTrue("Must not convert \\mbox{kg} into variables k, g", mboxKg.variables.isEmpty())
        assertEquals(MathExpressionKind.UNSUPPORTED_SEMANTIC, mboxKg.kind)
        assertEquals(SolverCompatibility.SYMBOLIC_UNSUPPORTED, mboxKg.compatibility)
        assertFalse(mboxKg.isSolverCompatible)
        assertEquals(mboxKg.normalized, MathIrNormalizer.normalize(mboxKg.normalized).normalized)

        val quantityUnit = MathIrNormalizer.normalize("""5 \text{ m} + 10 \mbox{ kg}""")
        assertTrue("Error: ${quantityUnit.error}", quantityUnit.ok)
        assertEquals("""5 \text{m} + 10 \mbox{kg}""", quantityUnit.normalized)
        assertTrue(quantityUnit.variables.isEmpty())
        assertEquals(MathExpressionKind.UNSUPPORTED_SEMANTIC, quantityUnit.kind)
        assertFalse(quantityUnit.isSolverCompatible)

        val boldVec = MathIrNormalizer.normalize("""\boldsymbol{v} + \bm{a}""")
        assertTrue("Error: ${boldVec.error}", boldVec.ok)
        assertEquals("""\boldsymbol{v} + \bm{a}""", boldVec.normalized)
        assertTrue(boldVec.variables.isEmpty())
        assertEquals(MathExpressionKind.UNSUPPORTED_SEMANTIC, boldVec.kind)
        assertFalse(boldVec.isSolverCompatible)
    }

    @Test
    fun coordinateImplicitProductsWorkWhileAmbiguousIdentifiersAreNeverSplit() {
        val xy = MathIrNormalizer.normalize("xy")
        assertTrue(xy.ok)
        assertEquals("x * y", xy.normalized)
        assertEquals(listOf("x", "y"), xy.variables)
        assertEquals(SolverCompatibility.SYMBOLIC_UNSUPPORTED, xy.compatibility)

        val x2y = MathIrNormalizer.normalize("x^2y")
        assertTrue(x2y.ok)
        assertEquals("x^2 * y", x2y.normalized)
        assertEquals(listOf("x", "y"), x2y.variables)
        assertEquals(SolverCompatibility.SYMBOLIC_UNSUPPORTED, x2y.compatibility)

        val xy3 = MathIrNormalizer.normalize("xy^3")
        assertTrue(xy3.ok)
        assertEquals("x * y^3", xy3.normalized)
        assertEquals(listOf("x", "y"), xy3.variables)
        assertEquals(SolverCompatibility.SYMBOLIC_UNSUPPORTED, xy3.compatibility)

        // Ambiguous / non-coordinate multi-letter identifiers MUST NOT be split
        val abc = MathIrNormalizer.normalize("abc")
        assertFalse("abc must not be silently split into a * b * c", abc.ok)
        assertEquals("abc", abc.normalized)
        assertEquals(MathExpressionKind.PARSE_ERROR, abc.kind)
        assertEquals(SolverCompatibility.SYNTAX_ERROR, abc.compatibility)
        assertFalse(abc.isSolverCompatible)

        val min = MathIrNormalizer.normalize("min")
        assertFalse("min must not be silently split into m * i * n", min.ok)
        assertEquals("min", min.normalized)
        assertEquals(MathExpressionKind.PARSE_ERROR, min.kind)
        assertEquals(SolverCompatibility.SYNTAX_ERROR, min.compatibility)
        assertFalse(min.isSolverCompatible)

        val abcSub = MathIrNormalizer.normalize("abc_{1}")
        assertFalse("abc_{1} must not be silently split", abcSub.ok)
        assertEquals(SolverCompatibility.SYNTAX_ERROR, abcSub.compatibility)
    }

    @Test
    fun semanticAccentsOverlineBarHatVecAreNeverStripped() {
        val accentCases = listOf(
            """\overline{x}""" to """\overline""",
            """\bar{x}""" to """\bar""",
            """\hat{u}""" to """\hat""",
            """\vec{v}""" to """\vec""",
        )
        for ((expr, expectedMacro) in accentCases) {
            val res = MathIrNormalizer.normalize(expr)
            assertFalse("Accent $expectedMacro must not be silently stripped in '$expr'", res.ok)
            assertEquals(MathExpressionKind.PARSE_ERROR, res.kind)
            assertEquals(SolverCompatibility.SYNTAX_ERROR, res.compatibility)
            assertFalse(res.isSolverCompatible)
            assertEquals(expr, res.cleaned)
            assertTrue(
                "Expected UNKNOWN_MACRO($expectedMacro) in error='${res.error}'",
                res.error?.contains("UNKNOWN_MACRO($expectedMacro)") == true,
            )
        }
    }
}
