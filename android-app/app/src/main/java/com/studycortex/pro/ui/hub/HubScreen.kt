package com.studycortex.pro.ui.hub

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.studycortex.pro.domain.engine.ExamReadinessEngine
import com.studycortex.pro.domain.engine.NormalizationEngine
import com.studycortex.pro.domain.engine.ReportAnalyticsEngine
import com.studycortex.pro.domain.model.AppStateSnapshot
import com.studycortex.pro.domain.model.ActiveMockSessionState
import com.studycortex.pro.domain.model.DoubtItem
import com.studycortex.pro.domain.model.ExamItem
import com.studycortex.pro.domain.model.MistakeEntry
import com.studycortex.pro.domain.model.MockTest
import com.studycortex.pro.domain.model.MockTestAttempt
import com.studycortex.pro.domain.model.ProblemLog
import com.studycortex.pro.domain.model.TestRecord
import com.studycortex.pro.ui.mock.mockTestsTabItems
import com.studycortex.pro.ui.state.HubSubTab
import com.studycortex.pro.ui.theme.CortexColors
import java.time.LocalDate
import java.time.YearMonth

@Composable
fun HubScreen(
    appState: AppStateSnapshot,
    examPartition: ExamReadinessEngine.ExamPartition,
    realToday: LocalDate,
    subTab: HubSubTab,
    calYearMonth: YearMonth,
    activeMockSession: ActiveMockSessionState?,
    activeMockElapsedSec: Long,
    showMockHistorySubTab: Boolean,
    onSelectSubTab: (HubSubTab) -> Unit,
    onSelectMockHistorySubTab: (Boolean) -> Unit,
    onOpenImportMockSheet: () -> Unit,
    onOpenMockStartSheet: (MockTest, String) -> Unit,
    onResumeActiveMock: () -> Unit,
    onDiscardActiveMock: () -> Unit,
    onDeleteMockTest: (MockTest) -> Unit,
    onViewMockAttemptResult: (MockTestAttempt) -> Unit,
    onRetakeMockAttempt: (MockTestAttempt) -> Unit,
    onDeleteMockAttempt: (MockTestAttempt) -> Unit,
    onPrevMonth: () -> Unit,
    onNextMonth: () -> Unit,
    onJumpToday: () -> Unit,
    onJumpToDate: (String) -> Unit,
    onAddProblem: () -> Unit,
    onEditProblem: (ProblemLog) -> Unit,
    onDeleteProblem: (ProblemLog) -> Unit,
    onAddExam: () -> Unit,
    onEditExam: (ExamItem) -> Unit,
    onDeleteExam: (ExamItem) -> Unit,
    onLogExamScore: (ExamItem) -> Unit,
    onAddTest: () -> Unit,
    onEditTest: (TestRecord) -> Unit,
    onDeleteTest: (TestRecord) -> Unit,
    onAddMistake: () -> Unit,
    onEditMistake: (MistakeEntry) -> Unit,
    onDeleteMistake: (MistakeEntry) -> Unit,
    onAddDoubt: () -> Unit,
    onEditDoubt: (DoubtItem) -> Unit,
    onToggleDoubtStatus: (DoubtItem) -> Unit,
    onDeleteDoubt: (DoubtItem) -> Unit
) {
    var selectedCalDate by remember { mutableStateOf<String?>(null) }

    val tabs = listOf(
        HubSubTab.PROBLEMS to "Problems",
        HubSubTab.MOCK_TESTS to "Mock Tests",
        HubSubTab.TESTS to "Tests / Exams",
        HubSubTab.MISTAKES to "Mistakes",
        HubSubTab.DOUBTS to "Doubts",
        HubSubTab.CALENDAR to "Calendar",
        HubSubTab.REPORTS to "Reports"
    )

    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(CortexColors.BgSubtle)
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 12.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            tabs.forEach { (tab, label) ->
                val active = tab == subTab
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(999.dp))
                        .background(if (active) CortexColors.PrimaryLight else CortexColors.Surface2)
                        .border(
                            1.dp,
                            if (active) CortexColors.PrimaryBorder else CortexColors.Border,
                            RoundedCornerShape(999.dp)
                        )
                        .clickable { onSelectSubTab(tab) }
                        .padding(horizontal = 13.dp, vertical = 7.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        label,
                        fontSize = 11.5.sp,
                        fontWeight = if (active) FontWeight.ExtraBold else FontWeight.SemiBold,
                        color = if (active) CortexColors.PrimaryText else CortexColors.TextSecondary,
                        maxLines = 1
                    )
                }
            }
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 14.dp, end = 14.dp, top = 10.dp, bottom = 96.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            when (subTab) {
                HubSubTab.PROBLEMS -> problemsTabItems(
                    appState = appState,
                    onAdd = onAddProblem,
                    onEdit = onEditProblem,
                    onDelete = onDeleteProblem
                )
                HubSubTab.MOCK_TESTS -> mockTestsTabItems(
                    appState = appState,
                    activeMockSession = activeMockSession,
                    activeMockElapsedSec = activeMockElapsedSec,
                    showHistorySubTab = showMockHistorySubTab,
                    onSelectHistorySubTab = onSelectMockHistorySubTab,
                    onOpenImportSheet = onOpenImportMockSheet,
                    onOpenStartSheet = onOpenMockStartSheet,
                    onResumeActiveMock = onResumeActiveMock,
                    onDiscardActiveMock = onDiscardActiveMock,
                    onDeleteMockTest = onDeleteMockTest,
                    onViewAttemptResult = onViewMockAttemptResult,
                    onRetakeFromAttempt = onRetakeMockAttempt,
                    onDeleteAttempt = onDeleteMockAttempt
                )
                HubSubTab.TESTS -> testsExamsTabItems(
                    appState = appState,
                    examPartition = examPartition,
                    onAddExam = onAddExam,
                    onEditExam = onEditExam,
                    onDeleteExam = onDeleteExam,
                    onLogExamScore = onLogExamScore,
                    onAddTest = onAddTest,
                    onEditTest = onEditTest,
                    onDeleteTest = onDeleteTest
                )
                HubSubTab.MISTAKES -> mistakesTabItems(
                    appState = appState,
                    onAdd = onAddMistake,
                    onEdit = onEditMistake,
                    onDelete = onDeleteMistake
                )
                HubSubTab.DOUBTS -> doubtsTabItems(
                    appState = appState,
                    onAdd = onAddDoubt,
                    onEdit = onEditDoubt,
                    onToggleStatus = onToggleDoubtStatus,
                    onDelete = onDeleteDoubt
                )
                HubSubTab.CALENDAR -> calendarTabItems(
                    appState = appState,
                    yearMonth = calYearMonth,
                    realToday = realToday,
                    onPrevMonth = onPrevMonth,
                    onNextMonth = onNextMonth,
                    onJumpToday = onJumpToday,
                    onDaySelected = { iso -> selectedCalDate = iso }
                )
                HubSubTab.REPORTS -> reportsTabItems(
                    appState = appState,
                    realToday = realToday
                )
            }
        }
    }

    selectedCalDate?.let { iso ->
        val events = remember(appState, iso) { ReportAnalyticsEngine.getEventsForDate(appState, iso) }
        AlertDialog(
            onDismissRequest = { selectedCalDate = null },
            containerColor = CortexColors.CardBg,
            titleContentColor = CortexColors.Text,
            textContentColor = CortexColors.TextSecondary,
            title = {
                Text(
                    NormalizationEngine.formatReadableDate(iso) + " ($iso)",
                    fontSize = 15.5.sp,
                    fontWeight = FontWeight.ExtraBold
                )
            },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    if (events.isEmpty()) {
                        Text("No events logged on this date.", fontSize = 13.sp, color = CortexColors.TextMuted)
                    } else {
                        events.forEach { ev ->
                            Text(ev, fontSize = 12.5.sp, color = CortexColors.TextSecondary, lineHeight = 18.sp)
                        }
                    }
                    Spacer(Modifier.height(2.dp))
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        selectedCalDate = null
                        onJumpToDate(iso)
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = CortexColors.Primary),
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Text("View Date", color = Color.White, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                OutlinedButton(
                    onClick = { selectedCalDate = null },
                    border = BorderStroke(1.dp, CortexColors.BorderStrong),
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Text("Close", color = CortexColors.TextSecondary)
                }
            }
        )
    }
}
