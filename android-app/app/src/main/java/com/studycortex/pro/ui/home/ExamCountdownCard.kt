package com.studycortex.pro.ui.home

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.studycortex.pro.domain.engine.ExamReadinessEngine
import com.studycortex.pro.domain.engine.NormalizationEngine
import com.studycortex.pro.domain.model.AppStateSnapshot
import com.studycortex.pro.domain.model.ExamItem
import com.studycortex.pro.ui.components.CortexProgressBar
import com.studycortex.pro.ui.components.CortexTag
import com.studycortex.pro.ui.components.TagStyle
import com.studycortex.pro.ui.theme.CortexColors

@Composable
fun ExamCountdownCard(
    appState: AppStateSnapshot,
    partition: ExamReadinessEngine.ExamPartition,
    selectedExamId: String,
    onSelectExam: (String) -> Unit,
    onAddExam: () -> Unit,
    onLogExamScore: (ExamItem) -> Unit,
    onOpenExamsTab: () -> Unit
) {
    val upcoming = partition.upcoming
    val recentPastUnlogged = partition.past.firstOrNull {
        it.days >= -14 && !ExamReadinessEngine.isExamResultLogged(it.exam, appState.tests, appState)
    }

    if (upcoming.isEmpty()) {
        if (recentPastUnlogged != null) {
            val ex = recentPastUnlogged.exam
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp),
                color = CortexColors.CardBg,
                border = BorderStroke(1.dp, CortexColors.WarningBorder)
            ) {
                Row(
                    modifier = Modifier.padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        CortexTag("RECENT EXAM COMPLETED", TagStyle.WARNING)
                        Spacer(Modifier.height(6.dp))
                        Text(ex.name, fontSize = 15.sp, fontWeight = FontWeight.ExtraBold, color = CortexColors.Text, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text("${ex.subjects} • ${ex.date}", fontSize = 11.5.sp, color = CortexColors.TextMuted)
                    }
                    Button(
                        onClick = { onLogExamScore(ex) },
                        colors = ButtonDefaults.buttonColors(containerColor = CortexColors.Warning),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Text("Log Score", color = CortexColors.Bg, fontWeight = FontWeight.ExtraBold, fontSize = 12.sp)
                    }
                }
            }
        } else {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp),
                color = CortexColors.CardBg,
                border = BorderStroke(1.dp, CortexColors.Border)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("No upcoming exams scheduled", fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold, color = CortexColors.TextSecondary)
                        Text("Track countdowns & syllabus readiness", fontSize = 11.sp, color = CortexColors.TextMuted)
                    }
                    TextButton(onClick = onAddExam) {
                        Text("+ Add Exam", color = CortexColors.PrimaryText, fontWeight = FontWeight.Bold, fontSize = 12.5.sp)
                    }
                }
            }
        }
        return
    }

    val activeRanked = upcoming.firstOrNull { it.exam.id == selectedExamId } ?: upcoming.first()
    val active = activeRanked.exam
    val isUrgent = !activeRanked.invalidDate && activeRanked.days <= 7
    val isToday = !activeRanked.invalidDate && activeRanked.days == 0
    val isLogged = ExamReadinessEngine.isExamResultLogged(active, appState.tests, appState)
    val readiness = ExamReadinessEngine.computeExamReadiness(active, appState.syllabus, appState)

    val grad = if (isUrgent) {
        Brush.linearGradient(listOf(CortexColors.ExamUrgentStart, CortexColors.ExamUrgentEnd))
    } else {
        Brush.linearGradient(listOf(CortexColors.ExamGradStart, CortexColors.ExamGradEnd))
    }
    val borderColor = if (isUrgent) CortexColors.DangerBorder else CortexColors.PrimaryBorder

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(grad)
            .border(1.dp, borderColor, RoundedCornerShape(16.dp))
            .clickable { onOpenExamsTab() }
            .padding(14.dp)
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                        CortexTag(
                            text = when {
                                activeRanked.invalidDate -> "CHECK DATE"
                                isToday -> "EXAM TODAY"
                                isUrgent -> "URGENT • ${active.priority.uppercase()}"
                                else -> "UPCOMING • ${active.priority.uppercase()}"
                            },
                            style = when {
                                activeRanked.invalidDate -> TagStyle.WARNING
                                isUrgent -> TagStyle.DANGER
                                else -> TagStyle.PRIMARY
                            }
                        )
                        if (isLogged) {
                            CortexTag("LOGGED", TagStyle.SUCCESS)
                        }
                    }
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = active.name,
                        fontSize = 17.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = CortexColors.Text,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "${active.subjects} • ${if (activeRanked.invalidDate) active.date else NormalizationEngine.formatReadableDate(active.date)}",
                        fontSize = 11.5.sp,
                        color = CortexColors.TextSecondary
                    )
                }

                Column(horizontalAlignment = Alignment.End) {
                    val countLabel = when {
                        activeRanked.invalidDate -> "!"
                        isToday -> "0"
                        else -> "${activeRanked.days}"
                    }
                    Text(
                        text = countLabel,
                        fontSize = 28.sp,
                        fontWeight = FontWeight.Black,
                        color = if (isUrgent) CortexColors.DangerText else CortexColors.PrimaryText,
                        lineHeight = 30.sp
                    )
                    Text(
                        text = when {
                            activeRanked.invalidDate -> "INVALID"
                            isToday -> "TODAY"
                            activeRanked.days == 1 -> "DAY LEFT"
                            else -> "DAYS LEFT"
                        },
                        fontSize = 9.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = CortexColors.TextMuted,
                        letterSpacing = 0.6.sp
                    )
                }
            }

            // Readiness bar or untracked state
            if (readiness.prepScore != null && readiness.trackedCount > 0) {
                val prepColor = when {
                    readiness.prepScore >= 75 -> CortexColors.SuccessText
                    readiness.prepScore >= 45 -> CortexColors.WarningText
                    else -> CortexColors.DangerText
                }
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(
                            "Readiness (${readiness.readyCount}/${readiness.trackedCount} topics ready)",
                            fontSize = 11.sp,
                            color = CortexColors.TextSecondary,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text("${readiness.prepScore}%", fontSize = 11.5.sp, color = prepColor, fontWeight = FontWeight.ExtraBold)
                    }
                    CortexProgressBar(
                        fraction = readiness.prepScore / 100f,
                        color = prepColor,
                        trackColor = Color.Black.copy(alpha = 0.35f),
                        height = 6.dp
                    )
                }
            } else {
                Text(
                    text = "Not tracked yet — add syllabus topics in Tests/Exams to compute readiness.",
                    fontSize = 11.sp,
                    color = CortexColors.TextMuted
                )
            }

            // Multi-Exam Switcher Pills
            if (upcoming.size > 1) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    upcoming.forEach { ranked ->
                        val isSelected = ranked.exam.id == active.id
                        val dTxt = when {
                            ranked.invalidDate -> "!"
                            ranked.days == 0 -> "Today"
                            else -> "${ranked.days}d"
                        }
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(999.dp))
                                .background(if (isSelected) Color.White.copy(alpha = 0.16f) else Color.Black.copy(alpha = 0.25f))
                                .border(1.dp, if (isSelected) Color.White.copy(alpha = 0.4f) else CortexColors.Border, RoundedCornerShape(999.dp))
                                .clickable { onSelectExam(ranked.exam.id) }
                                .padding(horizontal = 10.dp, vertical = 4.dp)
                        ) {
                            Text(
                                text = "${ranked.exam.name} • $dTxt",
                                fontSize = 10.5.sp,
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                color = if (isSelected) CortexColors.Text else CortexColors.TextSecondary,
                                maxLines = 1
                            )
                        }
                    }
                }
            }

            // Action row if exam is today and not logged yet
            if (isToday && !isLogged) {
                Button(
                    onClick = { onLogExamScore(active) },
                    modifier = Modifier.fillMaxWidth().height(38.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = CortexColors.Success),
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Text("Log Today's Exam Score", color = CortexColors.Bg, fontWeight = FontWeight.ExtraBold, fontSize = 12.5.sp)
                }
            }
        }
    }
}
