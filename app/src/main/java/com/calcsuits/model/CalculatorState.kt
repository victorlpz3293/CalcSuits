package com.calcsuits.model

import com.calcsuits.domain.model.UiText

data class CalculatorHistoryEntry(
    val expression: String,
    val result: String
)

data class CalculatorState(
    val expression: String = "",
    val previousExpression: String = "",
    val livePreview: String = "",
    val errorMessage: UiText? = null,
    val memory: String = "0",
    val history: List<CalculatorHistoryEntry> = emptyList(),
    val isScientificExpanded: Boolean = false,
    val useRadians: Boolean = false,
    val hapticEnabled: Boolean = true,
    val decimalPrecision: Int = 8,
    val justCalculated: Boolean = false
)
