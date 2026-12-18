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

package com.calcsuits.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.calcsuits.domain.repository.CalculatorRepository
import com.calcsuits.domain.usecase.CalculateExpressionUseCase
import com.calcsuits.domain.usecase.MathError
import com.calcsuits.domain.usecase.toMathUiText
import com.calcsuits.model.CalculatorAction
import com.calcsuits.model.CalculatorHistoryEntry
import com.calcsuits.model.CalculatorOperation
import com.calcsuits.model.CalculatorState
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.math.BigDecimal
import java.math.MathContext
import java.math.RoundingMode
import javax.inject.Inject

@HiltViewModel
class CalculatorViewModel @Inject constructor(
    private val repository: CalculatorRepository,
    private val calculateUseCase: CalculateExpressionUseCase
) : ViewModel() {
    private val _state = MutableStateFlow(CalculatorState())
    val state = _state.asStateFlow()

    private val internalContext = MathContext(CalculateExpressionUseCase.INTERNAL_PRECISION, RoundingMode.HALF_UP)
    private var exactResultAnchor: Pair<String, BigDecimal>? = null
    private var memoryValue: BigDecimal = BigDecimal.ZERO

    init {
        repository.getHistory().onEach { historyList ->
            _state.update {
                it.copy(history = historyList.map { item ->
                    CalculatorHistoryEntry(item.expression, item.result)
                })
            }
        }.launchIn(viewModelScope)

        repository.getSettings().onEach { settings ->
            _state.update { current ->
                val updatedMemory = calculateUseCase.formatResult(memoryValue, settings.decimalPrecision)
                val anchor = exactResultAnchor
                val updatedExpression = if (current.justCalculated && anchor != null) {
                    val reformatted = calculateUseCase.formatResult(anchor.second, settings.decimalPrecision)
                    exactResultAnchor = reformatted to anchor.second
                    reformatted
                } else {
                    current.expression
                }
                current.copy(
                    expression = updatedExpression,
                    memory = updatedMemory,
                    isScientificExpanded = settings.isScientificExpanded,
                    useRadians = settings.useRadians,
                    hapticEnabled = settings.hapticEnabled,
                    decimalPrecision = settings.decimalPrecision
                ).withLivePreview()
            }
        }.launchIn(viewModelScope)
    }

    fun onAction(action: CalculatorAction) {
        when (action) {
            is CalculatorAction.Number -> enterNumber(action.number)
            is CalculatorAction.Decimal -> enterDecimal()
            CalculatorAction.Clear -> clearAll()
            CalculatorAction.Delete -> performDeletion()
            is CalculatorAction.Operation -> enterOperation(action.operation)
            CalculatorAction.Calculate -> performCalculation()
            CalculatorAction.ToggleSign -> toggleSign()
            CalculatorAction.Percentage -> enterPercentage()
            CalculatorAction.SquareRoot -> enterScientificFunction("sqrt")
            CalculatorAction.Square -> enterSquare()
            CalculatorAction.OpenParenthesis -> enterOpenParenthesis()
            CalculatorAction.CloseParenthesis -> enterCloseParenthesis()
            is CalculatorAction.ScientificFunction -> enterScientificFunction(action.function)
            is CalculatorAction.Constant -> enterConstant(action.symbol)
            CalculatorAction.ToggleScientific -> toggleScientific()
            CalculatorAction.ToggleAngleUnit -> toggleAngleUnit()
            CalculatorAction.MemoryAdd -> updateMemory(add = true)
            CalculatorAction.MemorySubtract -> updateMemory(add = false)
            CalculatorAction.MemoryRecall -> recallMemory()
            CalculatorAction.MemoryClear -> clearMemory()
            is CalculatorAction.PasteFromClipboard -> pasteNumber(action.content)
            CalculatorAction.ClearHistory -> clearHistory()
            is CalculatorAction.ReuseHistoryResult -> reuseResult(action.result)
            is CalculatorAction.CopyToClipboard -> Unit
        }
    }

    private fun clearHistory() = viewModelScope.launch { repository.clearHistory() }

    private fun toggleScientific() = viewModelScope.launch {
        repository.setScientificExpanded(!_state.value.isScientificExpanded)
    }

    private fun toggleAngleUnit() = viewModelScope.launch {
        repository.setUseRadians(!_state.value.useRadians)
    }

    private fun clearAll() {
        exactResultAnchor = null
        _state.update {
            it.copy(
                expression = "",
                previousExpression = "",
                livePreview = "",
                errorMessage = null,
                justCalculated = false
            )
        }
    }

    private fun enterNumber(number: Int) {
        val digit = number.toString()
        _state.update { current ->
            val reset = current.errorMessage != null || current.justCalculated
            if (reset) exactResultAnchor = null
            val base = if (reset) "" else current.expression
            val prevExpr = if (reset) "" else current.previousExpression

            val updatedExpr = when {
                isCurrentNumberZero(base) -> base.dropLast(1) + digit
                canAppend(base, digit) -> base + digit
                else -> base
            }
            current.copy(
                expression = updatedExpr,
                previousExpression = prevExpr,
                errorMessage = null,
                justCalculated = false
            ).withLivePreview()
        }
    }

    private fun enterDecimal() {
        _state.update { current ->
            val reset = current.errorMessage != null || current.justCalculated
            if (reset) exactResultAnchor = null
            val base = if (reset) "" else current.expression
            val prevExpr = if (reset) "" else current.previousExpression

            val segment = trailingNumberSegment(base)
            if (segment.contains('.')) return@update current

            val addition = when {
                base.isEmpty() || endsWithOperatorOrOpenParen(base) -> "0."
                endsWithNonDigitValue(base) -> return@update current
                else -> "."
            }
            if (!canAppend(base, addition)) return@update current

            current.copy(
                expression = base + addition,
                previousExpression = prevExpr,
                errorMessage = null,
                justCalculated = false
            ).withLivePreview()
        }
    }

    private fun enterOperation(operation: CalculatorOperation) {
        _state.update { current ->
            if (current.errorMessage != null) return@update current
            val expr = current.expression
            val token = operationToken(operation)

            val updatedExpr = when {
                expr.isEmpty() -> {
                    if (operation == CalculatorOperation.Subtract) "-" else "0$token"
                }
                expr == "-" || expr.endsWith("(-") -> return@update current
                expr.endsWith("(") -> {
                    if (operation == CalculatorOperation.Subtract) {
                        if (!canAppend(expr, "-")) return@update current
                        "$expr-"
                    } else {
                        return@update current
                    }
                }
                endsWithOperatorFollowedByUnaryMinus(expr) -> {
                    if (operation == CalculatorOperation.Subtract) {
                        return@update current
                    }
                    val withoutUnary = expr.dropLast(1)
                    val withoutOp = stripTrailingBinaryOperator(withoutUnary)
                    if (!canAppend(withoutOp, token)) return@update current
                    withoutOp + token
                }
                endsWithBinaryOperator(expr) -> {
                    if (operation == CalculatorOperation.Subtract && allowsTrailingUnaryMinus(expr)) {
                        if (!canAppend(expr, "-")) return@update current
                        "$expr-"
                    } else if (operation == CalculatorOperation.Subtract && expr.endsWith("-")) {
                        return@update current
                    } else {
                        val stripped = stripTrailingBinaryOperator(expr)
                        if (!canAppend(stripped, token)) return@update current
                        stripped + token
                    }
                }
                expr.endsWith(".") -> {
                    val stripped = expr.dropLast(1)
                    if (!canAppend(stripped, token)) return@update current
                    stripped + token
                }
                else -> {
                    if (!canAppend(expr, token)) return@update current
                    expr + token
                }
            }

            current.copy(
                expression = updatedExpr,
                errorMessage = null,
                justCalculated = false
            ).withLivePreview()
        }
    }

    private fun enterPercentage() {
        _state.update { current ->
            if (current.errorMessage != null) return@update current
            val expr = current.expression
            if (!endsWithValue(expr) || expr.endsWith("%")) return@update current
            if (!canAppend(expr, "%")) return@update current

            current.copy(
                expression = "$expr%",
                errorMessage = null,
                justCalculated = false
            ).withLivePreview()
        }
    }

    private fun enterSquare() {
        _state.update { current ->
            if (current.errorMessage != null) return@update current
            val expr = current.expression
            if (!endsWithValue(expr)) return@update current
            if (!canAppend(expr, "²")) return@update current

            current.copy(
                expression = "$expr²",
                errorMessage = null,
                justCalculated = false
            ).withLivePreview()
        }
    }

    private fun enterOpenParenthesis() {
        _state.update { current ->
            val reset = current.errorMessage != null || current.justCalculated
            if (reset) exactResultAnchor = null
            val base = if (reset) "" else current.expression.removeSuffix(".")
            val prevExpr = if (reset) "" else current.previousExpression
            if (!canAppend(base, "(")) return@update current

            current.copy(
                expression = "$base(",
                previousExpression = prevExpr,
                errorMessage = null,
                justCalculated = false
            ).withLivePreview()
        }
    }

    private fun enterCloseParenthesis() {
        _state.update { current ->
            if (current.errorMessage != null || current.justCalculated) return@update current
            val expr = current.expression
            if (openParenthesesCount(expr) <= 0 || !endsWithValue(expr)) return@update current
            if (!canAppend(expr, ")")) return@update current

            current.copy(
                expression = "$expr)",
                errorMessage = null
            ).withLivePreview()
        }
    }

    private fun enterScientificFunction(function: String) {
        if (function == "fact") {
            _state.update { current ->
                if (current.errorMessage != null) return@update current
                val expr = current.expression
                if (!endsWithValue(expr) || expr.endsWith("!")) return@update current
                if (!canAppend(expr, "!")) return@update current

                current.copy(
                    expression = "$expr!",
                    errorMessage = null,
                    justCalculated = false
                ).withLivePreview()
            }
            return
        }

        val token = when (function) {
            "sqrt", "√" -> "√("
            "inv" -> "1÷("
            else -> "$function("
        }
        _state.update { current ->
            val reset = current.errorMessage != null || current.justCalculated
            if (reset) exactResultAnchor = null
            val base = if (reset) "" else current.expression.removeSuffix(".")
            val prevExpr = if (reset) "" else current.previousExpression
            val addition = if (function == "inv" && endsWithValue(base)) "×$token" else token
            if (!canAppend(base, addition)) return@update current

            current.copy(
                expression = base + addition,
                previousExpression = prevExpr,
                errorMessage = null,
                justCalculated = false
            ).withLivePreview()
        }
    }

    private fun enterConstant(symbol: String) {
        val token = if (symbol == "pi") "π" else symbol
        _state.update { current ->
            val reset = current.errorMessage != null || current.justCalculated
            if (reset) exactResultAnchor = null
            val base = if (reset) "" else current.expression.removeSuffix(".")
            val prevExpr = if (reset) "" else current.previousExpression
            if (!canAppend(base, token)) return@update current

            current.copy(
                expression = base + token,
                previousExpression = prevExpr,
                errorMessage = null,
                justCalculated = false
            ).withLivePreview()
        }
    }

    private fun performCalculation() {
        val current = _state.value
        val displayExpr = current.expression.trim()
        if (displayExpr.isBlank()) return

        val evalExpr = resolveForEvaluation(displayExpr)
        calculateUseCase.evaluateBigDecimal(
            expression = evalExpr,
            useRadians = current.useRadians
        ).fold(
            onSuccess = { exactResult ->
                val formatted = calculateUseCase.formatResult(exactResult, current.decimalPrecision)
                exactResultAnchor = formatted to exactResult
                if (shouldSaveToHistory(displayExpr)) {
                    viewModelScope.launch { repository.saveHistory(displayExpr, formatted) }
                }
                _state.update {
                    it.copy(
                        expression = formatted,
                        previousExpression = "$displayExpr =",
                        livePreview = "",
                        errorMessage = null,
                        justCalculated = true
                    )
                }
            },
            onFailure = { error ->
                _state.update {
                    it.copy(
                        livePreview = "",
                        errorMessage = error.toMathUiText(MathError.CalculationError),
                        justCalculated = false
                    )
                }
            }
        )
    }

    private fun performDeletion() {
        exactResultAnchor = null
        _state.update { current ->
            if (current.errorMessage != null) {
                return@update current.copy(errorMessage = null).withLivePreview()
            }
            val expr = current.expression
            if (expr.isEmpty()) return@update current

            val updatedExpr = when {
                expr.endsWith(MODULO_TOKEN) -> expr.dropLast(MODULO_TOKEN.length)
                else -> {
                    val matchedFn = FUNCTION_PREFIXES.firstOrNull { expr.endsWith(it) }
                    if (matchedFn != null) {
                        expr.dropLast(matchedFn.length)
                    } else {
                        expr.dropLast(1)
                    }
                }
            }
            current.copy(
                expression = updatedExpr,
                justCalculated = false
            ).withLivePreview()
        }
    }

    private fun toggleSign() {
        _state.update { current ->
            if (current.errorMessage != null) return@update current
            val expr = current.expression
            if (expr.isEmpty()) {
                return@update current.copy(expression = "-", justCalculated = false)
            }
            if (expr == "-") {
                exactResultAnchor = null
                return@update current.copy(expression = "", justCalculated = false)
            }
            if (current.justCalculated) {
                val anchor = exactResultAnchor
                if (anchor != null && anchor.second.compareTo(BigDecimal.ZERO) == 0) {
                    return@update current
                }
                val toggled = if (expr.startsWith("-")) expr.drop(1) else "-$expr"
                if (anchor != null) {
                    exactResultAnchor = toggled to anchor.second.negate(internalContext)
                }
                return@update current.copy(
                    expression = toggled,
                    justCalculated = false
                ).withLivePreview()
            }

            exactResultAnchor = null
            val updatedExpr = toggleLastOperandSign(expr) ?: return@update current
            if (updatedExpr.length > MAX_EXPRESSION_LENGTH) return@update current
            current.copy(
                expression = updatedExpr,
                justCalculated = false
            ).withLivePreview()
        }
    }

    private fun updateMemory(add: Boolean) {
        val current = _state.value
        if (current.errorMessage != null || current.expression.isBlank()) return

        val value = if (current.justCalculated && exactResultAnchor?.first == current.expression) {
            exactResultAnchor?.second
        } else {
            calculateUseCase.evaluateBigDecimal(
                expression = resolveForEvaluation(current.expression),
                useRadians = current.useRadians
            ).getOrNull()
        } ?: return

        memoryValue = if (add) {
            memoryValue.add(value, internalContext)
        } else {
            memoryValue.subtract(value, internalContext)
        }
        _state.update {
            it.copy(memory = calculateUseCase.formatResult(memoryValue, current.decimalPrecision))
        }
    }

    private fun recallMemory() {
        _state.update { current ->
            val formatted = calculateUseCase.formatResult(memoryValue, current.decimalPrecision)
            val reset = current.errorMessage != null || current.justCalculated || current.expression.isEmpty()
            val updatedExpr = when {
                reset -> {
                    exactResultAnchor = formatted to memoryValue
                    formatted
                }
                endsWithOperatorOrOpenParen(current.expression) -> {
                    if (!canAppend(current.expression, formatted)) return@update current
                    current.expression + formatted
                }
                else -> {
                    val addition = "×$formatted"
                    if (!canAppend(current.expression, addition)) return@update current
                    current.expression + addition
                }
            }
            current.copy(
                expression = updatedExpr,
                previousExpression = if (reset) "" else current.previousExpression,
                errorMessage = null,
                justCalculated = false
            ).withLivePreview()
        }
    }

    private fun clearMemory() {
        memoryValue = BigDecimal.ZERO
        _state.update { it.copy(memory = "0") }
    }

    private fun reuseResult(result: String) {
        val cleaned = result.trim()
        val parsed = cleaned.toBigDecimalOrNull() ?: return
        _state.update { current ->
            val reset = current.errorMessage != null || current.justCalculated || current.expression.isEmpty()
            val updatedExpr = when {
                reset -> {
                    exactResultAnchor = cleaned to parsed
                    cleaned
                }
                endsWithOperatorOrOpenParen(current.expression) -> {
                    if (!canAppend(current.expression, cleaned)) return@update current
                    current.expression + cleaned
                }
                else -> {
                    val addition = "×$cleaned"
                    if (!canAppend(current.expression, addition)) return@update current
                    current.expression + addition
                }
            }
            current.copy(
                expression = updatedExpr,
                previousExpression = if (reset) "" else current.previousExpression,
                errorMessage = null,
                justCalculated = false
            ).withLivePreview()
        }
    }

    private fun pasteNumber(content: String) {
        val cleaned = content.trim().filter { it.isDigit() || it == '.' || it == '-' || it == 'E' || it == 'e' || it == '+' }
        if (cleaned.toBigDecimalOrNull() == null) return
        reuseResult(cleaned)
    }

    private fun CalculatorState.withLivePreview(): CalculatorState {
        if (errorMessage != null || justCalculated || expression.isBlank() || !isPreviewableExpression(expression)) {
            return copy(livePreview = "")
        }
        val evalExpr = resolveForEvaluation(expression)
        val preview = calculateUseCase.evaluate(
            expression = evalExpr,
            useRadians = useRadians,
            maxDecimals = decimalPrecision
        ).getOrNull().orEmpty()
        return copy(livePreview = preview)
    }

    private fun resolveForEvaluation(expr: String): String {
        val anchor = exactResultAnchor ?: return expr
        if (!expr.startsWith(anchor.first)) return expr
        val boundaryChar = expr.getOrNull(anchor.first.length)
        if (boundaryChar != null && (boundaryChar.isDigit() || boundaryChar == '.')) {
            return expr
        }
        return anchor.second.stripTrailingZeros().toPlainString() + expr.substring(anchor.first.length)
    }

    private fun isPreviewableExpression(expr: String): Boolean {
        if (expr.toBigDecimalOrNull() != null) return false
        return expr.any { it in "+-×÷^%²!()πe√" || it.isLetter() }
    }

    private fun shouldSaveToHistory(expr: String): Boolean =
        isPreviewableExpression(expr)

    private fun operationToken(operation: CalculatorOperation): String = when (operation) {
        CalculatorOperation.Modulo -> MODULO_TOKEN
        else -> operation.symbol
    }

    private fun canAppend(current: String, addition: String): Boolean =
        current.length + addition.length <= MAX_EXPRESSION_LENGTH

    private fun endsWithValue(expr: String): Boolean {
        if (expr.isEmpty()) return false
        val last = expr.last()
        return last.isDigit() || last == ')' || last == 'π' || last == 'e' || last == '²' || last == '!' || last == '%'
    }

    private fun endsWithNonDigitValue(expr: String): Boolean {
        if (expr.isEmpty()) return false
        val last = expr.last()
        return last == ')' || last == 'π' || last == 'e' || last == '²' || last == '!' || last == '%'
    }

    private fun endsWithBinaryOperator(expr: String): Boolean =
        expr.endsWith(MODULO_TOKEN) || expr.lastOrNull() in setOf('+', '-', '×', '÷', '^')

    private fun endsWithOperatorOrOpenParen(expr: String): Boolean =
        expr.endsWith("(") || endsWithBinaryOperator(expr)

    private fun endsWithOperatorFollowedByUnaryMinus(expr: String): Boolean =
        expr.endsWith("×-") || expr.endsWith("÷-") || expr.endsWith("^-") || expr.endsWith("${MODULO_TOKEN}-")

    private fun allowsTrailingUnaryMinus(expr: String): Boolean =
        expr.endsWith("×") || expr.endsWith("÷") || expr.endsWith("^") || expr.endsWith(MODULO_TOKEN)

    private fun stripTrailingBinaryOperator(expr: String): String =
        if (expr.endsWith(MODULO_TOKEN)) expr.dropLast(MODULO_TOKEN.length) else expr.dropLast(1)

    private fun openParenthesesCount(expr: String): Int =
        expr.count { it == '(' } - expr.count { it == ')' }

    private fun trailingNumberSegment(expr: String): String {
        var idx = expr.length
        while (idx > 0 && (expr[idx - 1].isDigit() || expr[idx - 1] == '.')) {
            idx--
        }
        return expr.substring(idx)
    }

    private fun isCurrentNumberZero(expr: String): Boolean {
        if (!expr.endsWith("0")) return false
        val segment = trailingNumberSegment(expr)
        return segment == "0"
    }

    private fun toggleLastOperandSign(expr: String): String? {
        // Check if expression ends with a numeric literal or constant
        var start = expr.length
        if (expr.endsWith("π") || (expr.endsWith("e") && !expr.endsWith("ee") && expr.getOrNull(expr.length - 2)?.isLetter() != true)) {
            start = expr.length - 1
        } else {
            while (start > 0 && (expr[start - 1].isDigit() || expr[start - 1] == '.')) {
                start--
            }
        }

        if (start == expr.length) {
            return when {
                expr.endsWith("(-") -> expr.dropLast(1)
                endsWithOperatorFollowedByUnaryMinus(expr) -> expr.dropLast(1)
                expr.endsWith("(") || allowsTrailingUnaryMinus(expr) -> "$expr-"
                expr.endsWith("+") -> expr.dropLast(1) + "-"
                expr.endsWith("-") -> expr.dropLast(1) + "+"
                else -> null
            }
        }

        val prefix = expr.substring(0, start)
        val operand = expr.substring(start)
        return when {
            prefix.isEmpty() -> "-$operand"
            prefix == "-" -> operand
            prefix.endsWith("-") -> {
                val beforeMinus = prefix.dropLast(1)
                if (beforeMinus.endsWith("(") || allowsTrailingUnaryMinus(beforeMinus)) {
                    beforeMinus + operand
                } else {
                    "$beforeMinus+$operand"
                }
            }
            prefix.endsWith("+") -> prefix.dropLast(1) + "-$operand"
            prefix.endsWith("(") || allowsTrailingUnaryMinus(prefix) -> "$prefix-$operand"
            else -> null
        }
    }

    companion object {
        const val MAX_EXPRESSION_LENGTH = 100
        private const val MODULO_TOKEN = " mod "
        private val FUNCTION_PREFIXES = listOf(
            "asin(", "acos(", "atan(",
            "sinh(", "cosh(", "tanh(",
            "sin(", "cos(", "tan(",
            "log(", "ln(", "exp(", "abs(", "√("
        )
    }
}
