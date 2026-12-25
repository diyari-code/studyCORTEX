package com.studycortex.pro.ui.home

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.studycortex.pro.BuildConfig
import com.studycortex.pro.data.update.DownloadProgress
import com.studycortex.pro.data.update.ReleaseInfo
import com.studycortex.pro.data.update.UpdateUiState
import com.studycortex.pro.domain.engine.ExamReadinessEngine
import com.studycortex.pro.domain.engine.NormalizationEngine
import com.studycortex.pro.domain.engine.ReportAnalyticsEngine
import com.studycortex.pro.domain.engine.SmartPlanEngine
import com.studycortex.pro.domain.model.ActiveStudySessionState
import com.studycortex.pro.domain.model.AppStateSnapshot
import com.studycortex.pro.domain.model.ExamItem
import com.studycortex.pro.domain.model.RevisionItem
import com.studycortex.pro.ui.components.CortexCard
import com.studycortex.pro.ui.components.CortexIconActionButton
import com.studycortex.pro.ui.components.CortexProgressBar
import com.studycortex.pro.ui.components.CortexTag
import com.studycortex.pro.ui.components.TagStyle
import com.studycortex.pro.ui.components.categoryTagStyle
import com.studycortex.pro.ui.theme.CortexColors
import com.studycortex.pro.ui.theme.MonoFontFamily
import kotlin.math.round

@Composable
fun HomeScreen(
    appState: AppStateSnapshot,
    selectedDate: String,
    homeMetrics: ReportAnalyticsEngine.HomeMetrics,
    dailyPlan: List<SmartPlanEngine.DailyPlanItem>,
    examPartition: ExamReadinessEngine.ExamPartition,
    selectedHomeExamId: String,
    activeSession: ActiveStudySessionState?,
    liveElapsedSeconds: Long,
    updateUiState: UpdateUiState = UpdateUiState.Idle,
    skippedUpdateTag: String = "",
    dismissedBannerTag: String = "",
    onOpenUpdaterDetails: () -> Unit = {},
    onStartOneTapUpdate: (ReleaseInfo) -> Unit = {},
    onInstallUpdateNow: () -> Unit = {},
    onDismissUpdateBanner: (String) -> Unit = {},
    onSelectExam: (String) -> Unit,
    onAddExam: () -> Unit,
    onLogExamScore: (ExamItem) -> Unit,
    onOpenExamsTab: () -> Unit,
    onOpenDoubtsTab: () -> Unit,
    onTogglePauseTimer: () -> Unit,
    onCancelTimer: () -> Unit,
    onCompleteTimer: () -> Unit,
    onPlanTask: () -> Unit,
    onGeneratePlan: () -> Unit,
    onSkipPlanItem: (SmartPlanEngine.DailyPlanItem) -> Unit,
    onEditPlanItem: (SmartPlanEngine.DailyPlanItem) -> Unit = {},
    onDeletePlanItem: (SmartPlanEngine.DailyPlanItem) -> Unit,
    onStartTimer: (SmartPlanEngine.DailyPlanItem) -> Unit,
    onOpenRevisionRecall: (RevisionItem) -> Unit,
    onNewLearningSession: () -> Unit
) {
    val highDoubts = appState.doubts.count { it.priority == "HIGH" && it.status == "OPEN" }
    val showUpdateBanner = when (updateUiState) {
        is UpdateUiState.Available -> updateUiState.release.tagName != skippedUpdateTag && updateUiState.release.tagName != dismissedBannerTag
        is UpdateUiState.Downloading,
        is UpdateUiState.Verifying,
        is UpdateUiState.ReadyToInstall,
        is UpdateUiState.Installing -> true
        else -> false
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 14.dp, end = 14.dp, top = 10.dp, bottom = 96.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // In-App Update Banner (visible whenever a newer release is available / downloading / ready)
        if (showUpdateBanner) {
            item(key = "update_banner") {
                HomeUpdateBannerCard(
                    updateUiState = updateUiState,
                    onOpenDetails = onOpenUpdaterDetails,
                    onStartUpdate = onStartOneTapUpdate,
                    onInstallNow = onInstallUpdateNow,
                    onDismiss = onDismissUpdateBanner
                )
            }
        }

        // Exam Countdown Card
        item(key = "exam_card") {
            ExamCountdownCard(
                appState = appState,
                partition = examPartition,
                selectedExamId = selectedHomeExamId,
                onSelectExam = onSelectExam,
                onAddExam = onAddExam,
                onLogExamScore = onLogExamScore,
                onOpenExamsTab = onOpenExamsTab
            )
        }

        // High Doubt Alert Card
        if (highDoubts > 0) {
            item(key = "high_doubts") {
                Surface(
                    modifier = Modifier.fillMaxWidth().clickable { onOpenDoubtsTab() },
                    shape = RoundedCornerShape(12.dp),
                    color = CortexColors.DangerBg,
                    border = BorderStroke(1.dp, CortexColors.DangerBorder)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(Icons.Rounded.WarningAmber, contentDescription = null, tint = CortexColors.DangerText, modifier = Modifier.size(20.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                "$highDoubts High-Priority Doubt(s) Open",
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = CortexColors.DangerText
                            )
                            Text("Tap to review and resolve in Hub", fontSize = 11.sp, color = CortexColors.TextSecondary)
                        }
                    }
                }
            }
        }

        // Active Timer Console
        if (activeSession != null) {
            item(key = "active_timer") {
                ActiveTimerConsole(
                    session = activeSession,
                    elapsedSeconds = liveElapsedSeconds,
                    onTogglePause = onTogglePauseTimer,
                    onCancel = onCancelTimer,
                    onComplete = onCompleteTimer
                )
            }
        }

        // Smart Daily Plan Header
        item(key = "plan_header") {
            Row(
                modifier = Modifier.fillMaxWidth().padding(top = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column {
                    Text(
                        "SMART DAILY PLAN",
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.ExtraBold,
                        letterSpacing = 0.8.sp,
                        color = CortexColors.TextSecondary
                    )
                    Text(
                        text = if (dailyPlan.isEmpty()) "No items scheduled for $selectedDate"
                        else "${dailyPlan.count { it.completed }}/${dailyPlan.size} completed",
                        fontSize = 11.sp,
                        color = CortexColors.TextMuted
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    SmallHeaderButton(label = "+ Plan Task", onClick = onPlanTask)
                    SmallHeaderButton(label = "↻ Gen", onClick = onGeneratePlan)
                }
            }
        }

        if (dailyPlan.isEmpty()) {
            item(key = "plan_empty") {
                CortexCard(bg = CortexColors.BgSubtle) {
                    Text(
                        "Your daily plan is clear. Tap \"+ Plan Task\" to schedule study work, or \"↻ Gen\" to auto-pull exam-focus weak topics.",
                        fontSize = 12.5.sp,
                        color = CortexColors.TextMuted,
                        lineHeight = 18.sp
                    )
                }
            }
        } else {
            items(dailyPlan, key = { "plan_${it.subj}_${it.topic}_${it.planId ?: it.revId ?: it.backlogId}" }) { item ->
                val matchesTimer = !item.completed &&
                    activeSession?.matchesTask(item.subj, item.topic, item.planId, item.backlogId) == true
                PlanItemCard(
                    item = item,
                    isActiveTimer = matchesTimer,
                    isTimerPaused = matchesTimer && activeSession?.isPaused == true,
                    onSkip = { onSkipPlanItem(item) },
                    onEdit = if (!item.completed && item.planId != null) { { onEditPlanItem(item) } } else null,
                    onDelete = if (item.planId != null) { { onDeletePlanItem(item) } } else null,
                    onCompleteActive = onCompleteTimer,
                    onStart = {
                        if (item.revId != null) {
                            val revObj = appState.revisions.firstOrNull { it.id == item.revId }
                            if (revObj != null) onOpenRevisionRecall(revObj) else onStartTimer(item)
                        } else {
                            onStartTimer(item)
                        }
                    }
                )
            }
        }

        // Daily Goal Card
        item(key = "daily_goal") {
            val goalH = round((homeMetrics.dailyGoalMinutes / 60.0) * 10.0) / 10.0
            val actH = round((homeMetrics.actualMinutes / 60.0) * 10.0) / 10.0
            CortexCard {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Column {
                        Text("DAILY STUDY GOAL", fontSize = 10.5.sp, fontWeight = FontWeight.Bold, color = CortexColors.TextMuted, letterSpacing = 0.6.sp)
                        Text(
                            "${homeMetrics.actualMinutes}m / ${homeMetrics.dailyGoalMinutes}m (${actH}h / ${goalH}h)",
                            fontSize = 13.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = CortexColors.Text
                        )
                    }
                    Text(
                        "${homeMetrics.goalPercent}%",
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Black,
                        color = if (homeMetrics.goalPercent >= 100) CortexColors.SuccessText else CortexColors.PrimaryText
                    )
                }
                Spacer(Modifier.height(8.dp))
                CortexProgressBar(
                    fraction = homeMetrics.goalPercent / 100f,
                    color = if (homeMetrics.goalPercent >= 100) CortexColors.Success else CortexColors.Primary,
                    height = 8.dp
                )
            }
        }

        // 4-Tile Quality Metrics
        item(key = "quality_metrics") {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("STUDY QUALITY METRICS", fontSize = 10.5.sp, fontWeight = FontWeight.Bold, color = CortexColors.TextMuted, letterSpacing = 0.6.sp)
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    MetricTile(
                        label = "ACCURACY",
                        value = homeMetrics.accuracyPercent?.let { "$it%" } ?: "—",
                        accent = CortexColors.PrimaryText,
                        modifier = Modifier.weight(1f)
                    )
                    MetricTile(
                        label = "AVG CONCEPT",
                        value = if (homeMetrics.avgUnderstanding > 0.0) "${String.format(java.util.Locale.ROOT, "%.1f", homeMetrics.avgUnderstanding)}/5" else "—",
                        accent = CortexColors.SuccessText,
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    MetricTile(
                        label = "REVISIONS DONE",
                        value = homeMetrics.revisionsDoneToday.toString(),
                        accent = CortexColors.Olympiad,
                        modifier = Modifier.weight(1f)
                    )
                    MetricTile(
                        label = "TIME LOGGED",
                        value = "${homeMetrics.actualMinutes}m",
                        accent = CortexColors.School,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }

        // Time Allocation Tiles
        item(key = "allocation") {
            CortexCard {
                Text("TIME ALLOCATION", fontSize = 10.5.sp, fontWeight = FontWeight.Bold, color = CortexColors.TextMuted, letterSpacing = 0.6.sp)
                Spacer(Modifier.height(8.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    AllocationMiniTile("SCHOOL", "${homeMetrics.schoolMinutes}m", CortexColors.School, CortexColors.SchoolBg, Modifier.weight(1f))
                    AllocationMiniTile("OLYMPIAD", "${homeMetrics.olympiadMinutes}m", CortexColors.Olympiad, CortexColors.OlympiadBg, Modifier.weight(1f))
                    AllocationMiniTile("FOUND.", "${homeMetrics.foundationMinutes}m", CortexColors.Foundation, CortexColors.FoundationBg, Modifier.weight(1f))
                }
            }
        }

        // New Learning CTA
        item(key = "cta") {
            Button(
                onClick = onNewLearningSession,
                modifier = Modifier.fillMaxWidth().height(50.dp),
                colors = ButtonDefaults.buttonColors(containerColor = CortexColors.Primary),
                shape = RoundedCornerShape(12.dp)
            ) {
                Icon(Icons.Rounded.Add, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("NEW LEARNING SESSION", fontWeight = FontWeight.ExtraBold, fontSize = 13.sp, letterSpacing = 0.5.sp, color = Color.White)
            }
        }
    }
}

@Composable
private fun ActiveTimerConsole(
    session: ActiveStudySessionState,
    elapsedSeconds: Long,
    onTogglePause: () -> Unit,
    onCancel: () -> Unit,
    onComplete: () -> Unit
) {
    val plannedSec = (session.plannedMin * 60L).coerceAtLeast(60L)
    val frac = (elapsedSeconds.toFloat() / plannedSec.toFloat()).coerceIn(0f, 1f)
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(Brush.linearGradient(listOf(CortexColors.TimerStart, CortexColors.TimerEnd)))
            .border(1.dp, if (session.isPaused) CortexColors.WarningBorder else CortexColors.PrimaryBorder, RoundedCornerShape(16.dp))
            .padding(14.dp)
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    CortexTag(
                        text = if (session.isPaused) "SESSION PAUSED" else "LIVE STUDY TIMER",
                        style = if (session.isPaused) TagStyle.WARNING else TagStyle.PRIMARY
                    )
                    Spacer(Modifier.height(5.dp))
                    Text("${session.subj} — ${session.topic}", fontSize = 14.5.sp, fontWeight = FontWeight.Bold, color = CortexColors.Text, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text("Planned: ${session.plannedMin}m • ${session.type}", fontSize = 11.sp, color = CortexColors.TextMuted)
                }
                Text(
                    text = NormalizationEngine.formatTimerSeconds(elapsedSeconds),
                    fontFamily = MonoFontFamily,
                    fontSize = 26.sp,
                    fontWeight = FontWeight.Black,
                    color = if (session.isPaused) CortexColors.WarningText else CortexColors.Text
                )
            }
            CortexProgressBar(fraction = frac, color = if (session.isPaused) CortexColors.Warning else CortexColors.PrimaryText, height = 6.dp)
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = onCancel,
                    border = BorderStroke(1.dp, CortexColors.DangerBorder),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.weight(0.9f).height(40.dp),
                    contentPadding = PaddingValues(horizontal = 8.dp)
                ) {
                    Icon(Icons.Rounded.Close, contentDescription = null, tint = CortexColors.DangerText, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Cancel", color = CortexColors.DangerText, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }
                OutlinedButton(
                    onClick = onTogglePause,
                    border = BorderStroke(1.dp, CortexColors.BorderStrong),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.weight(1f).height(40.dp),
                    contentPadding = PaddingValues(horizontal = 8.dp)
                ) {
                    Icon(
                        if (session.isPaused) Icons.Rounded.PlayArrow else Icons.Rounded.Pause,
                        contentDescription = null,
                        tint = CortexColors.Text,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(Modifier.width(4.dp))
                    Text(if (session.isPaused) "Resume" else "Pause", color = CortexColors.Text, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }
                Button(
                    onClick = onComplete,
                    colors = ButtonDefaults.buttonColors(containerColor = CortexColors.Success),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.weight(1.2f).height(40.dp),
                    contentPadding = PaddingValues(horizontal = 8.dp)
                ) {
                    Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = CortexColors.Bg, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Complete", color = CortexColors.Bg, fontSize = 12.sp, fontWeight = FontWeight.ExtraBold)
                }
            }
        }
    }
}

@Composable
private fun PlanItemCard(
    item: SmartPlanEngine.DailyPlanItem,
    isActiveTimer: Boolean = false,
    isTimerPaused: Boolean = false,
    onSkip: () -> Unit,
    onEdit: (() -> Unit)? = null,
    onDelete: (() -> Unit)? = null,
    onCompleteActive: () -> Unit = {},
    onStart: () -> Unit
) {
    val isRev = item.revId != null
    val isOverdue = item.type == "OVERDUE REVISION"
    val borderColor = when {
        item.completed -> CortexColors.SuccessBorder
        isActiveTimer && isTimerPaused -> CortexColors.WarningBorder
        isActiveTimer -> CortexColors.PrimaryBorder
        isOverdue -> CortexColors.DangerBorder
        else -> CortexColors.Border
    }
    CortexCard(border = borderColor, padding = PaddingValues(12.dp)) {
        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(5.dp), verticalAlignment = Alignment.CenterVertically) {
                    CortexTag(item.subj, categoryTagStyle(item.category))
                    if (isActiveTimer && !item.completed) {
                        CortexTag(
                            text = if (isTimerPaused) "PAUSED" else "LIVE",
                            style = if (isTimerPaused) TagStyle.WARNING else TagStyle.SUCCESS
                        )
                    } else {
                        CortexTag(
                            text = item.type,
                            style = when {
                                item.completed -> TagStyle.SUCCESS
                                isOverdue -> TagStyle.DANGER
                                isRev -> TagStyle.WARNING
                                item.type == "BACKLOG" -> TagStyle.NEUTRAL
                                else -> TagStyle.PRIMARY
                            }
                        )
                    }
                }
                Text(
                    text = item.topic,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                    color = if (item.completed) CortexColors.TextMuted else CortexColors.Text,
                    textDecoration = if (item.completed) TextDecoration.LineThrough else TextDecoration.None,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Text("${item.dur}m • ${item.chapter.ifBlank { "General" }}", fontSize = 11.sp, color = CortexColors.TextMuted)
            }
            if (!item.completed) {
                Spacer(Modifier.width(8.dp))
                Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Button(
                        onClick = if (isActiveTimer && !isTimerPaused) onCompleteActive else onStart,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = when {
                                isActiveTimer && isTimerPaused -> CortexColors.Warning
                                isActiveTimer -> CortexColors.Success
                                isRev -> CortexColors.Warning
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
                                isActiveTimer -> "Complete"
                                isRev -> "Recall"
                                else -> "Start"
                            },
                            color = if (isActiveTimer || isRev) CortexColors.Bg else Color.White,
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.ExtraBold
                        )
                    }
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = "Skip",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = CortexColors.TextMuted,
                            modifier = Modifier.clickable(onClick = onSkip).padding(horizontal = 4.dp, vertical = 2.dp)
                        )
                        if (onEdit != null) {
                            CortexIconActionButton(
                                isDanger = false,
                                contentDescription = "Edit planned task",
                                onClick = onEdit,
                                modifier = Modifier.size(26.dp)
                            )
                        }
                        if (onDelete != null) {
                            CortexIconActionButton(
                                isDanger = true,
                                contentDescription = "Delete planned task",
                                onClick = onDelete,
                                modifier = Modifier.size(26.dp)
                            )
                        }
                    }
                }
            } else if (onDelete != null) {
                Spacer(Modifier.width(8.dp))
                CortexIconActionButton(
                    isDanger = true,
                    contentDescription = "Delete completed planned task",
                    onClick = onDelete
                )
            }
        }
    }
}

@Composable
private fun SmallHeaderButton(label: String, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .background(CortexColors.Surface2)
            .border(1.dp, CortexColors.BorderStrong, RoundedCornerShape(8.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 6.dp)
    ) {
        Text(label, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = CortexColors.PrimaryText)
    }
}

@Composable
private fun MetricTile(label: String, value: String, accent: Color, modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(12.dp),
        color = CortexColors.CardBg,
        border = BorderStroke(1.dp, CortexColors.Border)
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Text(label, fontSize = 9.5.sp, fontWeight = FontWeight.Bold, color = CortexColors.TextMuted, letterSpacing = 0.5.sp)
            Spacer(Modifier.height(4.dp))
            Text(value, fontSize = 19.sp, fontWeight = FontWeight.Black, color = accent)
        }
    }
}

@Composable
private fun AllocationMiniTile(label: String, value: String, fg: Color, bg: Color, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .background(bg)
            .border(1.dp, fg.copy(alpha = 0.28f), RoundedCornerShape(10.dp))
            .padding(10.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(label, fontSize = 9.5.sp, fontWeight = FontWeight.Bold, color = fg)
        Spacer(Modifier.height(2.dp))
        Text(value, fontSize = 14.sp, fontWeight = FontWeight.ExtraBold, color = CortexColors.Text)
    }
}

@Composable
private fun HomeUpdateBannerCard(
    updateUiState: UpdateUiState,
    onOpenDetails: () -> Unit,
    onStartUpdate: (ReleaseInfo) -> Unit,
    onInstallNow: () -> Unit,
    onDismiss: (String) -> Unit
) {
    val borderColor = when (updateUiState) {
        is UpdateUiState.ReadyToInstall -> CortexColors.SuccessBorder
        else -> CortexColors.PrimaryBorder
    }
    CortexCard(border = borderColor, bg = CortexColors.CardBg, padding = PaddingValues(12.dp)) {
        when (updateUiState) {
            is UpdateUiState.Available -> {
                val rel = updateUiState.release
                val sizeLabel = if (rel.apkSizeBytes > 0L) DownloadProgress.formatMegabytes(rel.apkSizeBytes) else "APK"
                val bullets = rel.formattedNotes.take(2)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Icon(Icons.Rounded.SystemUpdate, contentDescription = null, tint = CortexColors.SuccessText, modifier = Modifier.size(16.dp))
                        CortexTag("v${BuildConfig.VERSION_NAME} → ${rel.tagName}", TagStyle.SUCCESS)
                        Text(sizeLabel, fontSize = 10.sp, color = CortexColors.TextMuted, fontWeight = FontWeight.SemiBold)
                    }
                    Icon(
                        Icons.Rounded.Close,
                        contentDescription = "Dismiss update banner",
                        tint = CortexColors.TextMuted,
                        modifier = Modifier.size(18.dp).clickable { onDismiss(rel.tagName) }
                    )
                }
                if (bullets.isNotEmpty()) {
                    Spacer(Modifier.height(5.dp))
                    bullets.forEach { line ->
                        Text("• $line", fontSize = 11.sp, color = CortexColors.TextSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
                Spacer(Modifier.height(8.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = { onStartUpdate(rel) },
                        colors = ButtonDefaults.buttonColors(containerColor = CortexColors.Primary),
                        shape = RoundedCornerShape(9.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                        modifier = Modifier.weight(1f).height(34.dp)
                    ) {
                        Text(
                            if (updateUiState.hasPartialDownload) "Resume Update" else "Update Now",
                            color = Color.White,
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.ExtraBold
                        )
                    }
                    OutlinedButton(
                        onClick = onOpenDetails,
                        border = BorderStroke(1.dp, CortexColors.BorderStrong),
                        shape = RoundedCornerShape(9.dp),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                        modifier = Modifier.height(34.dp)
                    ) {
                        Text("Details", color = CortexColors.TextSecondary, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
            is UpdateUiState.Downloading -> {
                val p = updateUiState.progress
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("Downloading ${updateUiState.release.tagName}… ${p.percent}%", fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = CortexColors.PrimaryText)
                    Text(DownloadProgress.formatSpeed(p.bytesPerSecond), fontSize = 10.5.sp, color = CortexColors.TextMuted)
                }
                Spacer(Modifier.height(5.dp))
                CortexProgressBar(fraction = p.percent / 100f, color = CortexColors.Primary, height = 6.dp)
                Spacer(Modifier.height(3.dp))
                val metaParts = buildList {
                    if (p.totalBytes > 0L) add("${DownloadProgress.formatMegabytes(p.downloadedBytes)} / ${DownloadProgress.formatMegabytes(p.totalBytes)}")
                    val eta = DownloadProgress.formatEta(p.etaSeconds)
                    if (eta.isNotEmpty()) add(eta)
                    if (p.retryAttempt > 1) add("Retry ${p.retryAttempt}/3")
                }
                if (metaParts.isNotEmpty()) {
                    Text(metaParts.joinToString(" • "), fontSize = 10.sp, color = CortexColors.TextMuted)
                }
            }
            is UpdateUiState.Verifying -> {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    CircularProgressIndicator(modifier = Modifier.size(15.dp), strokeWidth = 2.dp, color = CortexColors.PrimaryText)
                    Text("Verifying ${updateUiState.release.tagName} SHA-256 & signature…", fontSize = 11.5.sp, color = CortexColors.TextSecondary, fontWeight = FontWeight.SemiBold)
                }
            }
            is UpdateUiState.Installing -> {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    CircularProgressIndicator(modifier = Modifier.size(15.dp), strokeWidth = 2.dp, color = CortexColors.SuccessText)
                    Text("Opening Android installer for ${updateUiState.release.tagName}…", fontSize = 11.5.sp, color = CortexColors.SuccessText, fontWeight = FontWeight.SemiBold)
                }
            }
            is UpdateUiState.ReadyToInstall -> {
                Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Rounded.VerifiedUser, contentDescription = null, tint = CortexColors.SuccessText, modifier = Modifier.size(18.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text("${updateUiState.release.tagName} verified & ready!", fontSize = 12.sp, fontWeight = FontWeight.ExtraBold, color = CortexColors.SuccessText)
                        Text("Tap to install safely — all data is kept.", fontSize = 10.5.sp, color = CortexColors.TextMuted)
                    }
                    Button(
                        onClick = onInstallNow,
                        colors = ButtonDefaults.buttonColors(containerColor = CortexColors.Success),
                        shape = RoundedCornerShape(9.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                        modifier = Modifier.height(34.dp)
                    ) {
                        Text(
                            if (updateUiState.needsInstallPermission) "Allow" else "Install",
                            color = CortexColors.Bg,
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.ExtraBold
                        )
                    }
                }
            }
            else -> {}
        }
    }
}
