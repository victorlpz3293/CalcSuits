package com.calcsuits.domain.usecase.programmer

import java.math.BigInteger
import javax.inject.Inject

sealed interface DecodeWithinWidthResult {
    data class Success(val normalizedValue: Long) : DecodeWithinWidthResult
    data object Overflow : DecodeWithinWidthResult
    data object Invalid : DecodeWithinWidthResult
}

class ConvertBaseUseCase @Inject constructor() {

    fun decode(value: String, fromBase: Int): Long? {
        val cleaned = value.trim().replace(" ", "")
        if (cleaned.isEmpty()) return 0L
        return try {
            if (fromBase == 10) {
                cleaned.toLong(10)
            } else {
                java.lang.Long.parseUnsignedLong(cleaned, fromBase)
            }
        } catch (_: Exception) {
            try {
                cleaned.toLong(fromBase)
            } catch (_: Exception) {
                null
            }
        }
    }

    /**
     * Decodes [value] in [fromBase] and verifies it fits within [wordSize] bits without silent wraparound:
     * - Base 10 (DEC): signed two's complement range `[-2^(w-1), 2^(w-1) - 1]`.
     * - Bases 2/8/16 (BIN/OCT/HEX): unsigned bit-pattern range `[0, 2^w - 1]`.
     */
    fun decodeWithinWordSize(value: String, fromBase: Int, wordSize: Int): DecodeWithinWidthResult {
        val cleaned = value.trim().replace(" ", "")
        if (cleaned.isEmpty()) return DecodeWithinWidthResult.Success(0L)
        val parsed = try {
            BigInteger(cleaned, fromBase)
        } catch (_: NumberFormatException) {
            return DecodeWithinWidthResult.Invalid
        }
        val fits = if (fromBase == 10) {
            val min = BigInteger.ONE.shiftLeft(wordSize - 1).negate()
            val max = BigInteger.ONE.shiftLeft(wordSize - 1).subtract(BigInteger.ONE)
            parsed >= min && parsed <= max
        } else {
            val max = BigInteger.ONE.shiftLeft(wordSize).subtract(BigInteger.ONE)
            parsed >= BigInteger.ZERO && parsed <= max
        }
        if (!fits) return DecodeWithinWidthResult.Overflow
        return DecodeWithinWidthResult.Success(normalizeSigned(parsed.toLong(), wordSize))
    }

    fun signedMin(wordSize: Int): Long =
        if (wordSize == 64) Long.MIN_VALUE else -(1L shl (wordSize - 1))

    fun signedMax(wordSize: Int): Long =
        if (wordSize == 64) Long.MAX_VALUE else (1L shl (wordSize - 1)) - 1L

    fun encodeUnsigned(value: Long, toBase: Int, wordSize: Int): String {
        val masked = if (wordSize == 64) value else value and maskFor(wordSize)
        return when (toBase) {
            2 -> {
                val padded = java.lang.Long.toBinaryString(masked).padStart(wordSize, '0')
                padded.chunked(4).joinToString(" ")
            }
            8 -> java.lang.Long.toOctalString(masked)
            10 -> normalizeSigned(value, wordSize).toString()
            16 -> formatGrouped(java.lang.Long.toHexString(masked).uppercase(), 4)
            else -> java.lang.Long.toUnsignedString(masked, toBase).uppercase()
        }
    }

    fun encodeRaw(value: Long, toBase: Int, wordSize: Int): String {
        val masked = if (wordSize == 64) value else value and maskFor(wordSize)
        return when (toBase) {
            2 -> java.lang.Long.toBinaryString(masked)
            8 -> java.lang.Long.toOctalString(masked)
            10 -> normalizeSigned(value, wordSize).toString()
            16 -> java.lang.Long.toHexString(masked).uppercase()
            else -> java.lang.Long.toUnsignedString(masked, toBase).uppercase()
        }
    }

    fun maskFor(size: Int): Long = when (size) {
        8 -> 0xFFL
        16 -> 0xFFFFL
        32 -> 0xFFFFFFFFL
        else -> -1L
    }

    fun normalizeSigned(value: Long, size: Int): Long {
        if (size == 64) return value
        val masked = value and maskFor(size)
        val signBit = 1L shl (size - 1)
        return if ((masked and signBit) != 0L) masked - (1L shl size) else masked
    }

    private fun formatGrouped(raw: String, groupSize: Int): String {
        if (raw.length <= groupSize) return raw
        val reversed = raw.reversed().chunked(groupSize).joinToString(" ")
        return reversed.reversed()
    }
}
