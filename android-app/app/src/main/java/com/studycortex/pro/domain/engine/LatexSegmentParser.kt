package com.studycortex.pro.domain.engine

/**
 * Pure-Kotlin LaTeX segment tokenizer, sanitizer, and graceful Unicode fallback.
 * Parses mixed prose + display math ($$...$$, \[...\]) + inline math ($...$, \(...\))
 * + naked LaTeX formulas, while safeguarding literal currency like "$50 and $80".
 */
object LatexSegmentParser {

    sealed interface MathTextBlock {
        data class DisplayMath(val latex: String) : MathTextBlock
        data class Paragraph(val segments: List<InlineSegment>) : MathTextBlock
    }

    sealed interface InlineSegment {
        data class Text(val content: String) : InlineSegment
        data class Math(val latex: String) : InlineSegment
    }

    private val KNOWN_LATEX_COMMAND_REGEX = Regex(
        """\\(?:frac|dfrac|tfrac|cfrac|sqrt|cbrt|int|iint|iiint|oint|sum|prod|lim|vec|overrightarrow|hat|bar|overline|underline|tilde|dot|ddot|binom|choose|begin|end|left|right|mathrm|mathbf|mathit|mathcal|mathbb|text|textbf|textit|ce|alpha|beta|gamma|delta|epsilon|varepsilon|zeta|eta|theta|vartheta|iota|kappa|lambda|mu|nu|xi|pi|rho|sigma|tau|upsilon|phi|varphi|chi|psi|omega|Gamma|Delta|Theta|Lambda|Xi|Pi|Sigma|Upsilon|Phi|Psi|Omega|pm|mp|times|div|cdot|ast|star|circ|bullet|le|leq|ge|geq|neq|ne|approx|equiv|cong|sim|propto|infty|partial|nabla|forall|exists|in|notin|subset|subseteq|cup|cap|emptyset|rightarrow|to|leftarrow|leftrightarrow|Rightarrow|implies|Leftarrow|Leftrightarrow|iff|uparrow|downarrow|sin|cos|tan|cot|sec|csc|arcsin|arccos|arctan|ln|log|exp|triangle|angle|perp|parallel)\b"""
    )

    private val SUB_SUPER_BRACED_REGEX = Regex("""[\^_]\{[^}]+\}""")

    private val CURRENCY_PROSE_WORDS_REGEX = Regex("""\b(?:and|or|to|for|at|in|of|per|with|from|than|each|only|is|are|was)\b""", RegexOption.IGNORE_CASE)

    fun containsMath(raw: String): Boolean {
        if (raw.isBlank()) return false
        if (raw.contains("$$") || raw.contains("\\[") || raw.contains("\\(")) return true
        if (raw.indexOf('$') >= 0) {
            val blocks = parseBlocks(raw)
            if (blocks.any { it is MathTextBlock.DisplayMath || (it is MathTextBlock.Paragraph && it.segments.any { s -> s is InlineSegment.Math }) }) {
                return true
            }
        }
        return KNOWN_LATEX_COMMAND_REGEX.containsMatchIn(raw) || SUB_SUPER_BRACED_REGEX.containsMatchIn(raw)
    }

    fun parseBlocks(raw: String): List<MathTextBlock> {
        if (raw.isEmpty()) return emptyList()
        val normalizedNewlines = raw.replace("\r\n", "\n").replace('\r', '\n')
        val out = mutableListOf<MathTextBlock>()

        var i = 0
        val n = normalizedNewlines.length
        val proseBuf = StringBuilder()

        fun flushProse() {
            if (proseBuf.isEmpty()) return
            val chunk = proseBuf.toString()
            proseBuf.setLength(0)
            val lines = chunk.split('\n')
            for ((idx, line) in lines.withIndex()) {
                if (line.isEmpty()) {
                    // Preserve intentional blank lines between paragraphs without trailing noise
                    if (idx > 0 && idx < lines.lastIndex && out.lastOrNull() != ParagraphEmptyMarker) {
                        out.add(MathTextBlock.Paragraph(listOf(InlineSegment.Text(""))))
                    }
                    continue
                }
                val segs = parseInlineSegments(line)
                if (segs.isNotEmpty()) {
                    out.add(MathTextBlock.Paragraph(segs))
                }
            }
        }

        while (i < n) {
            // Escaped \$
            if (normalizedNewlines[i] == '\\' && i + 1 < n && normalizedNewlines[i + 1] == '$') {
                proseBuf.append("\\$")
                i += 2
                continue
            }
            // Display math $$ ... $$
            if (normalizedNewlines.startsWith("$$", i)) {
                val closeIdx = findClosingDoubleDollar(normalizedNewlines, i + 2)
                if (closeIdx > i + 2) {
                    val inner = normalizedNewlines.substring(i + 2, closeIdx).trim()
                    if (inner.isNotEmpty()) {
                        flushProse()
                        out.add(MathTextBlock.DisplayMath(inner))
                        i = closeIdx + 2
                        // Skip single trailing newline right after $$ block
                        if (i < n && normalizedNewlines[i] == '\n') i++
                        continue
                    }
                }
            }
            // Display math \[ ... \]
            if (normalizedNewlines.startsWith("\\[", i)) {
                val closeIdx = normalizedNewlines.indexOf("\\]", i + 2)
                if (closeIdx > i + 2) {
                    val inner = normalizedNewlines.substring(i + 2, closeIdx).trim()
                    if (inner.isNotEmpty()) {
                        flushProse()
                        out.add(MathTextBlock.DisplayMath(inner))
                        i = closeIdx + 2
                        if (i < n && normalizedNewlines[i] == '\n') i++
                        continue
                    }
                }
            }
            proseBuf.append(normalizedNewlines[i])
            i++
        }
        flushProse()
        return out
    }

    private val ParagraphEmptyMarker = MathTextBlock.Paragraph(listOf(InlineSegment.Text("")))

    private fun findClosingDoubleDollar(s: String, start: Int): Int {
        var idx = start
        while (idx + 1 < s.length) {
            if (s[idx] == '\\' && s[idx + 1] == '$') {
                idx += 2
                continue
            }
            if (s[idx] == '$' && s[idx + 1] == '$') {
                return idx
            }
            idx++
        }
        return -1
    }

    fun parseInlineSegments(line: String): List<InlineSegment> {
        if (line.isEmpty()) return emptyList()

        // If line has no explicit math delimiters ($ or \(), check for naked LaTeX commands
        val hasExplicitDelimiter = line.contains('$') || line.contains("\\(")
        val workingLine = if (!hasExplicitDelimiter &&
            (KNOWN_LATEX_COMMAND_REGEX.containsMatchIn(line) || SUB_SUPER_BRACED_REGEX.containsMatchIn(line))
        ) {
            if (looksLikePureNakedFormula(line)) {
                return listOf(InlineSegment.Math(line.trim()))
            } else {
                autoWrapNakedLatexSpans(line)
            }
        } else {
            line
        }

        val segments = mutableListOf<InlineSegment>()
        val textBuf = StringBuilder()
        var i = 0
        val n = workingLine.length

        fun flushText() {
            if (textBuf.isNotEmpty()) {
                segments.add(InlineSegment.Text(textBuf.toString()))
                textBuf.setLength(0)
            }
        }

        while (i < n) {
            val c = workingLine[i]
            // Escaped \$ -> literal $
            if (c == '\\' && i + 1 < n && workingLine[i + 1] == '$') {
                textBuf.append('$')
                i += 2
                continue
            }
            // Inline \( ... \)
            if (c == '\\' && i + 1 < n && workingLine[i + 1] == '(') {
                val closeIdx = workingLine.indexOf("\\)", i + 2)
                if (closeIdx > i + 2) {
                    val inner = workingLine.substring(i + 2, closeIdx).trim()
                    if (inner.isNotEmpty()) {
                        flushText()
                        segments.add(InlineSegment.Math(inner))
                        i = closeIdx + 2
                        continue
                    }
                }
            }
            // Inline $ ... $
            if (c == '$') {
                val closeIdx = findClosingSingleDollar(workingLine, i + 1)
                if (closeIdx > i + 1) {
                    val rawInner = workingLine.substring(i + 1, closeIdx)
                    val nextCharAfterClose = if (closeIdx + 1 < n) workingLine[closeIdx + 1] else '\u0000'
                    if (!isLikelyCurrencyPair(rawInner, nextCharAfterClose) && rawInner.trim().isNotEmpty()) {
                        flushText()
                        segments.add(InlineSegment.Math(rawInner.trim()))
                        i = closeIdx + 1
                        continue
                    }
                }
                textBuf.append('$')
                i++
                continue
            }
            textBuf.append(c)
            i++
        }
        flushText()
        return mergeAdjacentTextSegments(segments)
    }

    private fun findClosingSingleDollar(s: String, start: Int): Int {
        var idx = start
        while (idx < s.length) {
            if (s[idx] == '\\' && idx + 1 < s.length && s[idx + 1] == '$') {
                idx += 2
                continue
            }
            if (s[idx] == '$') {
                return idx
            }
            idx++
        }
        return -1
    }

    private fun isLikelyCurrencyPair(inner: String, charAfterClose: Char): Boolean {
        // e.g. "costs $50 and another for $80" -> inner = "50 and another for ", charAfterClose = '8'
        if (inner.isEmpty()) return true
        val startsWithDigit = inner[0].isDigit()
        if (startsWithDigit && charAfterClose.isDigit()) {
            val hasMathOps = inner.any { it in "\\=+-*/^_<>{}" }
            if (!hasMathOps && CURRENCY_PROSE_WORDS_REGEX.containsMatchIn(inner)) {
                return true
            }
        }
        // Also reject "$ something $" if padded by spaces on BOTH sides with plain words and zero math chars
        if (inner.startsWith(' ') && inner.endsWith(' ') && inner.none { it in "\\=+-*/^_<>{}" }) {
            return true
        }
        return false
    }

    private fun looksLikePureNakedFormula(line: String): Boolean {
        // Strip all \command names and check if remaining alphabetic runs look like multi-word English prose
        val withoutCommands = line.replace(Regex("""\\[A-Za-z]+"""), " ")
        val longPlainWords = Regex("""\b[A-Za-z]{4,}\b""").findAll(withoutCommands).count()
        return longPlainWords <= 1
    }

    private val NAKED_LATEX_START_REGEX = Regex(
        """(?:${KNOWN_LATEX_COMMAND_REGEX.pattern}|[A-Za-z0-9)\]]+(?:[\^_]\{[^}]+\})+)"""
    )

    private fun autoWrapNakedLatexSpans(line: String): String {
        val sb = StringBuilder()
        var i = 0
        val n = line.length
        while (i < n) {
            val match = NAKED_LATEX_START_REGEX.find(line, i)
            if (match == null || match.range.first > i) {
                val endPlain = match?.range?.first ?: n
                sb.append(line, i, endPlain)
                if (match == null) break
                i = endPlain
            }
            // Extend from match.range.first across command + attached {..}, ^.., _.., digits/operators
            var end = match.range.last + 1
            while (end < n) {
                val ch = line[end]
                when {
                    ch == '{' -> {
                        val closed = skipBalancedBraces(line, end)
                        end = if (closed > end) closed else end + 1
                    }
                    ch == '^' || ch == '_' -> {
                        end++
                        if (end < n && line[end] == '{') {
                            val closed = skipBalancedBraces(line, end)
                            end = if (closed > end) closed else end + 1
                        } else if (end < n && (line[end].isLetterOrDigit() || line[end] in "+-")) {
                            end++
                        }
                    }
                    ch == '\\' -> {
                        val nextCmd = KNOWN_LATEX_COMMAND_REGEX.find(line, end)
                        if (nextCmd != null && nextCmd.range.first == end) {
                            end = nextCmd.range.last + 1
                        } else {
                            break
                        }
                    }
                    else -> break
                }
            }
            sb.append('$').append(line, match.range.first, end).append('$')
            i = end
        }
        return sb.toString()
    }

    private fun skipBalancedBraces(s: String, openIdx: Int): Int {
        var depth = 0
        var i = openIdx
        while (i < s.length) {
            if (s[i] == '\\' && i + 1 < s.length) {
                i += 2
                continue
            }
            if (s[i] == '{') depth++
            else if (s[i] == '}') {
                depth--
                if (depth == 0) return i + 1
            }
            i++
        }
        return s.length
    }

    private fun mergeAdjacentTextSegments(list: List<InlineSegment>): List<InlineSegment> {
        if (list.size <= 1) return list
        val merged = mutableListOf<InlineSegment>()
        for (seg in list) {
            val prev = merged.lastOrNull()
            if (seg is InlineSegment.Text && prev is InlineSegment.Text) {
                merged[merged.lastIndex] = InlineSegment.Text(prev.content + seg.content)
            } else {
                merged.add(seg)
            }
        }
        return merged
    }

    /**
     * Normalizes modern LaTeX / mhchem / Unicode math shorthands into standard TeX
     * commands supported 100% natively by JLaTeXMath.
     */
    fun prepareLatexForTeX(rawLatex: String): String {
        var s = rawLatex.trim()
        if (s.isEmpty()) return s

        // Convert \ce{...} chemistry expressions into \mathrm{...} TeX
        s = expandChemMacros(s)

        // Prevent double-superscripts on 30^\degree, 30^{\degree}, 30^°, 30^{°} before bare degree expansion
        s = s.replace("^{\\degree}", "^{\\circ}")
            .replace("^\\degree", "^{\\circ}")
            .replace("^{°}", "^{\\circ}")
            .replace("^°", "^{\\circ}")

        // Standardize macro aliases
        s = s.replace("\\implies", "\\Longrightarrow ")
            .replace("\\impliedby", "\\Longleftarrow ")
            .replace("\\iff", "\\Longleftrightarrow ")
            .replace("\\degree", "^{\\circ}")
            .replace("\\lt", "<")
            .replace("\\gt", ">")

        // Map direct Unicode math & Greek glyphs inside math mode to canonical TeX
        val sb = StringBuilder(s.length + 16)
        for (ch in s) {
            when (ch) {
                '×' -> sb.append("\\times ")
                '÷' -> sb.append("\\div ")
                '·' -> sb.append("\\cdot ")
                '±' -> sb.append("\\pm ")
                '∓' -> sb.append("\\mp ")
                '≤' -> sb.append("\\le ")
                '≥' -> sb.append("\\ge ")
                '≠' -> sb.append("\\neq ")
                '≈' -> sb.append("\\approx ")
                '≡' -> sb.append("\\equiv ")
                '∞' -> sb.append("\\infty ")
                '→' -> sb.append("\\rightarrow ")
                '←' -> sb.append("\\leftarrow ")
                '⇒' -> sb.append("\\Longrightarrow ")
                '⇔' -> sb.append("\\Longleftrightarrow ")
                '°' -> sb.append("^{\\circ}")
                '²' -> sb.append("^{2}")
                '³' -> sb.append("^{3}")
                '⁴' -> sb.append("^{4}")
                'α' -> sb.append("\\alpha ")
                'β' -> sb.append("\\beta ")
                'γ' -> sb.append("\\gamma ")
                'δ' -> sb.append("\\delta ")
                'ε' -> sb.append("\\varepsilon ")
                'ζ' -> sb.append("\\zeta ")
                'η' -> sb.append("\\eta ")
                'θ' -> sb.append("\\theta ")
                'λ' -> sb.append("\\lambda ")
                'μ' -> sb.append("\\mu ")
                'ν' -> sb.append("\\nu ")
                'ξ' -> sb.append("\\xi ")
                'π' -> sb.append("\\pi ")
                'ρ' -> sb.append("\\rho ")
                'σ' -> sb.append("\\sigma ")
                'τ' -> sb.append("\\tau ")
                'φ' -> sb.append("\\phi ")
                'ψ' -> sb.append("\\psi ")
                'ω' -> sb.append("\\omega ")
                'Δ' -> sb.append("\\Delta ")
                'Θ' -> sb.append("\\Theta ")
                'Λ' -> sb.append("\\Lambda ")
                'Π' -> sb.append("\\Pi ")
                'Σ' -> sb.append("\\Sigma ")
                'Φ' -> sb.append("\\Phi ")
                'Ψ' -> sb.append("\\Psi ")
                'Ω' -> sb.append("\\Omega ")
                else -> sb.append(ch)
            }
        }
        return sb.toString().trim()
    }

    private fun expandChemMacros(input: String): String {
        var cur = input
        while (true) {
            val idx = cur.indexOf("\\ce{")
            if (idx < 0) break
            val openBrace = idx + 3
            val afterClose = skipBalancedBraces(cur, openBrace)
            if (afterClose <= openBrace + 1 || afterClose > cur.length || cur[afterClose - 1] != '}') break
            val inner = cur.substring(openBrace + 1, afterClose - 1)
            val converted = convertChemInner(inner)
            cur = cur.substring(0, idx) + "\\mathrm{" + converted + "}" + cur.substring(afterClose)
        }
        return cur
    }

    private fun convertChemInner(chem: String): String {
        var s = chem
            .replace(Regex("""\s*<=>\s*"""), " \\\\rightleftharpoons ")
            .replace(Regex("""\s*<->\s*"""), " \\\\leftrightarrow ")
            .replace(Regex("""\s*->\s*"""), " \\\\rightarrow ")
        // Turn letter/paren followed by digits (e.g., H2SO4, (OH)2) into subscripts H_{2}SO_{4}
        s = s.replace(Regex("""([A-Za-z)\]])(\d+)""")) { m ->
            "${m.groupValues[1]}_{${m.groupValues[2]}}"
        }
        return s.trim()
    }

    /**
     * Crash-proof human-readable Unicode fallback if an exotic or malformed TeX string
     * cannot be parsed by JLaTeXMath.
     */
    fun toReadableUnicodeFallback(rawLatex: String): String {
        var s = rawLatex.trim()
        s = s.replace(Regex("""\\(?:d|t)?frac\{([^{}]*)\}\{([^{}]*)\}""")) { m ->
            "(${m.groupValues[1]})/(${m.groupValues[2]})"
        }
        s = s.replace(Regex("""\\sqrt\{([^{}]*)\}""")) { m -> "√(${m.groupValues[1]})" }
        s = s.replace(Regex("""\\(?:mathrm|mathbf|mathit|text)\{([^{}]*)\}""")) { m -> m.groupValues[1] }
        val replacements = listOf(
            "\\times" to "×", "\\div" to "÷", "\\cdot" to "·", "\\pm" to "±", "\\mp" to "∓",
            "\\le" to "≤", "\\leq" to "≤", "\\ge" to "≥", "\\geq" to "≥", "\\neq" to "≠", "\\ne" to "≠",
            "\\approx" to "≈", "\\equiv" to "≡", "\\infty" to "∞",
            "\\implies" to "⇒", "\\Longrightarrow" to "⇒", "\\Rightarrow" to "⇒",
            "\\iff" to "⇔", "\\Longleftrightarrow" to "⇔", "\\Leftrightarrow" to "⇔",
            "\\rightarrow" to "→", "\\to" to "→", "\\leftarrow" to "←",
            "\\alpha" to "α", "\\beta" to "β", "\\gamma" to "γ", "\\delta" to "δ",
            "\\varepsilon" to "ε", "\\epsilon" to "ε", "\\theta" to "θ", "\\lambda" to "λ",
            "\\mu" to "μ", "\\nu" to "ν", "\\pi" to "π", "\\rho" to "ρ", "\\sigma" to "σ",
            "\\tau" to "τ", "\\phi" to "φ", "\\omega" to "ω", "\\Delta" to "Δ", "\\Sigma" to "Σ",
            "\\Omega" to "Ω", "\\int" to "∫", "\\sum" to "∑", "\\prod" to "∏", "\\partial" to "∂",
            "\\nabla" to "∇", "\\circ" to "°", "\\," to " ", "\\;" to " ", "\\quad" to "  "
        )
        for ((k, v) in replacements) {
            s = s.replace(k, v)
        }
        s = s.replace("{", "").replace("}", "")
        return s.trim()
    }
}
