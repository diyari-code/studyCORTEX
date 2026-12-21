package com.studycortex.pro.ui.hub

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.studycortex.pro.domain.engine.ExamReadinessEngine
import com.studycortex.pro.domain.model.AppStateSnapshot
import com.studycortex.pro.domain.model.ExamItem
import com.studycortex.pro.domain.model.MistakeEntry
import com.studycortex.pro.domain.model.ProblemLog
import com.studycortex.pro.domain.model.TestRecord
import com.studycortex.pro.ui.components.CortexCard
import com.studycortex.pro.ui.components.CortexIconActionButton
import com.studycortex.pro.ui.components.CortexProgressBar
import com.studycortex.pro.ui.components.CortexTag
import com.studycortex.pro.ui.components.TagStyle
import com.studycortex.pro.ui.theme.CortexColors
import kotlin.math.round

fun LazyListScope.problemsTabItems(
    appState: AppStateSnapshot,
    onAdd: () -> Unit,
    onEdit: (ProblemLog) -> Unit,
    onDelete: (ProblemLog) -> Unit
) {
    val list = appState.problems.sortedByDescending { it.date }
    item(key = "prob_hdr") {
        HubSectionHeader("PROBLEM LOG (${list.size})", "+ Log Problem", onAdd)
    }
    if (list.isEmpty()) {
        item(key = "prob_empty") {
            CortexCard(bg = CortexColors.BgSubtle) {
                Text("No problems logged yet. Record solved/missed problems to track difficulty and accuracy.", fontSize = 12.5.sp, color = CortexColors.TextMuted)
            }
        }
    } else {
        items(list, key = { "prob_${it.id}" }) { p ->
            val resStyle = when (p.result) {
                "A", "R" -> TagStyle.SUCCESS
                "B" -> TagStyle.WARNING
                "C" -> TagStyle.PRIMARY
                else -> TagStyle.DANGER
            }
            val resLabel = when (p.result) {
                "A" -> "A • Clean Solve"
                "B" -> "B • Minor Hint"
                "C" -> "C • Major Hint"
                "R" -> "R • Redone"
                else -> "D • Couldn't Solve"
            }
            CortexCard(padding = PaddingValues(12.dp)) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.Top) {
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                            CortexTag(p.subject, TagStyle.PRIMARY)
                            CortexTag(p.difficulty, TagStyle.NEUTRAL)
                            CortexTag(resLabel, resStyle)
                        }
                        Text(p.source, fontSize = 14.sp, fontWeight = FontWeight.Bold, color = CortexColors.Text)
                        Text("${p.topic} • ${p.date} • ${p.timeTaken}m", fontSize = 11.5.sp, color = CortexColors.TextMuted)
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        CortexIconActionButton(isDanger = false, contentDescription = "Edit problem", onClick = { onEdit(p) })
                        CortexIconActionButton(isDanger = true, contentDescription = "Delete problem", onClick = { onDelete(p) })
                    }
                }
            }
        }
    }
}

fun LazyListScope.testsExamsTabItems(
    appState: AppStateSnapshot,
    examPartition: ExamReadinessEngine.ExamPartition,
    onAddExam: () -> Unit,
    onEditExam: (ExamItem) -> Unit,
    onDeleteExam: (ExamItem) -> Unit,
    onLogExamScore: (ExamItem) -> Unit,
    onAddTest: () -> Unit,
    onEditTest: (TestRecord) -> Unit,
    onDeleteTest: (TestRecord) -> Unit
) {
    // Upcoming Exams
    item(key = "ex_hdr") {
        HubSectionHeader("UPCOMING EXAMS (${examPartition.upcoming.size})", "+ Add Exam", onAddExam)
    }
    if (examPartition.upcoming.isEmpty()) {
        item(key = "ex_empty") {
            CortexCard(bg = CortexColors.BgSubtle) {
                Text("No upcoming exams. Add your next test or exam to track countdowns and readiness.", fontSize = 12.5.sp, color = CortexColors.TextMuted)
            }
        }
    } else {
        items(examPartition.upcoming, key = { "ex_${it.exam.id}" }) { ranked ->
            val ex = ranked.exam
            val readiness = ExamReadinessEngine.computeExamReadiness(ex, appState.syllabus, appState)
            val logged = ExamReadinessEngine.isExamResultLogged(ex, appState.tests, appState)
            val urgent = !ranked.invalidDate && ranked.days <= 7
            CortexCard(
                border = when {
                    ranked.invalidDate -> CortexColors.WarningBorder
                    urgent -> CortexColors.DangerBorder
                    else -> CortexColors.PrimaryBorder
                },
                padding = PaddingValues(12.dp)
            ) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.Top) {
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                            CortexTag(
                                text = when {
                                    ranked.invalidDate -> "INVALID DATE"
                                    ranked.days == 0 -> "TODAY"
                                    else -> "${ranked.days}d LEFT"
                                },
                                style = when {
                                    ranked.invalidDate -> TagStyle.WARNING
                                    urgent -> TagStyle.DANGER
                                    else -> TagStyle.PRIMARY
                                }
                            )
                            CortexTag(ex.priority.uppercase(), if (ex.priority == "High") TagStyle.DANGER else TagStyle.NEUTRAL)
                            if (logged) CortexTag("LOGGED", TagStyle.SUCCESS)
                        }
                        Text(ex.name, fontSize = 15.sp, fontWeight = FontWeight.ExtraBold, color = CortexColors.Text)
                        Text("${ex.subjects} • ${ex.date}", fontSize = 11.5.sp, color = CortexColors.TextMuted)
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        CortexIconActionButton(isDanger = false, contentDescription = "Edit exam", onClick = { onEditExam(ex) })
                        CortexIconActionButton(isDanger = true, contentDescription = "Delete exam", onClick = { onDeleteExam(ex) })
                    }
                }
                Spacer(Modifier.height(6.dp))
                if (readiness.prepScore != null && readiness.trackedCount > 0) {
                    val col = if (readiness.prepScore >= 75) CortexColors.SuccessText else if (readiness.prepScore >= 45) CortexColors.WarningText else CortexColors.DangerText
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Readiness (${readiness.readyCount}/${readiness.trackedCount} ready)", fontSize = 11.sp, color = CortexColors.TextSecondary)
                        Text("${readiness.prepScore}%", fontSize = 11.sp, fontWeight = FontWeight.ExtraBold, color = col)
                    }
                    Spacer(Modifier.height(3.dp))
                    CortexProgressBar(fraction = readiness.prepScore / 100f, color = col, height = 5.dp)
                } else {
                    Text("Not tracked yet — edit exam to pick syllabus topics.", fontSize = 11.sp, color = CortexColors.TextMuted)
                }
                if (!logged && !ranked.invalidDate && ranked.days <= 0) {
                    Spacer(Modifier.height(8.dp))
                    Button(
                        onClick = { onLogExamScore(ex) },
                        colors = ButtonDefaults.buttonColors(containerColor = CortexColors.Success),
                        shape = RoundedCornerShape(9.dp),
                        modifier = Modifier.fillMaxWidth().height(36.dp)
                    ) {
                        Text("Log Score", color = CortexColors.Bg, fontWeight = FontWeight.ExtraBold, fontSize = 12.sp)
                    }
                }
            }
        }
    }

    // Past Exams unlogged
    val pastUnlogged = examPartition.past.filter { !ExamReadinessEngine.isExamResultLogged(it.exam, appState.tests, appState) }
    if (pastUnlogged.isNotEmpty()) {
        item(key = "past_ex_hdr") {
            Text("PAST EXAMS AWAITING SCORE (${pastUnlogged.size})", fontSize = 10.5.sp, fontWeight = FontWeight.Bold, color = CortexColors.WarningText)
        }
        items(pastUnlogged, key = { "pex_${it.exam.id}" }) { ranked ->
            val ex = ranked.exam
            CortexCard(border = CortexColors.WarningBorder, padding = PaddingValues(12.dp)) {
                Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(ex.name, fontSize = 14.sp, fontWeight = FontWeight.Bold, color = CortexColors.Text)
                        Text("${ex.subjects} • ${ex.date}", fontSize = 11.sp, color = CortexColors.TextMuted)
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                        Button(
                            onClick = { onLogExamScore(ex) },
                            colors = ButtonDefaults.buttonColors(containerColor = CortexColors.Warning),
                            shape = RoundedCornerShape(8.dp),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp),
                            modifier = Modifier.height(32.dp)
                        ) {
                            Text("Log Score", color = CortexColors.Bg, fontSize = 11.sp, fontWeight = FontWeight.ExtraBold)
                        }
                        CortexIconActionButton(isDanger = true, contentDescription = "Delete exam", onClick = { onDeleteExam(ex) })
                    }
                }
            }
        }
    }

    // Recorded Tests & Summary Metrics
    val tests = appState.tests.sortedByDescending { it.date }
    item(key = "tst_hdr") {
        HubSectionHeader("RECORDED TESTS (${tests.size})", "+ Log Test", onAddTest)
    }

    if (tests.isNotEmpty()) {
        val avgPct = tests.filter { it.maxMarks > 0 }.map { (it.marksObtained / it.maxMarks) * 100.0 }.let {
            if (it.isNotEmpty()) round(it.average()).toInt() else 0
        }
        val bestPct = tests.filter { it.maxMarks > 0 }.maxOfOrNull { round((it.marksObtained / it.maxMarks) * 100.0).toInt() } ?: 0
        val latestPct = tests.firstOrNull { it.maxMarks > 0 }?.let { round((it.marksObtained / it.maxMarks) * 100.0).toInt() } ?: 0
        item(key = "tst_summary") {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                MiniStatBox("AVERAGE", "$avgPct%", CortexColors.PrimaryText, Modifier.weight(1f))
                MiniStatBox("BEST", "$bestPct%", CortexColors.SuccessText, Modifier.weight(1f))
                MiniStatBox("LATEST", "$latestPct%", if (latestPct >= 75) CortexColors.SuccessText else if (latestPct >= 50) CortexColors.WarningText else CortexColors.DangerText, Modifier.weight(1f))
            }
        }
        items(tests, key = { "tst_${it.id}" }) { t ->
            val pct = if (t.maxMarks > 0) round((t.marksObtained / t.maxMarks) * 100.0).toInt() else 0
            val sevStyle = when {
                pct >= 75 -> TagStyle.SUCCESS
                pct >= 50 -> TagStyle.WARNING
                else -> TagStyle.DANGER
            }
            val barCol = when {
                pct >= 75 -> CortexColors.Success
                pct >= 50 -> CortexColors.Warning
                else -> CortexColors.Danger
            }
            CortexCard(padding = PaddingValues(12.dp)) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.Top) {
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                            CortexTag(t.subject, TagStyle.PRIMARY)
                            CortexTag("$pct%", sevStyle)
                        }
                        Text(t.name, fontSize = 14.5.sp, fontWeight = FontWeight.Bold, color = CortexColors.Text)
                        Text(
                            "${ExamReadinessEngine.formatScoreNum(t.marksObtained)} / ${ExamReadinessEngine.formatScoreNum(t.maxMarks)} • ${t.date}" +
                                if (t.qAttempted > 0) " • Q: ${t.qCorrect}/${t.qAttempted}" else "",
                            fontSize = 11.5.sp,
                            color = CortexColors.TextMuted
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        CortexIconActionButton(isDanger = false, contentDescription = "Edit test", onClick = { onEditTest(t) })
                        CortexIconActionButton(isDanger = true, contentDescription = "Delete test", onClick = { onDeleteTest(t) })
                    }
                }
                Spacer(Modifier.height(6.dp))
                CortexProgressBar(fraction = pct / 100f, color = barCol, height = 5.dp)
                if (t.weakTopics.isNotBlank()) {
                    Spacer(Modifier.height(5.dp))
                    Text("Weak Topics: ${t.weakTopics}", fontSize = 11.sp, color = CortexColors.DangerText, fontWeight = FontWeight.SemiBold)
                }
            }
        }
    } else {
        item(key = "tst_empty") {
            CortexCard(bg = CortexColors.BgSubtle) {
                Text("No test results recorded yet.", fontSize = 12.5.sp, color = CortexColors.TextMuted)
            }
        }
    }
}

fun LazyListScope.mistakesTabItems(
    appState: AppStateSnapshot,
    onAdd: () -> Unit,
    onEdit: (MistakeEntry) -> Unit,
    onDelete: (MistakeEntry) -> Unit
) {
    val list = appState.mistakes.sortedByDescending { it.date }
    item(key = "mis_hdr") {
        HubSectionHeader("MISTAKE NOTEBOOK (${list.size})", "+ Log Mistake", onAdd)
    }
    if (list.isEmpty()) {
        item(key = "mis_empty") {
            CortexCard(bg = CortexColors.BgSubtle) {
                Text("No mistakes recorded. Capture conceptual or silly errors so you never repeat them.", fontSize = 12.5.sp, color = CortexColors.TextMuted)
            }
        }
    } else {
        items(list, key = { "mis_${it.id}" }) { m ->
            CortexCard(border = CortexColors.DangerBorder.copy(alpha = 0.35f), padding = PaddingValues(12.dp)) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.Top) {
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                            CortexTag(m.subject, TagStyle.PRIMARY)
                            CortexTag(m.mistakeType, TagStyle.DANGER)
                        }
                        Text(m.problem, fontSize = 14.sp, fontWeight = FontWeight.Bold, color = CortexColors.Text)
                        Text("${m.topic} • ${m.date}", fontSize = 11.sp, color = CortexColors.TextMuted)
                        if (m.wrong.isNotBlank()) {
                            Text("✗ Wrong: ${m.wrong}", fontSize = 11.5.sp, color = CortexColors.DangerText)
                        }
                        if (m.correct.isNotBlank()) {
                            Text("✓ Correct: ${m.correct}", fontSize = 11.5.sp, color = CortexColors.SuccessText)
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        CortexIconActionButton(isDanger = false, contentDescription = "Edit mistake", onClick = { onEdit(m) })
                        CortexIconActionButton(isDanger = true, contentDescription = "Delete mistake", onClick = { onDelete(m) })
                    }
                }
            }
        }
    }
}

@androidx.compose.runtime.Composable
fun HubSectionHeader(title: String, buttonLabel: String, onClick: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            title,
            fontSize = 11.5.sp,
            fontWeight = FontWeight.ExtraBold,
            letterSpacing = 0.7.sp,
            color = CortexColors.TextSecondary
        )
        Button(
            onClick = onClick,
            colors = ButtonDefaults.buttonColors(containerColor = CortexColors.Primary),
            shape = RoundedCornerShape(9.dp),
            contentPadding = PaddingValues(horizontal = 11.dp, vertical = 4.dp),
            modifier = Modifier.height(32.dp)
        ) {
            Text(buttonLabel, color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.ExtraBold)
        }
    }
}

@androidx.compose.runtime.Composable
private fun MiniStatBox(label: String, value: String, color: Color, modifier: Modifier = Modifier) {
    CortexCard(modifier = modifier, padding = PaddingValues(10.dp)) {
        Text(label, fontSize = 9.5.sp, fontWeight = FontWeight.Bold, color = CortexColors.TextMuted)
        Spacer(Modifier.height(2.dp))
        Text(value, fontSize = 18.sp, fontWeight = FontWeight.Black, color = color)
    }
}
