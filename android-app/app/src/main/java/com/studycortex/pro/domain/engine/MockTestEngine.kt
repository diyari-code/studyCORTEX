package com.studycortex.pro.domain.engine

import com.studycortex.pro.domain.model.AppStateSnapshot
import com.studycortex.pro.domain.model.MistakeEntry
import com.studycortex.pro.domain.model.MockQuestion
import com.studycortex.pro.domain.model.MockQuestionResponse
import com.studycortex.pro.domain.model.MockQuestionTypes
import com.studycortex.pro.domain.model.MockRunModes
import com.studycortex.pro.domain.model.MockTest
import com.studycortex.pro.domain.model.MockTestAttempt
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull
import java.util.Locale
import kotlin.math.abs
import kotlin.math.round

object MockTestEngine {

    enum class EvalStatus {
        CORRECT,
        PARTIAL,
        WRONG,
        SKIPPED
    }

    data class QuestionEvaluation(
        val questionId: String,
        val status: EvalStatus,
        val marksAwarded: Double,
        val maxMarks: Double,
        val negativePenalty: Double,
        val formattedUserAnswer: String,
        val formattedCorrectAnswer: String
    )

    data class TopicBreakdown(
        val subject: String,
        val topic: String,
        val totalQuestions: Int,
        val attempted: Int,
        val correct: Int,
        val partial: Int,
        val wrong: Int,
        val skipped: Int,
        val marksObtained: Double,
        val maxMarks: Double,
        val accuracyPercent: Int,
        val isWeak: Boolean
    )

    data class ParsedMockPreview(
        val mockTest: MockTest,
        val warnings: List<String> = emptyList()
    )

    private val lenientJson = Json {
        ignoreUnknownKeys = true
        isLenient = true
    }

    // Exact LaTeX commands starting with JSON single-char escape letters (b, f, n, r, t)
    private val ESCAPE_COLLISION_LATEX_COMMANDS = setOf(
        // b
        "beta", "binom", "bar", "begin", "bigcap", "bigcup", "big", "Big", "bigg", "Bigg",
        "bmod", "boldsymbol", "bot", "bowtie", "Box", "boxed", "bullet", "backslash", "because",
        // f
        "frac", "forall", "flat", "frown",
        // n
        "neq", "ne", "nabla", "nu", "notin", "ni", "neg", "natural", "newline",
        "nless", "ngtr", "nleq", "ngeq", "nsubseteq", "nsupseteq", "nparallel", "nmid",
        // r
        "rho", "rightarrow", "Rightarrow", "right", "rightleftharpoons", "rightharpoonup",
        "rangle", "rceil", "rfloor", "rm",
        // t
        "theta", "vartheta", "times", "tan", "tanh", "tau", "text", "textbf", "textit",
        "textrm", "texttt", "tfrac", "tilde", "to", "top", "triangle", "triangleleft",
        "triangleright", "triangleq", "therefore"
    )

    /**
     * Authoritative Gemini Master Prompt instructing Gemini to generate exam-grade JSON
     * strictly bound to the user's syllabus & preferences across SCQ, MSQ, and NUMERICAL
     * question types with double-escaped LaTeX math.
     */
    fun buildStrictGeminiPrompt(): String {
        val d = '$'
        return """
You are an expert competitive-exam question setter for StudyCORTEX Pro (supporting School, Foundation, NSEJS, IOQM, JEE Main/Advanced, and Olympiad exams).

Generate a Mock Test strictly obeying my syllabus and instructions at the bottom, and follow EVERY rule below without exception:

STRICT OUTPUT & QUALITY RULES:
1. SYLLABUS & INSTRUCTION FIDELITY:
   - Strictly restrict every question to the exact subject(s), chapters/topics, difficulty level, question count, and exam pattern I specify below. Never include out-of-syllabus topics.
   - Independently solve and double-check every mathematical/scientific step BEFORE writing the answer key so there are ZERO wrong answers, ambiguous options, or calculation errors.

2. OUTPUT FORMAT (RAW JSON ONLY):
   - Output ONLY a single valid JSON object inside one JSON markdown code block. Do NOT write any greeting, summary, or text before or after the code block.

3. THREE SUPPORTED QUESTION TYPES (use the mix I request, or a balanced exam-appropriate mix if I do not specify):
   - "SCQ" (Single Correct MCQ):
     * "type": "SCQ"
     * "options": array of 4 option strings (do NOT prefix options with "A)", "(A)", or "1." — the app renders A/B/C/D badges automatically).
     * "answer": single letter string ("A", "B", "C", or "D").
   - "MSQ" (Multiple Correct MCQ — e.g., NSEJS Part A-2 / JEE Advanced):
     * "type": "MSQ"
     * "options": array of 4 option strings (without "A)" prefixes).
     * "answer": array of ALL correct option letters, e.g. ["A", "C"] or ["A", "B", "D"].
     * "partialMarking": false for NSEJS exact-match rule (+6 if all correct, 0 negative), or true for JEE Advanced partial marking.
   - "NUMERICAL" (Integer / Decimal Value — e.g., IOQM / JEE Numerical):
     * "type": "NUMERICAL"
     * "options": []
     * "answer": exact numeric value (e.g., 42 or 2.5 or -15).
     * "tolerance": 0 for exact integer answers (IOQM/Integer type), or 0.02 for decimal answers.

4. MARKING SCHEME:
   - Set test-level "positiveMarks" and "negativeMarks" (use positive numbers for penalty, e.g., 1 for -1 penalty, 0 for no negative marking).
   - Whenever a test mixes question types or uses type-specific marking (e.g., NSEJS SCQ +3/-1 & MSQ +6/0, or IOQM +2/+3/+5 with 0 negative), explicitly specify "positiveMarks" and "negativeMarks" inside each question object.

5. STRICT LATEX MATH & JSON ESCAPING:
   - Wrap ALL mathematical formulas, variables, equations, fractions, roots, vectors, Greek symbols, scientific notation, and chemical equations inside $d...$d (inline) or $d$d...$d$d (display block).
   - CRITICAL JSON RULE: Inside JSON strings, EVERY LaTeX backslash MUST be double-escaped as \\ (for example: "\\frac{a}{b}", "\\sqrt{2gR}", "\\theta", "\\int_{0}^{\\pi}", "\\times", "\\le", "\\ge", "\\mathrm{H_2SO_4}"). NEVER write a single backslash like \frac or \theta in JSON.
   - Write chemical formulas using standard TeX \\mathrm{...} (e.g., "$d\\mathrm{2H_2 + O_2 \\rightarrow 2H_2O}$d"). Do NOT use TikZ, tables, or external packages.

6. MANDATORY METADATA & EXPLANATIONS:
   - Every question MUST include:
     * "subject": exact subject name (e.g., "Mathematics", "Physics", "Chemistry", "Biology", "Foundation Mathematics", "Foundation Physics", "Foundation Chemistry", "Foundation Biology", "IOQM Math", "NSEJS Science").
     * "topic": specific syllabus sub-topic name (for topic-wise accuracy analytics).
     * "difficulty": "Easy", "Medium", or "Hard".
     * "explanation": clear, concise step-by-step solution using $d...$d LaTeX.

REQUIRED JSON SCHEMA EXAMPLE:
```json
{
  "title": "NSEJS & Foundation Mixed Mock 1",
  "subject": "Foundation Physics",
  "durationMin": 45,
  "positiveMarks": 3,
  "negativeMarks": 1,
  "instructions": "SCQ: +3/-1 | MSQ: +6/0 (All correct required) | Numerical: +4/0",
  "questions": [
    {
      "type": "SCQ",
      "subject": "Foundation Physics",
      "topic": "Kinematics",
      "difficulty": "Medium",
      "positiveMarks": 3,
      "negativeMarks": 1,
      "q": "A particle starts from rest with uniform acceleration ${d}a = 2\\text{ m/s}^2$d. Distance covered in ${d}t = 5\\text{ s}$d is:",
      "options": ["${d}10\\text{ m}$d", "${d}20\\text{ m}$d", "${d}25\\text{ m}$d", "${d}50\\text{ m}$d"],
      "answer": "C",
      "explanation": "Using ${d}s = ut + \\frac{1}{2}at^2 = 0 + \\frac{1}{2}(2)(5)^2 = 25\\text{ m}$d."
    },
    {
      "type": "MSQ",
      "subject": "Foundation Physics",
      "topic": "Projectile Motion",
      "difficulty": "Hard",
      "positiveMarks": 6,
      "negativeMarks": 0,
      "partialMarking": false,
      "q": "For an oblique projectile launched with speed ${d}u$d at angle ${d}\\theta$d (${d}0 < \\theta < \\frac{\\pi}{2}$d) under uniform gravity ${d}g$d (neglecting air drag), which quantities remain constant throughout flight?",
      "options": [
        "Horizontal velocity ${d}u\\cos\\theta$d",
        "Vertical velocity ${d}u\\sin\\theta - gt$d",
        "Acceleration vector ${d}\\vec{g}$d",
        "Kinetic energy ${d}\\frac{1}{2}mv^2$d"
      ],
      "answer": ["A", "C"],
      "explanation": "No horizontal force acts, so ${d}v_x = u\\cos\\theta$d is constant, and gravitational acceleration ${d}\\vec{g}$d is constant downward."
    },
    {
      "type": "NUMERICAL",
      "subject": "Foundation Mathematics",
      "topic": "Coordinate Geometry",
      "difficulty": "Medium",
      "positiveMarks": 4,
      "negativeMarks": 0,
      "tolerance": 0,
      "q": "Find the distance between points ${d}A(1, 2)$d and ${d}B(4, 6)$d.",
      "options": [],
      "answer": 5,
      "explanation": "$d${d}AB = \\sqrt{(4-1)^2 + (6-2)^2} = \\sqrt{9 + 16} = \\sqrt{25} = 5$d$d"
    }
  ]
}
```

==================================================
MY SYLLABUS & MOCK TEST REQUIREMENTS:
(Generate the JSON strictly according to my specifications below)
- Subject / Exam Pattern: 
- Exact Syllabus Topics: 
- Number of Questions & Type Mix (SCQ / MSQ / Numerical): 
- Difficulty & Time Limit: 
""".trimIndent()
    }

    /**
     * Cleans raw text pasted from Gemini/LLMs:
     * 1. Extracts outermost JSON object `{...}` or array `[...]` ignoring markdown fences & prose.
     * 2. Repairs single-backslash LaTeX commands inside JSON string literals (\frac, \theta, \sqrt, etc.)
     *    and raw physical newlines inside string literals.
     * 3. Removes trailing commas before `}` or `]` outside string literals.
     */
    fun sanitizeRawGeminiJson(raw: String): String {
        val trimmed = raw.removePrefix("\uFEFF").trim()
        require(trimmed.isNotEmpty()) { "Please paste the Mock Test JSON first." }

        val extracted = extractOutermostJsonPayload(trimmed)
            ?: throw IllegalArgumentException("No JSON object '{...}' found in pasted text. Paste the JSON generated by Gemini.")

        val stringRepaired = repairJsonStringsAndLatexEscapes(extracted)
        return stripTrailingCommasOutsideStrings(stringRepaired)
    }

    private fun extractOutermostJsonPayload(s: String): String? {
        // 1. Prefer any markdown ```json ... ``` fenced block that starts with { or [
        val fenceRegex = Regex("```(?:json|JSON)?\\s*([\\s\\S]*?)```")
        val fencedCandidates = fenceRegex.findAll(s)
            .map { it.groupValues[1].trim() }
            .filter { it.startsWith("{") || it.startsWith("[") }
            .toList()
        fencedCandidates.firstOrNull {
            it.contains("\"questions\"") || it.contains("\"q\"") || it.contains("\"question\"")
        }?.let { return extractBalancedFromStart(it, 0) ?: it }
        fencedCandidates.firstOrNull()?.let { return extractBalancedFromStart(it, 0) ?: it }

        // 2. No fenced JSON block: scan top-level '{' or '[' positions in raw text, skipping small prose tokens like \frac{1}{2} or [Note]
        var searchFrom = 0
        var firstAnyBalanced: String? = null
        while (searchFrom < s.length) {
            val nextObj = s.indexOf('{', searchFrom)
            val nextArr = s.indexOf('[', searchFrom)
            val startIdx = when {
                nextObj < 0 && nextArr < 0 -> break
                nextObj < 0 -> nextArr
                nextArr < 0 -> nextObj
                else -> minOf(nextObj, nextArr)
            }
            // Skip LaTeX braces immediately preceded by backslash or command like \frac{...}
            if (startIdx > 0 && (s[startIdx - 1] == '\\' || s[startIdx - 1].isLetterOrDigit() || s[startIdx - 1] in "^_")) {
                searchFrom = startIdx + 1
                continue
            }
            val balanced = extractBalancedFromStart(s, startIdx)
            if (balanced != null) {
                if (firstAnyBalanced == null) firstAnyBalanced = balanced
                if (balanced.contains("\"questions\"") ||
                    balanced.contains("\"items\"") ||
                    balanced.contains("\"problems\"") ||
                    balanced.contains("\"q\"") ||
                    balanced.contains("\"question\"")
                ) {
                    return balanced
                }
                searchFrom = startIdx + balanced.length
            } else {
                // Unbalanced tail: fallback from startIdx to last matching close bracket
                val closeChar = if (s[startIdx] == '{') '}' else ']'
                val fallbackEnd = s.lastIndexOf(closeChar)
                if (fallbackEnd > startIdx) {
                    val sub = s.substring(startIdx, fallbackEnd + 1)
                    if (sub.contains("\"questions\"") || sub.contains("\"q\"") || firstAnyBalanced == null) {
                        return sub
                    }
                }
                break
            }
        }
        return firstAnyBalanced
    }

    private fun extractBalancedFromStart(candidate: String, startIdx: Int): String? {
        if (startIdx !in candidate.indices) return null
        val openChar = candidate[startIdx]
        val closeChar = if (openChar == '{') '}' else if (openChar == '[') ']' else return null
        var depth = 0
        var inString = false
        var i = startIdx
        while (i < candidate.length) {
            val ch = candidate[i]
            if (inString) {
                if (ch == '\\') {
                    i += 2
                    continue
                } else if (ch == '"') {
                    inString = false
                }
            } else {
                when (ch) {
                    '"' -> inString = true
                    openChar -> depth++
                    closeChar -> {
                        depth--
                        if (depth == 0) {
                            return candidate.substring(startIdx, i + 1)
                        }
                    }
                }
            }
            i++
        }
        return null
    }

    private fun repairJsonStringsAndLatexEscapes(json: String): String {
        val sb = StringBuilder(json.length + 64)
        var inString = false
        var i = 0
        val n = json.length

        while (i < n) {
            val c = json[i]
            if (!inString) {
                if (c == '"') {
                    inString = true
                }
                sb.append(c)
                i++
                continue
            }

            // Inside a JSON string literal
            when (c) {
                '"' -> {
                    inString = false
                    sb.append('"')
                    i++
                }
                '\n' -> {
                    sb.append("\\n")
                    i++
                }
                '\r' -> {
                    i++
                }
                '\t' -> {
                    sb.append(' ')
                    i++
                }
                '\\' -> {
                    if (i + 1 >= n) {
                        sb.append("\\\\")
                        i++
                        continue
                    }
                    val next = json[i + 1]
                    when (next) {
                        '\\', '"', '/' -> {
                            sb.append('\\').append(next)
                            i += 2
                        }
                        'u' -> {
                            val isHex4 = i + 5 < n && (i + 2..i + 5).all { k ->
                                val hc = json[k]
                                hc in '0'..'9' || hc in 'a'..'f' || hc in 'A'..'F'
                            }
                            if (isHex4) {
                                sb.append(json, i, i + 6)
                                i += 6
                            } else {
                                // e.g., \upsilon or \uparrow!
                                sb.append("\\\\")
                                i++
                            }
                        }
                        'b', 'f', 'n', 'r', 't' -> {
                            // Read full ASCII word starting at i+1 (e.g. "frac", "theta", "beta", "neq", "rho")
                            var wordEnd = i + 1
                            while (wordEnd < n && json[wordEnd].isLetter()) {
                                wordEnd++
                            }
                            val cmdWord = json.substring(i + 1, wordEnd)
                            val isLatexCmd = cmdWord in ESCAPE_COLLISION_LATEX_COMMANDS ||
                                // \f or \b almost never occur as formfeed/backspace in exam text!
                                ((next == 'f' || next == 'b') && cmdWord.isNotEmpty())
                            if (isLatexCmd) {
                                sb.append("\\\\")
                                i++
                            } else {
                                sb.append('\\').append(next)
                                i += 2
                            }
                        }
                        else -> {
                            // Any invalid JSON escape like \s (\sqrt), \a (\alpha), \i (\int), \{, \}, \, -> double-escape
                            sb.append("\\\\")
                            i++
                        }
                    }
                }
                else -> {
                    sb.append(c)
                    i++
                }
            }
        }
        return sb.toString()
    }

    private fun stripTrailingCommasOutsideStrings(json: String): String {
        val sb = StringBuilder(json.length)
        var inString = false
        var i = 0
        val n = json.length
        while (i < n) {
            val c = json[i]
            if (inString) {
                if (c == '\\' && i + 1 < n) {
                    sb.append(c).append(json[i + 1])
                    i += 2
                    continue
                }
                if (c == '"') inString = false
                sb.append(c)
                i++
                continue
            }
            if (c == '"') {
                inString = true
                sb.append(c)
                i++
                continue
            }
            if (c == ',') {
                var look = i + 1
                while (look < n && json[look].isWhitespace()) look++
                if (look < n && (json[look] == '}' || json[look] == ']')) {
                    // Drop trailing comma
                    i++
                    continue
                }
            }
            sb.append(c)
            i++
        }
        return sb.toString()
    }

    fun parseMockTestJson(
        rawInput: String,
        stateForInference: AppStateSnapshot = AppStateSnapshot(),
        defaultDate: String = NormalizationEngine.formatLocalDate()
    ): ParsedMockPreview {
        val cleanedJson = sanitizeRawGeminiJson(rawInput)
        val rootElement = try {
            lenientJson.parseToJsonElement(cleanedJson)
        } catch (e: Exception) {
            throw IllegalArgumentException("JSON syntax error: ${e.message?.lineSequence()?.firstOrNull() ?: "Invalid JSON format"}")
        }

        val rootObj: JsonObject? = rootElement as? JsonObject
        val rawQuestionsArray: JsonArray = when (rootElement) {
            is JsonArray -> rootElement
            is JsonObject -> {
                (rootElement["questions"] as? JsonArray)
                    ?: (rootElement["items"] as? JsonArray)
                    ?: (rootElement["problems"] as? JsonArray)
                    ?: throw IllegalArgumentException("JSON must contain a \"questions\" array.")
            }
            else -> throw IllegalArgumentException("Root JSON must be an object with a \"questions\" array.")
        }

        require(rawQuestionsArray.isNotEmpty()) { "The \"questions\" array is empty." }

        val rawTitle = rootObj.firstNonBlank("title", "name", "testName")
            .ifBlank { "Imported Mock Test" }
        val rawSubj = rootObj.firstNonBlank("subject", "subjects")
        val testDefaultPos = (rootObj?.firstDoubleOrNull("positiveMarks", "marks", "correctMarks") ?: 4.0)
            .coerceAtLeast(0.0)
        val testDefaultNeg = abs(rootObj?.firstDoubleOrNull("negativeMarks", "negMarks", "penalty") ?: 1.0)
        val rawDuration = rootObj?.firstIntOrNull("durationMin", "duration", "timeLimitMin", "timeMinutes")
        val instructions = rootObj.firstNonBlank("instructions", "description", "notes")

        val warnings = mutableListOf<String>()
        val parsedQuestions = mutableListOf<MockQuestion>()

        rawQuestionsArray.forEachIndexed { idx, el ->
            val qNum = idx + 1
            val qObj = el as? JsonObject
                ?: throw IllegalArgumentException("Question #$qNum is not a valid JSON object.")

            val stem = qObj.firstNonBlank("q", "question", "text", "prompt", "statement")
            require(stem.isNotBlank()) { "Question #$qNum is missing question text (\"q\" or \"question\")." }

            val rawOptions = extractOptionsList(qObj)
            val cleanedOptions = stripSequentialOptionPrefixes(rawOptions)
            val rawAnsEl = qObj["answer"] ?: qObj["correctAnswer"] ?: qObj["correct"] ?: qObj["correctOptions"] ?: qObj["ans"]

            val qType = inferQuestionType(
                explicitType = qObj.firstNonBlank("type", "questionType", "qType"),
                optionsCount = cleanedOptions.size,
                answerElement = rawAnsEl
            )

            val qPos = qObj.firstDoubleOrNull("positiveMarks", "marks", "correctMarks")?.coerceAtLeast(0.0)
            val qNeg = qObj.firstDoubleOrNull("negativeMarks", "negMarks", "penalty")?.let { abs(it) }
            val partial = qObj["partialMarking"]?.asBooleanOrNull() ?: false
            val qSubjRaw = qObj.firstNonBlank("subject")
            val qSubj = if (qSubjRaw.isNotBlank()) {
                NormalizationEngine.normalizeSubjectName(qSubjRaw, stateForInference).ifEmpty { qSubjRaw }
            } else ""
            val qTopic = NormalizationEngine.normalizeWhitespace(qObj.firstNonBlank("topic", "chapter", "subtopic"))
                .ifEmpty { "General" }
            val qDiff = normalizeDifficulty(qObj.firstNonBlank("difficulty", "level"))
            val qExpl = qObj.firstNonBlank("explanation", "solution", "rationale").trim()
            val qId = qObj.firstNonBlank("id").takeIf { it.isNotBlank() }
                ?: "mq_${qNum}_${NormalizationEngine.generateId("q").takeLast(6)}"

            when (qType) {
                MockQuestionTypes.SCQ -> {
                    require(cleanedOptions.size >= 2) {
                        "Question #$qNum (SCQ) must have at least 2 options."
                    }
                    val indices = parseOptionIndices(rawAnsEl, cleanedOptions, qNum)
                    require(indices.isNotEmpty()) {
                        "Question #$qNum (SCQ) has an invalid or missing \"answer\"."
                    }
                    if (indices.size > 1) {
                        // Auto-promote to MSQ instead of dropping correct answers!
                        warnings.add("Q$qNum had multiple answers (${formatOptionLetters(indices)}) — auto-upgraded to MSQ.")
                        parsedQuestions.add(
                            MockQuestion(
                                id = qId,
                                type = MockQuestionTypes.MSQ,
                                question = stem,
                                options = cleanedOptions,
                                correctOptions = indices.sorted(),
                                subject = qSubj,
                                topic = qTopic,
                                difficulty = qDiff,
                                positiveMarks = qPos,
                                negativeMarks = qNeg,
                                partialMarking = partial,
                                explanation = qExpl
                            )
                        )
                    } else {
                        parsedQuestions.add(
                            MockQuestion(
                                id = qId,
                                type = MockQuestionTypes.SCQ,
                                question = stem,
                                options = cleanedOptions,
                                correctOptions = indices,
                                subject = qSubj,
                                topic = qTopic,
                                difficulty = qDiff,
                                positiveMarks = qPos,
                                negativeMarks = qNeg,
                                explanation = qExpl
                            )
                        )
                    }
                }

                MockQuestionTypes.MSQ -> {
                    require(cleanedOptions.size >= 2) {
                        "Question #$qNum (MSQ) must have at least 2 options."
                    }
                    val indices = parseOptionIndices(rawAnsEl, cleanedOptions, qNum)
                    require(indices.isNotEmpty()) {
                        "Question #$qNum (MSQ) must specify at least 1 correct option in \"answer\"."
                    }
                    parsedQuestions.add(
                        MockQuestion(
                            id = qId,
                            type = MockQuestionTypes.MSQ,
                            question = stem,
                            options = cleanedOptions,
                            correctOptions = indices.distinct().sorted(),
                            subject = qSubj,
                            topic = qTopic,
                            difficulty = qDiff,
                            positiveMarks = qPos,
                            negativeMarks = qNeg,
                            partialMarking = partial,
                            explanation = qExpl
                        )
                    )
                }

                MockQuestionTypes.NUMERICAL -> {
                    val rangeEl = qObj["range"] as? JsonArray
                    val parsedNum = parseNumericalTarget(rawAnsEl, rangeEl, qObj, qNum)
                    // Note: in competitive exams, Numerical questions usually default to 0 negative marks
                    // if per-question negativeMarks wasn't explicitly set and test has mixed types,
                    // OR keep explicit qNeg if set; if whole test is numerical or testDefaultNeg set, keep qNeg nullable
                    // unless raw JSON omitted negativeMarks on root AND question.
                    parsedQuestions.add(
                        MockQuestion(
                            id = qId,
                            type = MockQuestionTypes.NUMERICAL,
                            question = stem,
                            options = emptyList(),
                            correctOptions = emptyList(),
                            numericalAnswer = parsedNum.target,
                            numericalAnswerText = parsedNum.displayText,
                            numericalMin = parsedNum.minVal,
                            numericalMax = parsedNum.maxVal,
                            tolerance = parsedNum.tolerance,
                            subject = qSubj,
                            topic = qTopic,
                            difficulty = qDiff,
                            positiveMarks = qPos,
                            negativeMarks = qNeg,
                            explanation = qExpl
                        )
                    )
                }
            }
        }

        // Resolve top-level subject from root or dominant question subject
        val resolvedSubj = when {
            rawSubj.isNotBlank() -> NormalizationEngine.normalizeSubjectName(rawSubj, stateForInference).ifEmpty { rawSubj }
            else -> {
                val distinctQSubjs = parsedQuestions.map { it.subject }.filter { it.isNotBlank() }.distinct()
                when {
                    distinctQSubjs.size == 1 -> distinctQSubjs.first()
                    distinctQSubjs.size > 1 -> distinctQSubjs.first()
                    else -> "Mathematics"
                }
            }
        }
        val rawCat = rootObj.firstNonBlank("category").uppercase(Locale.ROOT)
        val resolvedCat = if (rawCat in listOf("SCHOOL", "OLYMPIAD", "FOUNDATION")) {
            rawCat
        } else {
            NormalizationEngine.inferSubjectCategory(resolvedSubj, stateForInference).uppercase(Locale.ROOT)
        }
        val resolvedDuration = (rawDuration ?: (parsedQuestions.size * 2).coerceIn(10, 180)).coerceIn(1, 360)
        val normDate = NormalizationEngine.normalizeDateStr(defaultDate).ifEmpty { NormalizationEngine.formatLocalDate() }

        val mockTest = MockTest(
            id = NormalizationEngine.generateId("mock"),
            title = NormalizationEngine.normalizeWhitespace(rawTitle),
            subject = resolvedSubj,
            category = resolvedCat,
            createdDate = normDate,
            durationMin = resolvedDuration,
            positiveMarks = testDefaultPos,
            negativeMarks = testDefaultNeg,
            instructions = instructions.trim(),
            questions = parsedQuestions
        )
        return ParsedMockPreview(mockTest, warnings)
    }

    private fun extractOptionsList(qObj: JsonObject): List<String> {
        val arr = (qObj["options"] as? JsonArray) ?: (qObj["choices"] as? JsonArray)
        if (arr != null) {
            return arr.mapNotNull { el ->
                (el as? JsonPrimitive)?.contentOrNull?.trim()
            }.filter { it.isNotEmpty() }
        }
        // Fallback if options provided as {"A": "...", "B": "..."} or "optionA".."optionD"
        val objOpts = qObj["options"] as? JsonObject
        if (objOpts != null) {
            return listOf("A", "B", "C", "D", "E", "F").mapNotNull { k ->
                (objOpts[k] ?: objOpts[k.lowercase(Locale.ROOT)]).let { (it as? JsonPrimitive)?.contentOrNull?.trim() }
            }.filter { it.isNotEmpty() }
        }
        val lettered = listOf("optionA", "optionB", "optionC", "optionD")
            .map { qObj.firstNonBlank(it) }
            .filter { it.isNotEmpty() }
        return lettered
    }

    private fun stripSequentialOptionPrefixes(options: List<String>): List<String> {
        if (options.size < 2) return options
        // Only strip leading "A) ", "(A) ", "A. " if ALL options sequentially match A, B, C...
        val stripped = options.mapIndexed { idx, opt ->
            val expectedLetter = ('A' + idx)
            val regex = Regex("""^\s*(?:\($expectedLetter\)|$expectedLetter[).:])\s+(.+)$""", RegexOption.IGNORE_CASE)
            regex.find(opt)?.groupValues?.getOrNull(1)?.trim()
        }
        return if (stripped.all { !it.isNullOrEmpty() }) stripped.filterNotNull() else options
    }

    private fun inferQuestionType(
        explicitType: String,
        optionsCount: Int,
        answerElement: JsonElement?
    ): String {
        val norm = explicitType.trim().uppercase(Locale.ROOT)
            .replace("-", "_")
            .replace(" ", "_")
        when {
            norm in setOf("NUMERICAL", "NUM", "INTEGER", "INT", "DECIMAL", "FLOAT", "VALUE", "NAT") ->
                return MockQuestionTypes.NUMERICAL
            norm in setOf("MSQ", "MULTI", "MULTIPLE", "MULTIPLE_CORRECT", "MULTIPLE_CHOICE", "MMCQ", "MORE_THAN_ONE") ->
                return MockQuestionTypes.MSQ
            norm in setOf("SCQ", "MCQ", "SINGLE", "SINGLE_CORRECT", "SINGLE_CHOICE") -> {
                if (optionsCount == 0) return MockQuestionTypes.NUMERICAL
                return MockQuestionTypes.SCQ
            }
        }
        if (optionsCount == 0) return MockQuestionTypes.NUMERICAL
        if (answerElement is JsonArray && answerElement.size > 1) return MockQuestionTypes.MSQ
        if (answerElement is JsonPrimitive && answerElement.isString) {
            val ansStr = answerElement.content.trim()
            if (ansStr.contains(',') || ansStr.contains('&') || Regex("""^[A-Ha-h]{2,}$""").matches(ansStr)) {
                return MockQuestionTypes.MSQ
            }
        }
        return MockQuestionTypes.SCQ
    }

    private fun parseOptionIndices(
        ansEl: JsonElement?,
        options: List<String>,
        qNum: Int
    ): List<Int> {
        require(ansEl != null) { "Question #$qNum is missing \"answer\"." }
        val maxIdx = options.lastIndex

        fun parseSingleToken(tok: String): List<Int> {
            val clean = tok.trim()
            if (clean.isEmpty()) return emptyList()

            // 1. Single letter A..H or "(B)" or "Option C"
            val singleLetter = Regex("""^(?:option\s*)?\(?([A-Ha-h])\)?[.)]?$""", RegexOption.IGNORE_CASE)
                .find(clean)?.groupValues?.getOrNull(1)
            if (singleLetter != null) {
                val idx = singleLetter.uppercase(Locale.ROOT)[0] - 'A'
                require(idx in 0..maxIdx) {
                    "Question #$qNum answer '${singleLetter.uppercase(Locale.ROOT)}' is out of range for ${options.size} options."
                }
                return listOf(idx)
            }

            // 2. Compact multi-letter like "AC" or "ABD" (when not matching an option text literally)
            if (options.none { it.equals(clean, ignoreCase = true) } &&
                Regex("""^[A-Ha-h]{2,6}$""").matches(clean)
            ) {
                return clean.uppercase(Locale.ROOT).map { ch ->
                    val idx = ch - 'A'
                    require(idx in 0..maxIdx) {
                        "Question #$qNum answer '$ch' is out of range for ${options.size} options."
                    }
                    idx
                }
            }

            // 3. Exact match with option text
            val textMatchIdx = options.indexOfFirst { it.equals(clean, ignoreCase = true) }
            if (textMatchIdx >= 0) return listOf(textMatchIdx)

            // 4. 0-based integer index
            val asInt = clean.toIntOrNull()
            if (asInt != null && asInt in 0..maxIdx) {
                return listOf(asInt)
            }

            throw IllegalArgumentException("Question #$qNum has unrecognized option answer '$clean'. Expected letter A..${'A' + maxIdx}.")
        }

        return when (ansEl) {
            is JsonArray -> {
                ansEl.flatMap { item ->
                    val prim = item as? JsonPrimitive
                        ?: throw IllegalArgumentException("Question #$qNum answer array must contain letters or indices.")
                    if (!prim.isString && prim.intOrNull != null) {
                        val idx = prim.intOrNull!!
                        require(idx in 0..maxIdx) {
                            "Question #$qNum answer index $idx is out of range for ${options.size} options."
                        }
                        listOf(idx)
                    } else {
                        prim.content.split(',', ';', '&').flatMap { parseSingleToken(it) }
                    }
                }.distinct().sorted()
            }
            is JsonPrimitive -> {
                if (!ansEl.isString && ansEl.intOrNull != null) {
                    val idx = ansEl.intOrNull!!
                    require(idx in 0..maxIdx) {
                        "Question #$qNum answer index $idx is out of range for ${options.size} options."
                    }
                    listOf(idx)
                } else {
                    val raw = ansEl.content.trim()
                    // First check exact option text match before splitting on commas (in case option itself contains a comma!)
                    val exactIdx = options.indexOfFirst { it.equals(raw, ignoreCase = true) }
                    if (exactIdx >= 0) {
                        listOf(exactIdx)
                    } else {
                        raw.split(Regex("""[,;&]|\band\b""", RegexOption.IGNORE_CASE))
                            .flatMap { parseSingleToken(it) }
                            .distinct()
                            .sorted()
                    }
                }
            }
            else -> throw IllegalArgumentException("Question #$qNum has invalid \"answer\" format.")
        }
    }

    private data class ParsedNumericalTarget(
        val target: Double,
        val displayText: String,
        val minVal: Double?,
        val maxVal: Double?,
        val tolerance: Double
    )

    private fun parseNumericalTarget(
        ansEl: JsonElement?,
        rangeEl: JsonArray?,
        qObj: JsonObject,
        qNum: Int
    ): ParsedNumericalTarget {
        val explicitMin = qObj.firstDoubleOrNull("numericalMin", "minAnswer", "min")
        val explicitMax = qObj.firstDoubleOrNull("numericalMax", "maxAnswer", "max")
        val explicitTol = qObj.firstDoubleOrNull("tolerance", "tol")

        // Range from "range": [min, max] or answer: [min, max]
        val arr = rangeEl ?: (ansEl as? JsonArray)
        if (arr != null && arr.size == 2) {
            val a = parseNumericString((arr[0] as? JsonPrimitive)?.contentOrNull.orEmpty())
            val b = parseNumericString((arr[1] as? JsonPrimitive)?.contentOrNull.orEmpty())
            if (a != null && b != null) {
                val lo = minOf(a, b)
                val hi = maxOf(a, b)
                val mid = (lo + hi) / 2.0
                return ParsedNumericalTarget(
                    target = mid,
                    displayText = "${formatCleanNumber(lo)} to ${formatCleanNumber(hi)}",
                    minVal = lo,
                    maxVal = hi,
                    tolerance = explicitTol?.coerceAtLeast(0.0) ?: 0.0
                )
            }
        }

        if (explicitMin != null && explicitMax != null) {
            val lo = minOf(explicitMin, explicitMax)
            val hi = maxOf(explicitMin, explicitMax)
            return ParsedNumericalTarget(
                target = (lo + hi) / 2.0,
                displayText = "${formatCleanNumber(lo)} to ${formatCleanNumber(hi)}",
                minVal = lo,
                maxVal = hi,
                tolerance = explicitTol?.coerceAtLeast(0.0) ?: 0.0
            )
        }

        val rawStr = (ansEl as? JsonPrimitive)?.contentOrNull?.trim()
            ?: throw IllegalArgumentException("Question #$qNum (NUMERICAL) is missing a numeric \"answer\".")

        // Check range string "2.45..2.55" or "2.45 to 2.55"
        val rangeMatch = Regex("""^\s*([+-]?\d+(?:\.\d+)?)\s*(?:\.\.|to)\s*([+-]?\d+(?:\.\d+)?)\s*$""", RegexOption.IGNORE_CASE)
            .find(rawStr)
        if (rangeMatch != null) {
            val a = rangeMatch.groupValues[1].toDoubleOrNull()
            val b = rangeMatch.groupValues[2].toDoubleOrNull()
            if (a != null && b != null) {
                val lo = minOf(a, b)
                val hi = maxOf(a, b)
                return ParsedNumericalTarget(
                    target = (lo + hi) / 2.0,
                    displayText = "${formatCleanNumber(lo)} to ${formatCleanNumber(hi)}",
                    minVal = lo,
                    maxVal = hi,
                    tolerance = explicitTol?.coerceAtLeast(0.0) ?: 0.0
                )
            }
        }

        val value = parseNumericString(rawStr)
            ?: throw IllegalArgumentException("Question #$qNum (NUMERICAL) answer '$rawStr' is not a valid number.")

        val isExactIntegerLiteral = Regex("""^[+-]?\d+$""").matches(rawStr)
        val resolvedTol = explicitTol?.coerceAtLeast(0.0) ?: if (isExactIntegerLiteral) 0.0 else 0.01
        val display = if (isExactIntegerLiteral) value.toLong().toString() else formatCleanNumber(value)
        return ParsedNumericalTarget(
            target = value,
            displayText = display,
            minVal = null,
            maxVal = null,
            tolerance = resolvedTol
        )
    }

    /**
     * Parses integer, decimal, scientific notation, or simple fraction `a/b` (e.g. `-3/2`).
     */
    fun parseNumericString(raw: String): Double? {
        val clean = raw.trim()
            .replace("−", "-") // Unicode minus -> ASCII minus
            .replace(",", "")
        if (clean.isEmpty() || clean == "-" || clean == "+" || clean == "." || clean == "-.") return null
        clean.toDoubleOrNull()?.takeIf { it.isFinite() }?.let { return it }

        val fracMatch = Regex("""^([+-]?\d+(?:\.\d+)?)\s*/\s*([+-]?\d+(?:\.\d+)?)$""").find(clean)
        if (fracMatch != null) {
            val num = fracMatch.groupValues[1].toDoubleOrNull()
            val den = fracMatch.groupValues[2].toDoubleOrNull()
            if (num != null && den != null && abs(den) > 1e-12) {
                val ratio = num / den
                if (ratio.isFinite()) return ratio
            }
        }
        return null
    }

    fun evaluateQuestion(
        question: MockQuestion,
        response: MockQuestionResponse?,
        testDefaultPos: Double,
        testDefaultNeg: Double
    ): QuestionEvaluation {
        val pos = question.effectivePositiveMarks(testDefaultPos)
        val neg = question.effectiveNegativeMarks(testDefaultNeg)
        val qType = question.type.uppercase(Locale.ROOT)

        return when (qType) {
            MockQuestionTypes.NUMERICAL -> {
                val correctDisplay = question.numericalAnswerText.ifBlank {
                    if (question.numericalMin != null && question.numericalMax != null) {
                        "${formatCleanNumber(question.numericalMin)} to ${formatCleanNumber(question.numericalMax)}"
                    } else {
                        formatCleanNumber(question.numericalAnswer ?: 0.0)
                    }
                }
                val rawUser = response?.numericalInput?.trim().orEmpty()
                val userVal = parseNumericString(rawUser)
                if (userVal == null) {
                    QuestionEvaluation(
                        questionId = question.id,
                        status = EvalStatus.SKIPPED,
                        marksAwarded = 0.0,
                        maxMarks = pos,
                        negativePenalty = neg,
                        formattedUserAnswer = "Not Answered",
                        formattedCorrectAnswer = correctDisplay
                    )
                } else {
                    val isRight = if (question.numericalMin != null && question.numericalMax != null) {
                        val tol = question.tolerance.coerceAtLeast(1e-7)
                        userVal >= question.numericalMin - tol && userVal <= question.numericalMax + tol
                    } else {
                        val target = question.numericalAnswer ?: 0.0
                        val tol = maxOf(question.tolerance.coerceAtLeast(0.0), 1e-7)
                        abs(userVal - target) <= tol
                    }
                    QuestionEvaluation(
                        questionId = question.id,
                        status = if (isRight) EvalStatus.CORRECT else EvalStatus.WRONG,
                        marksAwarded = if (isRight) pos else -neg,
                        maxMarks = pos,
                        negativePenalty = neg,
                        formattedUserAnswer = rawUser,
                        formattedCorrectAnswer = correctDisplay
                    )
                }
            }

            MockQuestionTypes.MSQ -> {
                val correctSet = question.correctOptions.distinct().sorted()
                val correctLabels = formatOptionLetters(correctSet)
                val selected = response?.selectedOptions.orEmpty().distinct().sorted()
                if (selected.isEmpty()) {
                    QuestionEvaluation(
                        questionId = question.id,
                        status = EvalStatus.SKIPPED,
                        marksAwarded = 0.0,
                        maxMarks = pos,
                        negativePenalty = neg,
                        formattedUserAnswer = "Not Answered",
                        formattedCorrectAnswer = correctLabels
                    )
                } else {
                    val userLabels = formatOptionLetters(selected)
                    val corLookup = correctSet.toSet()
                    val selLookup = selected.toSet()
                    val hasAnyWrong = selLookup.any { it !in corLookup }
                    when {
                        selLookup == corLookup -> QuestionEvaluation(
                            questionId = question.id,
                            status = EvalStatus.CORRECT,
                            marksAwarded = pos,
                            maxMarks = pos,
                            negativePenalty = neg,
                            formattedUserAnswer = userLabels,
                            formattedCorrectAnswer = correctLabels
                        )
                        !hasAnyWrong && question.partialMarking && corLookup.isNotEmpty() -> {
                            val partialScore = round2(pos * (selLookup.size.toDouble() / corLookup.size.toDouble()))
                            QuestionEvaluation(
                                questionId = question.id,
                                status = EvalStatus.PARTIAL,
                                marksAwarded = partialScore,
                                maxMarks = pos,
                                negativePenalty = neg,
                                formattedUserAnswer = userLabels,
                                formattedCorrectAnswer = correctLabels
                            )
                        }
                        else -> QuestionEvaluation(
                            questionId = question.id,
                            status = EvalStatus.WRONG,
                            marksAwarded = -neg,
                            maxMarks = pos,
                            negativePenalty = neg,
                            formattedUserAnswer = userLabels,
                            formattedCorrectAnswer = correctLabels
                        )
                    }
                }
            }

            else -> { // SCQ
                val correctIdx = question.correctOptions.firstOrNull() ?: 0
                val correctLabel = optionLetter(correctIdx)
                val selectedIdx = response?.selectedOptions?.firstOrNull()
                if (selectedIdx == null) {
                    QuestionEvaluation(
                        questionId = question.id,
                        status = EvalStatus.SKIPPED,
                        marksAwarded = 0.0,
                        maxMarks = pos,
                        negativePenalty = neg,
                        formattedUserAnswer = "Not Answered",
                        formattedCorrectAnswer = correctLabel
                    )
                } else {
                    val isRight = selectedIdx == correctIdx
                    QuestionEvaluation(
                        questionId = question.id,
                        status = if (isRight) EvalStatus.CORRECT else EvalStatus.WRONG,
                        marksAwarded = if (isRight) pos else -neg,
                        maxMarks = pos,
                        negativePenalty = neg,
                        formattedUserAnswer = optionLetter(selectedIdx),
                        formattedCorrectAnswer = correctLabel
                    )
                }
            }
        }
    }

    fun buildAttemptFromSession(
        mockTestId: String,
        testTitle: String,
        subject: String,
        dateStr: String,
        timestampMs: Long,
        mode: String,
        defaultPosMarks: Double,
        defaultNegMarks: Double,
        durationTakenSec: Int,
        questions: List<MockQuestion>,
        responses: Map<String, MockQuestionResponse>
    ): MockTestAttempt {
        val evals = questions.map { q ->
            q to evaluateQuestion(q, responses[q.id], defaultPosMarks, defaultNegMarks)
        }
        val correctCount = evals.count { it.second.status == EvalStatus.CORRECT }
        val partialCount = evals.count { it.second.status == EvalStatus.PARTIAL }
        val wrongCount = evals.count { it.second.status == EvalStatus.WRONG }
        val skippedCount = evals.count { it.second.status == EvalStatus.SKIPPED }
        val attemptedCount = correctCount + partialCount + wrongCount
        val maxMarks = round2(evals.sumOf { it.second.maxMarks })
        val marksObtained = round2(evals.sumOf { it.second.marksAwarded })

        val breakdowns = computeTopicBreakdowns(questions, responses, subject, defaultPosMarks, defaultNegMarks)
        val weakTopics = breakdowns
            .filter { it.isWeak && !it.topic.equals("General", ignoreCase = true) }
            .map { it.topic }
            .distinctBy { it.lowercase(Locale.ROOT) }

        return MockTestAttempt(
            id = NormalizationEngine.generateId("matt"),
            mockTestId = mockTestId,
            testTitle = testTitle,
            subject = subject,
            date = NormalizationEngine.normalizeDateStr(dateStr).ifEmpty { NormalizationEngine.formatLocalDate() },
            timestampMs = timestampMs,
            mode = if (mode == MockRunModes.PRACTICE) MockRunModes.PRACTICE else MockRunModes.EXAM,
            defaultPositiveMarks = defaultPosMarks,
            defaultNegativeMarks = defaultNegMarks,
            totalQuestions = questions.size,
            attemptedCount = attemptedCount,
            correctCount = correctCount,
            partialCount = partialCount,
            wrongCount = wrongCount,
            skippedCount = skippedCount,
            maxMarks = maxMarks,
            marksObtained = marksObtained,
            durationTakenSec = durationTakenSec.coerceAtLeast(1),
            weakTopics = weakTopics,
            questionsSnapshot = questions,
            responses = responses
        )
    }

    fun computeTopicBreakdowns(
        questions: List<MockQuestion>,
        responses: Map<String, MockQuestionResponse>,
        fallbackSubject: String,
        defaultPosMarks: Double,
        defaultNegMarks: Double
    ): List<TopicBreakdown> {
        if (questions.isEmpty()) return emptyList()
        val grouped = questions.groupBy { q ->
            val s = q.subject.ifBlank { fallbackSubject }
            val t = q.topic.ifBlank { "General" }
            NormalizationEngine.makeTopicKey(s, t)
        }
        return grouped.values.map { qs ->
            val first = qs.first()
            val subj = first.subject.ifBlank { fallbackSubject }
            val topic = first.topic.ifBlank { "General" }
            val evals = qs.map { evaluateQuestion(it, responses[it.id], defaultPosMarks, defaultNegMarks) }
            val cor = evals.count { it.status == EvalStatus.CORRECT }
            val part = evals.count { it.status == EvalStatus.PARTIAL }
            val wrg = evals.count { it.status == EvalStatus.WRONG }
            val skp = evals.count { it.status == EvalStatus.SKIPPED }
            val att = cor + part + wrg
            val maxM = round2(evals.sumOf { it.maxMarks })
            val obtM = round2(evals.sumOf { it.marksAwarded })
            // Topic score ratio based on total questions in topic (counting partial as 0.5 weight)
            val pct = round(((cor + part * 0.5) / qs.size.toDouble()) * 100.0).toInt().coerceIn(0, 100)
            val isWeak = wrg > 0 && pct < 65 || (pct < 50 && qs.isNotEmpty())
            TopicBreakdown(
                subject = subj,
                topic = topic,
                totalQuestions = qs.size,
                attempted = att,
                correct = cor,
                partial = part,
                wrong = wrg,
                skipped = skp,
                marksObtained = obtM,
                maxMarks = maxM,
                accuracyPercent = pct,
                isWeak = isWeak
            )
        }.sortedWith(compareBy<TopicBreakdown> { it.accuracyPercent }.thenByDescending { it.wrong })
    }

    fun buildMistakeEntryFromQuestion(
        testTitle: String,
        fallbackSubject: String,
        dateStr: String,
        questionIndex1Based: Int,
        question: MockQuestion,
        evaluation: QuestionEvaluation
    ): MistakeEntry {
        val subj = question.subject.ifBlank { fallbackSubject }
        val topic = question.topic.ifBlank { "General" }
        val wrongDetail = buildString {
            append(evaluation.formattedUserAnswer)
            if (question.type.uppercase(Locale.ROOT) != MockQuestionTypes.NUMERICAL &&
                evaluation.status != EvalStatus.SKIPPED
            ) {
                val pickedTexts = evaluation.formattedUserAnswer.split(',')
                    .mapNotNull { tok ->
                        val idx = tok.trim().firstOrNull()?.let { it - 'A' }
                        if (idx != null && idx in question.options.indices) "${tok.trim()}: ${question.options[idx]}" else null
                    }
                if (pickedTexts.isNotEmpty()) {
                    append(" (").append(pickedTexts.joinToString("; ")).append(")")
                }
            }
        }
        val correctDetail = buildString {
            append(evaluation.formattedCorrectAnswer)
            if (question.type.uppercase(Locale.ROOT) != MockQuestionTypes.NUMERICAL) {
                val corTexts = question.correctOptions.mapNotNull { idx ->
                    if (idx in question.options.indices) "${optionLetter(idx)}: ${question.options[idx]}" else null
                }
                if (corTexts.isNotEmpty()) {
                    append(" (").append(corTexts.joinToString("; ")).append(")")
                }
            }
            if (question.explanation.isNotBlank()) {
                append(" — ").append(question.explanation.replace('\n', ' ').take(280))
            }
        }
        val cleanStem = question.question.replace('\n', ' ').trim().take(240)
        return MistakeEntry(
            id = NormalizationEngine.generateId("m"),
            date = NormalizationEngine.normalizeDateStr(dateStr).ifEmpty { NormalizationEngine.formatLocalDate() },
            subject = subj,
            topic = topic,
            problem = "[$testTitle • Q$questionIndex1Based] $cleanStem",
            mistakeType = if (evaluation.status == EvalStatus.SKIPPED) "Conceptual" else "Application",
            wrong = wrongDetail,
            correct = correctDetail
        )
    }

    fun optionLetter(index: Int): String = ('A' + index).toString()

    fun formatOptionLetters(indices: List<Int>): String =
        indices.sorted().joinToString(", ") { optionLetter(it) }

    fun formatCleanNumber(v: Double): String {
        val roundedLong = v.toLong()
        return if (abs(v - roundedLong.toDouble()) < 1e-9) {
            roundedLong.toString()
        } else {
            String.format(Locale.ROOT, "%.4f", v).trimEnd('0').trimEnd('.')
        }
    }

    fun formatDurationMmSs(seconds: Long): String {
        val safe = seconds.coerceAtLeast(0L)
        val h = safe / 3600L
        val m = (safe % 3600L) / 60L
        val s = safe % 60L
        return if (h > 0L) {
            String.format(Locale.ROOT, "%d:%02d:%02d", h, m, s)
        } else {
            String.format(Locale.ROOT, "%02d:%02d", m, s)
        }
    }

    private fun round2(v: Double): Double = round(v * 100.0) / 100.0

    private fun normalizeDifficulty(raw: String): String {
        return when (raw.trim().lowercase(Locale.ROOT)) {
            "easy", "basic", "low" -> "Easy"
            "hard", "tough", "advanced", "olympiad", "high" -> "Hard"
            else -> "Medium"
        }
    }

    private fun JsonObject?.firstNonBlank(vararg keys: String): String {
        if (this == null) return ""
        for (k in keys) {
            val v = (this[k] as? JsonPrimitive)?.contentOrNull?.trim()
            if (!v.isNullOrEmpty()) return v
        }
        return ""
    }

    private fun JsonObject.firstDoubleOrNull(vararg keys: String): Double? {
        for (k in keys) {
            val prim = this[k] as? JsonPrimitive ?: continue
            prim.doubleOrNull?.takeIf { it.isFinite() }?.let { return it }
            prim.contentOrNull?.trim()?.toDoubleOrNull()?.takeIf { it.isFinite() }?.let { return it }
        }
        return null
    }

    private fun JsonObject.firstIntOrNull(vararg keys: String): Int? {
        for (k in keys) {
            val prim = this[k] as? JsonPrimitive ?: continue
            prim.intOrNull?.let { return it }
            prim.contentOrNull?.trim()?.toIntOrNull()?.let { return it }
        }
        return null
    }

    private fun JsonElement.asBooleanOrNull(): Boolean? {
        val prim = this as? JsonPrimitive ?: return null
        prim.booleanOrNull?.let { return it }
        return when (prim.contentOrNull?.trim()?.lowercase(Locale.ROOT)) {
            "true", "yes", "1" -> true
            "false", "no", "0" -> false
            else -> null
        }
    }
}
