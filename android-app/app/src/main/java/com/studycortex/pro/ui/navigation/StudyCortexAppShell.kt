package com.studycortex.pro.ui.navigation

import android.app.DatePickerDialog
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import com.studycortex.pro.data.update.UpdateUiState
import com.studycortex.pro.ui.settings.SettingsBackupSheet
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoStories
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.Dashboard
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Timeline
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.studycortex.pro.domain.engine.NormalizationEngine
import com.studycortex.pro.ui.components.CortexAlertDialog
import com.studycortex.pro.ui.components.CortexCard
import com.studycortex.pro.ui.components.CortexConfirmDialog
import com.studycortex.pro.ui.home.HomeScreen
import com.studycortex.pro.ui.hub.DoubtBottomSheet
import com.studycortex.pro.ui.hub.ExamBottomSheet
import com.studycortex.pro.ui.hub.HubScreen
import com.studycortex.pro.ui.hub.MistakeBottomSheet
import com.studycortex.pro.ui.hub.ProblemBottomSheet
import com.studycortex.pro.ui.hub.TestBottomSheet
import com.studycortex.pro.ui.mock.ImportMockTestSheet
import com.studycortex.pro.ui.mock.MockTestResultOverlay
import com.studycortex.pro.ui.mock.MockTestRunnerOverlay
import com.studycortex.pro.ui.mock.MockTestStartSheet
import com.studycortex.pro.ui.progress.GoalBottomSheet
import com.studycortex.pro.ui.progress.ProgressScreen
import com.studycortex.pro.ui.revision.RevisionEvalSheet
import com.studycortex.pro.ui.revision.RevisionScreen
import com.studycortex.pro.ui.search.GlobalSearchOverlay
import com.studycortex.pro.ui.session.SessionBottomSheet
import com.studycortex.pro.ui.state.HubSubTab
import com.studycortex.pro.ui.state.MainTab
import com.studycortex.pro.ui.state.RevSubTab
import com.studycortex.pro.ui.state.SessionSheetMode
import com.studycortex.pro.ui.state.StudyCortexViewModel
import com.studycortex.pro.ui.study.StudyScreen
import com.studycortex.pro.ui.theme.CortexColors
import com.studycortex.pro.ui.theme.MonoFontFamily
import java.time.LocalDate

@Composable
fun StudyCortexAppShell(
    vm: StudyCortexViewModel,
    onRequestNotificationPermission: () -> Unit = {}
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    val appState by vm.appState.collectAsState()
    val selectedDate by vm.selectedDate.collectAsState()
    val realToday by vm.realToday.collectAsState()
    val currentTab by vm.currentTab.collectAsState()
    val activeSession by vm.activeSession.collectAsState()
    val liveElapsed by vm.liveElapsedSeconds.collectAsState()
    val headerDates by vm.headerDateOptions.collectAsState()
    val homeMetrics by vm.homeMetrics.collectAsState()
    val dailyPlan by vm.dailyPlan.collectAsState()
    val examPartition by vm.examPartition.collectAsState()
    val selectedHomeExamId by vm.selectedHomeExamId.collectAsState()
    val sessionSheet by vm.sessionSheet.collectAsState()
    val studySubTab by vm.studySubTab.collectAsState()
    val progressCategory by vm.progressCategory.collectAsState()
    val revSubTab by vm.revSubTab.collectAsState()
    val hubSubTab by vm.hubSubTab.collectAsState()
    val calYearMonth by vm.calYearMonth.collectAsState()
    val revEvalTarget by vm.revEvalTarget.collectAsState()
    val problemSheet by vm.problemSheet.collectAsState()
    val examSheet by vm.examSheet.collectAsState()
    val testSheet by vm.testSheet.collectAsState()
    val mistakeSheet by vm.mistakeSheet.collectAsState()
    val doubtSheet by vm.doubtSheet.collectAsState()
    val goalSheet by vm.goalSheet.collectAsState()
    val mockHistorySubTab by vm.mockHistorySubTab.collectAsState()
    val showImportMockSheet by vm.showImportMockSheet.collectAsState()
    val mockStartSheet by vm.mockStartSheet.collectAsState()
    val activeMockSession by vm.activeMockSession.collectAsState()
    val isMockRunnerOpen by vm.isMockRunnerOpen.collectAsState()
    val liveMockElapsed by vm.liveMockElapsedSeconds.collectAsState()
    val practiceMistakeSavedQIds by vm.practiceMistakeSavedQIds.collectAsState()
    val viewingMockAttempt by vm.viewingMockAttempt.collectAsState()
    val showSearchOverlay by vm.showSearchOverlay.collectAsState()
    val showSettingsSheet by vm.showSettingsSheet.collectAsState()
    val vaultMeta by vm.vaultMeta.collectAsState()
    val reminderPrefs by vm.reminderPrefs.collectAsState()
    val restorePoints by vm.restorePoints.collectAsState()
    val updateUiState by vm.updateUiState.collectAsState()
    val autoCheckUpdates by vm.autoCheckUpdates.collectAsState()
    val skippedUpdateTag by vm.skippedUpdateTag.collectAsState()
    val dismissedBannerTag by vm.dismissedBannerTag.collectAsState()
    val searchQuery by vm.searchQuery.collectAsState()
    val searchResults by vm.searchResults.collectAsState()
    val alertState by vm.alertState.collectAsState()
    val confirmState by vm.confirmState.collectAsState()

    var pendingImportMerge by remember { mutableStateOf(true) }

    val safFolderLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree()
    ) { uri ->
        if (uri != null) {
            try {
                val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                context.contentResolver.takePersistableUriPermission(uri, flags)
            } catch (_: Exception) {}
            vm.setSafFolderUri(uri)
        }
    }

    val exportJsonLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri != null) vm.exportJsonToUri(uri)
    }

    val importJsonLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) vm.importJsonFromUri(uri, pendingImportMerge)
    }

    val saveApkLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/vnd.android.package-archive")
    ) { uri ->
        if (uri != null) vm.exportDownloadedApkToUri(uri)
    }

    // Lifecycle observer for midnight rollover & foreground-only timer ticker
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> vm.setAppForeground(true)
                Lifecycle.Event.ON_PAUSE -> vm.setAppForeground(false)
                else -> {}
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    // Stack-ordered back button handling
    BackHandler(enabled = currentTab != MainTab.HOME || vm.hasAnyOpenOverlay) {
        vm.handleBackPress()
    }

    val realTodayStr = NormalizationEngine.formatLocalDate(realToday)
    val overdueRevCount = appState.revisions.count { it.status == "DUE" && it.scheduledDate <= realTodayStr }
    val highDoubts = appState.doubts.count { it.priority == "HIGH" && it.status == "OPEN" }
    val hasAlertDot = overdueRevCount > 0 || highDoubts > 0

    val showDatePicker = {
        val cur = NormalizationEngine.parseLocalDate(selectedDate) ?: LocalDate.now()
        DatePickerDialog(
            context,
            { _, year, month, dayOfMonth ->
                vm.selectDate(NormalizationEngine.formatLocalDate(LocalDate.of(year, month + 1, dayOfMonth)))
            },
            cur.year,
            cur.monthValue - 1,
            cur.dayOfMonth
        ).show()
    }

    val hasUpdateBadge = updateUiState is UpdateUiState.Available ||
        updateUiState is UpdateUiState.Downloading ||
        updateUiState is UpdateUiState.Verifying ||
        updateUiState is UpdateUiState.ReadyToInstall ||
        updateUiState is UpdateUiState.Installing

    Scaffold(
        containerColor = CortexColors.Bg,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            StickyAppHeader(
                selectedDate = selectedDate,
                headerDates = headerDates.map { it.isoDate to it.label },
                activeSessionRunning = activeSession != null,
                activeSessionPaused = activeSession?.isPaused == true,
                liveElapsedSeconds = liveElapsed,
                hasAlertDot = hasAlertDot,
                hasUpdateBadge = hasUpdateBadge,
                onSelectDate = vm::selectDate,
                onOpenDatePicker = showDatePicker,
                onOpenSearch = vm::openSearch,
                onOpenAlerts = {
                    val msg = buildString {
                        append("Overdue / Due Revisions: $overdueRevCount\n")
                        append("Open High-Priority Doubts: $highDoubts\n")
                        val nextExam = examPartition.upcoming.firstOrNull { !it.invalidDate }
                        if (nextExam != null) {
                            append("Next Exam: ${nextExam.exam.name} (${if (nextExam.days == 0) "Today" else "${nextExam.days}d left"})")
                        } else {
                            append("Upcoming Exams: None scheduled")
                        }
                    }
                    vm.showAlert("Alerts Summary", msg, secondaryLabel = if (overdueRevCount > 0) "Go to Revisions" else null) {
                        vm.selectRevSubTab(RevSubTab.DUE)
                        vm.selectTab(MainTab.REVISION)
                    }
                },
                onOpenSettings = vm::openSettings,
                onTapTimerChip = { vm.selectTab(MainTab.HOME) }
            )
        },
        bottomBar = {
            CortexBottomNav(
                currentTab = currentTab,
                overdueRevCount = overdueRevCount,
                onSelectTab = vm::selectTab
            )
        },
        floatingActionButton = {
            FloatingActionButton(
                onClick = { vm.openNewSessionSheet(SessionSheetMode.DEFAULT) },
                containerColor = CortexColors.Primary,
                contentColor = Color.White,
                shape = CircleShape
            ) {
                Icon(Icons.Rounded.Add, contentDescription = "Log Study Session")
            }
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .background(CortexColors.Bg)
        ) {
            when (currentTab) {
                MainTab.HOME -> HomeScreen(
                    appState = appState,
                    selectedDate = selectedDate,
                    homeMetrics = homeMetrics,
                    dailyPlan = dailyPlan,
                    examPartition = examPartition,
                    selectedHomeExamId = selectedHomeExamId,
                    activeSession = activeSession,
                    liveElapsedSeconds = liveElapsed,
                    updateUiState = updateUiState,
                    skippedUpdateTag = skippedUpdateTag,
                    dismissedBannerTag = dismissedBannerTag,
                    onOpenUpdaterDetails = vm::openSettings,
                    onStartOneTapUpdate = { rel -> vm.startOneTapUpdate(rel, autoInstall = true) },
                    onInstallUpdateNow = {
                        vm.launchInstallOrPermission { intent ->
                            context.startActivity(intent)
                        }
                    },
                    onDismissUpdateBanner = { tag -> vm.dismissHomeUpdateBanner(tag, skipPermanently = false) },
                    onSelectExam = vm::selectHomeExam,
                    onAddExam = { vm.openExamSheet() },
                    onLogExamScore = { exam -> vm.openTestSheet(convertFromExam = exam) },
                    onOpenExamsTab = {
                        vm.selectHubSubTab(HubSubTab.TESTS)
                        vm.selectTab(MainTab.HUB)
                    },
                    onOpenDoubtsTab = {
                        vm.selectHubSubTab(HubSubTab.DOUBTS)
                        vm.selectTab(MainTab.HUB)
                    },
                    onTogglePauseTimer = vm::togglePauseTimer,
                    onCancelTimer = vm::cancelTimerWithConfirm,
                    onCompleteTimer = vm::openCompleteTimerSheet,
                    onPlanTask = { vm.openNewSessionSheet(SessionSheetMode.PLAN) },
                    onGeneratePlan = vm::generateSmartPlan,
                    onSkipPlanItem = vm::skipPlanItem,
                    onEditPlanItem = { item ->
                        item.planId?.let { pid ->
                            appState.plannedSessions.firstOrNull { it.id == pid }?.let(vm::openEditPlanSheet)
                        }
                    },
                    onDeletePlanItem = { item ->
                        item.planId?.let { pid -> vm.deletePlannedSessionById(pid, "${item.subj} — ${item.topic}") }
                    },
                    onStartTimer = { item ->
                        onRequestNotificationPermission()
                        vm.startStudyTimer(item)
                    },
                    onOpenRevisionRecall = vm::openRevEval,
                    onNewLearningSession = { vm.openNewSessionSheet(SessionSheetMode.DEFAULT) }
                )
                MainTab.STUDY -> StudyScreen(
                    appState = appState,
                    selectedDate = selectedDate,
                    realTodayStr = realTodayStr,
                    activeSession = activeSession,
                    subTab = studySubTab,
                    onSelectSubTab = vm::selectStudySubTab,
                    onLogNewSession = { vm.openNewSessionSheet(SessionSheetMode.DEFAULT) },
                    onPlanTask = { vm.openNewSessionSheet(SessionSheetMode.PLAN) },
                    onStartPlannedTask = { item ->
                        onRequestNotificationPermission()
                        vm.startStudyTimer(item)
                    },
                    onEditPlan = vm::openEditPlanSheet,
                    onDeletePlan = vm::deletePlannedSession,
                    onEditSession = vm::openEditSessionSheet,
                    onDeleteSession = vm::deleteSession,
                    onStartBacklogNow = { item ->
                        onRequestNotificationPermission()
                        vm.startStudyTimer(item)
                    },
                    onDismissBacklog = { b -> vm.dismissBacklog(b.id, "${b.subject} — ${b.topic}") }
                )
                MainTab.PROGRESS -> ProgressScreen(
                    appState = appState,
                    selectedCategory = progressCategory,
                    onSelectCategory = vm::selectProgressCategory,
                    onAddGoal = { vm.openGoalSheet() },
                    onEditGoal = { vm.openGoalSheet(it) },
                    onUpdateGoalProgress = vm::updateGoalProgress,
                    onReopenGoal = vm::reopenGoal,
                    onDeleteGoal = vm::deleteGoal,
                    onDeleteTopic = { tp -> vm.deleteSyllabusTopic(tp.id, "${tp.subject} — ${tp.topic}") }
                )
                MainTab.REVISION -> RevisionScreen(
                    appState = appState,
                    selectedDate = selectedDate,
                    realTodayStr = realTodayStr,
                    subTab = revSubTab,
                    onSelectSubTab = vm::selectRevSubTab,
                    onEvaluateRevision = vm::openRevEval,
                    onDeleteRevision = vm::deleteRevision
                )
                MainTab.HUB -> HubScreen(
                    appState = appState,
                    examPartition = examPartition,
                    realToday = realToday,
                    subTab = hubSubTab,
                    calYearMonth = calYearMonth,
                    activeMockSession = activeMockSession,
                    activeMockElapsedSec = liveMockElapsed,
                    showMockHistorySubTab = mockHistorySubTab,
                    onSelectSubTab = vm::selectHubSubTab,
                    onSelectMockHistorySubTab = vm::selectMockHistorySubTab,
                    onOpenImportMockSheet = vm::openImportMockSheet,
                    onOpenMockStartSheet = vm::openMockStartSheet,
                    onResumeActiveMock = vm::resumeActiveMock,
                    onDiscardActiveMock = vm::discardActiveMockWithConfirm,
                    onDeleteMockTest = vm::deleteMockTest,
                    onViewMockAttemptResult = vm::openMockAttemptResult,
                    onRetakeMockAttempt = vm::retakeFromAttempt,
                    onDeleteMockAttempt = vm::deleteMockAttempt,
                    onPrevMonth = { vm.shiftCalendarMonth(-1) },
                    onNextMonth = { vm.shiftCalendarMonth(1) },
                    onJumpToday = vm::jumpCalendarToday,
                    onJumpToDate = { iso ->
                        vm.selectDate(iso)
                        vm.selectTab(MainTab.STUDY)
                    },
                    onAddProblem = { vm.openProblemSheet() },
                    onEditProblem = { vm.openProblemSheet(editing = it) },
                    onDeleteProblem = vm::deleteProblem,
                    onAddExam = { vm.openExamSheet() },
                    onEditExam = { vm.openExamSheet(editing = it) },
                    onDeleteExam = vm::deleteExam,
                    onLogExamScore = { ex -> vm.openTestSheet(convertFromExam = ex) },
                    onAddTest = { vm.openTestSheet() },
                    onEditTest = { vm.openTestSheet(editing = it) },
                    onDeleteTest = vm::deleteTest,
                    onAddMistake = { vm.openMistakeSheet() },
                    onEditMistake = { vm.openMistakeSheet(editing = it) },
                    onDeleteMistake = vm::deleteMistake,
                    onAddDoubt = { vm.openDoubtSheet() },
                    onEditDoubt = { vm.openDoubtSheet(editing = it) },
                    onToggleDoubtStatus = vm::toggleDoubtStatus,
                    onDeleteDoubt = vm::deleteDoubt
                )
            }
        }
    }

    // Active sheets & global dialogs
    sessionSheet?.let { st ->
        SessionBottomSheet(
            sheetState = st,
            appState = appState,
            selectedDate = selectedDate,
            onDismiss = vm::closeSessionSheet,
            onSaveSession = vm::saveSession,
            onSavePlan = vm::savePlannedSession
        )
    }

    revEvalTarget?.let { item ->
        RevisionEvalSheet(
            item = item,
            onDismiss = vm::closeRevEval,
            onSubmit = { und, recall, explain ->
                vm.submitRevisionEvaluation(item, und, recall, explain)
            }
        )
    }

    problemSheet?.let { pst ->
        ProblemBottomSheet(
            sheetState = pst,
            appState = appState,
            selectedDate = selectedDate,
            onDismiss = vm::closeProblemSheet,
            onSave = vm::saveProblem
        )
    }

    examSheet?.let { est ->
        ExamBottomSheet(
            sheetState = est,
            appState = appState,
            defaultDate = selectedDate,
            onDismiss = vm::closeExamSheet,
            onSave = vm::saveExam
        )
    }

    testSheet?.let { tst ->
        TestBottomSheet(
            sheetState = tst,
            appState = appState,
            selectedDate = selectedDate,
            onDismiss = vm::closeTestSheet,
            onSave = vm::saveTest
        )
    }

    mistakeSheet?.let { mst ->
        MistakeBottomSheet(
            sheetState = mst,
            appState = appState,
            selectedDate = selectedDate,
            onDismiss = vm::closeMistakeSheet,
            onSave = vm::saveMistake
        )
    }

    doubtSheet?.let { dst ->
        DoubtBottomSheet(
            sheetState = dst,
            appState = appState,
            selectedDate = selectedDate,
            onDismiss = vm::closeDoubtSheet,
            onSave = vm::saveDoubt
        )
    }

    goalSheet?.let { gst ->
        GoalBottomSheet(
            sheetState = gst,
            defaultDate = selectedDate,
            onDismiss = vm::closeGoalSheet,
            onSave = vm::saveGoal
        )
    }

    if (showImportMockSheet) {
        ImportMockTestSheet(
            appState = appState,
            defaultDate = realTodayStr,
            onDismiss = vm::closeImportMockSheet,
            onSaveMockTest = vm::saveImportedMockTest
        )
    }

    mockStartSheet?.let { mst ->
        MockTestStartSheet(
            mockTest = mst.mockTest,
            initialMode = mst.initialMode,
            onDismiss = vm::closeMockStartSheet,
            onLaunch = { mode, dur, shuffle ->
                vm.launchMockSession(
                    mockTest = mst.mockTest,
                    mode = mode,
                    durationMin = dur,
                    shuffleQuestions = shuffle
                )
            }
        )
    }

    if (showSearchOverlay) {
        GlobalSearchOverlay(
            query = searchQuery,
            results = searchResults,
            onQueryChange = vm::updateSearchQuery,
            onSelectResult = vm::navigateFromSearch,
            onClose = vm::closeSearch
        )
    }

    if (showSettingsSheet) {
        SettingsBackupSheet(
            appState = appState,
            vaultMeta = vaultMeta,
            reminderPrefs = reminderPrefs,
            restorePoints = restorePoints,
            updateUiState = updateUiState,
            autoCheckUpdates = autoCheckUpdates,
            onToggleAutoCheckUpdates = vm::setAutoCheckUpdates,
            onCheckForUpdates = { vm.checkForUpdates(silent = false) },
            onDownloadUpdate = { rel -> vm.startOneTapUpdate(rel, autoInstall = true) },
            onCancelDownload = vm::cancelUpdateDownload,
            onInstallUpdate = {
                vm.launchInstallOrPermission { intent ->
                    context.startActivity(intent)
                }
            },
            onAlternateInstall = {
                vm.triggerClassicFallbackInstall { intent ->
                    context.startActivity(intent)
                }
            },
            onSaveApk = { fileName ->
                saveApkLauncher.launch(fileName)
            },
            onOpenUrl = { url ->
                try {
                    context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
                } catch (_: Exception) {
                    vm.showAlert("Unable to Open Link", url)
                }
            },
            onRefreshRestorePoints = vm::refreshRestorePoints,
            onSaveDailyGoal = vm::saveDailyGoal,
            onPickSafFolder = { safFolderLauncher.launch(null) },
            onClearSafFolder = vm::clearSafFolder,
            onBackupNow = vm::backupNow,
            onExportJson = {
                val fileName = "StudyCORTEX_Backup_$realTodayStr.json"
                exportJsonLauncher.launch(fileName)
            },
            onShareJson = {
                vm.prepareShareJsonIntent { intent ->
                    context.startActivity(Intent.createChooser(intent, "Share StudyCORTEX Backup"))
                }
            },
            onImportJson = { mergeMode ->
                pendingImportMerge = mergeMode
                importJsonLauncher.launch(arrayOf("application/json", "text/plain", "*/*"))
            },
            onRestorePoint = vm::restoreFromPoint,
            onUpdateReminders = { enabled, h, m ->
                if (enabled) onRequestNotificationPermission()
                vm.updateReminders(enabled, h, m)
            },
            onResetAllData = vm::resetSystemDoubleConfirmed,
            onDismiss = vm::closeSettings
        )
    }

    viewingMockAttempt?.let { att ->
        MockTestResultOverlay(
            attempt = att,
            onClose = vm::closeMockAttemptResult,
            onSyncToTests = vm::syncMockAttemptToTests,
            onAddQuestionToMistakes = vm::addAttemptQuestionToMistakes,
            onRetakeFull = vm::retakeFromAttempt,
            onRetryMissedOnly = vm::retryMissedQuestionsFromAttempt
        )
    }

    val runningMock = activeMockSession
    if (isMockRunnerOpen && runningMock != null) {
        MockTestRunnerOverlay(
            session = runningMock,
            liveElapsedSeconds = liveMockElapsed,
            practiceMistakeSavedQIds = practiceMistakeSavedQIds,
            onSelectQuestionIndex = vm::selectMockQuestionIndex,
            onToggleOption = vm::toggleMockOption,
            onUpdateNumerical = vm::updateMockNumerical,
            onClearResponse = vm::clearMockResponse,
            onToggleMarkReview = vm::toggleMockMarkReview,
            onCheckPracticeAnswer = vm::checkMockPracticeAnswer,
            onSavePracticeMistake = vm::savePracticeQuestionToMistakes,
            onTogglePausePractice = vm::togglePausePracticeMock,
            onMinimizeAndKeepSaved = vm::minimizeActiveMockRunner,
            onSubmitMockTest = { vm.submitActiveMockTest(autoSubmittedByTimer = false) }
        )
    }

    alertState?.let { al ->
        CortexAlertDialog(
            title = al.title,
            message = al.message,
            onDismiss = vm::dismissAlert,
            secondaryActionLabel = al.secondaryLabel,
            onSecondaryAction = al.onSecondary
        )
    }

    confirmState?.let { cf ->
        CortexConfirmDialog(
            title = cf.title,
            message = cf.message,
            confirmLabel = cf.confirmLabel,
            isDestructive = cf.isDestructive,
            onConfirm = cf.onConfirm,
            onDismiss = vm::dismissConfirm
        )
    }
}

@Composable
private fun StickyAppHeader(
    selectedDate: String,
    headerDates: List<Pair<String, String>>,
    activeSessionRunning: Boolean,
    activeSessionPaused: Boolean,
    liveElapsedSeconds: Long,
    hasAlertDot: Boolean,
    hasUpdateBadge: Boolean,
    onSelectDate: (String) -> Unit,
    onOpenDatePicker: () -> Unit,
    onOpenSearch: () -> Unit,
    onOpenAlerts: () -> Unit,
    onOpenSettings: () -> Unit,
    onTapTimerChip: () -> Unit
) {
    var dateDropdownOpen by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(CortexColors.BgSubtle)
            .windowInsetsPadding(WindowInsets.statusBars)
            .border(width = 1.dp, color = CortexColors.Border)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column {
                Text(
                    "StudyCORTEX",
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Black,
                    color = CortexColors.Text,
                    letterSpacing = (-0.3).sp
                )
                Text(
                    "PRO • EXECUTIVE",
                    fontSize = 8.5.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = CortexColors.PrimaryText,
                    letterSpacing = 1.1.sp
                )
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onOpenSearch, modifier = Modifier.size(36.dp)) {
                    Icon(Icons.Rounded.Search, contentDescription = "Global Search", tint = CortexColors.TextSecondary, modifier = Modifier.size(20.dp))
                }
                Box {
                    IconButton(onClick = onOpenAlerts, modifier = Modifier.size(36.dp)) {
                        Icon(Icons.Rounded.Notifications, contentDescription = "Alerts", tint = CortexColors.TextSecondary, modifier = Modifier.size(20.dp))
                    }
                    if (hasAlertDot) {
                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .align(Alignment.TopEnd)
                                .offset(x = (-7).dp, y = 7.dp)
                                .clip(CircleShape)
                                .background(CortexColors.Danger)
                        )
                    }
                }
                Box {
                    IconButton(onClick = onOpenSettings, modifier = Modifier.size(36.dp)) {
                        Icon(Icons.Rounded.Settings, contentDescription = "Settings & Backup", tint = CortexColors.TextSecondary, modifier = Modifier.size(20.dp))
                    }
                    if (hasUpdateBadge) {
                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .align(Alignment.TopEnd)
                                .offset(x = (-7).dp, y = 7.dp)
                                .clip(CircleShape)
                                .background(CortexColors.Success)
                        )
                    }
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            // Date dropdown
            Box(modifier = Modifier.weight(1f)) {
                val activeLabel = headerDates.firstOrNull { it.first == selectedDate }?.second ?: selectedDate
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(9.dp))
                        .background(CortexColors.Surface2)
                        .border(1.dp, CortexColors.BorderStrong, RoundedCornerShape(9.dp))
                        .clickable { dateDropdownOpen = true }
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = activeLabel,
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = CortexColors.Text,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Icon(
                        Icons.Rounded.CalendarMonth,
                        contentDescription = "Pick date",
                        tint = CortexColors.PrimaryText,
                        modifier = Modifier
                            .size(16.dp)
                            .clickable(onClick = onOpenDatePicker)
                    )
                }
                DropdownMenu(
                    expanded = dateDropdownOpen,
                    onDismissRequest = { dateDropdownOpen = false },
                    containerColor = CortexColors.CardBg
                ) {
                    DropdownMenuItem(
                        text = { Text("Pick Any Date…", color = CortexColors.PrimaryText, fontWeight = FontWeight.Bold, fontSize = 12.5.sp) },
                        onClick = {
                            dateDropdownOpen = false
                            onOpenDatePicker()
                        }
                    )
                    headerDates.take(20).forEach { (iso, label) ->
                        DropdownMenuItem(
                            text = { Text(label, color = if (iso == selectedDate) CortexColors.PrimaryText else CortexColors.Text, fontSize = 12.5.sp) },
                            onClick = {
                                onSelectDate(iso)
                                dateDropdownOpen = false
                            }
                        )
                    }
                }
            }

            // Live timer chip when active
            if (activeSessionRunning) {
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(999.dp))
                        .background(if (activeSessionPaused) CortexColors.WarningBg else CortexColors.PrimaryLight)
                        .border(1.dp, if (activeSessionPaused) CortexColors.WarningBorder else CortexColors.PrimaryBorder, RoundedCornerShape(999.dp))
                        .clickable(onClick = onTapTimerChip)
                        .padding(horizontal = 9.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(6.dp)
                            .clip(CircleShape)
                            .background(if (activeSessionPaused) CortexColors.Warning else CortexColors.Success)
                    )
                    Text(
                        text = NormalizationEngine.formatTimerSeconds(liveElapsedSeconds),
                        fontFamily = MonoFontFamily,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = CortexColors.Text
                    )
                }
            }

            // Local Vault status pill
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(999.dp))
                    .background(CortexColors.SuccessBg)
                    .border(1.dp, CortexColors.SuccessBorder, RoundedCornerShape(999.dp))
                    .clickable(onClick = onOpenSettings)
                    .padding(horizontal = 8.dp, vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                Icon(Icons.Rounded.Shield, contentDescription = null, tint = CortexColors.SuccessText, modifier = Modifier.size(12.dp))
                Text("Local Vault", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = CortexColors.SuccessText)
            }
        }
    }
}

private data class NavDest(val tab: MainTab, val label: String, val icon: ImageVector)

@Composable
private fun CortexBottomNav(
    currentTab: MainTab,
    overdueRevCount: Int,
    onSelectTab: (MainTab) -> Unit
) {
    val items = listOf(
        NavDest(MainTab.HOME, "HOME", Icons.Rounded.Home),
        NavDest(MainTab.STUDY, "STUDY", Icons.AutoMirrored.Rounded.MenuBook),
        NavDest(MainTab.PROGRESS, "SYLLABUS", Icons.Rounded.Timeline),
        NavDest(MainTab.REVISION, "REVISION", Icons.Rounded.Repeat),
        NavDest(MainTab.HUB, "HUB", Icons.Rounded.Dashboard)
    )
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(CortexColors.BgSubtle)
            .windowInsetsPadding(WindowInsets.navigationBars)
            .border(width = 1.dp, color = CortexColors.Border)
            .padding(vertical = 6.dp, horizontal = 4.dp),
        horizontalArrangement = Arrangement.SpaceAround,
        verticalAlignment = Alignment.CenterVertically
    ) {
        items.forEach { dest ->
            val active = dest.tab == currentTab
            val fg = if (active) CortexColors.PrimaryText else CortexColors.TextLight
            Box(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(10.dp))
                    .background(if (active) CortexColors.PrimaryLight else Color.Transparent)
                    .clickable { onSelectTab(dest.tab) }
                    .padding(vertical = 6.dp),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Box {
                        Icon(dest.icon, contentDescription = dest.label, tint = fg, modifier = Modifier.size(20.dp))
                        if (dest.tab == MainTab.REVISION && overdueRevCount > 0) {
                            Box(
                                modifier = Modifier
                                    .size(7.dp)
                                    .align(Alignment.TopEnd)
                                    .offset(x = 3.dp, y = (-2).dp)
                                    .clip(CircleShape)
                                    .background(CortexColors.Danger)
                            )
                        }
                    }
                    Spacer(Modifier.height(2.dp))
                    Text(
                        dest.label,
                        fontSize = 9.sp,
                        fontWeight = if (active) FontWeight.ExtraBold else FontWeight.SemiBold,
                        color = fg,
                        letterSpacing = 0.4.sp,
                        maxLines = 1
                    )
                }
            }
        }
    }
}
