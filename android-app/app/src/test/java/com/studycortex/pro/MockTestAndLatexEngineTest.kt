package com.studycortex.pro

import com.studycortex.pro.data.backup.BackupJsonCodec
import com.studycortex.pro.data.backup.BackupVaultManager
import com.studycortex.pro.domain.engine.LatexSegmentParser
import com.studycortex.pro.domain.engine.MockTestEngine
import com.studycortex.pro.domain.engine.ReportAnalyticsEngine
import com.studycortex.pro.domain.model.ActiveMockSessionState
import com.studycortex.pro.domain.model.AppStateSnapshot
import com.studycortex.pro.domain.model.MockQuestion
import com.studycortex.pro.domain.model.MockQuestionResponse
import com.studycortex.pro.domain.model.MockQuestionTypes
import com.studycortex.pro.domain.model.MockRunModes
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MockTestAndLatexEngineTest {

    @Test
    fun `strict gemini prompt enforces syllabus rules all three question types and double escaped latex`() {
        val prompt = MockTestEngine.buildStrictGeminiPrompt()
        assertTrue(prompt.contains("SYLLABUS & INSTRUCTION FIDELITY"))
        assertTrue(prompt.contains("\"SCQ\""))
        assertTrue(prompt.contains("\"MSQ\""))
        assertTrue(prompt.contains("\"NUMERICAL\""))
        assertTrue(prompt.contains("EVERY LaTeX backslash MUST be double-escaped"))
        assertTrue(prompt.contains("MY SYLLABUS & MOCK TEST REQUIREMENTS:"))

        // The prompt's own embedded ```json example must parse 100% cleanly!
        val parsedSelfExample = MockTestEngine.parseMockTestJson(prompt).mockTest
        assertEquals(3, parsedSelfExample.questions.size)
        assertEquals(1, parsedSelfExample.scqCount)
        assertEquals(1, parsedSelfExample.msqCount)
        assertEquals(1, parsedSelfExample.numericalCount)
        assertTrue(parsedSelfExample.questions[0].question.contains("\$a = 2\\text{ m/s}^2\$"))
        assertTrue(parsedSelfExample.questions[2].explanation.startsWith("\$\$AB = \\sqrt{"))
        assertTrue(parsedSelfExample.questions[2].explanation.endsWith("= 5\$\$"))
    }

    @Test
    fun `json parser repairs single backslash latex fences trailing commas and negative mark sign`() {
        // Intentionally includes single-backslash \frac, \theta, \sqrt, \beta, \rho, \neq, \times
        // AND legitimate \n newline escapes ("Step 1:\nTherefore...") + trailing commas + markdown fence!
        val rawMessyGeminiOutput = "Here is your NSEJS mock test:\n```json\n" +
            "{\n" +
            "  \"title\": \"NSEJS & IOQM Mixed Mock\",\n" +
            "  \"subject\": \"Foundation Physics\",\n" +
            "  \"durationMin\": 40,\n" +
            "  \"positiveMarks\": 3,\n" +
            "  \"negativeMarks\": -1,\n" +
            "  \"questions\": [\n" +
            "    {\n" +
            "      \"type\": \"SCQ\",\n" +
            "      \"topic\": \"Kinematics\",\n" +
            "      \"q\": \"Find $\\frac{1}{2}mv^2$ when $\\theta = 30^\\circ$ and $\\rho \\neq 0$.\",\n" +
            "      \"options\": [\"A) $\\frac{\\sqrt{3}}{2}$\", \"B) $\\beta \\times 2$\", \"C) $25\\text{ J}$\", \"D) $0$\",],\n" +
            "      \"answer\": \"C\",\n" +
            "      \"explanation\": \"Step 1:\\nTherefore, equation gives $\\frac{1}{2}mv^2 = 25\\text{ J}$.\",\n" +
            "    },\n" +
            "    {\n" +
            "      \"type\": \"MSQ\",\n" +
            "      \"topic\": \"Projectiles\",\n" +
            "      \"positiveMarks\": 6,\n" +
            "      \"negativeMarks\": 0,\n" +
            "      \"partialMarking\": false,\n" +
            "      \"q\": \"Select all conserved quantities:\",\n" +
            "      \"options\": [\"\$v_x\$\", \"\$v_y\$\", \"\$\\vec{g}\$\", \"\$K\$\"],\n" +
            "      \"answer\": [\"A\", \"C\"],\n" +
            "    },\n" +
            "    {\n" +
            "      \"type\": \"NUMERICAL\",\n" +
            "      \"subject\": \"Foundation Mathematics\",\n" +
            "      \"topic\": \"Number Theory\",\n" +
            "      \"positiveMarks\": 5,\n" +
            "      \"negativeMarks\": 0,\n" +
            "      \"q\": \"Find remainder when $2^{10}$ is divided by $11$.\",\n" +
            "      \"options\": [],\n" +
            "      \"answer\": 1\n" +
            "    }\n" +
            "  ]\n" +
            "}\n```\nGood luck!"

        val preview = MockTestEngine.parseMockTestJson(rawMessyGeminiOutput, AppStateSnapshot(), "2026-12-29")
        val test = preview.mockTest

        assertEquals("NSEJS & IOQM Mixed Mock", test.title)
        assertEquals("FOUNDATION", test.category)
        assertEquals(1.0, test.negativeMarks, 1e-6) // -1 converted safely to +1.0 magnitude
        assertEquals(3, test.questions.size)
        assertEquals(1, test.scqCount)
        assertEquals(1, test.msqCount)
        assertEquals(1, test.numericalCount)
        assertEquals(14.0, test.totalMaxMarks, 1e-6) // 3 + 6 + 5

        val q1 = test.questions[0]
        assertTrue(q1.question.contains("\\frac{1}{2}mv^2"))
        assertTrue(q1.question.contains("\\theta"))
        assertTrue(q1.question.contains("\\rho \\neq 0"))
        // Sequential A), B), C), D) prefixes stripped cleanly
        assertEquals("\$\\frac{\\sqrt{3}}{2}\$", q1.options[0])
        assertEquals("\$\\beta \\times 2\$", q1.options[1])
        assertEquals(listOf(2), q1.correctOptions)
        // Real \n newline before "Therefore" preserved as actual newline!
        assertTrue(q1.explanation.contains("Step 1:\nTherefore"))

        val q2 = test.questions[1]
        assertEquals(MockQuestionTypes.MSQ, q2.type)
        assertEquals(listOf(0, 2), q2.correctOptions)

        val q3 = test.questions[2]
        assertEquals(MockQuestionTypes.NUMERICAL, q3.type)
        assertEquals(1.0, q3.numericalAnswer ?: 0.0, 1e-9)
        assertEquals(0.0, q3.tolerance, 1e-9) // exact integer -> 0 tolerance
    }

    @Test
    fun `scoring engine handles scq nsejs exact msq jee partial msq and numerical edge cases`() {
        val scq = MockQuestion(
            id = "q_scq",
            type = MockQuestionTypes.SCQ,
            question = "SCQ",
            options = listOf("1", "2", "3", "4"),
            correctOptions = listOf(1),
            positiveMarks = 3.0,
            negativeMarks = 1.0,
            topic = "Optics"
        )
        val nsejsMsq = MockQuestion(
            id = "q_msq_nsejs",
            type = MockQuestionTypes.MSQ,
            question = "NSEJS MSQ",
            options = listOf("A", "B", "C", "D"),
            correctOptions = listOf(0, 2),
            positiveMarks = 6.0,
            negativeMarks = 0.0,
            partialMarking = false,
            topic = "Mechanics"
        )
        val jeeMsq = MockQuestion(
            id = "q_msq_jee",
            type = MockQuestionTypes.MSQ,
            question = "JEE MSQ",
            options = listOf("A", "B", "C", "D"),
            correctOptions = listOf(0, 1, 3),
            positiveMarks = 4.0,
            negativeMarks = 2.0,
            partialMarking = true,
            topic = "Electrostatics"
        )
        val intNum = MockQuestion(
            id = "q_num_int",
            type = MockQuestionTypes.NUMERICAL,
            question = "Integer",
            numericalAnswer = 42.0,
            numericalAnswerText = "42",
            tolerance = 0.0,
            positiveMarks = 5.0,
            negativeMarks = 0.0,
            topic = "Combinatorics"
        )
        val fracNum = MockQuestion(
            id = "q_num_dec",
            type = MockQuestionTypes.NUMERICAL,
            question = "Decimal",
            numericalAnswer = -1.5,
            numericalAnswerText = "-1.5",
            tolerance = 0.01,
            positiveMarks = 4.0,
            negativeMarks = 1.0,
            topic = "Algebra"
        )

        // NSEJS exact MSQ: partial subset gets 0 (WRONG with 0 penalty), full set gets +6
        val nsejsSubsetEval = MockTestEngine.evaluateQuestion(
            nsejsMsq, MockQuestionResponse("q_msq_nsejs", selectedOptions = listOf(0)), 3.0, 1.0
        )
        assertEquals(MockTestEngine.EvalStatus.WRONG, nsejsSubsetEval.status)
        assertEquals(0.0, nsejsSubsetEval.marksAwarded, 1e-6)

        val nsejsFullEval = MockTestEngine.evaluateQuestion(
            nsejsMsq, MockQuestionResponse("q_msq_nsejs", selectedOptions = listOf(0, 2)), 3.0, 1.0
        )
        assertEquals(MockTestEngine.EvalStatus.CORRECT, nsejsFullEval.status)
        assertEquals(6.0, nsejsFullEval.marksAwarded, 1e-6)

        // JEE Partial MSQ: 2 of 3 correct with 0 wrong -> +2.67; any wrong -> -2.0
        val jeePartialEval = MockTestEngine.evaluateQuestion(
            jeeMsq, MockQuestionResponse("q_msq_jee", selectedOptions = listOf(0, 3)), 4.0, 1.0
        )
        assertEquals(MockTestEngine.EvalStatus.PARTIAL, jeePartialEval.status)
        assertEquals(2.67, jeePartialEval.marksAwarded, 1e-2)

        val jeeWrongEval = MockTestEngine.evaluateQuestion(
            jeeMsq, MockQuestionResponse("q_msq_jee", selectedOptions = listOf(0, 2)), 4.0, 1.0
        )
        assertEquals(MockTestEngine.EvalStatus.WRONG, jeeWrongEval.status)
        assertEquals(-2.0, jeeWrongEval.marksAwarded, 1e-6)

        // Integer numerical rejects 42.05, accepts 42
        assertEquals(
            MockTestEngine.EvalStatus.WRONG,
            MockTestEngine.evaluateQuestion(intNum, MockQuestionResponse("q_num_int", numericalInput = "42.05"), 4.0, 0.0).status
        )
        assertEquals(
            MockTestEngine.EvalStatus.CORRECT,
            MockTestEngine.evaluateQuestion(intNum, MockQuestionResponse("q_num_int", numericalInput = "42"), 4.0, 0.0).status
        )

        // Decimal numerical accepts negative fraction "-3/2" for -1.5, and treats bare "-" as SKIPPED
        assertEquals(
            MockTestEngine.EvalStatus.CORRECT,
            MockTestEngine.evaluateQuestion(fracNum, MockQuestionResponse("q_num_dec", numericalInput = "-3/2"), 4.0, 1.0).status
        )
        assertEquals(
            MockTestEngine.EvalStatus.SKIPPED,
            MockTestEngine.evaluateQuestion(fracNum, MockQuestionResponse("q_num_dec", numericalInput = "-"), 4.0, 1.0).status
        )

        // Full attempt summary & weak topic detection
        val attempt = MockTestEngine.buildAttemptFromSession(
            mockTestId = "m1",
            testTitle = "Full Mock",
            subject = "Physics",
            dateStr = "2026-12-29",
            timestampMs = 1000L,
            mode = MockRunModes.EXAM,
            defaultPosMarks = 4.0,
            defaultNegMarks = 1.0,
            durationTakenSec = 900,
            questions = listOf(scq, nsejsMsq, jeeMsq, intNum, fracNum),
            responses = mapOf(
                "q_scq" to MockQuestionResponse("q_scq", selectedOptions = listOf(0)), // Wrong (-1)
                "q_msq_nsejs" to MockQuestionResponse("q_msq_nsejs", selectedOptions = listOf(0, 2)), // Correct (+6)
                "q_msq_jee" to MockQuestionResponse("q_msq_jee", selectedOptions = listOf(0, 3)), // Partial (+2.67)
                "q_num_int" to MockQuestionResponse("q_num_int", numericalInput = ""), // Skipped (0)
                "q_num_dec" to MockQuestionResponse("q_num_dec", numericalInput = "-1.5") // Correct (+4)
            )
        )
        assertEquals(2, attempt.correctCount)
        assertEquals(1, attempt.partialCount)
        assertEquals(1, attempt.wrongCount)
        assertEquals(1, attempt.skippedCount)
        assertEquals(22.0, attempt.maxMarks, 1e-6)
        assertEquals(11.67, attempt.marksObtained, 1e-2)
        assertTrue("Optics" in attempt.weakTopics)
        assertTrue("Combinatorics" in attempt.weakTopics)
    }

    @Test
    fun `latex segment parser handles inline display naked formulas chemistry and ignores currency`() {
        // 1. Mixed inline + display math
        val text = "Energy is \$E = mc^2\$:\n\$\$K = \\frac{1}{2}mv^2\$\$\nDone."
        val blocks = LatexSegmentParser.parseBlocks(text)
        assertEquals(3, blocks.size)
        assertTrue(blocks[0] is LatexSegmentParser.MathTextBlock.Paragraph)
        assertTrue(blocks[1] is LatexSegmentParser.MathTextBlock.DisplayMath)
        assertEquals("K = \\frac{1}{2}mv^2", (blocks[1] as LatexSegmentParser.MathTextBlock.DisplayMath).latex)

        // 2. Currency "$50 and another for $80" is NOT falsely treated as math
        val currency = "A book costs \$50 and another for \$80 today."
        val curSegs = LatexSegmentParser.parseInlineSegments(currency)
        assertEquals(1, curSegs.size)
        assertTrue(curSegs[0] is LatexSegmentParser.InlineSegment.Text)

        // 3. True math "$x = 50$ and $y = 80$" parses two Math segments
        val twoMath = "Let \$x = 50\$ and \$y = 80\$."
        val mathSegs = LatexSegmentParser.parseInlineSegments(twoMath)
        assertEquals(2, mathSegs.count { it is LatexSegmentParser.InlineSegment.Math })

        // 4. Naked formula without $ delimiters in option
        val nakedOpt = "\\frac{\\sqrt{3}}{2} gR"
        val nakedSegs = LatexSegmentParser.parseInlineSegments(nakedOpt)
        assertEquals(1, nakedSegs.size)
        assertTrue(nakedSegs[0] is LatexSegmentParser.InlineSegment.Math)

        // 5. Chemistry \ce{...} and Unicode symbols inside math mode normalize to TeX
        val prepared = LatexSegmentParser.prepareLatexForTeX("\\ce{2H2 + O2 -> 2H2O} \\implies ΔH ≤ 0°")
        assertTrue(prepared.contains("\\mathrm{2H_{2} + O_{2} \\rightarrow 2H_{2}O}"))
        assertTrue(prepared.contains("\\Longrightarrow"))
        assertTrue(prepared.contains("\\Delta"))
        assertTrue(prepared.contains("\\le"))

        // 6. Prevent double-superscript on 30^\degree and 30^°, and handle unclosed \ce{ safely
        val degPrepared = LatexSegmentParser.prepareLatexForTeX("30^\\degree + 45^° + 60°")
        assertFalse(degPrepared.contains("^^"))
        assertEquals("30^{\\circ} + 45^{\\circ} + 60^{\\circ}", degPrepared)

        val unclosedChem = LatexSegmentParser.prepareLatexForTeX("\\ce{H2O")
        assertEquals("\\ce{H2O", unclosedChem)

        // 7. Naked braced superscript inside prose auto-wraps
        val nakedSupSegs = LatexSegmentParser.parseInlineSegments("Contains 6.022 \\times 10^{23} atoms in sample")
        assertTrue(nakedSupSegs.any { it is LatexSegmentParser.InlineSegment.Math })
    }

    @Test
    fun `backup codec roundtrips mockTests and mockAttempts and global search indexes mock tests`() {
        val parsed = MockTestEngine.parseMockTestJson(
            rawInput = """
                {
                  "title": "IOQM Number Theory Sprint",
                  "subject": "IOQM Math",
                  "durationMin": 25,
                  "questions": [
                    {
                      "type": "NUMERICAL",
                      "topic": "Modular Arithmetic",
                      "q": "Find $7^{100} \\pmod{5}$.",
                      "answer": 1,
                      "explanation": "$7 \\equiv 2 \\pmod 5 \\implies 2^4 \\equiv 1 \\pmod 5$."
                    }
                  ]
                }
            """.trimIndent(),
            defaultDate = "2026-12-29"
        ).mockTest

        val attempt = MockTestEngine.buildAttemptFromSession(
            mockTestId = parsed.id,
            testTitle = parsed.title,
            subject = parsed.subject,
            dateStr = "2026-12-29",
            timestampMs = 5000L,
            mode = MockRunModes.PRACTICE,
            defaultPosMarks = 4.0,
            defaultNegMarks = 0.0,
            durationTakenSec = 120,
            questions = parsed.questions,
            responses = mapOf(parsed.questions[0].id to MockQuestionResponse(parsed.questions[0].id, numericalInput = "1", practiceChecked = true))
        )

        val snap = AppStateSnapshot(
            mockTests = listOf(parsed),
            mockAttempts = listOf(attempt)
        )
        assertEquals(2, BackupVaultManager.countSnapshotRecords(snap))

        val encoded = BackupJsonCodec.encode(snap)
        val decoded = BackupJsonCodec.decodeLenient(encoded)
        assertEquals(1, decoded.mockTests.size)
        assertEquals("IOQM Number Theory Sprint", decoded.mockTests[0].title)
        assertEquals(1, decoded.mockAttempts.size)
        assertEquals(4.0, decoded.mockAttempts[0].marksObtained, 1e-6)

        val searchHits = ReportAnalyticsEngine.executeGlobalSearch(decoded, "modular arithmetic")
        assertTrue(searchHits.any { it.category == ReportAnalyticsEngine.SearchCategory.MOCK_TEST })

        // Active mock session remaining timer calculation
        val active = ActiveMockSessionState(
            sessionId = "s1",
            mockTestId = parsed.id,
            titleSnapshot = parsed.title,
            subjectSnapshot = parsed.subject,
            durationSec = 1500L,
            questionsSnapshot = parsed.questions,
            startWallMs = 10_000L,
            lastResumeWallMs = 10_000L,
            lastResumeElapsedRealtimeMs = 1_000L,
            bootId = 7
        )
        assertEquals(1200L, active.computeRemainingSeconds(310_000L, 301_000L, 7))
    }

    @Test
    fun `exam mode countdown freezes on save and exit and continues accurately on resume`() {
        val runningExam = ActiveMockSessionState(
            sessionId = "exam_1",
            mockTestId = "mock_1",
            titleSnapshot = "Eduport Class 9 Chemistry",
            subjectSnapshot = "Foundation Chemistry",
            mode = MockRunModes.EXAM,
            durationSec = 600L, // 10:00
            startWallMs = 1_000_000L,
            lastResumeWallMs = 1_000_000L,
            lastResumeElapsedRealtimeMs = 50_000L,
            bootId = 3,
            accumulatedSeconds = 0L,
            isPaused = false
        )

        // User writes for 12 seconds (09:48 remaining) and taps Save & Exit
        val elapsedAtExit = runningExam.computeElapsedSeconds(1_012_000L, 62_000L, 3)
        assertEquals(12L, elapsedAtExit)
        val pausedOnExit = runningExam.copy(
            isPaused = true,
            accumulatedSeconds = elapsedAtExit
        )
        assertEquals(588L, pausedOnExit.computeRemainingSeconds(1_012_000L, 62_000L, 3))

        // 30 minutes pass outside the test — countdown MUST remain frozen at 09:48 (588s)!
        assertEquals(12L, pausedOnExit.computeElapsedSeconds(2_812_000L, 1_862_000L, 3))
        assertEquals(588L, pausedOnExit.computeRemainingSeconds(2_812_000L, 1_862_000L, 3))

        // User taps Resume Mock at t = 2_812_000L and writes for 48 more seconds -> total 60s elapsed (09:00 remaining)
        val resumed = pausedOnExit.copy(
            isPaused = false,
            lastResumeWallMs = 2_812_000L,
            lastResumeElapsedRealtimeMs = 1_862_000L,
            bootId = 3
        )
        assertEquals(60L, resumed.computeElapsedSeconds(2_860_000L, 1_910_000L, 3))
        assertEquals(540L, resumed.computeRemainingSeconds(2_860_000L, 1_910_000L, 3))
    }
}
