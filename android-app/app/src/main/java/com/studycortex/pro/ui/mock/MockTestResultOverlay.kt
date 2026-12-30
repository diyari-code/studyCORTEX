package com.studycortex.pro.ui.mock

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.studycortex.pro.domain.engine.ExamReadinessEngine
import com.studycortex.pro.domain.engine.MockTestEngine
import com.studycortex.pro.domain.model.MockQuestion
import com.studycortex.pro.domain.model.MockQuestionTypes
import com.studycortex.pro.domain.model.MockTestAttempt
import com.studycortex.pro.ui.components.CortexCard
import com.studycortex.pro.ui.components.CortexProgressBar
import com.studycortex.pro.ui.components.CortexSegmentedBar
import com.studycortex.pro.ui.components.CortexTag
import com.studycortex.pro.ui.components.MathRichText
import com.studycortex.pro.ui.components.TagStyle
import com.studycortex.pro.ui.theme.CortexColors
import com.studycortex.pro.ui.theme.MonoFontFamily
import kotlin.math.round

private data class IndexedQuestionEval(
    val index1Based: Int,
    val question: MockQuestion,
    val selectedOptions: List<Int>,
    val eval: MockTestEngine.QuestionEvaluation
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MockTestResultOverlay(
    attempt: MockTestAttempt,
    onClose: () -> Unit,
    onSyncToTests: (MockTestAttempt) -> Unit,
    onAddQuestionToMistakes: (attempt: MockTestAttempt, qIndex1Based: Int, question: MockQuestion, eval: MockTestEngine.QuestionEvaluation) -> Unit,
    onRetakeFull: (MockTestAttempt) -> Unit,
    onRetryMissedOnly: (attempt: MockTestAttempt, missedQuestions: List<MockQuestion>) -> Unit
) {
    var solutionFilterIdx by remember(attempt.id) { mutableIntStateOf(0) } // 0=All, 1=Wrong, 2=Skipped, 3=Correct

    val evaluatedItems = remember(attempt) {
        attempt.questionsSnapshot.mapIndexed { idx, q ->
            val resp = attempt.responses[q.id]
            val ev = MockTestEngine.evaluateQuestion(
                question = q,
                response = resp,
                testDefaultPos = attempt.defaultPositiveMarks,
                testDefaultNeg = attempt.defaultNegativeMarks
            )
            IndexedQuestionEval(
                index1Based = idx + 1,
                question = q,
                selectedOptions = resp?.selectedOptions.orEmpty(),
                eval = ev
            )
        }
    }

    val topicBreakdowns = remember(attempt) {
        MockTestEngine.computeTopicBreakdowns(
            questions = attempt.questionsSnapshot,
            responses = attempt.responses,
            fallbackSubject = attempt.subject,
            defaultPosMarks = attempt.defaultPositiveMarks,
            defaultNegMarks = attempt.defaultNegativeMarks
        )
    }

    val missedQuestions = remember(evaluatedItems) {
        evaluatedItems
            .filter { it.eval.status != MockTestEngine.EvalStatus.CORRECT }
            .map { it.question }
    }

    val filteredSolutions = remember(evaluatedItems, solutionFilterIdx) {
        when (solutionFilterIdx) {
            1 -> evaluatedItems.filter {
                it.eval.status == MockTestEngine.EvalStatus.WRONG || it.eval.status == MockTestEngine.EvalStatus.PARTIAL
            }
            2 -> evaluatedItems.filter { it.eval.status == MockTestEngine.EvalStatus.SKIPPED }
            3 -> evaluatedItems.filter { it.eval.status == MockTestEngine.EvalStatus.CORRECT }
            else -> evaluatedItems
        }
    }

    val scorePct = if (attempt.maxMarks > 0.0) {
        round((attempt.marksObtained / attempt.maxMarks) * 100.0).toInt()
    } else 0
    val accuracyPct = if (attempt.attemptedCount > 0) {
        round(((attempt.correctCount + attempt.partialCount * 0.5) / attempt.attemptedCount.toDouble()) * 100.0).toInt()
    } else 0

    Dialog(
        onDismissRequest = onClose,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)
    ) {
        BackHandler(onBack = onClose)

        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(CortexColors.Bg)
                .statusBarsPadding()
                .navigationBarsPadding()
        ) {
            // Header
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(CortexColors.BgSubtle)
                    .padding(horizontal = 8.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                IconButton(onClick = onClose) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Close Result", tint = CortexColors.TextSecondary)
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = attempt.testTitle,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = CortexColors.Text,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "${attempt.subject} • ${attempt.mode} RESULT • ${attempt.date}",
                        fontSize = 11.sp,
                        color = CortexColors.TextMuted
                    )
                }
            }
            Box(modifier = Modifier.fillMaxWidth().height(1.dp).background(CortexColors.Border))

            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(14.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Hero Score Summary Card
                item(key = "res_hero") {
                    val accentCol = when {
                        scorePct >= 75 -> CortexColors.SuccessText
                        scorePct >= 50 -> CortexColors.WarningText
                        else -> CortexColors.DangerText
                    }
                    val barCol = when {
                        scorePct >= 75 -> CortexColors.Success
                        scorePct >= 50 -> CortexColors.Warning
                        else -> CortexColors.Danger
                    }
                    CortexCard(border = CortexColors.PrimaryBorder, padding = PaddingValues(14.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column {
                                Text("FINAL SCORE", fontSize = 10.5.sp, fontWeight = FontWeight.ExtraBold, color = CortexColors.TextMuted, letterSpacing = 0.7.sp)
                                Spacer(Modifier.height(2.dp))
                                Text(
                                    text = "${ExamReadinessEngine.formatScoreNum(attempt.marksObtained)} / ${ExamReadinessEngine.formatScoreNum(attempt.maxMarks)}",
                                    fontSize = 26.sp,
                                    fontWeight = FontWeight.Black,
                                    color = CortexColors.Text
                                )
                                Text(
                                    text = "Accuracy: $accuracyPct% • Time: ${MockTestEngine.formatDurationMmSs(attempt.durationTakenSec.toLong())}",
                                    fontSize = 11.5.sp,
                                    color = CortexColors.TextSecondary
                                )
                            }
                            Text(
                                text = "$scorePct%",
                                fontSize = 28.sp,
                                fontWeight = FontWeight.Black,
                                color = accentCol
                            )
                        }

                        Spacer(Modifier.height(10.dp))
                        CortexProgressBar(fraction = scorePct / 100f, color = barCol, height = 7.dp)
                        Spacer(Modifier.height(12.dp))

                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                            ResultCountPill("CORRECT", "${attempt.correctCount}", CortexColors.SuccessText, CortexColors.SuccessBg, Modifier.weight(1f))
                            if (attempt.partialCount > 0) {
                                ResultCountPill("PARTIAL", "${attempt.partialCount}", CortexColors.WarningText, CortexColors.WarningBg, Modifier.weight(1f))
                            }
                            ResultCountPill("WRONG", "${attempt.wrongCount}", CortexColors.DangerText, CortexColors.DangerBg, Modifier.weight(1f))
                            ResultCountPill("SKIPPED", "${attempt.skippedCount}", CortexColors.TextSecondary, CortexColors.Surface2, Modifier.weight(1f))
                        }

                        Spacer(Modifier.height(12.dp))

                        // 1-Tap StudyCORTEX Integration Actions
                        Button(
                            onClick = { if (!attempt.syncedToTests) onSyncToTests(attempt) },
                            enabled = !attempt.syncedToTests,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (attempt.syncedToTests) CortexColors.SuccessBg else CortexColors.Primary,
                                disabledContainerColor = CortexColors.SuccessBg
                            ),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.fillMaxWidth().height(40.dp)
                        ) {
                            Text(
                                text = if (attempt.syncedToTests) {
                                    "Saved to HUB → Tests & Syllabus Mastery ✓"
                                } else {
                                    "Save Score to HUB → Tests & Update Mastery"
                                },
                                fontSize = 12.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = if (attempt.syncedToTests) CortexColors.SuccessText else Color.White
                            )
                        }

                        Spacer(Modifier.height(8.dp))
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(
                                onClick = { onRetakeFull(attempt) },
                                border = BorderStroke(1.dp, CortexColors.BorderStrong),
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.weight(1f).height(38.dp),
                                contentPadding = PaddingValues(horizontal = 8.dp)
                            ) {
                                Icon(Icons.Rounded.Refresh, contentDescription = null, tint = CortexColors.TextSecondary, modifier = Modifier.size(15.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Retake Test", fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = CortexColors.TextSecondary)
                            }
                            if (missedQuestions.isNotEmpty()) {
                                OutlinedButton(
                                    onClick = { onRetryMissedOnly(attempt, missedQuestions) },
                                    border = BorderStroke(1.dp, CortexColors.PrimaryBorder),
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier.weight(1.15f).height(38.dp),
                                    contentPadding = PaddingValues(horizontal = 8.dp)
                                ) {
                                    Text(
                                        text = "Practice Missed (${missedQuestions.size})",
                                        fontSize = 11.5.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = CortexColors.PrimaryText
                                    )
                                }
                            }
                        }
                    }
                }

                // Topic-wise Performance Breakdown
                if (topicBreakdowns.isNotEmpty()) {
                    item(key = "res_topics") {
                        CortexCard(padding = PaddingValues(13.dp)) {
                            Text(
                                "TOPIC-WISE PERFORMANCE",
                                fontSize = 10.5.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = CortexColors.TextMuted,
                                letterSpacing = 0.7.sp
                            )
                            Spacer(Modifier.height(8.dp))
                            Column(verticalArrangement = Arrangement.spacedBy(9.dp)) {
                                topicBreakdowns.forEach { tb ->
                                    val col = when {
                                        tb.accuracyPercent >= 75 -> CortexColors.Success
                                        tb.accuracyPercent >= 50 -> CortexColors.Warning
                                        else -> CortexColors.Danger
                                    }
                                    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Row(
                                                modifier = Modifier.weight(1f),
                                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Text(
                                                    text = tb.topic,
                                                    fontSize = 12.5.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    color = CortexColors.Text,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                                if (tb.isWeak) {
                                                    CortexTag("WEAK", TagStyle.DANGER)
                                                }
                                            }
                                            Text(
                                                text = "${tb.correct}/${tb.totalQuestions} (${tb.accuracyPercent}%)",
                                                fontSize = 11.5.sp,
                                                fontWeight = FontWeight.ExtraBold,
                                                color = col
                                            )
                                        }
                                        CortexProgressBar(fraction = tb.accuracyPercent / 100f, color = col, height = 5.dp)
                                    }
                                }
                            }
                        }
                    }
                }

                // Filter Bar for Solutions
                item(key = "res_filter") {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            "DETAILED SOLUTIONS & REVIEW (${filteredSolutions.size})",
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = CortexColors.TextMuted,
                            letterSpacing = 0.7.sp
                        )
                        CortexSegmentedBar(
                            options = listOf(
                                "All (${evaluatedItems.size})",
                                "Wrong (${attempt.wrongCount + attempt.partialCount})",
                                "Skipped (${attempt.skippedCount})",
                                "Right (${attempt.correctCount})"
                            ),
                            selectedIndex = solutionFilterIdx,
                            onSelect = { solutionFilterIdx = it }
                        )
                    }
                }

                if (filteredSolutions.isEmpty()) {
                    item(key = "res_sol_empty") {
                        CortexCard(bg = CortexColors.BgSubtle) {
                            Text("No questions in this filter.", fontSize = 12.5.sp, color = CortexColors.TextMuted)
                        }
                    }
                } else {
                    items(filteredSolutions, key = { "sol_${it.question.id}" }) { item ->
                        SolutionReviewQuestionCard(
                            item = item,
                            fallbackSubject = attempt.subject,
                            alreadyInMistakes = item.question.id in attempt.syncedMistakeQIds,
                            onAddToMistakes = {
                                onAddQuestionToMistakes(attempt, item.index1Based, item.question, item.eval)
                            }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ResultCountPill(
    label: String,
    value: String,
    fg: Color,
    bg: Color,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .background(bg)
            .border(1.dp, CortexColors.Border, RoundedCornerShape(10.dp))
            .padding(vertical = 8.dp, horizontal = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(value, fontSize = 16.sp, fontWeight = FontWeight.Black, color = fg)
        Text(label, fontSize = 9.sp, fontWeight = FontWeight.Bold, color = CortexColors.TextMuted)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SolutionReviewQuestionCard(
    item: IndexedQuestionEval,
    fallbackSubject: String,
    alreadyInMistakes: Boolean,
    onAddToMistakes: () -> Unit
) {
    val q = item.question
    val ev = item.eval
    val (statusLabel, statusStyle, borderCol) = when (ev.status) {
        MockTestEngine.EvalStatus.CORRECT -> Triple(
            "CORRECT (+${ExamReadinessEngine.formatScoreNum(ev.marksAwarded)})",
            TagStyle.SUCCESS,
            CortexColors.SuccessBorder
        )
        MockTestEngine.EvalStatus.PARTIAL -> Triple(
            "PARTIAL (+${ExamReadinessEngine.formatScoreNum(ev.marksAwarded)})",
            TagStyle.WARNING,
            CortexColors.WarningBorder
        )
        MockTestEngine.EvalStatus.WRONG -> Triple(
            "WRONG (${ExamReadinessEngine.formatScoreNum(ev.marksAwarded)})",
            TagStyle.DANGER,
            CortexColors.DangerBorder
        )
        MockTestEngine.EvalStatus.SKIPPED -> Triple(
            "SKIPPED (0)",
            TagStyle.NEUTRAL,
            CortexColors.Border
        )
    }

    CortexCard(border = borderCol, padding = PaddingValues(13.dp)) {
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            CortexTag("Q${item.index1Based}", TagStyle.PRIMARY)
            CortexTag(MockQuestionTypes.shortBadgeOf(q.type), TagStyle.FOUNDATION)
            CortexTag(statusLabel, statusStyle)
            CortexTag("${q.subject.ifBlank { fallbackSubject }} • ${q.topic.ifBlank { "General" }}", TagStyle.NEUTRAL)
        }

        Spacer(Modifier.height(8.dp))
        MathRichText(
            text = q.question,
            color = CortexColors.Text,
            fontSize = 14.sp,
            fontWeight = FontWeight.Medium,
            lineHeight = 21.sp
        )

        Spacer(Modifier.height(10.dp))

        if (q.type.equals(MockQuestionTypes.NUMERICAL, ignoreCase = true)) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(9.dp))
                    .background(CortexColors.Surface2)
                    .border(1.dp, CortexColors.BorderStrong, RoundedCornerShape(9.dp))
                    .padding(horizontal = 11.dp, vertical = 9.dp),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column {
                    Text("YOUR ANSWER", fontSize = 9.5.sp, fontWeight = FontWeight.Bold, color = CortexColors.TextMuted)
                    Text(
                        text = ev.formattedUserAnswer,
                        fontFamily = MonoFontFamily,
                        fontSize = 13.5.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = if (ev.status == MockTestEngine.EvalStatus.CORRECT) CortexColors.SuccessText
                        else if (ev.status == MockTestEngine.EvalStatus.SKIPPED) CortexColors.TextMuted
                        else CortexColors.DangerText
                    )
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text("CORRECT ANSWER", fontSize = 9.5.sp, fontWeight = FontWeight.Bold, color = CortexColors.TextMuted)
                    Text(
                        text = ev.formattedCorrectAnswer,
                        fontFamily = MonoFontFamily,
                        fontSize = 13.5.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = CortexColors.SuccessText
                    )
                }
            }
        } else {
            val isMulti = q.type.equals(MockQuestionTypes.MSQ, ignoreCase = true)
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                q.options.forEachIndexed { idx, optText ->
                    val isUserPicked = idx in item.selectedOptions
                    val isCorrect = idx in q.correctOptions
                    val bg = when {
                        isCorrect -> CortexColors.SuccessBg
                        isUserPicked && !isCorrect -> CortexColors.DangerBg
                        else -> CortexColors.Surface2
                    }
                    val brd = when {
                        isCorrect -> CortexColors.SuccessBorder
                        isUserPicked && !isCorrect -> CortexColors.DangerBorder
                        else -> CortexColors.Border
                    }
                    val badgeBg = when {
                        isCorrect -> CortexColors.Success
                        isUserPicked && !isCorrect -> CortexColors.Danger
                        else -> CortexColors.Surface3
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(9.dp))
                            .background(bg)
                            .border(1.dp, brd, RoundedCornerShape(9.dp))
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(9.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(24.dp)
                                .clip(if (isMulti) RoundedCornerShape(6.dp) else CircleShape)
                                .background(badgeBg),
                            contentAlignment = Alignment.Center
                        ) {
                            when {
                                isCorrect -> Icon(Icons.Rounded.Check, contentDescription = null, tint = Color.White, modifier = Modifier.size(14.dp))
                                isUserPicked -> Icon(Icons.Rounded.Close, contentDescription = null, tint = Color.White, modifier = Modifier.size(14.dp))
                                else -> Text(
                                    MockTestEngine.optionLetter(idx),
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = CortexColors.TextSecondary
                                )
                            }
                        }
                        Box(modifier = Modifier.weight(1f)) {
                            MathRichText(
                                text = optText,
                                color = CortexColors.Text,
                                fontSize = 13.sp,
                                lineHeight = 19.sp
                            )
                        }
                        if (isUserPicked) {
                            CortexTag(
                                text = "YOUR PICK",
                                style = if (isCorrect) TagStyle.SUCCESS else TagStyle.DANGER
                            )
                        }
                    }
                }
            }
        }

        if (q.explanation.isNotBlank()) {
            Spacer(Modifier.height(10.dp))
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(9.dp))
                    .background(CortexColors.BgSubtle)
                    .border(1.dp, CortexColors.Border, RoundedCornerShape(9.dp))
                    .padding(10.dp)
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = "EXPLANATION",
                        fontSize = 9.5.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = CortexColors.PrimaryText,
                        letterSpacing = 0.6.sp
                    )
                    MathRichText(
                        text = q.explanation,
                        color = CortexColors.TextSecondary,
                        fontSize = 13.sp,
                        lineHeight = 19.5.sp
                    )
                }
            }
        }

        if (ev.status != MockTestEngine.EvalStatus.CORRECT) {
            Spacer(Modifier.height(9.dp))
            OutlinedButton(
                onClick = { if (!alreadyInMistakes) onAddToMistakes() },
                enabled = !alreadyInMistakes,
                border = BorderStroke(
                    1.dp,
                    if (alreadyInMistakes) CortexColors.SuccessBorder else CortexColors.DangerBorder
                ),
                shape = RoundedCornerShape(9.dp),
                modifier = Modifier.height(33.dp),
                contentPadding = PaddingValues(horizontal = 11.dp)
            ) {
                Text(
                    text = if (alreadyInMistakes) "In Mistakes ✓" else "+ Add to Mistakes",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    color = if (alreadyInMistakes) CortexColors.SuccessText else CortexColors.DangerText
                )
            }
        }
    }
}
