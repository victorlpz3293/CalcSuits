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

package com.calcsuits.features.ai.domain

/**
 * AST-based Mathematical Intermediate Representation (`MathIrNode`), Recursive-Descent LaTeX/OCR
 * Parser, and Precedence-Aware Serializer compatible with CalcSuits's `MathExpressionEvaluator`.
 *
 * CRITICAL PRECEDENCE NOTE (verified in MathExpressionEvaluator.kt):
 *   precedence = { "+":1, "-":1, "*":2, "/":2, "%":2, "^":3, "u-":4 }
 *   Because unary minus ("u-") has HIGHER precedence (4) than exponentiation ("^", 3),
 *   "-x^2" in MathExpressionEvaluator evaluates as "(-x)^2".
 *   Therefore, UnaryOp("-", Power(base, exp)) MUST be serialized as "-(base^exp)"
 *   to preserve standard mathematical semantics (-4 for x=2), whereas
 *   Power(UnaryOp("-", x), 2) is serialized as "(-x)^2" (+4 for x=2).
 */
sealed interface MathIrNode {
    data class NumberLiteral(val raw: String) : MathIrNode
    data class Variable(val name: String) : MathIrNode
    data class Constant(val symbol: String) : MathIrNode
    data class UnaryOp(val op: String, val operand: MathIrNode) : MathIrNode
    data class BinaryOp(val op: String, val left: MathIrNode, val right: MathIrNode) : MathIrNode
    data class Power(val base: MathIrNode, val exponent: MathIrNode) : MathIrNode
    data class Fraction(val numerator: MathIrNode, val denominator: MathIrNode) : MathIrNode
    data class Root(val radicand: MathIrNode, val index: MathIrNode? = null) : MathIrNode
    data class Group(val inner: MathIrNode) : MathIrNode
    data class FunctionCall(val name: String, val argument: MathIrNode) : MathIrNode
    data class PercentageOf(val percent: MathIrNode, val base: MathIrNode, val keyword: String = "de") : MathIrNode
    data class Equation(val lhs: MathIrNode, val rhs: MathIrNode) : MathIrNode
    /** Recognized LaTeX operator (\operatorname{...}) not supported by MathExpressionEvaluator. */
    data class UnsupportedOperator(val name: String, val argument: MathIrNode? = null) : MathIrNode
    /** Recognized semantic LaTeX macro (\text{...}, \mbox{...}, \boldsymbol{...}, etc.) preserved without stripping. */
    data class UnsupportedMacro(val rawLatex: String) : MathIrNode
    /** Mathematical expression followed by a semantic text/unit annotation (e.g. 5 \text{m}). */
    data class TextAnnotation(val expression: MathIrNode, val annotationLatex: String) : MathIrNode
}

enum class MathExpressionKind {
    NUMERIC_EVALUABLE,
    PERCENTAGE_OF,
    EQUATION_IN_X,
    GRAPHABLE_FUNCTION_OF_X,
    UNSUPPORTED_EQUATION,
    UNSUPPORTED_VARIABLES,
    UNSUPPORTED_SEMANTIC,
    PARSE_ERROR,
}

enum class SolverCompatibility {
    /** Syntactically valid and supported by CalcSuits's deterministic Solver / 2D Graph engine. */
    COMPATIBLE,

    /**
     * Syntactically valid mathematical or symbolic formula recognized accurately,
     * but outside the current numeric / single-variable-x solver capabilities.
     */
    SYMBOLIC_UNSUPPORTED,

    /** Genuine syntax error, malformed LaTeX, or unrecognized OCR output. */
    SYNTAX_ERROR,
}

data class MathIrNormalizationResult(
    val ok: Boolean,
    val cleaned: String,
    val normalized: String,
    val ast: MathIrNode?,
    val kind: MathExpressionKind,
    val variables: List<String>,
    val warnings: List<String>,
    val error: String?,
) {
    val compatibility: SolverCompatibility
        get() = when {
            !ok || kind == MathExpressionKind.PARSE_ERROR -> SolverCompatibility.SYNTAX_ERROR
            kind == MathExpressionKind.UNSUPPORTED_VARIABLES ||
                kind == MathExpressionKind.UNSUPPORTED_EQUATION ||
                kind == MathExpressionKind.UNSUPPORTED_SEMANTIC -> SolverCompatibility.SYMBOLIC_UNSUPPORTED
            else -> SolverCompatibility.COMPATIBLE
        }

    val isSolverCompatible: Boolean
        get() = compatibility == SolverCompatibility.COMPATIBLE
}

/**
 * Deterministic normalization rules for LaTeX / OCR expressions:
 *
 * 1. **Visual vs. Semantic Macros:**
 *    - Only purely visual framing wrappers (`\underline`, `\boxed`) are unwrapped globally because
 *      removing them preserves mathematical semantics unequivocally.
 *    - `\operatorname{name}` is parsed by operator semantics: exact matches in `KNOWN_FUNCTIONS`
 *      become `FunctionCall`; unsupported operator names (e.g. `\operatorname{sen}(x)`) are
 *      preserved intact as `UnsupportedOperator` (`UNSUPPORTED_SEMANTIC`, never split or rewritten).
 *    - Text, unit, and vector/font-semantic macros (`\text`, `\mbox`, `\mathrm`, `\boldsymbol`,
 *      `\bm`, `\mathbf`, etc.) are NEVER silently stripped into variables. Exceptions are strictly
 *      scoped to: (a) `% \text{de}` / `% \text{of}` percentage connectors immediately after `%`, and
 *      (b) font wrappers inside variable subscripts (`a_{\mathrm{max}}` -> `a_max`).
 *    - Semantic accents (`\overline`, `\bar`, `\hat`, `\vec`) retain their dedicated rejection via
 *      `UNKNOWN_MACRO` so their mathematical meaning is never altered.
 *
 * 2. **Identifier Disambiguation & Implicit Multiplication:**
 *    - Reserved functions (`sin`, `cos`, ...), constants (`pi`, `e`), keywords (`mod`, `de`, `of`),
 *      and subscripted variables (`v_t`, `v_p`, `a_max`, `x_1`) are always kept intact.
 *    - A contiguous multi-letter alphabetic token (not followed by `(`) is split into implicit
 *      multiplication ONLY when it consists of 2–3 distinct Cartesian coordinate letters from
 *      `{x, y, z}` (e.g. `xy` -> `x * y`, `xy^3` -> `x * y^3`, `xyz` -> `x * y * z`).
 *    - Adjacent single-letter variables separated by numbers, powers, or groups (e.g. `x^2y`,
 *      `3x^3y`) are already separate tokens and combine naturally via parser implicit multiplication.
 *    - Any other multi-letter identifier (e.g. `abc`, `min`, `sec`, `foo`) is NEVER split; it stays
 *      intact as `IDENT(...)` and is classified safely as non-evaluable for user review/editing.
 */
object MathIrNormalizer {
    private val KNOWN_FUNCTIONS = setOf(
        "sin", "cos", "tan", "asin", "acos", "atan",
        "sinh", "cosh", "tanh", "log", "ln", "sqrt", "abs", "exp", "fact",
    )

    // Purely visual framing wrappers whose removal unambiguously preserves mathematical meaning.
    private val VISUAL_PRESENTATION_MACROS = listOf(
        "underline",
        "boxed",
    )

    // Font/text wrappers allowed ONLY inside variable subscripts (e.g. a_{\mathrm{max}} -> a_max).
    private val SUBSCRIPT_FONT_MACROS = listOf(
        "mathrm", "text", "textrm", "mathit", "mathsf", "mathtt", "mbox", "rm", "it",
    )

    // Semantic text/unit/font macros preserved intact (never converted into bare math variables).
    private val SEMANTIC_TEXT_MACROS = setOf(
        "text", "mbox", "textrm", "textbf", "textit", "textsf", "texttt",
        "mathrm", "mathit", "mathsf", "mathtt", "rm", "it",
    )

    // Semantic bold/vector/matrix notation preserved intact (never silently downgraded to scalars).
    private val SEMANTIC_VECTOR_MACROS = setOf(
        "boldsymbol", "bm", "mathbf", "bf",
    )

    // Distinct letters allowed for contiguous implicit variable products (e.g. xy, xy^3, xyz).
    private val COORDINATE_IMPLICIT_VARS = setOf('x', 'y', 'z')

    private val OPERATOR_NAME_ALLOWED = Regex("""^[a-zA-Z][a-zA-Z0-9\s]*$""")
    private val PURE_ALNUM_SUBSCRIPT = Regex("""^[a-zA-Z0-9]+$""")
    private val BRACED_SUBSCRIPT_ALLOWED = Regex("""^[a-zA-Z0-9][a-zA-Z0-9,+\-]*$""")

    private val SUPERSCRIPT_MAP = mapOf(
        '⁰' to '0', '¹' to '1', '²' to '2', '³' to '3', '⁴' to '4',
        '⁵' to '5', '⁶' to '6', '⁷' to '7', '⁸' to '8', '⁹' to '9',
    )

    private enum class TokenType {
        NUMBER, VAR, CONST, FUNC, PCT_KW, IDENT, FRAC, SQRT, UNICODE_SQRT,
        UNSUPPORTED_OPERATOR, SEMANTIC_TEXT_MACRO, SEMANTIC_VECTOR_MACRO,
        UNKNOWN_MACRO, OP, EQ, BANG, LPAREN, RPAREN, LBRACE, RBRACE, LBRACK, RBRACK, INVALID,
    }

    private data class Token(val type: TokenType, val value: String)

    data class SurfaceCleanResult(val cleaned: String, val warnings: List<String>)

    fun cleanRawOcrSurface(rawInput: String?, latexStrict: Boolean = false): SurfaceCleanResult {
        if (rawInput.isNullOrBlank()) {
            return SurfaceCleanResult("", listOf("empty_input"))
        }
        val warnings = mutableListOf<String>()
        var s = rawInput.trim()

        // Deduplicate repeated identical lines
        val rawLines = s.split(Regex("\\r?\\n")).map { it.trim() }.filter { it.isNotEmpty() }
        if (rawLines.size >= 2 && rawLines[0] == rawLines[1]) {
            warnings.add("deduplicated_repeated_lines")
            s = rawLines[0]
        }

        // Extract $$...$$ or $...$ math block
        val displayBlock = Regex("""\$\$([\s\S]*?)\$\$""").find(s)
        if (displayBlock != null) {
            s = displayBlock.groupValues[1].trim()
        } else {
            val inlineBlock = Regex("""^\$([^$]+)\$""").find(s)
            if (inlineBlock != null) {
                s = inlineBlock.groupValues[1].trim()
            } else {
                if (Regex("""^#{1,6}\s+""").containsMatchIn(s) || Regex("""^\*\*.*\*\*$""").matches(s)) {
                    warnings.add("stripped_markdown_wrapper")
                    s = s.replace(Regex("""^#{1,6}\s+"""), "")
                        .replace(Regex("""^\*\*|\*\*$"""), "")
                        .trim()
                }
                s = s.replace("$$", "").replace("$", "")
                s = s.replace(Regex("""^\\\[|\\\]$"""), "")
                    .replace(Regex("""^\\\(|\\\)$"""), "")
                    .trim()
            }
        }

        // Collapse multiline fragments
        if (Regex("""\r?\n""").containsMatchIn(s)) {
            val lines = s.split(Regex("""\r?\n""")).map { it.trim() }.filter { it.isNotEmpty() }
            if (lines.size > 1) warnings.add("multiline_ocr_fragment")
            s = lines.joinToString(" ")
        }

        // Strip trailing sentence punctuation often emitted from textbook lines (e.g. "= t," or "= 0.")
        s = s.replace(Regex("""[,;.]\s*$"""), "").trim()

        // Iteratively unwrap ONLY purely visual presentation wrappers (\underline, \boxed)
        s = unwrapVisualPresentationMacros(s)

        // Strip LaTeX sizing & spacing macros + non-breaking space ~
        s = s.replace(Regex("""\\(?:left|right|big|Big|bigg|Bigg|displaystyle|textstyle)(?![a-zA-Z])"""), "")
        s = s.replace(Regex("""\\ |\\,|\\;|\\:|\\!|\\quad(?![a-zA-Z])|\\qquad(?![a-zA-Z])|~"""), " ")

        // Normalize ASCII-caret OCR artifacts emitted on dark-mode screens: "x^{\wedge}2" -> "x^2"
        s = s.replace(Regex("""\^\s*\{\s*\\wedge\s*\}|\\wedge(?![a-zA-Z])"""), "^")

        // Normalize LaTeX operators & symbols
        s = s.replace(Regex("""\\times(?![a-zA-Z])|\\cdot(?![a-zA-Z])|\\ast(?![a-zA-Z])"""), " * ")
        s = s.replace(Regex("""\\div(?![a-zA-Z])"""), " / ")
        s = s.replace("\\%", "%")
        // Allow \text{de} / \text{of} ONLY when acting as an explicit percentage connector right after '%'
        s = s.replace(
            Regex("""%\s*\\(?:text|mbox|textrm)\s*\{\s*(de|of)\s*\}""", RegexOption.IGNORE_CASE),
            "% $1 ",
        )
        s = s.replace(Regex("""\\pi(?![a-zA-Z])"""), " pi ")

        // Normalize LaTeX function macros (\sin -> sin, etc.)
        for (fn in KNOWN_FUNCTIONS) {
            if (fn == "sqrt") continue
            s = s.replace(Regex("""\\$fn(?![a-zA-Z])"""), " $fn ")
        }

        // Normalize Unicode operators, minus, brackets, constants, and superscripts
        s = s.replace(Regex("""[×✕✖·∙]"""), "*")
        s = s.replace(Regex("""[÷∶]"""), "/")
        s = s.replace(Regex("""[−–—]"""), "-")
        s = s.replace("π", " pi ")

        // Convert square brackets to parentheses except optional root index in \sqrt[n]{...}
        s = normalizeSquareBrackets(s)

        // Normalize Unicode superscripts -> ^{digits}
        s = Regex("""[⁰¹²³⁴⁵⁶⁷⁸⁹]+""").replace(s) { m ->
            val digits = m.value.map { SUPERSCRIPT_MAP[it] ?: it }.joinToString("")
            "^{$digits}"
        }

        // Normalize decimal commas between digits (12,75 -> 12.75)
        s = s.replace(Regex("""(\d),(\d)"""), "$1.$2")

        // Disambiguate "35 x 2" -> "35 * 2"
        if (!latexStrict) {
            s = s.replace(Regex("""(\d)\s+[xX]\s+(\d)"""), "$1 * $2")
        }

        // Normalize empty-base LaTeX superscript artifacts like "X{}^{2}" -> "X^{2}"
        s = s.replace(Regex("""\{\}\s*\^"""), "^")

        // Reorder LaTeX superscript-before-subscript on a single letter (e.g. "v^{2}_{t}" -> "v_{t}^{2}")
        s = s.replace(
            Regex("""([a-zA-Z])\s*\^\s*(\{[^{}]+\}|[a-zA-Z0-9])\s*_\s*(\{[^{}]+\}|[a-zA-Z0-9])"""),
            "$1_$3^$2",
        )

        // Collapse whitespace
        s = s.replace(Regex("""\s+"""), " ").trim()
        return SurfaceCleanResult(s, warnings)
    }

    private fun normalizeSquareBrackets(input: String): String {
        val sb = StringBuilder(input.length)
        var inSqrtIndex = false
        for (i in input.indices) {
            val ch = input[i]
            when (ch) {
                '[' -> {
                    val isSqrtPrefix = i >= 5 && input.substring(i - 5, i) == "\\sqrt"
                    if (isSqrtPrefix) {
                        inSqrtIndex = true
                        sb.append('[')
                    } else {
                        sb.append('(')
                    }
                }
                ']' -> {
                    if (inSqrtIndex) {
                        inSqrtIndex = false
                        sb.append(']')
                    } else {
                        sb.append(')')
                    }
                }
                else -> sb.append(ch)
            }
        }
        return sb.toString()
    }

    private fun unwrapVisualPresentationMacros(input: String): String =
        unwrapMacros(input, VISUAL_PRESENTATION_MACROS, padWithSpaces = true)

    private fun unwrapSubscriptStyleMacros(input: String): String =
        unwrapMacros(input, SUBSCRIPT_FONT_MACROS, padWithSpaces = false)

    private fun unwrapMacros(input: String, macros: List<String>, padWithSpaces: Boolean): String {
        var s = input
        var changed = true
        var guard = 0
        while (changed && guard++ < 30) {
            changed = false
            for (macro in macros) {
                val match = Regex("""\\$macro\s*\{""").find(s)
                if (match != null) {
                    val braceStart = match.range.last
                    val grp = extractBalancedGroup(s, braceStart, '{', '}')
                    if (grp != null && grp.first.trim().isNotEmpty()) {
                        val replacement = if (padWithSpaces) " ${grp.first} " else grp.first
                        s = s.substring(0, match.range.first) + replacement + s.substring(grp.second + 1)
                        changed = true
                        break
                    }
                }
            }
        }
        return s
    }

    private fun extractBalancedGroup(str: String, startIdx: Int, openCh: Char, closeCh: Char): Pair<String, Int>? {
        if (startIdx >= str.length || str[startIdx] != openCh) return null
        var depth = 0
        for (i in startIdx until str.length) {
            if (str[i] == openCh) depth++
            else if (str[i] == closeCh) {
                depth--
                if (depth == 0) {
                    return str.substring(startIdx + 1, i) to i
                }
            }
        }
        return null
    }

    private fun tokenizeCleaned(input: String): List<Token> {
        val tokens = mutableListOf<Token>()
        var i = 0
        while (i < input.length) {
            val ch = input[i]
            if (ch.isWhitespace()) {
                i++
                continue
            }
            if (ch == '\\') {
                var j = i + 1
                while (j < input.length && input[j].isLetter()) j++
                val cmd = input.substring(i + 1, j)
                when {
                    cmd == "frac" || cmd == "dfrac" || cmd == "tfrac" -> {
                        tokens.add(Token(TokenType.FRAC, "\\frac"))
                        i = j
                    }
                    cmd == "sqrt" -> {
                        tokens.add(Token(TokenType.SQRT, "\\sqrt"))
                        i = j
                    }
                    cmd == "operatorname" -> {
                        val grp = extractMacroGroupAfter(input, j)
                        val rawName = grp?.first?.trim()?.replace(Regex("""\s+"""), " ")
                        if (grp != null && rawName != null && rawName.isNotEmpty() && OPERATOR_NAME_ALLOWED.matches(rawName)) {
                            val lowName = rawName.lowercase()
                            when {
                                lowName in KNOWN_FUNCTIONS -> tokens.add(Token(TokenType.FUNC, lowName))
                                lowName == "mod" -> tokens.add(Token(TokenType.OP, "%"))
                                else -> tokens.add(Token(TokenType.UNSUPPORTED_OPERATOR, rawName))
                            }
                            i = grp.second + 1
                        } else {
                            tokens.add(Token(TokenType.UNKNOWN_MACRO, "\\operatorname"))
                            i = j
                        }
                    }
                    cmd in SEMANTIC_TEXT_MACROS -> {
                        val grp = extractMacroGroupAfter(input, j)
                        val content = grp?.first?.trim()?.replace(Regex("""\s+"""), " ")
                        if (grp != null && !content.isNullOrEmpty()) {
                            tokens.add(Token(TokenType.SEMANTIC_TEXT_MACRO, "\\$cmd{$content}"))
                            i = grp.second + 1
                        } else {
                            tokens.add(Token(TokenType.UNKNOWN_MACRO, "\\$cmd"))
                            i = j
                        }
                    }
                    cmd in SEMANTIC_VECTOR_MACROS -> {
                        val grp = extractMacroGroupAfter(input, j)
                        val content = grp?.first?.trim()?.replace(Regex("""\s+"""), " ")
                        if (grp != null && !content.isNullOrEmpty()) {
                            tokens.add(Token(TokenType.SEMANTIC_VECTOR_MACRO, "\\$cmd{$content}"))
                            i = grp.second + 1
                        } else {
                            tokens.add(Token(TokenType.UNKNOWN_MACRO, "\\$cmd"))
                            i = j
                        }
                    }
                    cmd.isNotEmpty() -> {
                        tokens.add(Token(TokenType.UNKNOWN_MACRO, "\\$cmd"))
                        i = j
                    }
                    else -> {
                        tokens.add(Token(TokenType.INVALID, "\\"))
                        i = j
                    }
                }
                continue
            }
            if (ch == '√') {
                tokens.add(Token(TokenType.UNICODE_SQRT, "√"))
                i++
                continue
            }
            if (ch.isDigit() || ch == '.') {
                var j = i
                var dots = 0
                while (j < input.length && (input[j].isDigit() || input[j] == '.')) {
                    if (input[j] == '.') dots++
                    j++
                }
                val num = input.substring(i, j)
                if (dots > 1 || num == ".") {
                    tokens.add(Token(TokenType.INVALID, num))
                } else {
                    tokens.add(Token(TokenType.NUMBER, num))
                }
                i = j
                continue
            }
            if (ch.isLetter()) {
                var j = i
                while (j < input.length && input[j].isLetter()) j++
                val word = input.substring(i, j)
                val low = word.lowercase()
                val hasSubscript = j < input.length && input[j] == '_'
                if (hasSubscript) {
                    when {
                        low in KNOWN_FUNCTIONS -> {
                            // e.g. \log_{2}(x) is not supported as a subscripted variable; preserve as unknown/invalid
                            tokens.add(Token(TokenType.IDENT, word))
                            i = j
                        }
                        word.length == 1 -> {
                            val sub = parseSubscriptAt(input, j)
                            if (sub != null) {
                                tokens.add(Token(TokenType.VAR, formatSubscriptedVarName(low, sub.first)))
                                i = sub.second
                            } else {
                                tokens.add(Token(TokenType.VAR, low))
                                i = j
                            }
                        }
                        isUnambiguousCoordinateProduct(low) -> {
                            // Implicit coordinate product ending in a subscripted variable (e.g. xy_{1} -> x * y_1)
                            for (k in 0 until low.length - 1) {
                                tokens.add(Token(TokenType.VAR, low[k].toString()))
                            }
                            val lastChar = low.last().toString()
                            val sub = parseSubscriptAt(input, j)
                            if (sub != null) {
                                tokens.add(Token(TokenType.VAR, formatSubscriptedVarName(lastChar, sub.first)))
                                i = sub.second
                            } else {
                                tokens.add(Token(TokenType.VAR, lastChar))
                                i = j
                            }
                        }
                        else -> {
                            tokens.add(Token(TokenType.IDENT, word))
                            i = j
                        }
                    }
                    continue
                }
                when {
                    low == "pi" || low == "e" -> tokens.add(Token(TokenType.CONST, low))
                    low == "mod" -> tokens.add(Token(TokenType.OP, "%"))
                    low == "de" || low == "of" -> tokens.add(Token(TokenType.PCT_KW, low))
                    low in KNOWN_FUNCTIONS -> tokens.add(Token(TokenType.FUNC, low))
                    word.length == 1 -> tokens.add(Token(TokenType.VAR, low))
                    isUnambiguousCoordinateProduct(low) && !isFollowedByOpenParen(input, j) -> {
                        // Deterministic implicit product limited strictly to distinct Cartesian coordinates {x, y, z}
                        for (c in low) {
                            tokens.add(Token(TokenType.VAR, c.toString()))
                        }
                    }
                    else -> tokens.add(Token(TokenType.IDENT, word))
                }
                i = j
                continue
            }
            if (ch in "+-*/%^=!") {
                val type = when (ch) {
                    '=' -> TokenType.EQ
                    '!' -> TokenType.BANG
                    else -> TokenType.OP
                }
                tokens.add(Token(type, ch.toString()))
                i++
                continue
            }
            when (ch) {
                '(' -> tokens.add(Token(TokenType.LPAREN, "("))
                ')' -> tokens.add(Token(TokenType.RPAREN, ")"))
                '{' -> tokens.add(Token(TokenType.LBRACE, "{"))
                '}' -> tokens.add(Token(TokenType.RBRACE, "}"))
                '[' -> tokens.add(Token(TokenType.LBRACK, "["))
                ']' -> tokens.add(Token(TokenType.RBRACK, "]"))
                else -> tokens.add(Token(TokenType.INVALID, ch.toString()))
            }
            i++
        }
        return tokens
    }

    private fun extractMacroGroupAfter(input: String, afterCmdIdx: Int): Pair<String, Int>? {
        var braceIdx = afterCmdIdx
        while (braceIdx < input.length && input[braceIdx].isWhitespace()) braceIdx++
        if (braceIdx >= input.length || input[braceIdx] != '{') return null
        return extractBalancedGroup(input, braceIdx, '{', '}')
    }

    private fun isUnambiguousCoordinateProduct(low: String): Boolean {
        if (low.length !in 2..3) return false
        if (!low.all { it in COORDINATE_IMPLICIT_VARS }) return false
        return low.toSet().size == low.length
    }

    private fun isFollowedByOpenParen(input: String, idx: Int): Boolean {
        var k = idx
        while (k < input.length && input[k].isWhitespace()) k++
        return k < input.length && input[k] == '('
    }

    private fun parseSubscriptAt(input: String, underscoreIdx: Int): Pair<String, Int>? {
        if (underscoreIdx >= input.length || input[underscoreIdx] != '_') return null
        val k = underscoreIdx + 1
        var braceIdx = k
        while (braceIdx < input.length && input[braceIdx].isWhitespace()) braceIdx++
        return if (braceIdx < input.length && input[braceIdx] == '{') {
            val grp = extractBalancedGroup(input, braceIdx, '{', '}') ?: return null
            val unwrapped = unwrapSubscriptStyleMacros(grp.first)
            val compact = unwrapped.trim().replace(Regex("""\s+"""), "")
            if (compact.isEmpty() || !BRACED_SUBSCRIPT_ALLOWED.matches(compact)) return null
            compact to (grp.second + 1)
        } else {
            if (k >= input.length || !input[k].isLetterOrDigit()) return null
            var end = k
            while (end < input.length && input[end].isLetterOrDigit()) end++
            input.substring(k, end) to end
        }
    }

    private fun formatSubscriptedVarName(base: String, subscript: String): String {
        return if (PURE_ALNUM_SUBSCRIPT.matches(subscript)) {
            "${base}_$subscript"
        } else {
            "${base}_{$subscript}"
        }
    }

    private class Parser(private val tokens: List<Token>) {
        private var pos = 0

        private fun peek(offset: Int = 0): Token? = tokens.getOrNull(pos + offset)
        private fun consume(): Token? = if (pos < tokens.size) tokens[pos++] else null
        private fun expect(type: TokenType): Token {
            val t = peek()
            if (t == null || t.type != type) {
                throw IllegalArgumentException(
                    "Expected $type but found ${if (t != null) "${t.type}(${t.value})" else "EOF"}"
                )
            }
            return consume()!!
        }

        fun parseTopLevel(): MathIrNode {
            if (tokens.isEmpty()) throw IllegalArgumentException("Empty expression")
            val saved = pos
            runCatching {
                val maybePct = tryParsePercentageOf()
                if (maybePct != null && peek() == null) return maybePct
            }
            pos = saved

            val lhs = parseAdditive()
            if (peek()?.type == TokenType.EQ) {
                consume()
                val rhs = parseAdditive()
                if (peek() != null) {
                    throw IllegalArgumentException("Unexpected token after equation: ${peek()!!.value}")
                }
                return MathIrNode.Equation(lhs, rhs)
            }
            if (peek() != null) {
                throw IllegalArgumentException("Unexpected trailing token: ${peek()!!.value}")
            }
            return lhs
        }

        private fun tryParsePercentageOf(): MathIrNode? {
            val pctExpr = parseUnary()
            val opTok = peek()
            if (opTok?.type == TokenType.OP && opTok.value == "%") {
                consume()
                val kwTok = peek()
                if (kwTok?.type == TokenType.PCT_KW) {
                    val kw = consume()!!.value
                    val baseExpr = parseAdditive()
                    return MathIrNode.PercentageOf(pctExpr, baseExpr, kw)
                }
            }
            return null
        }

        private fun parseAdditive(): MathIrNode {
            var left = parseMultiplicative()
            while (peek()?.type == TokenType.OP && (peek()!!.value == "+" || peek()!!.value == "-")) {
                val op = consume()!!.value
                val right = parseMultiplicative()
                left = MathIrNode.BinaryOp(op, left, right)
            }
            return left
        }

        private fun canStartImplicitFactor(tok: Token?): Boolean {
            if (tok == null) return false
            return tok.type == TokenType.VAR ||
                tok.type == TokenType.CONST ||
                tok.type == TokenType.FUNC ||
                tok.type == TokenType.UNSUPPORTED_OPERATOR ||
                tok.type == TokenType.SEMANTIC_VECTOR_MACRO ||
                tok.type == TokenType.LPAREN ||
                tok.type == TokenType.FRAC ||
                tok.type == TokenType.SQRT ||
                tok.type == TokenType.UNICODE_SQRT
        }

        private fun canStartOperatorArg(tok: Token?): Boolean {
            if (tok == null) return false
            return tok.type == TokenType.NUMBER ||
                tok.type == TokenType.LBRACE ||
                canStartImplicitFactor(tok)
        }

        private fun parseMultiplicative(): MathIrNode {
            var left = parseUnary()
            while (true) {
                val tok = peek()
                if (tok?.type == TokenType.OP && (tok.value == "*" || tok.value == "/" || tok.value == "%")) {
                    val op = consume()!!.value
                    val right = parseUnary()
                    left = MathIrNode.BinaryOp(op, left, right)
                } else if (canStartImplicitFactor(tok)) {
                    val right = parsePower()
                    left = MathIrNode.BinaryOp("*", left, right)
                } else {
                    break
                }
            }
            return left
        }

        private fun parseUnary(): MathIrNode {
            val tok = peek()
            if (tok?.type == TokenType.OP && tok.value == "-") {
                consume()
                return MathIrNode.UnaryOp("-", parseUnary())
            }
            if (tok?.type == TokenType.OP && tok.value == "+") {
                consume()
                return parseUnary()
            }
            return parsePower()
        }

        private fun parsePower(): MathIrNode {
            val base = parsePostfix()
            if (peek()?.type == TokenType.OP && peek()!!.value == "^") {
                consume()
                val exponent = parseUnary()
                return MathIrNode.Power(base, exponent)
            }
            return base
        }

        private fun parsePostfix(): MathIrNode {
            var node = parsePrimary()
            while (true) {
                val next = peek()
                when (next?.type) {
                    TokenType.BANG -> {
                        consume()
                        node = MathIrNode.FunctionCall("fact", node)
                    }
                    TokenType.SEMANTIC_TEXT_MACRO -> {
                        consume()
                        node = MathIrNode.TextAnnotation(node, next.value)
                    }
                    else -> break
                }
            }
            return node
        }

        private fun parseLatexArg(): MathIrNode {
            if (peek()?.type == TokenType.LBRACE) {
                consume()
                val inner = parseAdditive()
                expect(TokenType.RBRACE)
                return inner
            }
            return parsePrimary()
        }

        private fun parsePrimary(): MathIrNode {
            val tok = peek() ?: throw IllegalArgumentException("Unexpected end of expression")
            return when (tok.type) {
                TokenType.NUMBER -> {
                    consume()
                    MathIrNode.NumberLiteral(tok.value)
                }
                TokenType.VAR -> {
                    consume()
                    MathIrNode.Variable(tok.value)
                }
                TokenType.CONST -> {
                    consume()
                    MathIrNode.Constant(tok.value)
                }
                TokenType.FRAC -> {
                    consume()
                    val num = parseLatexArg()
                    val den = parseLatexArg()
                    MathIrNode.Fraction(num, den)
                }
                TokenType.SQRT -> {
                    consume()
                    var index: MathIrNode? = null
                    if (peek()?.type == TokenType.LBRACK) {
                        consume()
                        index = parseAdditive()
                        expect(TokenType.RBRACK)
                    }
                    val radicand = parseLatexArg()
                    MathIrNode.Root(radicand, index)
                }
                TokenType.UNICODE_SQRT -> {
                    consume()
                    if (peek()?.type == TokenType.LPAREN) {
                        consume()
                        val rad = parseAdditive()
                        expect(TokenType.RPAREN)
                        MathIrNode.Root(rad, null)
                    } else {
                        val rad = parsePower()
                        MathIrNode.Root(rad, null)
                    }
                }
                TokenType.FUNC -> {
                    val fn = consume()!!.value
                    val arg = if (peek()?.type == TokenType.LPAREN) {
                        consume()
                        val a = parseAdditive()
                        expect(TokenType.RPAREN)
                        a
                    } else {
                        parsePower()
                    }
                    if (fn == "sqrt") MathIrNode.Root(arg, null) else MathIrNode.FunctionCall(fn, arg)
                }
                TokenType.UNSUPPORTED_OPERATOR -> {
                    val opName = consume()!!.value
                    val arg = when {
                        peek()?.type == TokenType.LPAREN -> {
                            consume()
                            val a = parseAdditive()
                            expect(TokenType.RPAREN)
                            a
                        }
                        canStartOperatorArg(peek()) -> parsePower()
                        else -> null
                    }
                    MathIrNode.UnsupportedOperator(opName, arg)
                }
                TokenType.SEMANTIC_TEXT_MACRO, TokenType.SEMANTIC_VECTOR_MACRO -> {
                    consume()
                    MathIrNode.UnsupportedMacro(tok.value)
                }
                TokenType.LPAREN -> {
                    consume()
                    val inner = parseAdditive()
                    expect(TokenType.RPAREN)
                    MathIrNode.Group(inner)
                }
                TokenType.LBRACE -> {
                    consume()
                    val inner = parseAdditive()
                    expect(TokenType.RBRACE)
                    inner
                }
                else -> throw IllegalArgumentException("Unsupported or invalid token: ${tok.type}(${tok.value})")
            }
        }
    }

    private fun nodePrecedence(node: MathIrNode): Int = when (node) {
        is MathIrNode.Equation, is MathIrNode.PercentageOf -> 0
        is MathIrNode.BinaryOp -> if (node.op == "+" || node.op == "-") 1 else 2
        is MathIrNode.Fraction -> 2
        is MathIrNode.UnaryOp -> 3
        is MathIrNode.Power -> 4
        else -> 5
    }

    private fun isSimpleAtom(node: MathIrNode): Boolean =
        node is MathIrNode.NumberLiteral || node is MathIrNode.Variable || node is MathIrNode.Constant

    fun serializeToCalcSuits(node: MathIrNode): String = when (node) {
        is MathIrNode.NumberLiteral -> node.raw
        is MathIrNode.Variable -> node.name
        is MathIrNode.Constant -> node.symbol
        is MathIrNode.Group -> "(${serializeToCalcSuits(node.inner)})"
        is MathIrNode.UnaryOp -> {
            val inner = node.operand
            if (node.op == "-" && (inner is MathIrNode.Power || inner is MathIrNode.BinaryOp || inner is MathIrNode.Fraction)) {
                "-(${serializeToCalcSuits(inner)})"
            } else {
                "${node.op}${serializeToCalcSuits(inner)}"
            }
        }
        is MathIrNode.BinaryOp -> {
            val p = nodePrecedence(node)
            val leftStr = if (nodePrecedence(node.left) < p) {
                "(${serializeToCalcSuits(node.left)})"
            } else {
                serializeToCalcSuits(node.left)
            }
            val needRightParen = nodePrecedence(node.right) < p ||
                ((node.op == "-" || node.op == "/") && nodePrecedence(node.right) == p)
            val rightStr = if (needRightParen) {
                "(${serializeToCalcSuits(node.right)})"
            } else {
                serializeToCalcSuits(node.right)
            }
            "$leftStr ${node.op} $rightStr"
        }
        is MathIrNode.Fraction -> {
            val numStr = if (isSimpleAtom(node.numerator) || node.numerator is MathIrNode.Group) {
                serializeToCalcSuits(node.numerator)
            } else {
                "(${serializeToCalcSuits(node.numerator)})"
            }
            val denStr = if (isSimpleAtom(node.denominator) || node.denominator is MathIrNode.Group) {
                serializeToCalcSuits(node.denominator)
            } else {
                "(${serializeToCalcSuits(node.denominator)})"
            }
            "$numStr / $denStr"
        }
        is MathIrNode.Power -> {
            val baseNeedsParen = node.base is MathIrNode.UnaryOp ||
                node.base is MathIrNode.BinaryOp ||
                node.base is MathIrNode.Fraction ||
                node.base is MathIrNode.Power
            val baseStr = if (baseNeedsParen) {
                "(${serializeToCalcSuits(node.base)})"
            } else {
                serializeToCalcSuits(node.base)
            }
            val expNeedsParen = node.exponent is MathIrNode.BinaryOp ||
                node.exponent is MathIrNode.Fraction ||
                node.exponent is MathIrNode.UnaryOp ||
                node.exponent is MathIrNode.Power
            val expStr = if (expNeedsParen) {
                "(${serializeToCalcSuits(node.exponent)})"
            } else {
                serializeToCalcSuits(node.exponent)
            }
            "$baseStr^$expStr"
        }
        is MathIrNode.Root -> {
            val radStr = serializeToCalcSuits(node.radicand)
            if (node.index == null) {
                "sqrt($radStr)"
            } else {
                val idxStr = serializeToCalcSuits(node.index)
                val baseWrapped = if (isSimpleAtom(node.radicand)) radStr else "($radStr)"
                val idxWrapped = if (isSimpleAtom(node.index)) idxStr else "($idxStr)"
                "$baseWrapped^(1 / $idxWrapped)"
            }
        }
        is MathIrNode.FunctionCall -> {
            if (node.name == "fact") {
                val argStr = if (isSimpleAtom(node.argument)) {
                    serializeToCalcSuits(node.argument)
                } else {
                    "(${serializeToCalcSuits(node.argument)})"
                }
                "$argStr!"
            } else {
                "${node.name}(${serializeToCalcSuits(node.argument)})"
            }
        }
        is MathIrNode.PercentageOf -> {
            "${serializeToCalcSuits(node.percent)}% ${node.keyword} ${serializeToCalcSuits(node.base)}"
        }
        is MathIrNode.Equation -> {
            "${serializeToCalcSuits(node.lhs)} = ${serializeToCalcSuits(node.rhs)}"
        }
        is MathIrNode.UnsupportedOperator -> {
            if (node.argument != null) {
                "\\operatorname{${node.name}}(${serializeToCalcSuits(node.argument)})"
            } else {
                "\\operatorname{${node.name}}"
            }
        }
        is MathIrNode.UnsupportedMacro -> node.rawLatex
        is MathIrNode.TextAnnotation -> "${serializeToCalcSuits(node.expression)} ${node.annotationLatex}"
    }

    fun collectVariables(node: MathIrNode, acc: LinkedHashSet<String> = LinkedHashSet()): Set<String> {
        when (node) {
            is MathIrNode.Variable -> acc.add(node.name)
            is MathIrNode.UnaryOp -> collectVariables(node.operand, acc)
            is MathIrNode.BinaryOp -> {
                collectVariables(node.left, acc)
                collectVariables(node.right, acc)
            }
            is MathIrNode.Power -> {
                collectVariables(node.base, acc)
                collectVariables(node.exponent, acc)
            }
            is MathIrNode.Fraction -> {
                collectVariables(node.numerator, acc)
                collectVariables(node.denominator, acc)
            }
            is MathIrNode.Root -> {
                collectVariables(node.radicand, acc)
                node.index?.let { collectVariables(it, acc) }
            }
            is MathIrNode.Group -> collectVariables(node.inner, acc)
            is MathIrNode.FunctionCall -> collectVariables(node.argument, acc)
            is MathIrNode.PercentageOf -> {
                collectVariables(node.percent, acc)
                collectVariables(node.base, acc)
            }
            is MathIrNode.Equation -> {
                collectVariables(node.lhs, acc)
                collectVariables(node.rhs, acc)
            }
            is MathIrNode.UnsupportedOperator -> node.argument?.let { collectVariables(it, acc) }
            is MathIrNode.TextAnnotation -> collectVariables(node.expression, acc)
            is MathIrNode.UnsupportedMacro, is MathIrNode.NumberLiteral, is MathIrNode.Constant -> Unit
        }
        return acc
    }

    private fun collectSemanticWarnings(node: MathIrNode, acc: MutableList<String>) {
        when (node) {
            is MathIrNode.UnsupportedOperator -> {
                acc.add("unsupported_operator:${node.name}")
                node.argument?.let { collectSemanticWarnings(it, acc) }
            }
            is MathIrNode.UnsupportedMacro -> acc.add("unsupported_semantic_macro:${node.rawLatex}")
            is MathIrNode.TextAnnotation -> {
                collectSemanticWarnings(node.expression, acc)
                acc.add("unsupported_semantic_macro:${node.annotationLatex}")
            }
            is MathIrNode.UnaryOp -> collectSemanticWarnings(node.operand, acc)
            is MathIrNode.BinaryOp -> {
                collectSemanticWarnings(node.left, acc)
                collectSemanticWarnings(node.right, acc)
            }
            is MathIrNode.Power -> {
                collectSemanticWarnings(node.base, acc)
                collectSemanticWarnings(node.exponent, acc)
            }
            is MathIrNode.Fraction -> {
                collectSemanticWarnings(node.numerator, acc)
                collectSemanticWarnings(node.denominator, acc)
            }
            is MathIrNode.Root -> {
                collectSemanticWarnings(node.radicand, acc)
                node.index?.let { collectSemanticWarnings(it, acc) }
            }
            is MathIrNode.Group -> collectSemanticWarnings(node.inner, acc)
            is MathIrNode.FunctionCall -> collectSemanticWarnings(node.argument, acc)
            is MathIrNode.PercentageOf -> {
                collectSemanticWarnings(node.percent, acc)
                collectSemanticWarnings(node.base, acc)
            }
            is MathIrNode.Equation -> {
                collectSemanticWarnings(node.lhs, acc)
                collectSemanticWarnings(node.rhs, acc)
            }
            is MathIrNode.NumberLiteral, is MathIrNode.Variable, is MathIrNode.Constant -> Unit
        }
    }

    fun normalize(rawInput: String?, latexStrict: Boolean = false): MathIrNormalizationResult {
        val surface = cleanRawOcrSurface(rawInput, latexStrict)
        val tokens = tokenizeCleaned(surface.cleaned)
        return try {
            val ast = Parser(tokens).parseTopLevel()
            val normalized = serializeToCalcSuits(ast)
            val vars = collectVariables(ast).toList()
            val semanticWarnings = mutableListOf<String>()
            collectSemanticWarnings(ast, semanticWarnings)
            val allWarnings = if (semanticWarnings.isEmpty()) surface.warnings else surface.warnings + semanticWarnings
            val kind = when {
                semanticWarnings.isNotEmpty() -> MathExpressionKind.UNSUPPORTED_SEMANTIC
                ast is MathIrNode.PercentageOf -> {
                    if (vars.isEmpty() && isSimpleNumericNode(ast.percent) && isSimpleNumericNode(ast.base)) {
                        MathExpressionKind.PERCENTAGE_OF
                    } else {
                        MathExpressionKind.UNSUPPORTED_VARIABLES
                    }
                }
                ast is MathIrNode.Equation -> {
                    if (vars.size == 1 && vars[0] == "x") MathExpressionKind.EQUATION_IN_X
                    else MathExpressionKind.UNSUPPORTED_EQUATION
                }
                vars.size == 1 && vars[0] == "x" -> MathExpressionKind.GRAPHABLE_FUNCTION_OF_X
                vars.isNotEmpty() -> MathExpressionKind.UNSUPPORTED_VARIABLES
                else -> MathExpressionKind.NUMERIC_EVALUABLE
            }
            MathIrNormalizationResult(
                ok = true,
                cleaned = surface.cleaned,
                normalized = normalized,
                ast = ast,
                kind = kind,
                variables = vars,
                warnings = allWarnings,
                error = null,
            )
        } catch (e: Exception) {
            MathIrNormalizationResult(
                ok = false,
                cleaned = surface.cleaned,
                normalized = surface.cleaned,
                ast = null,
                kind = MathExpressionKind.PARSE_ERROR,
                variables = emptyList(),
                warnings = surface.warnings,
                error = e.message ?: "Parse error",
            )
        }
    }

    private fun isSimpleNumericNode(node: MathIrNode): Boolean = when (node) {
        is MathIrNode.NumberLiteral -> true
        is MathIrNode.UnaryOp -> node.op == "-" && node.operand is MathIrNode.NumberLiteral
        else -> false
    }
}
