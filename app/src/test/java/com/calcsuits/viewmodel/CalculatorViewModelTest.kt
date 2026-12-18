package com.calcsuits.viewmodel

import com.calcsuits.R
import com.calcsuits.data.local.datastore.AppSettings
import com.calcsuits.domain.model.History
import com.calcsuits.domain.model.UiText
import com.calcsuits.domain.repository.CalculatorRepository
import com.calcsuits.domain.usecase.CalculateExpressionUseCase
import com.calcsuits.model.CalculatorAction
import com.calcsuits.model.CalculatorOperation
import com.calcsuits.ui.theme.AppThemeMode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class CalculatorViewModelTest {

    private val testDispatcher = UnconfinedTestDispatcher()
    private lateinit var repository: FakeCalculatorRepository
    private lateinit var viewModel: CalculatorViewModel

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
        repository = FakeCalculatorRepository()
        viewModel = CalculatorViewModel(repository, CalculateExpressionUseCase())
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun memoryOperationsAddSubtractRecallClearAndSurviveAc() = runTest {
        enterDigits("15")
        viewModel.onAction(CalculatorAction.MemoryAdd)
        assertEquals("15", viewModel.state.value.memory)

        viewModel.onAction(CalculatorAction.Clear)
        assertEquals("15", viewModel.state.value.memory)

        enterDigits("5")
        viewModel.onAction(CalculatorAction.MemoryAdd)
        assertEquals("20", viewModel.state.value.memory)

        viewModel.onAction(CalculatorAction.Clear)
        enterDigits("8")
        viewModel.onAction(CalculatorAction.MemorySubtract)
        assertEquals("12", viewModel.state.value.memory)

        // Recall into fresh expression
        viewModel.onAction(CalculatorAction.Clear)
        viewModel.onAction(CalculatorAction.MemoryRecall)
        assertEquals("12", viewModel.state.value.expression)

        // Recall after operator and calculate
        viewModel.onAction(CalculatorAction.Operation(CalculatorOperation.Add))
        viewModel.onAction(CalculatorAction.MemoryRecall)
        assertEquals("12+12", viewModel.state.value.expression)
        assertEquals("24", viewModel.state.value.livePreview)
        viewModel.onAction(CalculatorAction.Calculate)
        assertEquals("24", viewModel.state.value.expression)

        // Memory clear
        viewModel.onAction(CalculatorAction.MemoryClear)
        assertEquals("0", viewModel.state.value.memory)
    }

    @Test
    fun standardModeRespectsOperatorPrecedenceLeftToRightDivisionAndSavesFullHistory() = runTest {
        // 2 + 3 × 4 = 14 (precedence: × before +)
        enterDigits("2")
        viewModel.onAction(CalculatorAction.Operation(CalculatorOperation.Add))
        enterDigits("3")
        assertEquals("5", viewModel.state.value.livePreview)

        viewModel.onAction(CalculatorAction.Operation(CalculatorOperation.Multiply))
        enterDigits("4")
        assertEquals("2+3×4", viewModel.state.value.expression)
        assertEquals("14", viewModel.state.value.livePreview)

        viewModel.onAction(CalculatorAction.Calculate)
        assertEquals("14", viewModel.state.value.expression)
        assertEquals("2+3×4 =", viewModel.state.value.previousExpression)
        assertEquals(1, viewModel.state.value.history.size)
        assertEquals("2+3×4", viewModel.state.value.history.first().expression)
        assertEquals("14", viewModel.state.value.history.first().result)

        // Continuing with an operator uses previous result: 14 - 5 = 9
        viewModel.onAction(CalculatorAction.Operation(CalculatorOperation.Subtract))
        enterDigits("5")
        viewModel.onAction(CalculatorAction.Calculate)
        assertEquals("9", viewModel.state.value.expression)
        assertEquals(2, viewModel.state.value.history.size)

        // Pressing a digit right after '=' starts a fresh expression
        viewModel.onAction(CalculatorAction.Number(1))
        viewModel.onAction(CalculatorAction.Number(0))
        assertEquals("10", viewModel.state.value.expression)
        assertEquals("", viewModel.state.value.previousExpression)

        // 10 - 2 × 3 = 4
        viewModel.onAction(CalculatorAction.Operation(CalculatorOperation.Subtract))
        enterDigits("2")
        viewModel.onAction(CalculatorAction.Operation(CalculatorOperation.Multiply))
        enterDigits("3")
        assertEquals("4", viewModel.state.value.livePreview)
        viewModel.onAction(CalculatorAction.Calculate)
        assertEquals("4", viewModel.state.value.expression)

        // 100 ÷ 10 ÷ 5 = 2 (left-to-right associativity)
        enterDigits("100")
        viewModel.onAction(CalculatorAction.Operation(CalculatorOperation.Divide))
        enterDigits("10")
        viewModel.onAction(CalculatorAction.Operation(CalculatorOperation.Divide))
        enterDigits("5")
        assertEquals("2", viewModel.state.value.livePreview)
        viewModel.onAction(CalculatorAction.Calculate)
        assertEquals("2", viewModel.state.value.expression)
    }

    @Test
    fun fullPemdasHierarchyParenthesesAndClosingScientificPanelPreserveExpression() = runTest {
        // Open scientific panel and enter 4(2-5)²÷2+5-20
        viewModel.onAction(CalculatorAction.ToggleScientific)
        assertTrue(viewModel.state.value.isScientificExpanded)

        enterDigits("4")
        viewModel.onAction(CalculatorAction.OpenParenthesis)
        enterDigits("2")
        viewModel.onAction(CalculatorAction.Operation(CalculatorOperation.Subtract))
        enterDigits("5")
        viewModel.onAction(CalculatorAction.CloseParenthesis)
        viewModel.onAction(CalculatorAction.Square)
        viewModel.onAction(CalculatorAction.Operation(CalculatorOperation.Divide))
        enterDigits("2")
        viewModel.onAction(CalculatorAction.Operation(CalculatorOperation.Add))
        enterDigits("5")
        viewModel.onAction(CalculatorAction.Operation(CalculatorOperation.Subtract))
        enterDigits("20")

        assertEquals("4(2-5)²÷2+5-20", viewModel.state.value.expression)
        assertEquals("3", viewModel.state.value.livePreview)

        // Closing scientific panel keeps the parenthesized expression and evaluates it properly
        viewModel.onAction(CalculatorAction.ToggleScientific)
        assertFalse(viewModel.state.value.isScientificExpanded)
        assertEquals("4(2-5)²÷2+5-20", viewModel.state.value.expression)

        viewModel.onAction(CalculatorAction.Calculate)
        assertEquals("3", viewModel.state.value.expression)
        assertEquals("4(2-5)²÷2+5-20", viewModel.state.value.history.first().expression)
        assertEquals("3", viewModel.state.value.history.first().result)

        // -2² = -4
        viewModel.onAction(CalculatorAction.Clear)
        viewModel.onAction(CalculatorAction.Operation(CalculatorOperation.Subtract))
        enterDigits("2")
        viewModel.onAction(CalculatorAction.Square)
        assertEquals("-2²", viewModel.state.value.expression)
        viewModel.onAction(CalculatorAction.Calculate)
        assertEquals("-4", viewModel.state.value.expression)

        // 2^3^2 = 512 (right-associative exponentiation)
        viewModel.onAction(CalculatorAction.Clear)
        enterDigits("2")
        viewModel.onAction(CalculatorAction.Operation(CalculatorOperation.Power))
        enterDigits("3")
        viewModel.onAction(CalculatorAction.Operation(CalculatorOperation.Power))
        enterDigits("2")
        viewModel.onAction(CalculatorAction.Calculate)
        assertEquals("512", viewModel.state.value.expression)
    }

    @Test
    fun scientificFunctionsWaitForArgumentAndRespectAngleUnit() = runTest {
        // sin(30) in DEG = 0.5
        viewModel.onAction(CalculatorAction.ScientificFunction("sin"))
        assertEquals("sin(", viewModel.state.value.expression)
        enterDigits("30")
        viewModel.onAction(CalculatorAction.CloseParenthesis)
        assertEquals("sin(30)", viewModel.state.value.expression)
        assertEquals("0.5", viewModel.state.value.livePreview)
        viewModel.onAction(CalculatorAction.Calculate)
        assertEquals("0.5", viewModel.state.value.expression)

        // Switch to RAD: sin(π÷6) = 0.5
        viewModel.onAction(CalculatorAction.ToggleAngleUnit)
        assertTrue(viewModel.state.value.useRadians)
        viewModel.onAction(CalculatorAction.ScientificFunction("sin"))
        viewModel.onAction(CalculatorAction.Constant("π"))
        viewModel.onAction(CalculatorAction.Operation(CalculatorOperation.Divide))
        enterDigits("6")
        viewModel.onAction(CalculatorAction.CloseParenthesis)
        viewModel.onAction(CalculatorAction.Calculate)
        assertEquals("0.5", viewModel.state.value.expression)
    }

    @Test
    fun preventsInconsistentDoubleOperatorsAllowsUnaryMinusAndCapsLength() = runTest {
        // 2++3 collapses to 2+3
        enterDigits("2")
        viewModel.onAction(CalculatorAction.Operation(CalculatorOperation.Add))
        viewModel.onAction(CalculatorAction.Operation(CalculatorOperation.Add))
        enterDigits("3")
        assertEquals("2+3", viewModel.state.value.expression)
        assertEquals("5", viewModel.state.value.livePreview)

        // 2×-3 allows unary minus and ignores second '-'
        viewModel.onAction(CalculatorAction.Clear)
        enterDigits("2")
        viewModel.onAction(CalculatorAction.Operation(CalculatorOperation.Multiply))
        viewModel.onAction(CalculatorAction.Operation(CalculatorOperation.Subtract))
        viewModel.onAction(CalculatorAction.Operation(CalculatorOperation.Subtract))
        enterDigits("3")
        assertEquals("2×-3", viewModel.state.value.expression)
        viewModel.onAction(CalculatorAction.Calculate)
        assertEquals("-6", viewModel.state.value.expression)

        // Expression length is bounded
        viewModel.onAction(CalculatorAction.Clear)
        repeat(CalculatorViewModel.MAX_EXPRESSION_LENGTH + 25) {
            viewModel.onAction(CalculatorAction.Number(9))
        }
        assertEquals(CalculatorViewModel.MAX_EXPRESSION_LENGTH, viewModel.state.value.expression.length)
    }

    @Test
    fun clearAllResetsExpressionPreviewAndErrors() = runTest {
        enterDigits("12")
        viewModel.onAction(CalculatorAction.Operation(CalculatorOperation.Add))
        enterDigits("34")
        assertEquals("46", viewModel.state.value.livePreview)

        viewModel.onAction(CalculatorAction.Clear)
        val s = viewModel.state.value
        assertEquals("", s.expression)
        assertEquals("", s.previousExpression)
        assertEquals("", s.livePreview)
        assertNull(s.errorMessage)
    }

    @Test
    fun deleteRemovesOneCharacterAtATimeAndClearsErrors() = runTest {
        enterDigits("12")
        viewModel.onAction(CalculatorAction.Operation(CalculatorOperation.Add))
        enterDigits("34")

        viewModel.onAction(CalculatorAction.Delete)
        assertEquals("12+3", viewModel.state.value.expression)
        assertEquals("15", viewModel.state.value.livePreview)

        viewModel.onAction(CalculatorAction.Delete)
        assertEquals("12+", viewModel.state.value.expression)
        assertEquals("", viewModel.state.value.livePreview)

        viewModel.onAction(CalculatorAction.Delete)
        assertEquals("12", viewModel.state.value.expression)

        viewModel.onAction(CalculatorAction.Delete)
        assertEquals("1", viewModel.state.value.expression)

        viewModel.onAction(CalculatorAction.Delete)
        assertEquals("", viewModel.state.value.expression)

        // Delete clears error state while keeping expression editable
        enterDigits("5")
        viewModel.onAction(CalculatorAction.Operation(CalculatorOperation.Divide))
        enterDigits("0")
        viewModel.onAction(CalculatorAction.Calculate)
        assertEquals(UiText.StringResource(R.string.error_division_by_zero), viewModel.state.value.errorMessage)

        viewModel.onAction(CalculatorAction.Delete)
        assertNull(viewModel.state.value.errorMessage)
        assertEquals("5÷0", viewModel.state.value.expression)
    }

    @Test
    fun percentageInsideExpressionEvaluatesAllCasesAccurately() = runTest {
        // 50+10% = 55
        enterDigits("50")
        viewModel.onAction(CalculatorAction.Operation(CalculatorOperation.Add))
        enterDigits("10")
        viewModel.onAction(CalculatorAction.Percentage)
        assertEquals("50+10%", viewModel.state.value.expression)
        assertEquals("55", viewModel.state.value.livePreview)
        viewModel.onAction(CalculatorAction.Calculate)
        assertEquals("55", viewModel.state.value.expression)

        // 200×10% = 20
        enterDigits("200")
        viewModel.onAction(CalculatorAction.Operation(CalculatorOperation.Multiply))
        enterDigits("10")
        viewModel.onAction(CalculatorAction.Percentage)
        viewModel.onAction(CalculatorAction.Calculate)
        assertEquals("20", viewModel.state.value.expression)

        // 50% = 0.5
        enterDigits("50")
        viewModel.onAction(CalculatorAction.Percentage)
        viewModel.onAction(CalculatorAction.Calculate)
        assertEquals("0.5", viewModel.state.value.expression)

        // 200-10% = 180
        enterDigits("200")
        viewModel.onAction(CalculatorAction.Operation(CalculatorOperation.Subtract))
        enterDigits("10")
        viewModel.onAction(CalculatorAction.Percentage)
        viewModel.onAction(CalculatorAction.Calculate)
        assertEquals("180", viewModel.state.value.expression)
    }

    @Test
    fun errorsForDivisionByZeroUnclosedParenthesesAndDomainShowTypedMessages() = runTest {
        // Division by zero
        enterDigits("8")
        viewModel.onAction(CalculatorAction.Operation(CalculatorOperation.Divide))
        enterDigits("0")
        viewModel.onAction(CalculatorAction.Calculate)
        assertEquals(UiText.StringResource(R.string.error_division_by_zero), viewModel.state.value.errorMessage)

        // Unclosed parentheses
        viewModel.onAction(CalculatorAction.Clear)
        enterDigits("5")
        viewModel.onAction(CalculatorAction.Operation(CalculatorOperation.Add))
        viewModel.onAction(CalculatorAction.OpenParenthesis)
        enterDigits("2")
        viewModel.onAction(CalculatorAction.Calculate)
        assertEquals(UiText.StringResource(R.string.error_unbalanced_parentheses), viewModel.state.value.errorMessage)

        // Domain error: sqrt(-9)
        viewModel.onAction(CalculatorAction.Clear)
        viewModel.onAction(CalculatorAction.SquareRoot)
        enterDigits("9")
        viewModel.onAction(CalculatorAction.ToggleSign)
        viewModel.onAction(CalculatorAction.CloseParenthesis)
        assertEquals("√(-9)", viewModel.state.value.expression)
        viewModel.onAction(CalculatorAction.Calculate)
        assertEquals(UiText.StringResource(R.string.error_negative_root), viewModel.state.value.errorMessage)

        // Domain error: log(0)
        viewModel.onAction(CalculatorAction.Clear)
        viewModel.onAction(CalculatorAction.ScientificFunction("log"))
        enterDigits("0")
        viewModel.onAction(CalculatorAction.CloseParenthesis)
        viewModel.onAction(CalculatorAction.Calculate)
        assertEquals(UiText.StringResource(R.string.error_log_positive), viewModel.state.value.errorMessage)
    }

    @Test
    fun largeResultsPreserveFullBigDecimalInternallyAndUseScientificFrom15Digits() = runTest {
        // 14-digit product (< 1e14) is shown in full plain form, not truncated to 9 digits
        enterDigits("123456789")
        viewModel.onAction(CalculatorAction.Operation(CalculatorOperation.Multiply))
        enterDigits("100000")
        viewModel.onAction(CalculatorAction.Calculate)
        assertEquals("12345678900000", viewModel.state.value.expression)

        // 10^14 (15 digits) uses scientific notation for display
        viewModel.onAction(CalculatorAction.Clear)
        enterDigits("10")
        viewModel.onAction(CalculatorAction.Operation(CalculatorOperation.Power))
        enterDigits("14")
        viewModel.onAction(CalculatorAction.Calculate)
        assertEquals("1e+14", viewModel.state.value.expression)

        // 10^15 uses scientific notation for display
        viewModel.onAction(CalculatorAction.Clear)
        enterDigits("10")
        viewModel.onAction(CalculatorAction.Operation(CalculatorOperation.Power))
        enterDigits("15")
        viewModel.onAction(CalculatorAction.Calculate)
        assertEquals("1e+15", viewModel.state.value.expression)

        // Internal BigDecimal keeps full precision beyond displayed scientific digits:
        // (10^16 + 1) - 10^16 == 1
        viewModel.onAction(CalculatorAction.Clear)
        enterDigits("10")
        viewModel.onAction(CalculatorAction.Operation(CalculatorOperation.Power))
        enterDigits("16")
        viewModel.onAction(CalculatorAction.Operation(CalculatorOperation.Add))
        enterDigits("1")
        viewModel.onAction(CalculatorAction.Calculate)
        assertEquals("1e+16", viewModel.state.value.expression)

        viewModel.onAction(CalculatorAction.Operation(CalculatorOperation.Subtract))
        enterDigits("10")
        viewModel.onAction(CalculatorAction.Operation(CalculatorOperation.Power))
        enterDigits("16")
        viewModel.onAction(CalculatorAction.Calculate)
        assertEquals("1", viewModel.state.value.expression)
    }

    @Test
    fun factorialSupportsUpTo3248FormatsScientificWithSettingsPrecisionAndValidatesDomain() = runTest {
        // 0! = 1, 5! = 120, 2×3!+1 = 13
        enterDigits("0")
        viewModel.onAction(CalculatorAction.ScientificFunction("fact"))
        viewModel.onAction(CalculatorAction.Calculate)
        assertEquals("1", viewModel.state.value.expression)

        enterDigits("5")
        viewModel.onAction(CalculatorAction.ScientificFunction("fact"))
        viewModel.onAction(CalculatorAction.Calculate)
        assertEquals("120", viewModel.state.value.expression)

        enterDigits("2")
        viewModel.onAction(CalculatorAction.Operation(CalculatorOperation.Multiply))
        enterDigits("3")
        viewModel.onAction(CalculatorAction.ScientificFunction("fact"))
        viewModel.onAction(CalculatorAction.Operation(CalculatorOperation.Add))
        enterDigits("1")
        viewModel.onAction(CalculatorAction.Calculate)
        assertEquals("13", viewModel.state.value.expression)

        // 21! keeps exact BigDecimal internally even when displayed in scientific notation
        enterDigits("21")
        viewModel.onAction(CalculatorAction.ScientificFunction("fact"))
        viewModel.onAction(CalculatorAction.Calculate)
        assertEquals("5.10909422e+19", viewModel.state.value.expression)

        viewModel.onAction(CalculatorAction.Operation(CalculatorOperation.Subtract))
        enterDigits("51090942171709440000")
        viewModel.onAction(CalculatorAction.Calculate)
        assertEquals("0", viewModel.state.value.expression)

        // 1000! formats directly from BigDecimal and responds dynamically to Settings precision
        enterDigits("1000")
        viewModel.onAction(CalculatorAction.ScientificFunction("fact"))
        viewModel.onAction(CalculatorAction.Calculate)
        assertEquals("4.0238726e+2567", viewModel.state.value.expression)

        repository.setDecimalPrecision(4)
        assertEquals("4.0239e+2567", viewModel.state.value.expression)

        repository.setDecimalPrecision(8)
        assertEquals("4.0238726e+2567", viewModel.state.value.expression)

        // 3248! succeeds cleanly in scientific notation
        enterDigits("3248")
        viewModel.onAction(CalculatorAction.ScientificFunction("fact"))
        viewModel.onAction(CalculatorAction.Calculate)
        assertNull(viewModel.state.value.errorMessage)
        assertTrue(viewModel.state.value.expression.endsWith("e+9997"))

        // 3249!, (-1)!, and 5.5! show factorial domain error
        enterDigits("3249")
        viewModel.onAction(CalculatorAction.ScientificFunction("fact"))
        viewModel.onAction(CalculatorAction.Calculate)
        assertEquals(UiText.StringResource(R.string.error_factorial_range), viewModel.state.value.errorMessage)

        viewModel.onAction(CalculatorAction.Clear)
        viewModel.onAction(CalculatorAction.OpenParenthesis)
        viewModel.onAction(CalculatorAction.Operation(CalculatorOperation.Subtract))
        enterDigits("1")
        viewModel.onAction(CalculatorAction.CloseParenthesis)
        viewModel.onAction(CalculatorAction.ScientificFunction("fact"))
        viewModel.onAction(CalculatorAction.Calculate)
        assertEquals(UiText.StringResource(R.string.error_factorial_range), viewModel.state.value.errorMessage)

        viewModel.onAction(CalculatorAction.Clear)
        enterDigits("5.5")
        viewModel.onAction(CalculatorAction.ScientificFunction("fact"))
        viewModel.onAction(CalculatorAction.Calculate)
        assertEquals(UiText.StringResource(R.string.error_factorial_range), viewModel.state.value.errorMessage)
    }

    private fun enterDigits(digits: String) {
        digits.forEach { ch ->
            when (ch) {
                '.' -> viewModel.onAction(CalculatorAction.Decimal)
                else -> viewModel.onAction(CalculatorAction.Number(ch.digitToInt()))
            }
        }
    }

    private class FakeCalculatorRepository : CalculatorRepository {
        private val historyFlow = MutableStateFlow<List<History>>(emptyList())
        private val settingsFlow = MutableStateFlow(AppSettings())

        override fun getHistory(): Flow<List<History>> = historyFlow

        override suspend fun saveHistory(expression: String, result: String) {
            historyFlow.update { current ->
                listOf(
                    History(
                        id = (current.size + 1).toLong(),
                        expression = expression,
                        result = result,
                        timestamp = current.size.toLong()
                    )
                ) + current
            }
        }

        override suspend fun clearHistory() {
            historyFlow.value = emptyList()
        }

        override fun getSettings(): Flow<AppSettings> = settingsFlow

        override fun isScientificExpanded(): Flow<Boolean> = settingsFlow.map { it.isScientificExpanded }

        override suspend fun setScientificExpanded(isExpanded: Boolean) {
            settingsFlow.update { it.copy(isScientificExpanded = isExpanded) }
        }

        override suspend fun setThemeMode(mode: AppThemeMode) {
            settingsFlow.update { it.copy(themeMode = mode) }
        }

        override suspend fun setUseOledBlack(enabled: Boolean) {
            settingsFlow.update { it.copy(useOledBlack = enabled) }
        }

        override suspend fun setUseRadians(useRadians: Boolean) {
            settingsFlow.update { it.copy(useRadians = useRadians) }
        }

        override suspend fun setDecimalPrecision(precision: Int) {
            settingsFlow.update { it.copy(decimalPrecision = precision) }
        }

        override suspend fun setHapticEnabled(enabled: Boolean) {
            settingsFlow.update { it.copy(hapticEnabled = enabled) }
        }
    }
}
