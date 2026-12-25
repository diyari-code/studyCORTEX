package com.studycortex.pro.ui.study

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.studycortex.pro.domain.engine.NormalizationEngine
import com.studycortex.pro.domain.engine.ReportAnalyticsEngine
import com.studycortex.pro.domain.engine.SmartPlanEngine
import com.studycortex.pro.domain.model.ActiveStudySessionState
import com.studycortex.pro.domain.model.AppStateSnapshot
import com.studycortex.pro.domain.model.BacklogItem
import com.studycortex.pro.domain.model.PlannedSession
import com.studycortex.pro.domain.model.StudySession
import com.studycortex.pro.ui.components.CortexCard
import com.studycortex.pro.ui.components.CortexIconActionButton
import com.studycortex.pro.ui.components.CortexProgressBar
import com.studycortex.pro.ui.components.CortexSegmentedBar
import com.studycortex.pro.ui.components.CortexTag
import com.studycortex.pro.ui.components.TagStyle
import com.studycortex.pro.ui.components.categoryTagStyle
import com.studycortex.pro.ui.state.StudySubTab
import com.studycortex.pro.ui.theme.CortexColors

@Composable
fun StudyScreen(
    appState: AppStateSnapshot,
    selectedDate: String,
    realTodayStr: String,
    activeSession: ActiveStudySessionState? = null,
    subTab: StudySubTab,
    onSelectSubTab: (StudySubTab) -> Unit,
    onLogNewSession: () -> Unit,
    onPlanTask: () -> Unit,
    onStartPlannedTask: (SmartPlanEngine.DailyPlanItem) -> Unit,
    onEditPlan: (PlannedSession) -> Unit,
    onDeletePlan: (PlannedSession) -> Unit,
    onEditSession: (StudySession) -> Unit,
    onDeleteSession: (StudySession) -> Unit,
    onStartBacklogNow: (SmartPlanEngine.DailyPlanItem) -> Unit,
    onDismissBacklog: (BacklogItem) -> Unit
) {
    val normSelected = remember(selectedDate) {
        NormalizationEngine.normalizeDateStr(selectedDate).ifEmpty { selectedDate }
    }
    val allocation = remember(appState, normSelected) {
        ReportAnalyticsEngine.computeStudyAllocation(appState, normSelected)
    }
    val dayPlans = remember(appState.plannedSessions, normSelected) {
        appState.plannedSessions
            .filter { (NormalizationEngine.normalizeDateStr(it.date).ifEmpty { it.date }) == normSelected }
            .sortedWith(compareBy<PlannedSession> { if (it.status == "COMPLETED") 1 else 0 }.thenByDescending { it.id })
    }
    val daySessions = remember(appState.sessions, normSelected) {
        appState.sessions
            .filter { (NormalizationEngine.normalizeDateStr(it.date).ifEmpty { it.date }) == normSelected }
            .sortedByDescending { it.id }
    }
    val isRealToday = normSelected == realTodayStr
    val visibleBacklog = remember(appState.backlog, normSelected, isRealToday) {
        appState.backlog.filter { b ->
            val bd = NormalizationEngine.normalizeDateStr(b.date).ifEmpty { b.date }
            if (isRealToday) (bd.isBlank() || bd <= normSelected) else bd == normSelected
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 14.dp, end = 14.dp, top = 12.dp, bottom = 96.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item(key = "alloc_card") {
            CortexCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(
                            "PLANNED VS ACTUAL",
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = CortexColors.TextMuted,
                            letterSpacing = 0.6.sp
                        )
                        Text(
                            "Allocation for $normSelected",
                            fontSize = 13.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = CortexColors.Text
                        )
                    }
                    val gap = allocation.gapMinutes
                    val gapText = when {
                        gap > 0 -> "+${gap}m Ahead"
                        gap < 0 -> "${gap}m Gap"
                        else -> "On Target"
                    }
                    CortexTag(
                        text = gapText,
                        style = when {
                            gap > 0 -> TagStyle.SUCCESS
                            gap < 0 -> TagStyle.WARNING
                            else -> TagStyle.PRIMARY
                        }
                    )
                }
                Spacer(Modifier.height(10.dp))
                AllocationBarRow("Planned", "${allocation.plannedMinutes}m", allocation.plannedPercent / 100f, CortexColors.TextLight)
                Spacer(Modifier.height(8.dp))
                AllocationBarRow("Actual", "${allocation.actualMinutes}m", allocation.actualPercent / 100f, CortexColors.Primary)
                Spacer(Modifier.height(12.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = onPlanTask,
                        modifier = Modifier.weight(1f).height(40.dp),
                        border = BorderStroke(1.dp, CortexColors.BorderStrong),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Text("+ Plan Task", color = CortexColors.TextSecondary, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                    Button(
                        onClick = onLogNewSession,
                        modifier = Modifier.weight(1f).height(40.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = CortexColors.Primary),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Text("+ Log Session", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.ExtraBold)
                    }
                }
            }
        }

        item(key = "subtab_bar") {
            CortexSegmentedBar(
                options = listOf("Plan & Logs (${dayPlans.size + daySessions.size})", "Backlog (${visibleBacklog.size})"),
                selectedIndex = if (subTab == StudySubTab.LOGS) 0 else 1,
                onSelect = { idx -> onSelectSubTab(if (idx == 0) StudySubTab.LOGS else StudySubTab.BACKLOG) }
            )
        }

        if (subTab == StudySubTab.LOGS) {
            if (dayPlans.isNotEmpty()) {
                item(key = "plans_hdr") {
                    Text(
                        "PLANNED TASKS (${dayPlans.count { it.status != "COMPLETED" }} active / ${dayPlans.size} total)",
                        fontSize = 10.5.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = CortexColors.PrimaryText,
                        letterSpacing = 0.6.sp
                    )
                }
                items(dayPlans, key = { "plan_study_${it.id}" }) { p ->
                    val matchesTimer = p.status != "COMPLETED" &&
                        activeSession?.matchesTask(p.subject, p.topic, taskPlanId = p.id) == true
                    PlannedTaskCard(
                        plan = p,
                        isActiveTimer = matchesTimer,
                        isTimerPaused = matchesTimer && activeSession?.isPaused == true,
                        onStart = {
                            onStartPlannedTask(
                                SmartPlanEngine.DailyPlanItem(
                                    subj = p.subject,
                                    topic = p.topic,
                                    chapter = p.chapter.ifBlank { "General" },
                                    category = p.category.ifBlank { NormalizationEngine.inferSubjectCategory(p.subject, appState) },
                                    dur = p.dur.coerceAtLeast(1),
                                    type = p.type.ifBlank { "New learning" },
                                    planId = p.id
                                )
                            )
                        },
                        onEdit = { onEditPlan(p) },
                        onDelete = { onDeletePlan(p) }
                    )
                }
            }

            item(key = "logs_hdr") {
                Text(
                    "RECENT LOGS (${daySessions.size})",
                    fontSize = 10.5.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = CortexColors.TextMuted,
                    letterSpacing = 0.6.sp
                )
            }

            if (daySessions.isEmpty()) {
                item(key = "logs_empty") {
                    CortexCard(bg = CortexColors.BgSubtle) {
                        Text(
                            "No study sessions logged on $normSelected yet.",
                            fontSize = 12.5.sp,
                            color = CortexColors.TextMuted
                        )
                    }
                }
            } else {
                items(daySessions, key = { "ses_${it.id}" }) { s ->
                    SessionLogCard(
                        session = s,
                        onEdit = { onEditSession(s) },
                        onDelete = { onDeleteSession(s) }
                    )
                }
            }
        } else {
            if (visibleBacklog.isEmpty()) {
                item(key = "backlog_empty") {
                    CortexCard(bg = CortexColors.BgSubtle) {
                        Text(
                            "No backlog items pending for $normSelected. Missed planned tasks roll over here automatically.",
                            fontSize = 12.5.sp,
                            color = CortexColors.TextMuted
                        )
                    }
                }
            } else {
                items(visibleBacklog, key = { "bl_${it.id}" }) { b ->
                    val matchesTimer = activeSession?.matchesTask(b.subject, b.topic, taskBacklogId = b.id) == true
                    BacklogItemCard(
                        item = b,
                        isActiveTimer = matchesTimer,
                        isTimerPaused = matchesTimer && activeSession?.isPaused == true,
                        onDoNow = {
                            onStartBacklogNow(
                                SmartPlanEngine.DailyPlanItem(
                                    subj = b.subject,
                                    topic = b.topic,
                                    chapter = b.chapter.ifBlank { "General" },
                                    category = b.category.ifBlank { NormalizationEngine.inferSubjectCategory(b.subject, appState) },
                                    dur = 45,
                                    type = "BACKLOG",
                                    backlogId = b.id
                                )
                            )
                        },
                        onDismiss = { onDismissBacklog(b) }
                    )
                }
            }
        }
    }
}

@Composable
private fun PlannedTaskCard(
    plan: PlannedSession,
    isActiveTimer: Boolean = false,
    isTimerPaused: Boolean = false,
    onStart: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    val isDone = plan.status == "COMPLETED"
    CortexCard(
        border = when {
            isDone -> CortexColors.SuccessBorder
            isActiveTimer && isTimerPaused -> CortexColors.WarningBorder
            isActiveTimer -> CortexColors.SuccessBorder
            else -> CortexColors.PrimaryBorder
        },
        padding = PaddingValues(12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.Top
        ) {
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(5.dp), verticalAlignment = Alignment.CenterVertically) {
                    CortexTag(plan.subject, categoryTagStyle(plan.category))
                    if (isActiveTimer) {
                        CortexTag(if (isTimerPaused) "PAUSED" else "LIVE", if (isTimerPaused) TagStyle.WARNING else TagStyle.SUCCESS)
                    } else {
                        CortexTag(if (isDone) "COMPLETED" else plan.type, if (isDone) TagStyle.SUCCESS else TagStyle.PRIMARY)
                    }
                }
                Text(
                    plan.topic,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                    color = if (isDone) CortexColors.TextMuted else CortexColors.Text,
                    textDecoration = if (isDone) TextDecoration.LineThrough else TextDecoration.None
                )
                Text("${plan.dur}m planned • ${plan.chapter.ifBlank { "General" }}", fontSize = 11.sp, color = CortexColors.TextMuted)
            }
            Spacer(Modifier.width(8.dp))
            Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                if (!isDone) {
                    Button(
                        onClick = onStart,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = when {
                                isActiveTimer && isTimerPaused -> CortexColors.Warning
                                isActiveTimer -> CortexColors.Success
                                else -> CortexColors.Primary
                            }
                        ),
                        shape = RoundedCornerShape(9.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                        modifier = Modifier.height(30.dp)
                    ) {
                        Text(
                            text = when {
                                isActiveTimer && isTimerPaused -> "Resume"
                                isActiveTimer -> "Active ↗"
                                else -> "Start"
                            },
                            color = if (isActiveTimer) CortexColors.Bg else Color.White,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.ExtraBold
                        )
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (!isDone) {
                        CortexIconActionButton(isDanger = false, contentDescription = "Edit planned task", onClick = onEdit)
                    }
                    CortexIconActionButton(isDanger = true, contentDescription = "Delete planned task", onClick = onDelete)
                }
            }
        }
    }
}

@Composable
private fun AllocationBarRow(label: String, value: String, fraction: Float, color: Color) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(label, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold, color = CortexColors.TextSecondary)
            Text(value, fontSize = 11.5.sp, fontWeight = FontWeight.ExtraBold, color = CortexColors.Text)
        }
        CortexProgressBar(fraction = fraction, color = color, height = 8.dp)
    }
}

@Composable
private fun SessionLogCard(
    session: StudySession,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    CortexCard(padding = PaddingValues(12.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.Top
        ) {
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(5.dp), verticalAlignment = Alignment.CenterVertically) {
                    CortexTag(session.subject, categoryTagStyle(session.category))
                    CortexTag(session.type, TagStyle.NEUTRAL)
                }
                Text(session.topic, fontSize = 14.5.sp, fontWeight = FontWeight.Bold, color = CortexColors.Text)
                Text(
                    "${session.chapter.ifBlank { "General" }} • ${session.actualMin}m actual (${session.plannedMin}m planned) • Concept: ${session.understanding}/5",
                    fontSize = 11.5.sp,
                    color = CortexColors.TextMuted
                )
                if (session.qAttempted > 0 || session.qHints > 0) {
                    val acc = if (session.qAttempted > 0) " (${(session.qCorrect * 100) / session.qAttempted}%)" else ""
                    Text(
                        "Questions: ${session.qCorrect}/${session.qAttempted}$acc • Hints: ${session.qHints}",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = CortexColors.PrimaryText
                    )
                }
                if (session.notes.isNotBlank()) {
                    Text(
                        "Notes: ${session.notes}",
                        fontSize = 11.5.sp,
                        color = CortexColors.TextSecondary,
                        lineHeight = 16.sp
                    )
                }
            }
            Spacer(Modifier.width(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                CortexIconActionButton(isDanger = false, contentDescription = "Edit session", onClick = onEdit)
                CortexIconActionButton(isDanger = true, contentDescription = "Delete session", onClick = onDelete)
            }
        }
    }
}

@Composable
private fun BacklogItemCard(
    item: BacklogItem,
    isActiveTimer: Boolean = false,
    isTimerPaused: Boolean = false,
    onDoNow: () -> Unit,
    onDismiss: () -> Unit
) {
    CortexCard(
        border = when {
            isActiveTimer && isTimerPaused -> CortexColors.WarningBorder
            isActiveTimer -> CortexColors.SuccessBorder
            else -> CortexColors.WarningBorder
        },
        padding = PaddingValues(12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                    CortexTag(item.subject, categoryTagStyle(item.category.ifBlank { "SCHOOL" }))
                    if (isActiveTimer) {
                        CortexTag(if (isTimerPaused) "PAUSED" else "LIVE", if (isTimerPaused) TagStyle.WARNING else TagStyle.SUCCESS)
                    } else if (item.date.isNotBlank()) {
                        CortexTag(item.date, TagStyle.WARNING)
                    }
                }
                Text(item.topic, fontSize = 14.sp, fontWeight = FontWeight.Bold, color = CortexColors.Text)
                Text(item.chapter.ifBlank { "General" }, fontSize = 11.sp, color = CortexColors.TextMuted)
            }
            Spacer(Modifier.width(8.dp))
            Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Button(
                    onClick = onDoNow,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = when {
                            isActiveTimer && isTimerPaused -> CortexColors.Warning
                            isActiveTimer -> CortexColors.Success
                            else -> CortexColors.Primary
                        }
                    ),
                    shape = RoundedCornerShape(9.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                    modifier = Modifier.height(34.dp)
                ) {
                    Text(
                        text = when {
                            isActiveTimer && isTimerPaused -> "Resume"
                            isActiveTimer -> "Active ↗"
                            else -> "Do Now"
                        },
                        color = if (isActiveTimer) CortexColors.Bg else Color.White,
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.ExtraBold
                    )
                }
                OutlinedButton(
                    onClick = onDismiss,
                    border = BorderStroke(1.dp, CortexColors.DangerBorder),
                    shape = RoundedCornerShape(9.dp),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp),
                    modifier = Modifier.height(30.dp)
                ) {
                    Text("Dismiss", color = CortexColors.DangerText, fontSize = 10.5.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}
