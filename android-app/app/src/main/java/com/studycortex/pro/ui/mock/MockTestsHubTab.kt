package com.studycortex.pro.ui.mock

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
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
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Upload
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.studycortex.pro.domain.engine.ExamReadinessEngine
import com.studycortex.pro.domain.engine.MockTestEngine
import com.studycortex.pro.domain.model.ActiveMockSessionState
import com.studycortex.pro.domain.model.AppStateSnapshot
import com.studycortex.pro.domain.model.MockRunModes
import com.studycortex.pro.domain.model.MockTest
import com.studycortex.pro.domain.model.MockTestAttempt
import com.studycortex.pro.ui.components.CortexCard
import com.studycortex.pro.ui.components.CortexIconActionButton
import com.studycortex.pro.ui.components.CortexProgressBar
import com.studycortex.pro.ui.components.CortexSegmentedBar
import com.studycortex.pro.ui.components.CortexTag
import com.studycortex.pro.ui.components.TagStyle
import com.studycortex.pro.ui.components.categoryTagStyle
import com.studycortex.pro.ui.theme.CortexColors
import com.studycortex.pro.ui.theme.MonoFontFamily
import kotlinx.coroutines.delay
import kotlin.math.round

fun copyGeminiMockPromptToClipboard(context: Context): Boolean {
    return runCatching {
        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        val clip = ClipData.newPlainText(
            "StudyCORTEX Gemini Mock Test Prompt",
            MockTestEngine.buildStrictGeminiPrompt()
        )
        cm.setPrimaryClip(clip)
        true
    }.getOrDefault(false)
}

@Composable
fun CompactCopyPromptButton(
    modifier: Modifier = Modifier,
    label: String = "Copy Prompt",
    fillStyle: Boolean = false
) {
    val context = LocalContext.current
    var copied by remember { mutableStateOf(false) }

    LaunchedEffect(copied) {
        if (copied) {
            delay(2200L)
            copied = false
        }
    }

    val bg = if (copied) CortexColors.SuccessBg else CortexColors.Surface2
    val border = if (copied) CortexColors.SuccessBorder else CortexColors.BorderStrong
    val fg = if (copied) CortexColors.SuccessText else CortexColors.TextSecondary

    Row(
        modifier = modifier
            .let { if (fillStyle) it.height(38.dp) else it.height(34.dp) }
            .clip(RoundedCornerShape(10.dp))
            .background(bg)
            .border(1.dp, border, RoundedCornerShape(10.dp))
            .clickable {
                if (copyGeminiMockPromptToClipboard(context)) {
                    copied = true
                }
            }
            .padding(horizontal = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center
    ) {
        Icon(
            imageVector = if (copied) Icons.Rounded.Check else Icons.Rounded.ContentCopy,
            contentDescription = "Copy Gemini Prompt",
            tint = fg,
            modifier = Modifier.size(14.dp)
        )
        Spacer(Modifier.width(5.dp))
        Text(
            text = if (copied) "Prompt Copied" else label,
            fontSize = 11.5.sp,
            fontWeight = FontWeight.Bold,
            color = fg,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
fun LazyListScope.mockTestsTabItems(
    appState: AppStateSnapshot,
    activeMockSession: ActiveMockSessionState?,
    activeMockElapsedSec: Long,
    showHistorySubTab: Boolean,
    onSelectHistorySubTab: (Boolean) -> Unit,
    onOpenImportSheet: () -> Unit,
    onOpenStartSheet: (MockTest, String) -> Unit,
    onResumeActiveMock: () -> Unit,
    onDiscardActiveMock: () -> Unit,
    onDeleteMockTest: (MockTest) -> Unit,
    onViewAttemptResult: (MockTestAttempt) -> Unit,
    onRetakeFromAttempt: (MockTestAttempt) -> Unit,
    onDeleteAttempt: (MockTestAttempt) -> Unit
) {
    val library = appState.mockTests.sortedWith(
        compareByDescending<MockTest> { it.createdDate }.thenByDescending { it.id }
    )
    val attempts = appState.mockAttempts.sortedWith(
        compareByDescending<MockTestAttempt> { it.timestampMs }
            .thenByDescending { it.date }
            .thenByDescending { it.id }
    )

    // Active Unfinished Mock Banner
    if (activeMockSession != null) {
        item(key = "mock_active_banner") {
            val isExam = activeMockSession.mode == MockRunModes.EXAM
            val isPaused = activeMockSession.isPaused
            val timeVal = if (isExam) {
                (activeMockSession.durationSec - activeMockElapsedSec).coerceAtLeast(0L)
            } else {
                activeMockElapsedSec
            }
            CortexCard(
                border = if (isPaused) CortexColors.WarningBorder else CortexColors.PrimaryBorder,
                bg = CortexColors.Surface2,
                padding = PaddingValues(13.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    FlowRow(
                        modifier = Modifier.weight(1f),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        CortexTag(
                            text = when {
                                isExam && isPaused -> "EXAM PAUSED"
                                isExam -> "EXAM IN PROGRESS"
                                isPaused -> "PRACTICE PAUSED"
                                else -> "PRACTICE IN PROGRESS"
                            },
                            style = if (isPaused || isExam) TagStyle.WARNING else TagStyle.PRIMARY
                        )
                        CortexTag(
                            "${activeMockSession.answeredCount}/${activeMockSession.questionsSnapshot.size} Ans",
                            TagStyle.SUCCESS
                        )
                    }
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = MockTestEngine.formatDurationMmSs(timeVal),
                        fontFamily = MonoFontFamily,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Black,
                        color = if (isPaused) CortexColors.WarningText else CortexColors.PrimaryText,
                        maxLines = 1,
                        softWrap = false
                    )
                }
                Spacer(Modifier.height(6.dp))
                Text(
                    text = activeMockSession.titleSnapshot,
                    fontSize = 14.5.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = CortexColors.Text
                )
                Text(
                    text = if (isExam) {
                        "${activeMockSession.subjectSnapshot} • Countdown paused & answers saved"
                    } else {
                        "${activeMockSession.subjectSnapshot} • Progress auto-saved"
                    },
                    fontSize = 11.5.sp,
                    color = CortexColors.TextMuted
                )
                Spacer(Modifier.height(10.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = onDiscardActiveMock,
                        border = BorderStroke(1.dp, CortexColors.DangerBorder),
                        shape = RoundedCornerShape(9.dp),
                        modifier = Modifier.weight(0.85f).height(36.dp),
                        contentPadding = PaddingValues(horizontal = 10.dp)
                    ) {
                        Text(
                            "Discard",
                            color = CortexColors.DangerText,
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                    Button(
                        onClick = onResumeActiveMock,
                        colors = ButtonDefaults.buttonColors(containerColor = CortexColors.Primary),
                        shape = RoundedCornerShape(9.dp),
                        modifier = Modifier.weight(1.35f).height(36.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp)
                    ) {
                        Icon(Icons.Rounded.PlayArrow, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(
                            "Resume Mock",
                            color = Color.White,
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

    // Clean spacious Section Title + Symmetric 2-Button Action Row (never wraps or crowds!)
    item(key = "mock_hdr") {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "MOCK TEST ENGINE",
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = CortexColors.TextSecondary,
                    letterSpacing = 0.7.sp
                )
                Text(
                    text = "${library.size} saved • ${attempts.size} attempts",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = CortexColors.TextMuted
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                CompactCopyPromptButton(
                    label = "Copy Prompt",
                    fillStyle = true,
                    modifier = Modifier.weight(1f)
                )
                Button(
                    onClick = onOpenImportSheet,
                    colors = ButtonDefaults.buttonColors(containerColor = CortexColors.Primary),
                    shape = RoundedCornerShape(10.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                    modifier = Modifier.weight(1f).height(38.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Upload,
                        contentDescription = "Import Mock Test JSON",
                        tint = Color.White,
                        modifier = Modifier.size(15.dp)
                    )
                    Spacer(Modifier.width(5.dp))
                    Text(
                        text = "+ Import JSON",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = Color.White,
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }
        }
    }

    // Library vs Attempt History toggle
    item(key = "mock_subtab") {
        CortexSegmentedBar(
            options = listOf("Test Library (${library.size})", "Attempts (${attempts.size})"),
            selectedIndex = if (showHistorySubTab) 1 else 0,
            onSelect = { idx -> onSelectHistorySubTab(idx == 1) }
        )
    }

    if (!showHistorySubTab) {
        if (library.isEmpty()) {
            item(key = "mock_lib_empty") {
                CortexCard(bg = CortexColors.BgSubtle) {
                    Text(
                        text = "No mock tests imported yet.",
                        fontSize = 13.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = CortexColors.Text
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = "1. Tap \"Copy Prompt\", paste into Gemini with your syllabus/exam topics, and generate JSON.\n2. Tap \"+ Import JSON\" to take live CBT Exam or Practice tests with LaTeX math (SCQ, MSQ & Numerical).",
                        fontSize = 12.sp,
                        color = CortexColors.TextMuted,
                        lineHeight = 18.sp
                    )
                }
            }
        } else {
            items(library, key = { "mock_lib_${it.id}" }) { test ->
                val testAttempts = attempts.filter { it.mockTestId == test.id }
                val bestAttempt = testAttempts.maxByOrNull {
                    if (it.maxMarks > 0.0) it.marksObtained / it.maxMarks else 0.0
                }
                CortexCard(padding = PaddingValues(13.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.Top
                    ) {
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(5.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                CortexTag(test.subject, categoryTagStyle(test.category))
                                if (test.scqCount > 0) CortexTag("${test.scqCount} SCQ", TagStyle.PRIMARY)
                                if (test.msqCount > 0) CortexTag("${test.msqCount} MSQ", TagStyle.OLYMPIAD)
                                if (test.numericalCount > 0) CortexTag("${test.numericalCount} NUM", TagStyle.FOUNDATION)
                            }
                            Text(
                                text = test.title,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = CortexColors.Text
                            )
                            Text(
                                text = "${test.questions.size} Qs • ${test.durationMin}m • Max ${ExamReadinessEngine.formatScoreNum(test.totalMaxMarks)} marks • ${test.createdDate}",
                                fontSize = 11.5.sp,
                                color = CortexColors.TextMuted
                            )
                            if (bestAttempt != null) {
                                val pct = if (bestAttempt.maxMarks > 0.0) {
                                    round((bestAttempt.marksObtained / bestAttempt.maxMarks) * 100.0).toInt()
                                } else 0
                                Text(
                                    text = "Best: ${ExamReadinessEngine.formatScoreNum(bestAttempt.marksObtained)}/${ExamReadinessEngine.formatScoreNum(bestAttempt.maxMarks)} ($pct%) • ${testAttempts.size} attempt(s)",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = if (pct >= 70) CortexColors.SuccessText else CortexColors.PrimaryText
                                )
                            }
                        }
                        Spacer(Modifier.width(6.dp))
                        CortexIconActionButton(
                            isDanger = true,
                            contentDescription = "Delete mock test",
                            onClick = { onDeleteMockTest(test) }
                        )
                    }
                    Spacer(Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = { onOpenStartSheet(test, MockRunModes.PRACTICE) },
                            border = BorderStroke(1.dp, CortexColors.BorderStrong),
                            shape = RoundedCornerShape(9.dp),
                            modifier = Modifier.weight(1f).height(36.dp),
                            contentPadding = PaddingValues(horizontal = 10.dp)
                        ) {
                            Text(
                                text = "Practice Mode",
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = CortexColors.TextSecondary
                            )
                        }
                        Button(
                            onClick = { onOpenStartSheet(test, MockRunModes.EXAM) },
                            colors = ButtonDefaults.buttonColors(containerColor = CortexColors.Primary),
                            shape = RoundedCornerShape(9.dp),
                            modifier = Modifier.weight(1.15f).height(36.dp),
                            contentPadding = PaddingValues(horizontal = 10.dp)
                        ) {
                            Text(
                                text = "Start Exam",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = Color.White
                            )
                        }
                    }
                }
            }
        }
    } else {
        if (attempts.isEmpty()) {
            item(key = "mock_att_empty") {
                CortexCard(bg = CortexColors.BgSubtle) {
                    Text(
                        text = "No mock test attempts completed yet. Complete an Exam or Practice test to review scores, weak topics, and LaTeX solutions here.",
                        fontSize = 12.5.sp,
                        color = CortexColors.TextMuted,
                        lineHeight = 18.sp
                    )
                }
            }
        } else {
            items(attempts, key = { "mock_att_${it.id}" }) { att ->
                val pct = if (att.maxMarks > 0.0) {
                    round((att.marksObtained / att.maxMarks) * 100.0).toInt()
                } else 0
                val acc = if (att.attemptedCount > 0) {
                    round(((att.correctCount + att.partialCount * 0.5) / att.attemptedCount.toDouble()) * 100.0).toInt()
                } else 0
                val scoreStyle = when {
                    pct >= 75 -> TagStyle.SUCCESS
                    pct >= 50 -> TagStyle.WARNING
                    else -> TagStyle.DANGER
                }
                val barCol = when {
                    pct >= 75 -> CortexColors.Success
                    pct >= 50 -> CortexColors.Warning
                    else -> CortexColors.Danger
                }
                CortexCard(
                    modifier = Modifier.clickable { onViewAttemptResult(att) },
                    padding = PaddingValues(13.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.Top
                    ) {
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(5.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                CortexTag(att.subject, TagStyle.PRIMARY)
                                CortexTag(att.mode, if (att.mode == MockRunModes.EXAM) TagStyle.OLYMPIAD else TagStyle.NEUTRAL)
                                CortexTag("$pct%", scoreStyle)
                                if (att.syncedToTests) CortexTag("IN TESTS", TagStyle.SUCCESS)
                            }
                            Text(
                                text = att.testTitle,
                                fontSize = 14.5.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = CortexColors.Text,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                            val partialTxt = if (att.partialCount > 0) " • ${att.partialCount} Partial" else ""
                            Text(
                                text = "${ExamReadinessEngine.formatScoreNum(att.marksObtained)} / ${ExamReadinessEngine.formatScoreNum(att.maxMarks)} • " +
                                    "${att.correctCount} Right$partialTxt • ${att.wrongCount} Wrong • ${att.skippedCount} Skip",
                                fontSize = 11.5.sp,
                                color = CortexColors.TextSecondary
                            )
                            Text(
                                text = "${att.date} • Accuracy: $acc% • Time: ${MockTestEngine.formatDurationMmSs(att.durationTakenSec.toLong())}",
                                fontSize = 11.sp,
                                color = CortexColors.TextMuted
                            )
                        }
                        Spacer(Modifier.width(6.dp))
                        CortexIconActionButton(
                            isDanger = true,
                            contentDescription = "Delete attempt",
                            onClick = { onDeleteAttempt(att) }
                        )
                    }
                    Spacer(Modifier.height(7.dp))
                    CortexProgressBar(fraction = pct / 100f, color = barCol, height = 5.dp)
                    if (att.weakTopics.isNotEmpty()) {
                        Spacer(Modifier.height(5.dp))
                        Text(
                            text = "Weak Topics: ${att.weakTopics.joinToString(", ")}",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = CortexColors.DangerText
                        )
                    }
                    Spacer(Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = { onRetakeFromAttempt(att) },
                            border = BorderStroke(1.dp, CortexColors.BorderStrong),
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier.weight(0.9f).height(33.dp),
                            contentPadding = PaddingValues(horizontal = 8.dp)
                        ) {
                            Text("Retake", fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = CortexColors.TextSecondary)
                        }
                        Button(
                            onClick = { onViewAttemptResult(att) },
                            colors = ButtonDefaults.buttonColors(containerColor = CortexColors.PrimaryLight),
                            border = BorderStroke(1.dp, CortexColors.PrimaryBorder),
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier.weight(1.2f).height(33.dp),
                            contentPadding = PaddingValues(horizontal = 8.dp)
                        ) {
                            Text("Solutions & Review", fontSize = 11.5.sp, fontWeight = FontWeight.ExtraBold, color = CortexColors.PrimaryText)
                        }
                    }
                }
            }
        }
    }
}
