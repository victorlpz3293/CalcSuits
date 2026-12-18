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
import java.math.BigInteger
import java.math.MathContext
import java.util.ArrayDeque
import kotlin.math.E
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.asin
import kotlin.math.atan
import kotlin.math.cos
import kotlin.math.cosh
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.log10
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sinh
import kotlin.math.sqrt
import kotlin.math.tan
import kotlin.math.tanh

/**
 * Safe deterministic evaluator for arithmetic and scientific expressions.
 * Supports operator precedence, right-associative exponentiation, implicit multiplication,
 * constants (pi/π, e), factorial, modulo, and configurable DEG/RAD trigonometry.
 */
class MathExpressionEvaluator(
    private val mathContext: MathContext,
    private val useRadians: Boolean = false
) {
    private val functions = setOf(
        "sin", "cos", "tan",
        "asin", "acos", "atan",
        "sinh", "cosh", "tanh",
        "log", "ln", "sqrt", "abs", "exp", "fact"
    )
    private val precedence = mapOf(
        "+" to 1,
        "-" to 1,
        "*" to 2,
        "/" to 2,
        "mod" to 2,
        "u-" to 3,
        "^" to 4
    )
    private val rightAssociative = setOf("^", "u-")

    private data class EvalValue(
        val value: BigDecimal,
        val isPercent: Boolean = false
    )

    fun evaluate(expression: String): BigDecimal = evaluateInternal(expression, variableX = null)

    fun evaluate(expression: String, x: Double): BigDecimal = evaluateInternal(expression, variableX = x)

    private fun evaluateInternal(expression: String, variableX: Double?): BigDecimal {
        if (expression.isBlank()) {
            throw MathEvaluationException(MathError.EmptyExpression, "Expression is empty")
        }
        val normalized = expression
            .replace("×", "*")
            .replace("·", "*")
            .replace("÷", "/")
            .replace("−", "-")
            .replace("π", "pi")
            .replace("√", "sqrt")
            .replace("²", "^2")
        val rawTokens = tokenize(normalized, variableX)
        if (rawTokens.isEmpty()) {
            throw MathEvaluationException(MathError.NoValidTokens, "Expression contains no valid tokens")
        }
        val tokens = insertImplicitMultiplication(rawTokens)
        return evaluateRpn(shuntingYard(tokens))
    }

    private fun tokenize(expression: String, variableX: Double?): List<String> {
        val tokens = mutableListOf<String>()
        var i = 0
        while (i < expression.length) {
            val c = expression[i]
            when {
                c.isWhitespace() -> i++
                c.isDigit() || c == '.' -> {
                    val start = i
                    var dots = 0
                    while (i < expression.length && (expression[i].isDigit() || expression[i] == '.')) {
                        if (expression[i] == '.') dots++
                        i++
                    }
                    if (i < expression.length && (expression[i] == 'e' || expression[i] == 'E')) {
                        val nextIdx = i + 1
                        val hasExpDigits = if (nextIdx < expression.length && (expression[nextIdx] == '+' || expression[nextIdx] == '-')) {
                            nextIdx + 1 < expression.length && expression[nextIdx + 1].isDigit()
                        } else {
                            nextIdx < expression.length && expression[nextIdx].isDigit()
                        }
                        if (hasExpDigits) {
                            i++
                            if (i < expression.length && (expression[i] == '+' || expression[i] == '-')) i++
                            while (i < expression.length && expression[i].isDigit()) i++
                        }
                    }
                    if (dots > 1) {
                        throw MathEvaluationException(MathError.InvalidDecimal, "Invalid decimal number")
                    }
                    val number = expression.substring(start, i)
                    if (number == "." || number.toBigDecimalOrNull() == null) {
                        throw MathEvaluationException(MathError.InvalidNumber, "Invalid number")
                    }
                    tokens.add(number)
                }
                c.isLetter() -> {
                    val start = i
                    while (i < expression.length && expression[i].isLetter()) i++
                    val word = expression.substring(start, i).lowercase()
                    when {
                        word == "x" && variableX != null -> tokens.add(variableX.toString())
                        word == "pi" -> tokens.add(PI.toString())
                        word == "e" -> tokens.add(E.toString())
                        word == "mod" -> tokens.add("mod")
                        word in functions -> tokens.add(word)
                        else -> throw MathEvaluationException(
                            MathError.UnknownIdentifier(word),
                            "Unknown function or identifier: $word"
                        )
                    }
                }
                c == '!' -> {
                    if (tokens.isEmpty() || !tokens.last().endsValue()) {
                        throw MathEvaluationException(MathError.MissingOperand("!"), "Missing operand for !")
                    }
                    tokens.add("!")
                    i++
                }
                c == '%' -> {
                    if (tokens.isEmpty() || !tokens.last().endsValue()) {
                        throw MathEvaluationException(MathError.MissingOperand("%"), "Missing operand for %")
                    }
                    var lookahead = i + 1
                    while (lookahead < expression.length && expression[lookahead].isWhitespace()) {
                        lookahead++
                    }
                    val nextChar = expression.getOrNull(lookahead)
                    val isBinaryModulo = nextChar != null && (
                        nextChar.isDigit() ||
                            nextChar == '.' ||
                            nextChar.isLetter() ||
                            nextChar == '('
                        )
                    tokens.add(if (isBinaryModulo) "mod" else PERCENT_POSTFIX)
                    i++
                }
                c in "+-*/^()" -> {
                    if (c == '-' && (tokens.isEmpty() || tokens.last() == "(" || tokens.last() in precedence)) {
                        tokens.add("u-")
                    } else if (c == '+' && (tokens.isEmpty() || tokens.last() == "(" || tokens.last() in precedence)) {
                        // Unary plus is a no-op
                    } else {
                        tokens.add(c.toString())
                    }
                    i++
                }
                else -> throw MathEvaluationException(
                    MathError.InvalidCharacter(c.toString()),
                    "Invalid character: $c"
                )
            }
        }
        return tokens
    }

    private fun insertImplicitMultiplication(tokens: List<String>): List<String> {
        if (tokens.size < 2) return tokens
        val result = mutableListOf<String>()
        for (idx in tokens.indices) {
            val current = tokens[idx]
            if (idx > 0) {
                val prev = tokens[idx - 1]
                val prevIsValue = prev.endsValue()
                val currentStartsValue = current.isNumber() || current == "(" || current in functions
                if (prevIsValue && currentStartsValue) {
                    result.add("*")
                }
            }
            result.add(current)
        }
        return result
    }

    private fun shuntingYard(tokens: List<String>): List<String> {
        val output = mutableListOf<String>()
        val operators = ArrayDeque<String>()
        var openParentheses = 0
        for (token in tokens) {
            when {
                token.isNumber() -> output.add(token)
                token == "!" -> output.add("fact")
                token == PERCENT_POSTFIX -> output.add(PERCENT_POSTFIX)
                token in functions -> operators.addLast(token)
                token == "(" -> {
                    operators.addLast(token)
                    openParentheses++
                }
                token == ")" -> {
                    if (openParentheses <= 0) {
                        throw MathEvaluationException(MathError.UnbalancedParentheses, "Unbalanced parentheses")
                    }
                    while (operators.isNotEmpty() && operators.peekLast() != "(") {
                        output.add(operators.removeLast())
                    }
                    if (operators.isEmpty()) {
                        throw MathEvaluationException(MathError.UnbalancedParentheses, "Unbalanced parentheses")
                    }
                    operators.removeLast()
                    openParentheses--
                    if (operators.isNotEmpty() && operators.peekLast() in functions) {
                        output.add(operators.removeLast())
                    }
                }
                token == "u-" -> {
                    operators.addLast(token)
                }
                token in precedence -> {
                    while (operators.isNotEmpty() && operators.peekLast() != "(") {
                        val top = operators.peekLast()
                        if (top in functions) {
                            output.add(operators.removeLast())
                        } else if (top in precedence) {
                            val topPrec = precedence.getValue(top)
                            val curPrec = precedence.getValue(token)
                            val shouldPop = if (token in rightAssociative) topPrec > curPrec else topPrec >= curPrec
                            if (shouldPop) output.add(operators.removeLast()) else break
                        } else break
                    }
                    operators.addLast(token)
                }
                else -> throw MathEvaluationException(
                    MathError.UnknownOperator(token),
                    "Unknown function or operator: $token"
                )
            }
        }
        if (openParentheses != 0) {
            throw MathEvaluationException(MathError.UnbalancedParentheses, "Unbalanced parentheses")
        }
        while (operators.isNotEmpty()) {
            val op = operators.removeLast()
            if (op == "(") {
                throw MathEvaluationException(MathError.UnbalancedParentheses, "Unbalanced parentheses")
            }
            output.add(op)
        }
        return output
    }

    private fun evaluateRpn(rpn: List<String>): BigDecimal {
        val stack = ArrayDeque<EvalValue>()
        for (token in rpn) {
            when {
                token.isNumber() -> stack.addLast(EvalValue(token.toBigDecimal()))
                token == PERCENT_POSTFIX -> {
                    if (stack.isEmpty()) {
                        throw MathEvaluationException(MathError.MissingOperand("%"), "Missing operand for %")
                    }
                    val top = stack.removeLast()
                    stack.addLast(EvalValue(top.value.divide(HUNDRED, mathContext), isPercent = true))
                }
                token == "u-" -> {
                    if (stack.isEmpty()) {
                        throw MathEvaluationException(MathError.MissingNegationOperand, "Missing operand for negation")
                    }
                    val top = stack.removeLast()
                    stack.addLast(EvalValue(top.value.negate(mathContext), isPercent = top.isPercent))
                }
                token == "fact" -> {
                    if (stack.isEmpty()) {
                        throw MathEvaluationException(MathError.MissingOperand(token), "Missing operand for $token")
                    }
                    val x = stack.removeLast().value
                    stack.addLast(EvalValue(evaluateFactorial(x)))
                }
                token in functions -> {
                    if (stack.isEmpty()) {
                        throw MathEvaluationException(MathError.MissingOperand(token), "Missing operand for $token")
                    }
                    val x = stack.removeLast().value.toDouble()
                    val result = evaluateFunction(token, x)
                    if (!result.isFinite()) {
                        throw MathArithmeticException(MathError.UndefinedResult, "Undefined result")
                    }
                    val cleaned = if (abs(result) < 1e-13) 0.0 else result
                    stack.addLast(EvalValue(cleaned.toBigDecimal(mathContext)))
                }
                token in precedence -> {
                    if (stack.size < 2) {
                        throw MathEvaluationException(MathError.MissingOperands(token), "Missing operands for $token")
                    }
                    val b = stack.removeLast()
                    val a = stack.removeLast()
                    val result = when (token) {
                        "+" -> if (b.isPercent) {
                            a.value.add(a.value.multiply(b.value, mathContext), mathContext)
                        } else {
                            a.value.add(b.value, mathContext)
                        }
                        "-" -> if (b.isPercent) {
                            a.value.subtract(a.value.multiply(b.value, mathContext), mathContext)
                        } else {
                            a.value.subtract(b.value, mathContext)
                        }
                        "*" -> a.value.multiply(b.value, mathContext)
                        "/" -> {
                            if (b.value.compareTo(BigDecimal.ZERO) == 0) {
                                throw MathArithmeticException(MathError.DivisionByZero, "Division by zero")
                            }
                            a.value.divide(b.value, mathContext)
                        }
                        "mod" -> {
                            if (b.value.compareTo(BigDecimal.ZERO) == 0) {
                                throw MathArithmeticException(MathError.ModuloByZero, "Modulo by zero")
                            }
                            a.value.remainder(b.value, mathContext)
                        }
                        "^" -> evaluatePower(a.value, b.value)
                        else -> throw MathEvaluationException(MathError.UnsupportedOperator, "Unsupported operator")
                    }
                    stack.addLast(EvalValue(result))
                }
                else -> throw MathEvaluationException(MathError.UnknownToken(token), "Unknown token: $token")
            }
        }
        if (stack.size != 1) {
            throw MathEvaluationException(MathError.IncompleteExpression, "Incomplete expression")
        }
        return stack.removeLast().value
    }

    private fun evaluatePower(base: BigDecimal, exponent: BigDecimal): BigDecimal {
        val doubleValue = base.toDouble().pow(exponent.toDouble())
        if (!doubleValue.isFinite()) {
            throw MathArithmeticException(MathError.UndefinedResult, "Undefined result")
        }
        val strippedExp = exponent.stripTrailingZeros()
        if (strippedExp.scale() <= 0) {
            val expInt = runCatching { strippedExp.intValueExact() }.getOrNull()
            if (expInt != null && expInt in 0..999) {
                return base.pow(expInt, mathContext)
            }
        }
        return doubleValue.toBigDecimal(mathContext)
    }

    private fun evaluateFactorial(value: BigDecimal): BigDecimal {
        val stripped = value.stripTrailingZeros()
        if (stripped.scale() > 0 || stripped < BigDecimal.ZERO || stripped > MAX_FACTORIAL_BD) {
            throw MathEvaluationException(
                MathError.FactorialRange,
                "Factorial requires an integer between 0 and $MAX_FACTORIAL"
            )
        }
        val n = stripped.intValueExact()
        return BigDecimal(computeFactorial(n))
    }

    private fun computeFactorial(n: Int): BigInteger {
        if (n <= 1) return BigInteger.ONE
        return productRange(2, n)
    }

    private fun productRange(lo: Int, hi: Int): BigInteger {
        if (lo > hi) return BigInteger.ONE
        if (lo == hi) return BigInteger.valueOf(lo.toLong())
        if (hi - lo == 1) return BigInteger.valueOf(lo.toLong() * hi.toLong())
        val mid = lo + (hi - lo) / 2
        return productRange(lo, mid).multiply(productRange(mid + 1, hi))
    }

    private fun evaluateFunction(fn: String, x: Double): Double {
        val angle = if (useRadians) x else Math.toRadians(x)
        return when (fn) {
            "sin" -> sin(angle)
            "cos" -> cos(angle)
            "tan" -> {
                if (!useRadians) {
                    val mod = ((x % 180.0) + 180.0) % 180.0
                    if (abs(mod - 90.0) <= 1e-9) {
                        throw MathArithmeticException(
                            MathError.UndefinedTangentAtDegrees(x.toString()),
                            "Undefined tangent at $x°"
                        )
                    }
                } else if (abs(cos(angle)) <= 1e-12) {
                    throw MathArithmeticException(MathError.UndefinedTangent, "Undefined tangent")
                }
                tan(angle)
            }
            "asin" -> {
                if (x !in -1.0..1.0) {
                    throw MathEvaluationException(MathError.DomainFnMinusOneOne("asin"), "asin domain: [-1, 1]")
                }
                val r = asin(x)
                if (useRadians) r else Math.toDegrees(r)
            }
            "acos" -> {
                if (x !in -1.0..1.0) {
                    throw MathEvaluationException(MathError.DomainFnMinusOneOne("acos"), "acos domain: [-1, 1]")
                }
                val r = acos(x)
                if (useRadians) r else Math.toDegrees(r)
            }
            "atan" -> {
                val r = atan(x)
                if (useRadians) r else Math.toDegrees(r)
            }
            "sinh" -> sinh(x)
            "cosh" -> cosh(x)
            "tanh" -> tanh(x)
            "log" -> {
                if (x <= 0.0) {
                    throw MathEvaluationException(MathError.LogPositive, "Logarithm requires a positive value")
                }
                log10(x)
            }
            "ln" -> {
                if (x <= 0.0) {
                    throw MathEvaluationException(MathError.LnPositive, "Natural logarithm requires a positive value")
                }
                ln(x)
            }
            "sqrt" -> {
                if (x < 0.0) {
                    throw MathEvaluationException(MathError.NegativeRoot, "Negative square root")
                }
                sqrt(x)
            }
            "abs" -> abs(x)
            "exp" -> exp(x)
            else -> throw MathEvaluationException(MathError.UnsupportedFunction(fn), "Unsupported function: $fn")
        }
    }

    private fun String.isNumber(): Boolean = toBigDecimalOrNull() != null

    private fun String.endsValue(): Boolean =
        isNumber() || this == ")" || this == "!" || this == PERCENT_POSTFIX

    companion object {
        const val MAX_FACTORIAL = 3248
        private val MAX_FACTORIAL_BD: BigDecimal = BigDecimal.valueOf(MAX_FACTORIAL.toLong())
        private const val PERCENT_POSTFIX = "%p"
        private val HUNDRED: BigDecimal = BigDecimal("100")
    }
}
