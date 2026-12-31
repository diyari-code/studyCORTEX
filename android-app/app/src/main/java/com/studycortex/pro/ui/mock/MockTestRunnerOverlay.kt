package com.studycortex.pro.ui.mock

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.BookmarkBorder
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.studycortex.pro.domain.engine.ExamReadinessEngine
import com.studycortex.pro.domain.engine.MockTestEngine
import com.studycortex.pro.domain.model.ActiveMockSessionState
import com.studycortex.pro.domain.model.MockQuestion
import com.studycortex.pro.domain.model.MockQuestionResponse
import com.studycortex.pro.domain.model.MockQuestionTypes
import com.studycortex.pro.domain.model.MockRunModes
import com.studycortex.pro.ui.components.CortexCard
import com.studycortex.pro.ui.components.CortexTag
import com.studycortex.pro.ui.components.MathRichText
import com.studycortex.pro.ui.components.TagStyle
import com.studycortex.pro.ui.components.cortexTextFieldColors
import com.studycortex.pro.ui.theme.CortexColors
import com.studycortex.pro.ui.theme.MonoFontFamily

private val ReviewPurple = Color(0xFFC084FC)
private val ReviewPurpleBg = Color(0xFF231638)
private val ReviewPurpleBorder = Color(0xFF7E22CE)

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
fun MockTestRunnerOverlay(
    session: ActiveMockSessionState,
    liveElapsedSeconds: Long,
    practiceMistakeSavedQIds: Set<String>,
    onSelectQuestionIndex: (Int) -> Unit,
    onToggleOption: (questionId: String, optionIndex: Int, isMulti: Boolean) -> Unit,
    onUpdateNumerical: (questionId: String, value: String) -> Unit,
    onClearResponse: (questionId: String) -> Unit,
    onToggleMarkReview: (questionId: String) -> Unit,
    onCheckPracticeAnswer: (questionId: String) -> Unit,
    onSavePracticeMistake: (questionIndex1Based: Int, question: MockQuestion, eval: MockTestEngine.QuestionEvaluation) -> Unit,
    onTogglePausePractice: () -> Unit,
    onMinimizeAndKeepSaved: () -> Unit,
    onSubmitMockTest: () -> Unit
) {
    val questions = session.questionsSnapshot
    if (questions.isEmpty()) return

    val safeIndex = session.currentIndex.coerceIn(0, questions.lastIndex)
    val currentQuestion = questions[safeIndex]
    val currentResp = session.responses[currentQuestion.id] ?: MockQuestionResponse(questionId = currentQuestion.id)
    val isExamMode = session.mode == MockRunModes.EXAM
    val isPracticeChecked = !isExamMode && currentResp.practiceChecked

    var showPalette by remember { mutableStateOf(false) }
    var showSubmitConfirm by remember { mutableStateOf(false) }
    var showExitConfirm by remember { mutableStateOf(false) }

    val scrollState = rememberScrollState()
    LaunchedEffect(currentQuestion.id) {
        scrollState.scrollTo(0)
    }

    val remainingSec = (session.durationSec - liveElapsedSeconds).coerceAtLeast(0L)

    Dialog(
        onDismissRequest = {
            when {
                showPalette -> showPalette = false
                showSubmitConfirm -> showSubmitConfirm = false
                else -> showExitConfirm = true
            }
        },
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false
        )
    ) {
        BackHandler {
            when {
                showPalette -> showPalette = false
                showSubmitConfirm -> showSubmitConfirm = false
                showExitConfirm -> showExitConfirm = false
                else -> showExitConfirm = true
            }
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(CortexColors.Bg)
                .statusBarsPadding()
                .navigationBarsPadding()
                .imePadding()
        ) {
            // Top CBT Header Bar
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(CortexColors.BgSubtle)
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.weight(1f),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        IconButton(
                            onClick = { showExitConfirm = true },
                            modifier = Modifier.size(34.dp)
                        ) {
                            Icon(
                                Icons.AutoMirrored.Rounded.ArrowBack,
                                contentDescription = "Save & Exit",
                                tint = CortexColors.TextSecondary,
                                modifier = Modifier.size(19.dp)
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = session.titleSnapshot,
                                fontSize = 13.5.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = CortexColors.Text,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "Q ${safeIndex + 1} of ${questions.size} • ${session.answeredCount}/${questions.size} ans",
                                fontSize = 10.5.sp,
                                color = CortexColors.TextMuted,
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        // Timer Pill
                        val isLowTime = isExamMode && remainingSec in 1..299
                        val isCriticalTime = isExamMode && remainingSec < 60
                        val timerBg = when {
                            isCriticalTime -> CortexColors.DangerBg
                            isLowTime || session.isPaused -> CortexColors.WarningBg
                            else -> CortexColors.Surface2
                        }
                        val timerBorder = when {
                            isCriticalTime -> CortexColors.DangerBorder
                            isLowTime || session.isPaused -> CortexColors.WarningBorder
                            else -> CortexColors.BorderStrong
                        }
                        val timerColor = when {
                            isCriticalTime -> CortexColors.DangerText
                            isLowTime || session.isPaused -> CortexColors.WarningText
                            else -> CortexColors.Text
                        }

                        Row(
                            modifier = Modifier
                                .height(34.dp)
                                .clip(RoundedCornerShape(9.dp))
                                .background(timerBg)
                                .border(1.dp, timerBorder, RoundedCornerShape(9.dp))
                                .let { mod ->
                                    if (!isExamMode) mod.clickable(onClick = onTogglePausePractice) else mod
                                }
                                .padding(horizontal = 9.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            if (!isExamMode) {
                                Icon(
                                    imageVector = if (session.isPaused) Icons.Rounded.PlayArrow else Icons.Rounded.Pause,
                                    contentDescription = if (session.isPaused) "Resume" else "Pause",
                                    tint = timerColor,
                                    modifier = Modifier.size(13.dp)
                                )
                            }
                            Text(
                                text = MockTestEngine.formatDurationMmSs(if (isExamMode) remainingSec else liveElapsedSeconds),
                                fontFamily = MonoFontFamily,
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.Black,
                                color = timerColor,
                                maxLines = 1,
                                softWrap = false
                            )
                        }

                        // Question Palette Button
                        Box(
                            modifier = Modifier
                                .size(34.dp)
                                .clip(RoundedCornerShape(9.dp))
                                .background(CortexColors.Surface2)
                                .border(1.dp, CortexColors.BorderStrong, RoundedCornerShape(9.dp))
                                .clickable { showPalette = true },
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                Icons.Rounded.GridView,
                                contentDescription = "Question Palette",
                                tint = CortexColors.PrimaryText,
                                modifier = Modifier.size(17.dp)
                            )
                        }

                        // Submit Button
                        Button(
                            onClick = { showSubmitConfirm = true },
                            colors = ButtonDefaults.buttonColors(containerColor = CortexColors.Success),
                            shape = RoundedCornerShape(9.dp),
                            contentPadding = PaddingValues(horizontal = 11.dp, vertical = 0.dp),
                            modifier = Modifier.height(34.dp)
                        ) {
                            Text(
                                "Submit",
                                color = CortexColors.Bg,
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.ExtraBold,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }
                }
            }

            Box(modifier = Modifier.fillMaxWidth().height(1.dp).background(CortexColors.Border))

            // Main Scrollable Question & Answer Area
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .verticalScroll(scrollState)
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                val posMarks = currentQuestion.effectivePositiveMarks(session.defaultPositiveMarks)
                val negMarks = currentQuestion.effectiveNegativeMarks(session.defaultNegativeMarks)
                val marksBadge = buildString {
                    append("+").append(ExamReadinessEngine.formatScoreNum(posMarks))
                    if (negMarks > 0.0) {
                        append(" / -").append(ExamReadinessEngine.formatScoreNum(negMarks))
                    } else {
                        append(" / 0")
                    }
                    if (currentQuestion.type.equals(MockQuestionTypes.MSQ, ignoreCase = true) && currentQuestion.partialMarking) {
                        append(" • Partial")
                    }
                }

                // Question Metadata Tags
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    CortexTag("Q${safeIndex + 1}", TagStyle.PRIMARY)
                    CortexTag(
                        text = MockQuestionTypes.labelOf(currentQuestion.type),
                        style = when (currentQuestion.type.uppercase()) {
                            MockQuestionTypes.MSQ -> TagStyle.OLYMPIAD
                            MockQuestionTypes.NUMERICAL -> TagStyle.FOUNDATION
                            else -> TagStyle.SCHOOL
                        }
                    )
                    CortexTag(marksBadge, TagStyle.SUCCESS)
                    val subjLabel = currentQuestion.subject.ifBlank { session.subjectSnapshot }
                    val topicLabel = currentQuestion.topic.ifBlank { "General" }
                    CortexTag("$subjLabel • $topicLabel", TagStyle.NEUTRAL)
                    if (currentResp.markedForReview) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(999.dp))
                                .background(ReviewPurpleBg)
                                .border(1.dp, ReviewPurpleBorder, RoundedCornerShape(999.dp))
                                .padding(horizontal = 8.dp, vertical = 2.dp)
                        ) {
                            Text("REVIEW", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = ReviewPurple)
                        }
                    }
                }

                // Question Stem Card with Full Offline LaTeX Rendering
                CortexCard(
                    border = CortexColors.BorderStrong,
                    padding = PaddingValues(14.dp)
                ) {
                    MathRichText(
                        text = currentQuestion.question,
                        color = CortexColors.Text,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Medium,
                        lineHeight = 23.sp
                    )
                }

                val qType = currentQuestion.type.uppercase()
                val practiceEval = remember(currentQuestion, currentResp, isPracticeChecked) {
                    if (isPracticeChecked) {
                        MockTestEngine.evaluateQuestion(
                            question = currentQuestion,
                            response = currentResp,
                            testDefaultPos = session.defaultPositiveMarks,
                            testDefaultNeg = session.defaultNegativeMarks
                        )
                    } else null
                }

                // Input Controls by Question Type
                when (qType) {
                    MockQuestionTypes.NUMERICAL -> {
                        NumericalAnswerInputCard(
                            questionId = currentQuestion.id,
                            currentText = currentResp.numericalInput,
                            locked = isPracticeChecked,
                            practiceEval = practiceEval,
                            onUpdate = { next -> onUpdateNumerical(currentQuestion.id, next) }
                        )
                    }

                    else -> {
                        val isMulti = qType == MockQuestionTypes.MSQ
                        if (isMulti) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(9.dp))
                                    .background(CortexColors.OlympiadBg)
                                    .border(1.dp, CortexColors.OlympiadBorder, RoundedCornerShape(9.dp))
                                    .padding(horizontal = 11.dp, vertical = 7.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = if (currentQuestion.partialMarking) {
                                        "Multiple Correct (MSQ): Select ONE OR MORE correct options (Partial marking active)."
                                    } else {
                                        "Multiple Correct (MSQ): Select ALL correct options to earn full marks."
                                    },
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = CortexColors.Olympiad
                                )
                            }
                        }

                        Column(verticalArrangement = Arrangement.spacedBy(9.dp)) {
                            currentQuestion.options.forEachIndexed { optIdx, optText ->
                                val isSelected = optIdx in currentResp.selectedOptions
                                val isCorrectOpt = optIdx in currentQuestion.correctOptions
                                OptionChoiceCard(
                                    optionLetter = MockTestEngine.optionLetter(optIdx),
                                    optionText = optText,
                                    isMultiSelect = isMulti,
                                    isSelected = isSelected,
                                    showPracticeResult = isPracticeChecked,
                                    isCorrectOption = isCorrectOpt,
                                    onClick = {
                                        if (!isPracticeChecked) {
                                            onToggleOption(currentQuestion.id, optIdx, isMulti)
                                        }
                                    }
                                )
                            }
                        }
                    }
                }

                // Practice Mode Live Check & LaTeX Solution Panel
                if (!isExamMode) {
                    if (!isPracticeChecked) {
                        val hasAnswer = currentResp.hasAnswer(currentQuestion.type)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Button(
                                onClick = { onCheckPracticeAnswer(currentQuestion.id) },
                                enabled = hasAnswer,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = CortexColors.Primary,
                                    disabledContainerColor = CortexColors.Surface3
                                ),
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.weight(1.35f).height(42.dp)
                            ) {
                                Icon(
                                    Icons.Rounded.CheckCircle,
                                    contentDescription = null,
                                    tint = if (hasAnswer) Color.White else CortexColors.TextMuted,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(Modifier.width(5.dp))
                                Text(
                                    "Check Answer",
                                    fontSize = 12.5.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = if (hasAnswer) Color.White else CortexColors.TextMuted
                                )
                            }
                            OutlinedButton(
                                onClick = { onCheckPracticeAnswer(currentQuestion.id) },
                                border = BorderStroke(1.dp, CortexColors.BorderStrong),
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.weight(0.9f).height(42.dp)
                            ) {
                                Text("Show Solution", fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = CortexColors.TextSecondary)
                            }
                        }
                    } else if (practiceEval != null) {
                        PracticeInstantSolutionCard(
                            questionIndex1Based = safeIndex + 1,
                            question = currentQuestion,
                            eval = practiceEval,
                            alreadySavedToMistakes = currentQuestion.id in practiceMistakeSavedQIds,
                            onSaveToMistakes = {
                                onSavePracticeMistake(safeIndex + 1, currentQuestion, practiceEval)
                            }
                        )
                    }
                }

                Spacer(Modifier.height(10.dp))
            }

            Box(modifier = Modifier.fillMaxWidth().height(1.dp).background(CortexColors.Border))

            // Bottom CBT Control Bar — uniform 38.dp height across all 4 actions
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(CortexColors.BgSubtle)
                    .padding(horizontal = 10.dp, vertical = 9.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(7.dp)
            ) {
                // Mark for Review toggle
                val isMarked = currentResp.markedForReview
                Row(
                    modifier = Modifier
                        .height(38.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(if (isMarked) ReviewPurpleBg else CortexColors.Surface2)
                        .border(1.dp, if (isMarked) ReviewPurpleBorder else CortexColors.BorderStrong, RoundedCornerShape(10.dp))
                        .clickable { onToggleMarkReview(currentQuestion.id) }
                        .padding(horizontal = 11.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(
                        imageVector = if (isMarked) Icons.Rounded.Bookmark else Icons.Rounded.BookmarkBorder,
                        contentDescription = "Mark for Review",
                        tint = if (isMarked) ReviewPurple else CortexColors.TextSecondary,
                        modifier = Modifier.size(15.dp)
                    )
                    Text(
                        text = if (isMarked) "Marked" else "Review",
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (isMarked) ReviewPurple else CortexColors.TextSecondary,
                        maxLines = 1,
                        softWrap = false
                    )
                }

                // Clear Response
                val canClear = !isPracticeChecked &&
                    (currentResp.selectedOptions.isNotEmpty() || currentResp.numericalInput.isNotEmpty())
                Row(
                    modifier = Modifier
                        .height(38.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(CortexColors.Surface2)
                        .border(1.dp, CortexColors.BorderStrong, RoundedCornerShape(10.dp))
                        .let { mod -> if (canClear) mod.clickable { onClearResponse(currentQuestion.id) } else mod }
                        .padding(horizontal = 11.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center
                ) {
                    Text(
                        text = "Clear",
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (canClear) CortexColors.DangerText else CortexColors.TextLight,
                        maxLines = 1,
                        softWrap = false
                    )
                }

                Spacer(Modifier.weight(1f))

                // Prev Button
                OutlinedButton(
                    onClick = { if (safeIndex > 0) onSelectQuestionIndex(safeIndex - 1) },
                    enabled = safeIndex > 0,
                    border = BorderStroke(1.dp, if (safeIndex > 0) CortexColors.BorderStrong else CortexColors.Border),
                    shape = RoundedCornerShape(10.dp),
                    contentPadding = PaddingValues(horizontal = 11.dp, vertical = 0.dp),
                    modifier = Modifier.height(38.dp)
                ) {
                    Icon(
                        Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = "Previous Question",
                        tint = if (safeIndex > 0) CortexColors.Text else CortexColors.TextLight,
                        modifier = Modifier.size(15.dp)
                    )
                    Spacer(Modifier.width(3.dp))
                    Text(
                        "Prev",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (safeIndex > 0) CortexColors.Text else CortexColors.TextLight,
                        maxLines = 1,
                        softWrap = false
                    )
                }

                // Next / Finish Button
                val isLast = safeIndex == questions.lastIndex
                Button(
                    onClick = {
                        if (isLast) showSubmitConfirm = true
                        else onSelectQuestionIndex(safeIndex + 1)
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (isLast) CortexColors.Success else CortexColors.Primary
                    ),
                    shape = RoundedCornerShape(10.dp),
                    contentPadding = PaddingValues(horizontal = 13.dp, vertical = 0.dp),
                    modifier = Modifier.height(38.dp)
                ) {
                    Text(
                        text = if (isLast) "Finish" else "Next",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = if (isLast) CortexColors.Bg else Color.White,
                        maxLines = 1,
                        softWrap = false
                    )
                    if (!isLast) {
                        Spacer(Modifier.width(3.dp))
                        Icon(
                            Icons.AutoMirrored.Rounded.ArrowForward,
                            contentDescription = "Next Question",
                            tint = Color.White,
                            modifier = Modifier.size(15.dp)
                        )
                    }
                }
            }
        }

        // Question Palette Bottom Sheet
        if (showPalette) {
            QuestionPaletteBottomSheet(
                questions = questions,
                responses = session.responses,
                currentIndex = safeIndex,
                onDismiss = { showPalette = false },
                onJumpToQuestion = { idx ->
                    onSelectQuestionIndex(idx)
                    showPalette = false
                },
                onOpenSubmit = {
                    showPalette = false
                    showSubmitConfirm = true
                }
            )
        }

        // Submit Summary Confirmation Dialog (Clean single-row buttons, zero M3 button wrapping)
        if (showSubmitConfirm) {
            val answered = session.answeredCount
            val marked = session.markedCount
            val unattempted = (questions.size - answered).coerceAtLeast(0)
            Dialog(onDismissRequest = { showSubmitConfirm = false }) {
                CortexCard(
                    border = CortexColors.BorderStrong,
                    cornerRadius = 16.dp,
                    padding = PaddingValues(18.dp)
                ) {
                    Text("Submit Mock Test?", fontSize = 17.sp, fontWeight = FontWeight.ExtraBold, color = CortexColors.Text)
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "Review your attempt summary before final submission:",
                        fontSize = 12.5.sp,
                        color = CortexColors.TextSecondary
                    )
                    Spacer(Modifier.height(10.dp))
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        SummaryStatLine("Total Questions", "${questions.size}", CortexColors.Text)
                        SummaryStatLine("Answered", "$answered", CortexColors.SuccessText)
                        SummaryStatLine("Unattempted", "$unattempted", if (unattempted > 0) CortexColors.WarningText else CortexColors.TextMuted)
                        SummaryStatLine("Marked for Review", "$marked", ReviewPurple)
                    }
                    Spacer(Modifier.height(16.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = { showSubmitConfirm = false },
                            border = BorderStroke(1.dp, CortexColors.BorderStrong),
                            shape = RoundedCornerShape(10.dp),
                            contentPadding = PaddingValues(horizontal = 10.dp),
                            modifier = Modifier.weight(0.95f).height(42.dp)
                        ) {
                            Text(
                                "Keep Writing",
                                color = CortexColors.TextSecondary,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                        Button(
                            onClick = {
                                showSubmitConfirm = false
                                onSubmitMockTest()
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = CortexColors.Success),
                            shape = RoundedCornerShape(10.dp),
                            contentPadding = PaddingValues(horizontal = 12.dp),
                            modifier = Modifier.weight(1.25f).height(42.dp)
                        ) {
                            Text(
                                "Submit Test",
                                color = CortexColors.Bg,
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.ExtraBold,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }
                }
            }
        }

        // Pause & Exit Dialog — clean aligned layout + pauses Exam countdown on Save & Exit!
        if (showExitConfirm) {
            Dialog(onDismissRequest = { showExitConfirm = false }) {
                CortexCard(
                    border = CortexColors.BorderStrong,
                    cornerRadius = 16.dp,
                    padding = PaddingValues(18.dp)
                ) {
                    Text("Pause & Exit Test?", fontSize = 17.sp, fontWeight = FontWeight.ExtraBold, color = CortexColors.Text)
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = if (isExamMode) {
                            "Your ${session.answeredCount} answered response(s) are auto-saved and the countdown timer (${MockTestEngine.formatDurationMmSs(remainingSec)} remaining) will stay paused until you tap Resume Mock."
                        } else {
                            "Your Practice progress (${session.answeredCount}/${questions.size} answered) and timer are paused and auto-saved. You can resume anytime from HUB → Mock Tests."
                        },
                        fontSize = 12.5.sp,
                        color = CortexColors.TextSecondary,
                        lineHeight = 18.5.sp
                    )
                    Spacer(Modifier.height(16.dp))
                    Button(
                        onClick = {
                            showExitConfirm = false
                            onMinimizeAndKeepSaved()
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = CortexColors.Primary),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth().height(42.dp)
                    ) {
                        Text(
                            "Save & Exit (Pause Timer)",
                            color = Color.White,
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.ExtraBold,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                    Spacer(Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = { showExitConfirm = false },
                            border = BorderStroke(1.dp, CortexColors.BorderStrong),
                            shape = RoundedCornerShape(10.dp),
                            contentPadding = PaddingValues(horizontal = 10.dp),
                            modifier = Modifier.weight(1f).height(40.dp)
                        ) {
                            Text(
                                "Stay in Test",
                                color = CortexColors.TextSecondary,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                        OutlinedButton(
                            onClick = {
                                showExitConfirm = false
                                showSubmitConfirm = true
                            },
                            border = BorderStroke(1.dp, CortexColors.SuccessBorder),
                            shape = RoundedCornerShape(10.dp),
                            contentPadding = PaddingValues(horizontal = 10.dp),
                            modifier = Modifier.weight(1f).height(40.dp)
                        ) {
                            Text(
                                "Submit Now",
                                color = CortexColors.SuccessText,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.ExtraBold,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SummaryStatLine(label: String, value: String, valueColor: Color) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .background(CortexColors.Surface2)
            .padding(horizontal = 10.dp, vertical = 7.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, fontSize = 12.sp, color = CortexColors.TextSecondary)
        Text(value, fontSize = 13.sp, fontWeight = FontWeight.ExtraBold, color = valueColor)
    }
}

@Composable
private fun OptionChoiceCard(
    optionLetter: String,
    optionText: String,
    isMultiSelect: Boolean,
    isSelected: Boolean,
    showPracticeResult: Boolean,
    isCorrectOption: Boolean,
    onClick: () -> Unit
) {
    val bg = when {
        showPracticeResult && isCorrectOption -> CortexColors.SuccessBg
        showPracticeResult && isSelected && !isCorrectOption -> CortexColors.DangerBg
        isSelected -> CortexColors.PrimaryLight
        else -> CortexColors.CardBg
    }
    val border = when {
        showPracticeResult && isCorrectOption -> CortexColors.SuccessBorder
        showPracticeResult && isSelected && !isCorrectOption -> CortexColors.DangerBorder
        isSelected -> CortexColors.Primary
        else -> CortexColors.BorderStrong
    }
    val badgeBg = when {
        showPracticeResult && isCorrectOption -> CortexColors.Success
        showPracticeResult && isSelected && !isCorrectOption -> CortexColors.Danger
        isSelected -> CortexColors.Primary
        else -> CortexColors.Surface3
    }
    val badgeFg = when {
        showPracticeResult && (isCorrectOption || isSelected) -> Color.White
        isSelected -> Color.White
        else -> CortexColors.TextSecondary
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(bg)
            .border(if (isSelected || (showPracticeResult && isCorrectOption)) 1.5.dp else 1.dp, border, RoundedCornerShape(12.dp))
            .clickable(enabled = !showPracticeResult, onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(11.dp)
    ) {
        Box(
            modifier = Modifier
                .size(28.dp)
                .clip(if (isMultiSelect) RoundedCornerShape(7.dp) else CircleShape)
                .background(badgeBg)
                .border(
                    width = 1.dp,
                    color = if (isSelected || (showPracticeResult && isCorrectOption)) badgeBg else CortexColors.BorderStrong,
                    shape = if (isMultiSelect) RoundedCornerShape(7.dp) else CircleShape
                ),
            contentAlignment = Alignment.Center
        ) {
            when {
                showPracticeResult && isCorrectOption -> {
                    Icon(Icons.Rounded.Check, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
                }
                showPracticeResult && isSelected && !isCorrectOption -> {
                    Icon(Icons.Rounded.Close, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
                }
                else -> {
                    Text(
                        text = optionLetter,
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = badgeFg
                    )
                }
            }
        }

        Box(modifier = Modifier.weight(1f)) {
            MathRichText(
                text = optionText,
                color = CortexColors.Text,
                fontSize = 14.sp,
                fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
                lineHeight = 21.sp
            )
        }
    }
}

@Composable
private fun NumericalAnswerInputCard(
    questionId: String,
    currentText: String,
    locked: Boolean,
    practiceEval: MockTestEngine.QuestionEvaluation?,
    onUpdate: (String) -> Unit
) {
    var localValue by remember(questionId) { mutableStateOf(currentText) }
    LaunchedEffect(currentText) {
        if (currentText != localValue) {
            localValue = currentText
        }
    }

    val parsedNum = remember(localValue) { MockTestEngine.parseNumericString(localValue) }

    CortexCard(
        border = when (practiceEval?.status) {
            MockTestEngine.EvalStatus.CORRECT -> CortexColors.SuccessBorder
            MockTestEngine.EvalStatus.WRONG -> CortexColors.DangerBorder
            else -> CortexColors.FoundationBorder
        },
        padding = PaddingValues(13.dp)
    ) {
        Text(
            text = "NUMERICAL ANSWER (Integer / Decimal / Fraction a/b)",
            fontSize = 10.5.sp,
            fontWeight = FontWeight.ExtraBold,
            color = CortexColors.Foundation,
            letterSpacing = 0.5.sp
        )
        Spacer(Modifier.height(8.dp))

        OutlinedTextField(
            value = localValue,
            onValueChange = { raw ->
                if (!locked) {
                    val filtered = raw.filter { ch -> ch.isDigit() || ch == '-' || ch == '.' || ch == '/' }.take(18)
                    localValue = filtered
                    onUpdate(filtered)
                }
            },
            readOnly = locked,
            label = { Text("Type numeric value (e.g. 42, -2.5, 3/2)", fontSize = 12.sp) },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            singleLine = true,
            colors = cortexTextFieldColors(),
            shape = RoundedCornerShape(10.dp),
            textStyle = androidx.compose.ui.text.TextStyle(
                fontFamily = MonoFontFamily,
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold,
                color = CortexColors.Text
            ),
            modifier = Modifier.fillMaxWidth()
        )

        if (!locked) {
            Spacer(Modifier.height(8.dp))
            // Helper keypad chips for Android keyboards that hide minus '-' or fraction '/' on Decimal pads
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                NumericHelperChip(label = "± Minus") {
                    val next = if (localValue.startsWith("-")) localValue.removePrefix("-") else "-$localValue"
                    localValue = next
                    onUpdate(next)
                }
                NumericHelperChip(label = ". Decimal") {
                    if (!localValue.contains('.')) {
                        val next = if (localValue.isEmpty() || localValue == "-") "${localValue}0." else "$localValue."
                        localValue = next
                        onUpdate(next)
                    }
                }
                NumericHelperChip(label = "/ Fraction") {
                    if (!localValue.contains('/') && localValue.isNotEmpty() && localValue != "-") {
                        val next = "$localValue/"
                        localValue = next
                        onUpdate(next)
                    }
                }
                Spacer(Modifier.weight(1f))
                if (localValue.isNotEmpty()) {
                    Text(
                        text = if (parsedNum != null) "Value: ${MockTestEngine.formatCleanNumber(parsedNum)}" else "Incomplete",
                        fontSize = 11.sp,
                        fontFamily = MonoFontFamily,
                        color = if (parsedNum != null) CortexColors.SuccessText else CortexColors.WarningText
                    )
                }
            }
        }
    }
}

@Composable
private fun NumericHelperChip(label: String, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .background(CortexColors.Surface2)
            .border(1.dp, CortexColors.BorderStrong, RoundedCornerShape(8.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 9.dp, vertical = 6.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(label, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = CortexColors.TextSecondary)
    }
}

@Composable
private fun PracticeInstantSolutionCard(
    questionIndex1Based: Int,
    question: MockQuestion,
    eval: MockTestEngine.QuestionEvaluation,
    alreadySavedToMistakes: Boolean,
    onSaveToMistakes: () -> Unit
) {
    val (statusText, tagStyle, borderCol) = when (eval.status) {
        MockTestEngine.EvalStatus.CORRECT -> Triple(
            "CORRECT (+${ExamReadinessEngine.formatScoreNum(eval.marksAwarded)})",
            TagStyle.SUCCESS,
            CortexColors.SuccessBorder
        )
        MockTestEngine.EvalStatus.PARTIAL -> Triple(
            "PARTIAL (+${ExamReadinessEngine.formatScoreNum(eval.marksAwarded)})",
            TagStyle.WARNING,
            CortexColors.WarningBorder
        )
        MockTestEngine.EvalStatus.WRONG -> Triple(
            "WRONG (${ExamReadinessEngine.formatScoreNum(eval.marksAwarded)})",
            TagStyle.DANGER,
            CortexColors.DangerBorder
        )
        MockTestEngine.EvalStatus.SKIPPED -> Triple(
            "SOLUTION REVEALED (0)",
            TagStyle.NEUTRAL,
            CortexColors.PrimaryBorder
        )
    }

    CortexCard(border = borderCol, bg = CortexColors.Surface2, padding = PaddingValues(13.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            CortexTag(statusText, tagStyle)
            Text(
                text = "Correct Answer: ${eval.formattedCorrectAnswer}",
                fontSize = 12.sp,
                fontWeight = FontWeight.ExtraBold,
                color = CortexColors.SuccessText
            )
        }

        if (question.explanation.isNotBlank()) {
            Spacer(Modifier.height(8.dp))
            Text(
                text = "STEP-BY-STEP EXPLANATION",
                fontSize = 10.sp,
                fontWeight = FontWeight.ExtraBold,
                color = CortexColors.TextMuted,
                letterSpacing = 0.6.sp
            )
            Spacer(Modifier.height(5.dp))
            MathRichText(
                text = question.explanation,
                color = CortexColors.TextSecondary,
                fontSize = 13.5.sp,
                lineHeight = 20.sp
            )
        }

        if (eval.status != MockTestEngine.EvalStatus.CORRECT) {
            Spacer(Modifier.height(10.dp))
            OutlinedButton(
                onClick = { if (!alreadySavedToMistakes) onSaveToMistakes() },
                enabled = !alreadySavedToMistakes,
                border = BorderStroke(
                    1.dp,
                    if (alreadySavedToMistakes) CortexColors.SuccessBorder else CortexColors.DangerBorder
                ),
                shape = RoundedCornerShape(9.dp),
                modifier = Modifier.height(34.dp),
                contentPadding = PaddingValues(horizontal = 12.dp)
            ) {
                Text(
                    text = if (alreadySavedToMistakes) "Saved to Mistakes ✓" else "+ Add Q$questionIndex1Based to Mistakes",
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.Bold,
                    color = if (alreadySavedToMistakes) CortexColors.SuccessText else CortexColors.DangerText
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun QuestionPaletteBottomSheet(
    questions: List<MockQuestion>,
    responses: Map<String, MockQuestionResponse>,
    currentIndex: Int,
    onDismiss: () -> Unit,
    onJumpToQuestion: (Int) -> Unit,
    onOpenSubmit: () -> Unit
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        modifier = Modifier.statusBarsPadding(),
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = CortexColors.CardBg,
        contentColor = CortexColors.Text
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp)
                .padding(bottom = 20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text("Question Palette (${questions.size})", fontSize = 16.5.sp, fontWeight = FontWeight.ExtraBold, color = CortexColors.Text)

            // Legend
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                PaletteLegendDot("Answered", CortexColors.SuccessBg, CortexColors.SuccessBorder)
                PaletteLegendDot("Unanswered", CortexColors.Surface2, CortexColors.BorderStrong)
                PaletteLegendDot("Review", ReviewPurpleBg, ReviewPurpleBorder)
                PaletteLegendDot("Ans + Review", ReviewPurpleBg, CortexColors.Success)
            }

            // Number Grid
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                questions.forEachIndexed { idx, q ->
                    val resp = responses[q.id]
                    val answered = resp?.hasAnswer(q.type) == true
                    val marked = resp?.markedForReview == true
                    val isCurrent = idx == currentIndex

                    val bg = when {
                        marked -> ReviewPurpleBg
                        answered -> CortexColors.SuccessBg
                        else -> CortexColors.Surface2
                    }
                    val border = when {
                        isCurrent -> CortexColors.Primary
                        marked && answered -> CortexColors.Success
                        marked -> ReviewPurpleBorder
                        answered -> CortexColors.SuccessBorder
                        else -> CortexColors.BorderStrong
                    }
                    val textCol = when {
                        marked -> ReviewPurple
                        answered -> CortexColors.SuccessText
                        isCurrent -> CortexColors.PrimaryText
                        else -> CortexColors.TextSecondary
                    }

                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(bg)
                            .border(if (isCurrent) 2.dp else 1.dp, border, RoundedCornerShape(10.dp))
                            .clickable { onJumpToQuestion(idx) },
                        contentAlignment = Alignment.Center
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(
                                text = "${idx + 1}",
                                fontSize = 13.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = textCol
                            )
                            Text(
                                text = MockQuestionTypes.shortBadgeOf(q.type),
                                fontSize = 8.sp,
                                fontWeight = FontWeight.Bold,
                                color = CortexColors.TextMuted
                            )
                        }
                    }
                }
            }

            Spacer(Modifier.height(4.dp))
            Button(
                onClick = onOpenSubmit,
                colors = ButtonDefaults.buttonColors(containerColor = CortexColors.Success),
                shape = RoundedCornerShape(11.dp),
                modifier = Modifier.fillMaxWidth().height(44.dp)
            ) {
                Text("Proceed to Submit Test", color = CortexColors.Bg, fontWeight = FontWeight.ExtraBold)
            }
        }
    }
}

@Composable
private fun PaletteLegendDot(label: String, bg: Color, border: Color) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
        Box(
            modifier = Modifier
                .size(13.dp)
                .clip(RoundedCornerShape(4.dp))
                .background(bg)
                .border(1.dp, border, RoundedCornerShape(4.dp))
        )
        Text(label, fontSize = 11.sp, color = CortexColors.TextSecondary)
    }
}
