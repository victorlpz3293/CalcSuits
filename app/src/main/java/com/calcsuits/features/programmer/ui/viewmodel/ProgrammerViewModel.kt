package com.calcsuits.features.programmer.ui.viewmodel

import androidx.lifecycle.ViewModel
import com.calcsuits.R
import com.calcsuits.domain.model.UiText
import com.calcsuits.domain.usecase.programmer.ConvertBaseUseCase
import com.calcsuits.domain.usecase.programmer.DecodeWithinWidthResult
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import javax.inject.Inject

data class ProgrammerState(
    val rawValue: Long = 0L,
    val input: String = "0",
    val activeBase: Int = 10,
    val wordSize: Int = 32,
    val hexValue: String = "0",
    val decValue: String = "0",
    val octValue: String = "0",
    val binValue: String = "0000 0000 0000 0000 0000 0000 0000 0000",
    val pendingOperand: Long? = null,
    val pendingOperator: String? = null,
    val pendingExpression: String = "",
    val lastOperation: UiText? = null,
    val overflowWarning: UiText? = null
)

@HiltViewModel
class ProgrammerViewModel @Inject constructor(
    private val convertBaseUseCase: ConvertBaseUseCase
) : ViewModel() {
    private val _state = MutableStateFlow(ProgrammerState())
    val state = _state.asStateFlow()

    fun selectBase(base: Int) {
        val current = _state.value
        val newInput = convertBaseUseCase.encodeRaw(current.rawValue, base, current.wordSize)
        _state.update { it.copy(activeBase = base, input = newInput, overflowWarning = null) }
    }

    fun selectWordSize(size: Int) {
        if (size !in setOf(8, 16, 32, 64)) return
        val current = _state.value
        val normalized = convertBaseUseCase.normalizeSigned(current.rawValue, size)
        updateFromValue(normalized, size = size, base = current.activeBase, overflowWarning = null)
    }

    fun onKeyPress(digit: String) {
        val current = _state.value
        val validChars = when (current.activeBase) {
            2 -> "01"
            8 -> "01234567"
            10 -> "0123456789"
            16 -> "0123456789ABCDEF"
            else -> "0123456789"
        }
        val upper = digit.uppercase()
        if (upper.length != 1 || upper[0] !in validChars) return

        val nextInput = if (current.input == "0") upper else current.input + upper
        when (val result = convertBaseUseCase.decodeWithinWordSize(nextInput, current.activeBase, current.wordSize)) {
            is DecodeWithinWidthResult.Success -> {
                updateFromValue(result.normalizedValue, overflowWarning = null)
            }
            DecodeWithinWidthResult.Overflow -> {
                val warning = if (current.activeBase == 10) {
                    UiText.StringResource(
                        R.string.prog_overflow_warning_signed,
                        current.wordSize,
                        convertBaseUseCase.signedMin(current.wordSize).toString(),
                        convertBaseUseCase.signedMax(current.wordSize).toString()
                    )
                } else {
                    UiText.StringResource(
                        R.string.prog_overflow_warning_unsigned,
                        current.wordSize
                    )
                }
                _state.update { it.copy(overflowWarning = warning) }
            }
            DecodeWithinWidthResult.Invalid -> return
        }
    }

    fun onBackspace() {
        val current = _state.value
        val dropped = current.input.dropLast(1)
        val next = if (dropped.isEmpty() || dropped == "-") "0" else dropped
        val decoded = convertBaseUseCase.decode(next, current.activeBase) ?: 0L
        val normalized = convertBaseUseCase.normalizeSigned(decoded, current.wordSize)
        updateFromValue(normalized, overflowWarning = null)
    }

    fun onClear() {
        _state.update {
            it.copy(
                rawValue = 0L,
                input = "0",
                hexValue = "0",
                decValue = "0",
                octValue = "0",
                binValue = convertBaseUseCase.encodeUnsigned(0L, 2, it.wordSize),
                pendingOperand = null,
                pendingOperator = null,
                pendingExpression = "",
                lastOperation = null,
                overflowWarning = null
            )
        }
    }

    fun toggleBit(bitIndex: Int) {
        val current = _state.value
        if (bitIndex !in 0 until current.wordSize) return
        val flipped = current.rawValue xor (1L shl bitIndex)
        val normalized = convertBaseUseCase.normalizeSigned(flipped, current.wordSize)
        updateFromValue(
            normalized,
            lastOp = UiText.StringResource(R.string.prog_last_op_toggle_bit, bitIndex),
            overflowWarning = null
        )
    }

    fun onBitwise(operation: String) {
        val current = _state.value
        when (operation) {
            "NOT" -> {
                val res = convertBaseUseCase.normalizeSigned(current.rawValue.inv(), current.wordSize)
                updateFromValue(res, lastOp = UiText.DynamicString("NOT"), overflowWarning = null)
            }
            "SHL" -> {
                val res = convertBaseUseCase.normalizeSigned(current.rawValue shl 1, current.wordSize)
                updateFromValue(res, lastOp = UiText.DynamicString("<< 1"), overflowWarning = null)
            }
            "SHR" -> {
                val masked = if (current.wordSize == 64) current.rawValue else current.rawValue and convertBaseUseCase.maskFor(current.wordSize)
                val res = convertBaseUseCase.normalizeSigned(masked ushr 1, current.wordSize)
                updateFromValue(res, lastOp = UiText.DynamicString(">> 1"), overflowWarning = null)
            }
            "AND", "OR", "XOR", "NAND", "NOR" -> {
                val left = if (current.pendingOperand != null && current.pendingOperator != null) {
                    applyBinary(current.pendingOperand, current.rawValue, current.pendingOperator, current.wordSize)
                } else {
                    current.rawValue
                }
                val label = "${convertBaseUseCase.encodeRaw(left, current.activeBase, current.wordSize)} $operation"
                _state.update {
                    it.copy(
                        pendingOperand = left,
                        pendingOperator = operation,
                        pendingExpression = label,
                        rawValue = 0L,
                        input = "0",
                        hexValue = "0",
                        decValue = "0",
                        octValue = "0",
                        binValue = convertBaseUseCase.encodeUnsigned(0L, 2, current.wordSize),
                        overflowWarning = null
                    )
                }
            }
            "=" -> {
                val left = current.pendingOperand ?: return
                val op = current.pendingOperator ?: return
                val res = applyBinary(left, current.rawValue, op, current.wordSize)
                val leftStr = convertBaseUseCase.encodeRaw(left, current.activeBase, current.wordSize)
                val rightStr = convertBaseUseCase.encodeRaw(current.rawValue, current.activeBase, current.wordSize)
                _state.update {
                    it.copy(pendingOperand = null, pendingOperator = null, pendingExpression = "", overflowWarning = null)
                }
                updateFromValue(res, lastOp = UiText.DynamicString("$leftStr $op $rightStr"), overflowWarning = null)
            }
        }
    }

    private fun applyBinary(a: Long, b: Long, op: String, wordSize: Int): Long {
        val raw = when (op) {
            "AND" -> a and b
            "OR" -> a or b
            "XOR" -> a xor b
            "NAND" -> (a and b).inv()
            "NOR" -> (a or b).inv()
            else -> b
        }
        return convertBaseUseCase.normalizeSigned(raw, wordSize)
    }

    private fun updateFromValue(
        value: Long,
        size: Int = _state.value.wordSize,
        base: Int = _state.value.activeBase,
        lastOp: UiText? = _state.value.lastOperation,
        overflowWarning: UiText? = _state.value.overflowWarning
    ) {
        val rawInput = convertBaseUseCase.encodeRaw(value, base, size)
        _state.update {
            it.copy(
                rawValue = value,
                wordSize = size,
                activeBase = base,
                input = rawInput,
                hexValue = convertBaseUseCase.encodeUnsigned(value, 16, size),
                decValue = convertBaseUseCase.normalizeSigned(value, size).toString(),
                octValue = convertBaseUseCase.encodeUnsigned(value, 8, size),
                binValue = convertBaseUseCase.encodeUnsigned(value, 2, size),
                lastOperation = lastOp,
                overflowWarning = overflowWarning
            )
        }
    }
}
